package com.kiloxgo.kuri

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import android.webkit.CookieManager
import android.webkit.WebSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Dispatcher
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resumeWithException

/** 页面需要登录才能看。 */
internal class LoginRequired : IOException("这里需要登录论坛账号才能查看")

/** 登录状态就是论坛的 Cookie，由系统 CookieManager 保存，WebView 登录后这里直接可用。 */
internal object Session {
    const val loginUrl = "${ForumHost}member.php?mod=logging&action=login&mobile=2"

    fun signedIn(): Boolean = CookieManager.getInstance().getCookie(ForumHost).orEmpty().split(';')
        .any { it.substringBefore('=').trim().endsWith("_auth") && it.substringAfter('=', "").isNotBlank() }

    fun signOut(done: () -> Unit) {
        // 应用内的 WebView 只访问论坛，清空即退出。
        CookieManager.getInstance().removeAllCookies {
            CookieManager.getInstance().flush()
            done()
        }
    }

    val jar = object : CookieJar {
        override fun loadForRequest(url: HttpUrl): List<Cookie> =
            if (!trusted(url.host)) emptyList()
            else CookieManager.getInstance().getCookie(url.toString()).orEmpty().split(';')
                .mapNotNull { Cookie.parse(url, it.trim()) }

        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            if (trusted(url.host)) cookies.forEach { CookieManager.getInstance().setCookie(url.toString(), it.toString()) }
        }
    }

    fun trusted(host: String?) = host == "yamibo.com" || host?.endsWith(".yamibo.com") == true
}

internal object Http {
    private lateinit var pages: OkHttpClient
    private lateinit var quick: OkHttpClient
    private lateinit var images: OkHttpClient
    private lateinit var agent: String
    private lateinit var disk: Cache
    private val gate = Mutex()
    private var lastRequest = 0L

    fun start(context: Context) {
        if (::pages.isInitialized) return
        agent = runCatching { WebSettings.getDefaultUserAgent(context) }.getOrDefault("Mozilla/5.0 (Linux; Android)")
        disk = Cache(File(context.cacheDir, "images"), 256L * 1024 * 1024)
        // 同时下载的数量由 Images 控制，默认的每站 5 个会让头像和大图互相等。
        val dispatcher = Dispatcher().apply { maxRequestsPerHost = 12 }
        pages = OkHttpClient.Builder().dispatcher(dispatcher).cookieJar(Session.jar).callTimeout(30, TimeUnit.SECONDS).build()
        quick = pages.newBuilder().connectTimeout(6, TimeUnit.SECONDS).readTimeout(6, TimeUnit.SECONDS).build()
        // 附件不会改动，强制缓存一个月，重看不重复下载。
        // 网站按连接限速，HTTP/2 会把所有图片挤进同一条连接，几张图要五六秒；分开连接后多在一秒内。
        images = pages.newBuilder().protocols(listOf(Protocol.HTTP_1_1)).cache(disk).callTimeout(90, TimeUnit.SECONDS).addNetworkInterceptor { chain ->
            val response = chain.proceed(chain.request())
            if (!response.isSuccessful) response
            else response.newBuilder().removeHeader("Pragma").removeHeader("Vary")
                .header("Cache-Control", "max-age=2592000").build()
        }.build()
    }

    data class Page(val html: String, val url: String)

    /** 请求论坛页面。两次请求至少间隔 400 毫秒，避免给网站添负担。 */
    suspend fun page(url: String): Page = try {
        load(quick, request(url))
    } catch (error: IOException) {
        // 闲置连接可能已经失效却没有报错，一直等下去没有结果。换一条新连接再试一次，只用于读取页面。
        if (error !is InterruptedIOException && error.cause !is InterruptedIOException) throw error
        // 关闭加密连接也要收发数据，不能放在主线程。
        withContext(Dispatchers.IO) { pages.connectionPool.evictAll() }
        load(pages, request(url))
    }

    /** 提交表单。连接中断时不自动重发，免得同一条内容发出两次。 */
    suspend fun submit(url: String, fields: List<Pair<String, String>>): Page {
        val target = request(url)
        if (!Session.trusted(target.url.host)) throw IOException("链接无效")
        val body = FormBody.Builder(Charsets.UTF_8).apply { fields.forEach { (name, value) -> add(name, value) } }.build()
        return load(pages.newBuilder().retryOnConnectionFailure(false).build(), target.newBuilder().post(body).build())
    }

    /** 上传图片。大图较久，超时放宽。 */
    suspend fun upload(url: String, fields: List<Pair<String, String>>, picture: Picture): Page {
        val target = request(url)
        if (!Session.trusted(target.url.host)) throw IOException("链接无效")
        val body = MultipartBody.Builder().setType(MultipartBody.FORM).apply { fields.forEach { (name, value) -> addFormDataPart(name, value) } }
            .addFormDataPart("Filedata", picture.name, picture.bytes.toRequestBody(picture.type.toMediaType())).build()
        val client = pages.newBuilder().retryOnConnectionFailure(false).callTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()
        return load(client, target.newBuilder().post(body).build())
    }

    /** 登录页和登录提交。别处跳到登录页表示没有登录，这里则是正常页面。 */
    suspend fun signInPage(url: String, fields: List<Pair<String, String>>? = null): Page {
        val target = request(url)
        if (!Session.trusted(target.url.host)) throw IOException("链接无效")
        if (fields == null) return load(pages, target, true)
        val body = FormBody.Builder(Charsets.UTF_8).apply { fields.forEach { (name, value) -> add(name, value) } }.build()
        return load(pages.newBuilder().retryOnConnectionFailure(false).build(), target.newBuilder().post(body).build(), true)
    }

    private suspend fun load(client: OkHttpClient, request: Request, signing: Boolean = false): Page {
        gate.withLock {
            delay((lastRequest + 400 - System.currentTimeMillis()).coerceIn(0, 400))
            lastRequest = System.currentTimeMillis()
        }
        return withContext(Dispatchers.IO) {
            client.newCall(request).await().use { response ->
                val final = response.request.url
                if (!signing && final.encodedPath.endsWith("member.php") && final.queryParameter("mod") == "logging") throw LoginRequired()
                if (response.code == 403 || response.code == 405) throw IOException("访问被网站防护拦截，请稍后再试")
                if (!response.isSuccessful) throw IOException("论坛暂时无法访问（${response.code}）")
                Page(response.body?.string().orEmpty(), final.toString())
            }
        }
    }

    /** 论坛以外的接口，不带论坛的登录状态。 */
    suspend fun outside(url: String): String = withContext(Dispatchers.IO) {
        try {
            pages.newCall(Request.Builder().url(url).header("User-Agent", "Kuri").build()).await().use { response ->
                if (!response.isSuccessful) throw IOException("GitHub 暂时无法访问（${response.code}），稍后再试")
                response.body?.string().orEmpty()
            }
        } catch (error: IOException) {
            throw if (error.message?.startsWith("GitHub") == true) error else IOException("连不上 GitHub，检查网络后再试", error)
        }
    }

    suspend fun image(url: String): ByteArray = withContext(Dispatchers.IO) {
        images.newCall(request(url)).await().use { response ->
            if (!response.isSuccessful) throw IOException("图片加载失败（${response.code}）")
            try {
                response.body?.bytes() ?: throw IOException("图片为空")
            } catch (error: IOException) {
                throw IOException("图片下载中断", error)
            }
        }
    }

    fun cacheSize(): Long = runCatching { disk.size() }.getOrDefault(0L)
    /** 图片强制缓存一个月，换过头像后要把旧的去掉。 */
    fun forget(part: String) { runCatching { val all = disk.urls(); while (all.hasNext()) if (part in all.next()) all.remove() } }
    fun clearCache() { runCatching { disk.evictAll() } }

    private fun request(url: String): Request {
        val target = url.toHttpUrlOrNull() ?: throw IOException("链接无效")
        return Request.Builder().url(target).header("User-Agent", agent).apply {
            if (Session.trusted(target.host)) header("Referer", ForumHost)
        }.build()
    }

    private suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (!continuation.isCancelled) continuation.resumeWithException(IOException("网络连接失败，请检查网络后重试", e))
            }

            override fun onResponse(call: Call, response: Response) {
                if (continuation.isActive) continuation.resumeWith(Result.success(response)) else response.close()
            }
        })
    }
}

/** 论坛请求。解析放在后台线程。 */
internal object Forum {
    private suspend fun <T> fetch(url: String, parse: (String) -> T): T {
        val page = Http.page(url)
        return withContext(Dispatchers.Default) { parse(page.html) }
    }

    suspend fun home(): ForumHome = fetch("${ForumHost}forum.php?mobile=2", ForumParser::home)

    fun boardUrl(id: String) = "${ForumHost}forum.php?mod=forumdisplay&fid=$id&mobile=2"

    suspend fun board(url: String, page: Int): BoardPage = fetch("$url&page=$page", ForumParser::board)

    suspend fun thread(id: String, page: Int, authorId: String?, reversed: Boolean = false): ThreadPage =
        fetch(threadUrl(id, page) + authorId?.let { "&authorid=$it" }.orEmpty() + (if (reversed) "&ordertype=1" else ""), ForumParser::thread)

    fun threadUrl(id: String, page: Int = 1) = "${ForumHost}forum.php?mod=viewthread&tid=$id&page=$page&mobile=2"

    data class Location(val thread: String, val page: Int, val post: String?)

    /** 楼层链接要经过一次跳转才知道在第几页。 */
    suspend fun locate(url: String): Location? {
        val final = Http.page(url).url
        val thread = ForumParser.threadId(final) ?: return null
        val page = ForumParser.query(final, "page")
            ?: Regex("thread-\\d+-(\\d+)-").find(final)?.groupValues?.get(1)
        return Location(thread, page?.toIntOrNull() ?: 1, ForumParser.query(url, "pid"))
    }

    fun spaceUrl(uid: String, section: String) = "${ForumHost}home.php?mod=space&uid=$uid&do=$section&mobile=2"
    fun blogUrl(uid: String, id: String) = spaceUrl(uid, "blog") + "&id=$id"

    fun replyUrl(board: String, thread: String, post: String?) =
        "${ForumHost}forum.php?mod=post&action=reply&fid=$board&tid=$thread${post?.let { "&repquote=$it" }.orEmpty()}&mobile=2"

    /** uid 为空时是自己的资料。 */
    suspend fun profile(uid: String?): Profile = fetch(
        if (uid == null) "${ForumHost}home.php?mod=space&do=profile&mycenter=1&mobile=2" else spaceUrl(uid, "profile"), SpaceParser::profile)

    /** 空间里的栏目。手机版说没有页面时，到电脑版确认是不是主人设了隐私。 */
    private suspend fun <T> section(url: String, parse: (String) -> T): T = try {
        fetch(url, parse)
    } catch (error: ForumNotice) {
        if ("mod=space" !in url || !SpaceParser.noMobilePage(error.message)) throw error
        val desktop = url.replace("mobile=2", "mobile=no").let { if ("mobile=" in it) it else "$it&mobile=no" }
        throw if (fetch(desktop, SpaceParser::isPrivate)) PrivateSpace() else ForumNotice("论坛没有给这一栏做手机页面，暂时看不了")
    }

    suspend fun feed(url: String, page: Int): FeedPage = section(if (page == 1) url else "$url&page=$page", SpaceParser::feed)

    suspend fun blog(uid: String, id: String, page: Int): BlogPage = fetch("${blogUrl(uid, id)}&page=$page") { SpaceParser.blog(id, it) }

    /** 手机版页面没有表态，从电脑版的局部刷新接口取。clickid 只是必填，不影响结果。 */
    suspend fun reactions(id: String): Reactions =
        fetch("${ForumHost}home.php?mod=spacecp&ac=click&op=show&clickid=1&idtype=blogid&id=$id&mobile=no&inajax=1", SpaceParser::reactions)

    suspend fun react(item: Reaction) {
        val result = Http.page(item.link + "&mobile=no&inajax=1").html
        withContext(Dispatchers.Default) { SpaceParser.requireReacted(result) }
    }

    /** 返回结果和可翻页的地址。 */
    suspend fun search(text: String): Pair<FeedPage, String> {
        val form = fetch("${ForumHost}search.php?mod=forum&mobile=2") { SpaceParser.form(it, "input[name=srchtxt]") }
        val result = Http.submit(form.action, form.with(mapOf("srchtxt" to text, "searchsubmit" to "yes")).fields)
        return withContext(Dispatchers.Default) { SpaceParser.feed(result.html) } to result.url
    }

    /** 取表单、填入内容、提交。formhash 等字段都以提交前最新的页面为准。 */
    suspend fun send(url: String, marker: String, values: Map<String, String?>, repeated: List<Pair<String, String>> = emptyList()) {
        val dialog = "inajax=1" in url
        val names = repeated.map { it.first }.toSet()
        val form = fetch(url) { SpaceParser.form(SpaceParser.unwrap(it), marker) }.with(values)
        val result = Http.submit(form.action, form.fields.filter { it.first !in names } + repeated)
        if (dialog) return withContext(Dispatchers.Default) { SpaceParser.requireDialog(result.html) }
        withContext(Dispatchers.Default) { SpaceParser.requireSuccess(result.html, form.action.toHttpUrlOrNull().toString(), result.url) }
    }

    suspend fun vote(thread: String, options: List<String>) =
        send(threadUrl(thread), "input[name^=pollanswers]", emptyMap(), options.map { "pollanswers[]" to it })

    private fun dialog(action: String, thread: String, post: String) =
        "${ForumHost}forum.php?mod=misc&action=$action&tid=$thread&pid=$post&mobile=2&inajax=1&handlekey=kuri"

    fun rateUrl(thread: String, post: String) = dialog("rate", thread, post)
    fun commentUrl(thread: String, post: String) = dialog("comment", thread, post)

    suspend fun rateForm(thread: String, post: String): RateForm = fetch(rateUrl(thread, post), PostTools::rateForm)
    suspend fun ratings(thread: String, post: String): List<Rating> = fetch(dialog("viewratings", thread, post), PostTools::ratings)

    /** 手机版的日志表单没有隐私设置，直接用它保存会把私密日志变成公开，所以用电脑版表单。 */
    fun blogFormUrl(id: String?) =
        "${ForumHost}home.php?mod=spacecp&ac=blog${id?.let { "&blogid=$it&op=edit" }.orEmpty()}&mobile=no"

    private fun api(module: String) = "${ForumHost}api/mobile/index.php?version=4&module=$module"

    /** 和网页列表同样的筛选条件，换成接口再问一次，只为拿附图地址。 */
    suspend fun covers(url: String, page: Int): Map<String, String> =
        fetch(api("forumdisplay") + url.substringAfter("mod=forumdisplay").replace("&mobile=2", "") + "&page=$page", AccountParser::covers)

    suspend fun cover(thread: String): String? = fetch(api("viewthread&ppp=5&tid=$thread"), AccountParser::cover)

    suspend fun overview(): Overview = fetch(api("profile"), AccountParser::overview)

    suspend fun dialogs(page: Int): Paged<Unit, Dialog> = fetch(api("mypm&page=$page")) { json ->
        AccountParser.dialogs(json).let { Paged(Unit, it.first, it.second) }
    }

    /** page 为 0 时取最新的一页。 */
    suspend fun conversation(uid: String, page: Int): Conversation =
        fetch(api("mypm&subop=view&touid=$uid${if (page > 0) "&page=$page" else ""}"), AccountParser::conversation)

    suspend fun favorites(page: Int): Paged<Unit, Favorite> = fetch(api("myfavthread&page=$page")) { json ->
        AccountParser.favorites(json).let { Paged(Unit, it.first, it.second) }
    }

    fun chatUrl(uid: String) = "${ForumHost}home.php?mod=space&do=pm&subop=view&touid=$uid&mobile=2"
    fun messageUrl(uid: String) = "${ForumHost}home.php?mod=spacecp&ac=pm&touid=$uid&mobile=2"
    fun favoriteUrl(thread: String) = "${ForumHost}home.php?mod=spacecp&ac=favorite&type=thread&id=$thread&mobile=2"
    fun unfavoriteUrl(id: String) = "${ForumHost}home.php?mod=spacecp&ac=favorite&op=delete&favid=$id&type=all&mobile=2"
    const val avatarFormUrl = "${ForumHost}home.php?mod=spacecp&ac=avatar&mobile=no"
    const val signUrl = "${ForumHost}plugin.php?id=zqlj_sign&mobile=2"
    val creditUrl = "${ForumHost}home.php?mod=spacecp&ac=credit&op=log&mobile=2"

    /** 头像按用户编号存放，路径是固定规则。 */
    fun avatarUrl(uid: String): String {
        val id = uid.padStart(9, '0')
        return "${ForumHost}uc_server/data/avatar/${id.take(3)}/${id.substring(3, 5)}/${id.substring(5, 7)}/${id.substring(7)}_avatar_middle.jpg"
    }

    suspend fun credits(url: String, page: Int): Paged<List<FeedTab>, CreditEntry> =
        fetch("$url&page=$page") { html -> AccountPages.credits(html).let { Paged(it.tabs, it.entries, it.pages) } }

    suspend fun albums(url: String, page: Int): Paged<List<FeedTab>, Album> =
        section("$url&page=$page") { html -> AccountPages.albums(html).let { Paged(it.tabs, it.albums, it.pages) } }

    suspend fun album(url: String, page: Int): Paged<String, String> =
        section("$url&page=$page") { html -> AccountPages.albums(html).let { Paged(it.name, it.pictures, it.pages) } }

    const val profileFormUrl = "${ForumHost}home.php?mod=spacecp&ac=profile&op=base&mobile=2"

    suspend fun profileForm(): Pair<SiteForm, List<FormItem>> =
        fetch(profileFormUrl) { SpaceParser.form(it, "input[name=profilesubmit]") to AccountPages.profileItems(it) }

    suspend fun form(url: String, marker: String): SiteForm = fetch(url) { SpaceParser.form(it, marker) }

    suspend fun ticket(url: String): Ticket = fetch(url, UploadParser::ticket)

    private fun passport(ticket: Ticket) = listOf("uid" to ticket.uid, "hash" to ticket.hash)

    /** 帖子和回复的附图。 */
    suspend fun attach(ticket: Ticket, picture: Picture): Uploaded = UploadParser.attachment(
        Http.upload("${ForumHost}misc.php?mod=swfupload&operation=upload&type=image&inajax=yes&infloat=yes&simple=2", passport(ticket), picture).html)

    const val albumFormUrl = "${ForumHost}home.php?mod=spacecp&ac=upload&mobile=no"

    /** 传进自己的相册空间，返回图片编号和地址。日志配图也走这里。 */
    suspend fun uploadPicture(ticket: Ticket, picture: Picture): Pair<String, String> = UploadParser.picture(
        Http.upload("${ForumHost}misc.php?mod=swfupload&action=swfupload&operation=album", passport(ticket), picture).html)

    /** 头像由用户中心接收，地址里带一次性凭据，从设置页面取。 */
    suspend fun changeAvatar(sizes: List<String>) {
        val target = avatarTarget(Http.page(avatarFormUrl).html)
        val result = Http.submit(target, sizes.mapIndexed { index, data -> "avatar${index + 1}" to data }).html
        if ("success" !in result || "failure" in result || "success=\"0\"" in result) throw ForumNotice("论坛没有接受这个头像，换一张试试")
        Images.forget("/avatar/")
        withContext(Dispatchers.IO) { Http.forget("/avatar/") }
    }

    fun avatarTarget(html: String): String =
        Regex("stl_src,(https://[^,\"]+)").find(html)?.groupValues?.get(1) ?: throw ForumNotice("论坛没有给出上传头像的入口")

    suspend fun districts(path: List<String>): List<District> {
        val ids = listOf("countryid", "pid", "cid", "did", "coid").mapIndexed { index, name -> "&$name=${path.getOrElse(index) { "0" }}" }.joinToString("")
        val names = listOf("country", "province", "city", "district", "community").zip(DistrictParser.levels) { name, field -> "&$name=birth$field" }.joinToString("")
        return fetch("${ForumHost}home.php?mod=misc&ac=ajax&op=district&container=birthdistrictbox&containertype=birth$names$ids&level=${path.size}&showlevel=1&inajax=1") {
            DistrictParser.options(it, path.size)
        }
    }

    /** 成功与否以论坛发下的登录 Cookie 为准。 */
    suspend fun signIn(user: String, password: String, question: Int, answer: String) {
        val page = Http.signInPage(Session.loginUrl).html
        if ("seccodeverify" in page || "seccodehash" in page) throw ForumNotice("这次登录需要验证码，请用下面的网页登录")
        val form = withContext(Dispatchers.Default) { SpaceParser.form(page, "input[name=username]") }
            .with(mapOf("username" to user, "password" to password, "questionid" to "$question", "answer" to if (question > 0) answer else ""))
        val result = Http.signInPage(form.action, form.fields).html
        if (Session.signedIn()) { CookieManager.getInstance().flush(); return }
        throw ForumNotice(withContext(Dispatchers.Default) { SpaceParser.notice(result) } ?: "没有登录成功，请检查账号密码，或用下面的网页登录")
    }

    suspend fun blogForm(id: String?): SiteForm = fetch(blogFormUrl(id)) { SpaceParser.form(it, "input[name=blogsubmit]") }
}

/** 图片解码与内存缓存。 */
internal object Images {
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 4).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

    /** 见过的图片宽高比。位图被回收后重新进入屏幕时，占位高度不变，列表不会跳。 */
    private val ratios = ConcurrentHashMap<String, Float>()

    fun cached(url: String, width: Int): Bitmap? = cache.get("$width:$url")
    fun ratio(url: String): Float? = ratios[url]
    fun clear() = cache.evictAll()
    fun forget(part: String) = cache.snapshot().keys.filter { part in it }.forEach { cache.remove(it) }

    fun put(url: String, width: Int, bitmap: Bitmap) {
        ratios[url] = bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1)
        cache.put("$width:$url", bitmap)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val running = HashMap<String, Deferred<Bitmap>>()
    private val largeSlots = Semaphore(4)
    private val smallSlots = Semaphore(6)

    /**
     * 排队时滑出屏幕就放弃，轮到当前看得见的图片；一旦开始下载就会下完并缓存，
     * 来回滑动不会反复从头下载。头像等小图和大图分开排队。
     */
    suspend fun load(url: String, width: Int): Bitmap {
        val key = "$width:$url"
        fun current(): Deferred<Bitmap>? = synchronized(running) { running[key] }
        cached(url, width)?.let { return it }
        current()?.let { return it.await() }
        val slots = if (width > 400) largeSlots else smallSlots
        slots.acquire()
        val task = synchronized(running) {
            running[key]?.also { slots.release() } ?: scope.async(start = CoroutineStart.LAZY) {
                try {
                    cached(url, width) ?: fetch(url, width)
                } finally {
                    synchronized(running) { running.remove(key) }
                    slots.release()
                }
            }.also { running[key] = it }
        }
        task.start()
        return task.await()
    }

    private suspend fun fetch(url: String, width: Int): Bitmap {
        val data = Http.image(url)
        return withContext(Dispatchers.Default) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("图片无法解码")
            var sample = 1
            // 长条图的高度不能超过 GPU 纹理上限，否则画不出来。
            while (bounds.outWidth / (sample * 2) >= width || bounds.outHeight / sample > 8192 ||
                (bounds.outWidth / sample).toLong() * (bounds.outHeight / sample) * 4 > 64_000_000L) sample *= 2
            val bitmap = BitmapFactory.decodeByteArray(data, 0, data.size,
                BitmapFactory.Options().apply { inSampleSize = sample }) ?: throw IOException("图片无法解码")
            put(url, width, bitmap)
            bitmap.prepareToDraw()
            bitmap
        }
    }
}
