package com.kiloxgo.kuri

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.launch
import java.io.IOException

@Composable
internal fun ShelfPage(store: KuriStore, padding: PaddingValues, open: (ThreadRecord) -> Unit) {
    var history by rememberSaveable { mutableStateOf(false) }
    val records = if (history) store.history else store.shelf
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, padding.calculateTopPadding(), 16.dp, padding.calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item("title") { PageTitle("书架") }
        item("switch") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Chip("收藏 ${store.shelf.size}", !history) { history = false }
                Chip("看过 ${store.history.size}", history) { history = true }
                Box(Modifier.weight(1f))
                if (history && records.isNotEmpty()) Label("清空", 14, Theme.colors.coral, FontWeight.SemiBold,
                    Modifier.pressable { store.clearHistory() }.padding(8.dp))
            }
        }
        if (records.isEmpty()) item("empty") {
            if (history) Pondering("还没看过帖子", "看过的帖子会记在这里，随时接着读。")
            else Pondering("书架还是空的", "在帖子底部点一下星星，就会收到这里。")
        }
        items(records, { it.id }) { record ->
            val work = remember(record.title) { Work.of(record.title) }
            Row(Modifier.fillMaxWidth().animateItem().clip(cardShape).background(Theme.colors.card).pressable(depth = 0.98f) { open(record) }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                BookCover(work, store.coverOf(work), Modifier.size(58.dp, 80.dp), small = true)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Label(listOf(work.name, work.chapter).filter { it.isNotBlank() }.joinToString(" "), 16, weight = FontWeight.SemiBold, lines = 2)
                    Label(listOf(record.board, record.author).filter { it.isNotBlank() }.joinToString(" · "), 12, Theme.colors.muted, lines = 1)
                    Label("读到 ${store.placeOf(record.id)?.label?.ifBlank { null } ?: record.place()}", 12, Theme.colors.chestnut, FontWeight.Medium, lines = 1)
                }
            }
        }
    }
}

@Composable
internal fun SettingsScreen(store: KuriStore, padding: PaddingValues, signedIn: Boolean, latest: suspend () -> Release = Updates::latest, login: () -> Unit, signOut: () -> Unit) {
    var cache by remember { mutableLongStateOf(Http.cacheSize()) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, padding.calculateTopPadding(), 16.dp, padding.calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { PageTitle("设置") }
        item {
            Group {
                Line("论坛账号", if (signedIn) "已登录" else "登录后可浏览会员版块") {
                    if (signedIn) Label("退出", 15, Theme.colors.coral, FontWeight.SemiBold, Modifier.pressable(onClick = signOut).padding(8.dp))
                    else PrimaryButton("登录", onClick = login)
                }
            }
        }
        item {
            Group {
                Label("外观", 13, Theme.colors.muted, FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode -> Chip(mode.title, store.theme == mode) { store.updateTheme(mode) } }
                }
                if (dev.miglasskit.MiGlassSupport.available) Line("柔光玻璃", "导航、按钮和面板透出背后的内容") { Toggle("柔光玻璃", store.glass, store::updateGlass) }
                else Line("柔光玻璃", "需要 HyperOS 4，这台手机显示纯色") { }
            }
        }
        item {
            Group {
                Label("正文字号", 13, Theme.colors.muted, FontWeight.SemiBold)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(14, 16, 18, 20, 22).forEach { size -> Chip("$size", store.fontSize == size) { store.updateFontSize(size) } }
                }
                Label("栗子落在雪地上，她弯腰捡起来，放进了我的口袋。", store.fontSize)
            }
        }
        item {
            Group {
                Line("图片缓存", "%.1f MB".format(cache / 1048576f)) {
                    Label("清除", 15, Theme.colors.coral, FontWeight.SemiBold, Modifier.pressable {
                        Http.clearCache(); Images.clear(); cache = Http.cacheSize()
                    }.padding(8.dp))
                }
            }
        }
        item { UpdateCard(latest) }
        item { SourceCard() }
        item {
            Label("Kuri 是第三方客户端，与百合会官方无关。内容版权归原作者所有。", 12, Theme.colors.muted,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp))
        }
    }
}

@Composable
private fun UpdateCard(latest: suspend () -> Release) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val current = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    var checking by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var found by remember { mutableStateOf<Release?>(null) }
    val update = found?.takeIf { Updates.newer(it.version, current) }
    Group {
        Line(if (update != null) "有新版本 ${update.version}" else "版本更新", when {
            checking -> "正在询问 GitHub…"
            error != null -> error!!
            update != null -> "当前 $current，下载后直接安装即可覆盖"
            found != null -> "当前 $current，已经是最新版本"
            else -> "当前 $current"
        }) {
            if (update != null) PrimaryButton("去下载") { openExternal(context, update.link) }
            else if (!checking) Label("检查更新", 15, Theme.colors.chestnut, FontWeight.SemiBold, Modifier.pressable {
                checking = true
                error = null
                scope.launch {
                    try { found = latest() } catch (problem: IOException) { error = problem.message } finally { checking = false }
                }
            }.padding(8.dp))
        }
    }
}

internal const val SourceUrl = "https://github.com/KiloxGo/Kuri"

/** 源码仓库，点开交给浏览器。 */
@Composable
private fun SourceCard() {
    val context = LocalContext.current
    val ink = Theme.colors.ink
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
    val mark = remember { PathParser().parsePathString(GitHubMark).toPath() }
    Row(Modifier.fillMaxWidth().clip(cardShape).background(Theme.colors.card)
        .pressable(description = "打开 GitHub 仓库", depth = 0.98f) { openExternal(context, SourceUrl) }.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Canvas(Modifier.size(32.dp)) { scale(size.width / 16f, pivot = Offset.Zero) { drawPath(mark, ink) } }
        Column(Modifier.weight(1f)) {
            Label("KiloxGo/Kuri", 16, weight = FontWeight.Medium)
            Label(listOfNotNull("源码、新版本和问题反馈", version?.let { "当前 $it" }).joinToString(" · "), 13, Theme.colors.muted)
        }
        Symbol(Glyph.Next, Theme.colors.muted, size = 14.dp)
    }
}

/** GitHub 标志，16×16。 */
private const val GitHubMark = "M8 0c4.42 0 8 3.58 8 8a8.013 8.013 0 0 1-5.45 7.59c-.4.08-.55-.17-.55-.38 0-.27.01-1.13.01-2.2 0-.75-.25-1.23-.54-1.48 " +
    "1.78-.2 3.65-.88 3.65-3.95 0-.88-.31-1.59-.82-2.15.08-.2.36-1.02-.08-2.12 0 0-.67-.22-2.2.82-.64-.18-1.32-.27-2-.27-.68 0-1.36.09-2 .27-1.53-1.03-2.2-.82-2.2-.82" +
    "-.44 1.1-.16 1.92-.08 2.12-.51.56-.82 1.28-.82 2.15 0 3.06 1.86 3.75 3.64 3.95-.23.2-.44.55-.51 1.07-.46.21-1.61.55-2.33-.66-.15-.24-.6-.83-1.23-.82-.67.01-.27.38.01.53" +
    ".34.19.73.9.82 1.13.16.45.68 1.31 2.69.94 0 .67.01 1.3.01 1.49 0 .21-.15.45-.55.38A7.995 7.995 0 0 1 0 8c0-4.42 3.58-8 8-8Z"

@Composable
private fun Group(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(cardShape).background(Theme.colors.card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
}

@Composable
private fun Line(title: String, detail: String, trailing: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Label(title, 16, weight = FontWeight.Medium)
            Label(detail, 13, Theme.colors.muted)
        }
        trailing()
    }
}

/**
 * 论坛自己的登录页。密码只填在网站页面里，应用不读取也不保存，
 * 登录成功后 Cookie 由系统 CookieManager 共享给网络层。
 */
@Composable
internal fun LoginScreen(padding: PaddingValues, done: () -> Unit) {
    var finished by remember { mutableStateOf(false) }
    // 论坛用异步表单登录，成功后才跳转，每次地址变化都检查。
    SitePage(Session.loginUrl, "在论坛页面登录，Kuri 不会保存密码", padding) {
        if (!finished && Session.signedIn()) {
            finished = true
            CookieManager.getInstance().flush()
            done()
        }
    }
}

/** 只能在论坛网页里做的事，例如登录、签到、换头像。登录状态与应用共用。 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun SitePage(url: String, title: String, padding: PaddingValues, visited: () -> Unit = {}) {
    var loading by remember { mutableStateOf(true) }
    var web by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        picking?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data))
        picking = null
    }
    BackHandler(canGoBack) { web?.goBack() }
    Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()).imePadding()) {
        Label(if (loading) "正在打开…" else title, 13, Theme.colors.muted,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp).height(20.dp), lines = 1)
        AndroidView({ context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                CookieManager.getInstance().setAcceptCookie(true)
                webChromeClient = object : WebChromeClient() {
                    override fun onShowFileChooser(view: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
                        picking?.onReceiveValue(null)
                        picking = callback
                        return runCatching { picker.launch(params.createIntent()) }.onFailure { picking = null }.isSuccess
                    }
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        if (request.url.scheme == "https" && Session.trusted(request.url.host)) return false
                        // 站外链接交给浏览器，这里只访问论坛。
                        if (request.url.scheme in listOf("http", "https"))
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, request.url)) }
                        return true
                    }

                    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) { loading = true }
                    override fun onPageFinished(view: WebView, url: String?) { loading = false; visited() }
                    override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) { canGoBack = view.canGoBack(); visited() }
                }
                web = this
                loadUrl(url)
            }
        }, Modifier.fillMaxWidth().weight(1f), onRelease = { it.destroy() })
    }
}
