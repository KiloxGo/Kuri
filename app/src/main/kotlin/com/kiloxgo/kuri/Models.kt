package com.kiloxgo.kuri

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

/** 加载失败的原因。needsLogin 时界面给出登录入口。 */
internal data class Problem(val message: String, val needsLogin: Boolean = false)

/**
 * 页面状态放在导航栈里，不随界面销毁，返回时列表和滚动位置原样还在。
 * 同一时间只有一个请求，新的请求会取消旧的。
 */
internal abstract class PageModel(private val scope: CoroutineScope) {
    var loading by mutableStateOf(false)
        private set
    var problem by mutableStateOf<Problem?>(null)
        private set
    private var job: Job? = null

    protected fun launch(block: suspend () -> Unit) {
        job?.cancel()
        loading = true
        problem = null
        job = scope.launch {
            val self = coroutineContext[Job]
            try {
                block()
            } catch (error: IOException) {
                if (job === self) problem = Problem(error.message ?: "加载失败", error is LoginRequired)
            } finally {
                if (job === self) loading = false
            }
        }
    }
}

internal class HomeModel(private val scope: CoroutineScope, private val store: KuriStore? = null) : PageModel(scope) {
    var data by mutableStateOf<ForumHome?>(null)
        private set
    val list = LazyListState()

    /** 头图只有图片和链接，标题要到它指向的帖子里取。 */
    val titles = mutableStateMapOf<String, String>()
    private var naming: Job? = null

    fun refresh() = launch { show(Forum.home()) }

    fun show(home: ForumHome) {
        data = home
        home.banners.forEach { banner -> store?.bannerTitle(banner.link)?.let { titles[banner.link] = it } }
        val unknown = home.banners.filter { it.link !in titles && ForumParser.threadId(it.link) != null }
        if (store == null || unknown.isEmpty()) return
        naming?.cancel()
        naming = scope.launch {
            unknown.forEach { banner ->
                // 会员帖在未登录时取不到，先不显示，登录后刷新会再取。
                val title = try { Forum.thread(ForumParser.threadId(banner.link)!!, 1, null).title } catch (_: IOException) { "" }
                if (title.isNotBlank()) { titles[banner.link] = title; store.saveBannerTitle(banner.link, title) }
            }
        }
    }
}

/** store 不为空时给帖子配封面：列表接口一次带回整页帖子的附图，个别没有的再单独取。 */
internal class BoardModel(val board: Board, private val scope: CoroutineScope, private val store: KuriStore? = null) : PageModel(scope) {
    /** 帖子编号到封面地址；空字符串表示找过了，帖子里没有图。 */
    val covers = mutableStateMapOf<String, String>()
    /** 列表接口已经查过的帖子，没有结果的才值得单独去取。 */
    private val checked = mutableStateMapOf<String, Boolean>()
    private val single = Mutex()

    private fun dress(url: String, page: Int) {
        if (store == null) return
        val items = threads
        scope.launch {
            val found = try { Forum.covers(url, page) } catch (_: IOException) { emptyMap() }
            covers.putAll(found)
            items.forEach { checked[it.id] = true }
            store.saveCovers(items.mapNotNull { item -> found[item.id]?.let { Work.of(item.title) to it } })
        }
    }

    fun needsCover(id: String) = checked[id] == true && id !in covers

    /** 一次只取一个，不和打开帖子抢请求。 */
    suspend fun findCover(item: ThreadItem) = single.withLock {
        if (item.id in covers) return@withLock
        val url = try { Forum.cover(item.id).orEmpty() } catch (_: IOException) { "" }
        covers[item.id] = url
        if (url.isNotEmpty()) store?.saveCover(Work.of(item.title), url)
    }

    var head by mutableStateOf<BoardPage?>(null)
        private set
    var threads by mutableStateOf<List<ThreadItem>>(emptyList())
        private set
    var url by mutableStateOf(Forum.boardUrl(board.id))
        private set
    private var page = 0
    private var pages = 1
    val list = LazyListState()
    val hasMore get() = page < pages

    fun refresh() = launch {
        val first = Forum.board(url, 1)
        show(first)
        list.requestScrollToItem(0)
        dress(url, 1)
    }

    fun show(data: BoardPage) {
        // 筛选后的页面可能不带完整分类，保留第一次拿到的。
        val old = head
        head = if (old == null) data else data.copy(
            sorts = data.sorts.ifEmpty { old.sorts }, types = data.types.ifEmpty { old.types }, children = old.children)
        threads = data.threads
        page = data.page
        pages = data.pages
    }

    fun more() {
        if (loading || !hasMore) return
        launch {
            val next = Forum.board(url, page + 1)
            page++
            pages = next.pages
            // 翻页期间有人回帖会把旧帖挤到下一页，按编号去重。
            threads = (threads + next.threads).distinctBy { it.id }
            dress(url, page)
        }
    }

    fun filter(value: BoardFilter) {
        url = value.url
        refresh()
    }
}

/** 楼层列表里的一项。正文按块拆开，图片多的帖子滚动时只组合屏幕附近的块。 */
internal sealed interface ThreadRow {
    val key: String
    val post: Post

    data class Head(override val post: Post) : ThreadRow { override val key get() = "${post.id}:head" }
    data class Body(override val post: Post, val index: Int) : ThreadRow {
        override val key get() = "${post.id}:$index"
        val block get() = post.blocks[index]
    }
    data class Foot(override val post: Post) : ThreadRow { override val key get() = "${post.id}:foot" }
}

internal class ThreadModel(
    val id: String,
    title: String,
    private val startPage: Int,
    private val startPost: String?,
    scope: CoroutineScope,
) : PageModel(scope) {
    var title by mutableStateOf(title)
        private set
    var head by mutableStateOf<ThreadPage?>(null)
        private set
    var rows by mutableStateOf<List<ThreadRow>>(emptyList())
        private set
    var pages by mutableStateOf(1)
        private set
    var firstPage by mutableStateOf(startPage)
        private set
    var lastPage by mutableStateOf(startPage)
        private set
    /** 只看楼主时为楼主的用户编号。 */
    var onlyAuthor by mutableStateOf<String?>(null)
        private set
    /** 最新的楼层排在前面。 */
    var reversed by mutableStateOf(false)
        private set
    private var posts = emptyList<Post>()
    private val pageOfPost = HashMap<String, Int>()
    val list = LazyListState()
    val images: List<String> get() = posts.flatMap { post -> post.blocks.flat.filterIsInstance<Block.Image>().map { it.url } }
    val author: Post? get() = posts.firstOrNull { it.floor == "1" }
    private var ownerId by mutableStateOf<String?>(null)
    val canFilterAuthor get() = ownerId != null

    fun start() = open(startPage, startPost)

    fun retry() = if (posts.isEmpty()) start() else more()

    fun open(page: Int, post: String? = null) = launch { show(Forum.thread(id, page, onlyAuthor, reversed), post) }

    fun show(data: ThreadPage, post: String? = null) {
        head = data
        if (data.title.isNotBlank()) title = data.title
        pages = data.pages
        data.ownerId?.let { ownerId = it }
        firstPage = data.page
        lastPage = data.page
        pageOfPost.clear()
        merge(data.posts, data.page, data.posts)
        val target = post?.let { wanted -> rows.indexOfFirst { it.post.id == wanted } } ?: -1
        // 第 0 项是标题区。
        list.requestScrollToItem(if (target >= 0) target + 1 else 0)
    }

    fun more() {
        if (loading || lastPage >= pages) return
        launch {
            val next = Forum.thread(id, lastPage + 1, onlyAuthor, reversed)
            lastPage++
            pages = next.pages
            merge(posts + next.posts, lastPage, next.posts)
        }
    }

    /** 从中间某页进入时，向前补一页。列表按 key 保持当前位置。 */
    fun previous() {
        if (loading || firstPage <= 1) return
        launch {
            val before = Forum.thread(id, firstPage - 1, onlyAuthor, reversed)
            firstPage--
            merge(before.posts + posts, firstPage, before.posts)
        }
    }

    private fun merge(all: List<Post>, page: Int, added: List<Post>) {
        added.forEach { pageOfPost[it.id] = page }
        posts = all.distinctBy { it.id }
        posts.firstOrNull { it.floor == "1" }?.authorId?.takeIf { it.isNotBlank() }?.let { ownerId = it }
        rows = posts.flatMap { post ->
            listOf(ThreadRow.Head(post)) + post.blocks.indices.map { ThreadRow.Body(post, it) } + ThreadRow.Foot(post)
        }
    }

    /** 回复之后刷新末页，新楼层接在后面；「回复可见」的楼层一并重新取。 */
    fun replied() {
        val hidden = posts.filter { post -> post.blocks.flat.any { it is Block.Locked } }.mapNotNull { pageOfPost[it.id] }.distinct().take(2)
        val append = lastPage >= pages && onlyAuthor == null && !reversed
        if (!append && hidden.isEmpty()) return
        launch {
            if (append) {
                val tail = Forum.thread(id, lastPage, null)
                pages = tail.pages
                merge(posts + tail.posts, lastPage, tail.posts)
            }
            hidden.forEach { renew(it) }
        }
    }

    /** 投票、评分、点评之后更新那一层，不动滚动位置。 */
    fun renew(post: Post) = launch { renew(pageOfPost[post.id] ?: 1) }

    private suspend fun renew(page: Int) {
        val fresh = Forum.thread(id, page, onlyAuthor, reversed).posts.associateBy { it.id }
        merge(posts.map { fresh[it.id] ?: it }, page, emptyList())
    }

    fun reverse() {
        reversed = !reversed
        open(1)
    }

    val owner get() = ownerId
    /** 已加载的楼主楼层，阅读模式用它判断能不能读、先显示什么。 */
    val ownPosts get() = posts.filter { it.authorId == ownerId }

    fun isOwner(post: Post) = ownerId != null && post.authorId == ownerId

    fun toggleAuthor() {
        onlyAuthor = if (onlyAuthor == null) ownerId else null
        open(1)
    }

    fun scrollTo(post: String): Boolean {
        val index = rows.indexOfFirst { it.post.id == post }
        if (index >= 0) list.requestScrollToItem(index + 1)
        return index >= 0
    }

    /** 屏幕顶端的楼层，用来记录读到哪里。 */
    fun record(): ThreadRecord? {
        val data = head ?: return null
        val index = (list.firstVisibleItemIndex - 1).coerceAtLeast(0)
        val post = rows.getOrNull(index.coerceAtMost(rows.lastIndex))?.post ?: return null
        return ThreadRecord(id, title, author?.author.orEmpty(), data.boardName, pageOfPost[post.id] ?: data.page, pages,
            post.id, post.floor, System.currentTimeMillis())
    }
}

/** 日志、记录、提醒、好友、搜索等列表。query 不为空时是搜索。 */
internal class FeedModel(val title: String, url: String, private val query: String?, scope: CoroutineScope) : PageModel(scope) {
    var url by mutableStateOf(url)
        private set
    var head by mutableStateOf<FeedPage?>(null)
        private set
    var entries by mutableStateOf<List<Entry>>(emptyList())
        private set
    var threads by mutableStateOf<List<ThreadItem>>(emptyList())
        private set
    private var page = 0
    private var pages = 1
    val list = LazyListState()
    val hasMore get() = page < pages

    fun refresh() = launch {
        if (query != null) {
            val (data, address) = Forum.search(query)
            url = address
            show(data)
        } else show(Forum.feed(url, 1))
    }

    fun show(data: FeedPage) {
        head = data
        entries = data.entries
        threads = data.threads
        page = data.page
        pages = data.pages
        list.requestScrollToItem(0)
    }

    fun more() {
        if (loading || !hasMore) return
        launch {
            val next = Forum.feed(url, page + 1)
            page++
            pages = next.pages
            entries = (entries + next.entries).distinctBy { it.id }
            threads = (threads + next.threads).distinctBy { it.id }
        }
    }

    fun retry() = if (head == null) refresh() else more()

    /** 先切换高亮再加载，点按立刻有反应。 */
    fun select(tab: FeedTab) {
        val old = head ?: return
        fun mark(tabs: List<FeedTab>) = if (tab in tabs) tabs.map { it.copy(active = it == tab) } else tabs
        head = old.copy(tabs = mark(old.tabs), subs = mark(old.subs), canPost = false)
        url = tab.url
        entries = emptyList()
        threads = emptyList()
        refresh()
    }
}

internal class BlogModel(val uid: String, val id: String, title: String, scope: CoroutineScope) : PageModel(scope) {
    var title by mutableStateOf(title)
        private set
    var data by mutableStateOf<BlogPage?>(null)
        private set
    var comments by mutableStateOf<List<Entry>>(emptyList())
        private set
    private var page = 1
    val list = LazyListState()
    val hasMore get() = page < (data?.pages ?: 1)

    fun refresh() = launch { show(Forum.blog(uid, id, 1)) }

    fun show(value: BlogPage) {
        data = value
        title = value.title
        comments = value.comments
        page = value.page
    }

    fun more() {
        if (loading || !hasMore) return
        launch {
            val next = Forum.blog(uid, id, page + 1)
            page++
            comments = (comments + next.comments).distinctBy { it.id }
        }
    }
}

/** uid 为空时是登录的自己。 */
internal class ProfileModel(val uid: String?, scope: CoroutineScope) : PageModel(scope) {
    var data by mutableStateOf<Profile?>(null)
        private set
    var overview by mutableStateOf<Overview?>(null)
        private set

    fun refresh() = launch {
        data = Forum.profile(uid)
        if (uid == null) checkUnread()
    }

    /** 数量和未读取不到时不影响页面。 */
    suspend fun checkUnread() { try { overview = Forum.overview() } catch (_: IOException) { } }

    fun show(value: Profile?, counts: Overview? = null) { data = value; overview = counts }
}

/** 写日志。id 为空时是新日志；每次改动都存草稿，发表成功后清除。 */
internal class EditorModel(val id: String?, private val store: KuriStore, scope: CoroutineScope) : PageModel(scope) {
    var ready by mutableStateOf(false)
        private set
    /** 原文里图片和样式的记号，保存时还原。 */
    var marks by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    var title by mutableStateOf("")
        private set
    var body by mutableStateOf("")
        private set
    var kinds by mutableStateOf<List<Choice>>(emptyList())
        private set
    var kind by mutableStateOf("0")
    var privacy by mutableStateOf("0")
    var feed by mutableStateOf(true)
    private val key = "blog:${id ?: "new"}"
    val tray = PhotoTray(key, store, scope, Forum.blogFormUrl(null)) { ticket, picture -> UploadParser.inBlog(Forum.uploadPicture(ticket, picture)) }

    fun load() = launch { show(Forum.blogForm(id)) }

    fun show(form: SiteForm) {
        val original = Markup.read(form["message"].orEmpty())
        marks = original.marks
        title = store.draft("$key:title").ifBlank { form["subject"].orEmpty() }
        body = store.draft("$key:body").ifBlank { original.text }
        kinds = form.choices["classid"].orEmpty().filter { it.value.all(Char::isDigit) }
            .map { if (it.value == "0") it.copy(name = "不分类") else it }
        kind = form["classid"] ?: "0"
        privacy = form["friend"] ?: "0"
        feed = form["makefeed"] != null
        ready = true
    }

    fun editTitle(value: String) { title = value; store.saveDraft("$key:title", value) }
    fun editBody(value: String) { body = value; store.saveDraft("$key:body", value) }

    fun publish(done: () -> Unit) {
        if (loading) return
        launch {
            val (html, pictures) = tray.finish(Markup.write(body, marks), "<br />")
            Forum.send(Forum.blogFormUrl(id), "input[name=blogsubmit]", pictures + mapOf("subject" to title.trim(), "message" to html,
                "classid" to kind, "friend" to privacy, "makefeed" to if (feed) "1" else null))
            store.saveDraft("$key:title", "")
            store.saveDraft("$key:body", "")
            tray.clear()
            done()
        }
    }
}
