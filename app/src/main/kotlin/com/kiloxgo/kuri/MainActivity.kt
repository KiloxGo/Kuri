package com.kiloxgo.kuri

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import kotlinx.coroutines.delay
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import kotlinx.coroutines.launch
import java.io.IOException

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Http.start(applicationContext)
        val store = KuriStore(applicationContext)
        preferHighRefreshRate()
        setContent {
            val dark = when (store.theme) {
                ThemeMode.System -> isSystemInDarkTheme()
                ThemeMode.Light -> false
                ThemeMode.Dark -> true
            }
            remember(dark) { Theme.use(dark) }
            KuriApp(store)
        }
    }

    /** 请求屏幕支持的最高刷新率；部分系统默认把应用限制在 60Hz。 */
    private fun preferHighRefreshRate() {
        val display = display ?: return
        val current = display.mode
        val best = display.supportedModes
            .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
            .maxByOrNull { it.refreshRate } ?: return
        window.attributes = window.attributes.apply { preferredDisplayModeId = best.modeId }
    }
}

internal enum class Tab(val title: String, val glyph: Glyph) {
    Forum("论坛", Glyph.Forum), Manga("漫画", Glyph.Panels), Novel("小说", Glyph.Book), Shelf("书架", Glyph.Shelf), Me("我的", Glyph.Person)
}

/** 导航栈里的页面，连同它的数据。serial 让同一个帖子可以重复入栈。 */
private sealed class Screen(val serial: Int) {
    data object Tabs : Screen(0)
    class BoardView(serial: Int, val model: BoardModel) : Screen(serial)
    class ThreadView(serial: Int, val model: ThreadModel) : Screen(serial)
    class SpaceView(serial: Int, val model: ProfileModel) : Screen(serial)
    class FeedView(serial: Int, val model: FeedModel) : Screen(serial)
    class BlogView(serial: Int, val model: BlogModel) : Screen(serial)
    class Editor(serial: Int, val model: EditorModel) : Screen(serial)
    class Reader(serial: Int, val model: ReaderModel) : Screen(serial)
    class Dialogs(serial: Int, val model: PagedModel<Unit, Dialog>) : Screen(serial)
    class Chat(serial: Int, val model: ChatModel) : Screen(serial)
    class Favorites(serial: Int, val model: PagedModel<Unit, Favorite>) : Screen(serial)
    class Credits(serial: Int, val model: PagedModel<List<FeedTab>, CreditEntry>) : Screen(serial)
    class Albums(serial: Int, val model: PagedModel<List<FeedTab>, Album>) : Screen(serial)
    class AlbumView(serial: Int, val model: PagedModel<String, String>) : Screen(serial)
    class ProfileEdit(serial: Int, val model: ProfileEditModel) : Screen(serial)
    class Compose(serial: Int, val model: ComposeModel) : Screen(serial)
    class Avatar(serial: Int) : Screen(serial)
    class AlbumUpload(serial: Int, val model: AlbumUploadModel) : Screen(serial)
    class Sign(serial: Int, val model: PagedModel<List<FeedTab>, CreditEntry>) : Screen(serial)
    class Web(serial: Int, val url: String, val title: String) : Screen(serial)
    class Search(serial: Int) : Screen(serial)
    class Settings(serial: Int) : Screen(serial)
    class Login(serial: Int) : Screen(serial)
    /** 原生登录走不通时，用论坛自己的登录页。 */
    class WebLogin(serial: Int) : Screen(serial)
}

/** 用通用列表页显示的空间栏目。 */
private val feeds = mapOf("blog" to "日志", "doing" to "记录", "wall" to "留言板", "thread" to "主题", "friend" to "好友", "notice" to "提醒")

private fun mobile(url: String) = if ("mobile=" in url) url else url + (if ('?' in url) "&" else "?") + "mobile=2"

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun KuriApp(store: KuriStore) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val home = remember { HomeModel(scope, store) }
    val manga = remember { BoardModel(Boards.manga, scope, store) }
    val novel = remember { BoardModel(Boards.novel, scope, store) }
    val stack = remember { mutableStateListOf<Screen>(Screen.Tabs) }
    val holder = rememberSaveableStateHolder()
    var serial by remember { mutableStateOf(1) }
    var tab by remember { mutableStateOf(Tab.Forum) }
    var pushing by remember { mutableStateOf(true) }
    var viewing by remember { mutableStateOf<Viewing?>(null) }
    var signedIn by remember { mutableStateOf(Session.signedIn()) }
    val me = remember { ProfileModel(null, scope) }
    var writing by remember { mutableStateOf<Draft?>(null) }
    var confirming by remember { mutableStateOf<Confirm?>(null) }
    var menu by remember { mutableStateOf<ThreadModel?>(null) }
    var judging by remember { mutableStateOf<Judging?>(null) }
    val top = stack.last()
    // 阅读时会隐藏状态栏，用固定的高度，返回后页面不会跳一下。
    val statusTop = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    fun push(make: (Int) -> Screen) { pushing = true; stack.add(make(serial++)) }
    var hint by remember { mutableStateOf<String?>(null) }
    fun toast(text: String?) { hint = text }
    fun openBoard(board: Board) = push { Screen.BoardView(it, BoardModel(board, scope)) }
    fun openThread(id: String, title: String, page: Int = 1, post: String? = null) =
        push { Screen.ThreadView(it, ThreadModel(id, title, page, post, scope)) }
    fun resume(record: ThreadRecord) = openThread(record.id, record.title, record.page, record.post.ifBlank { null })
    fun login() { if (stack.last() !is Screen.Login && stack.last() !is Screen.WebLogin) push { Screen.Login(it) } }

    /** 内容有变化后，重新加载现在显示的页面。 */
    fun refreshTop() {
        when (val back = stack.last()) {
            is Screen.BoardView -> back.model.refresh()
            is Screen.ThreadView -> if (back.model.problem != null) back.model.retry()
            is Screen.SpaceView -> back.model.refresh()
            is Screen.FeedView -> back.model.refresh()
            is Screen.BlogView -> back.model.refresh()
            is Screen.Editor -> if (!back.model.ready) back.model.load()
            is Screen.Dialogs -> back.model.refresh()
            is Screen.Chat -> back.model.refresh()
            is Screen.Favorites -> back.model.refresh()
            is Screen.Credits -> back.model.refresh()
            is Screen.Albums -> back.model.refresh()
            is Screen.Sign -> back.model.refresh()
            is Screen.AlbumView -> back.model.refresh()
            is Screen.ProfileEdit -> if (back.model.items == null) back.model.load()
            is Screen.Compose -> if (back.model.types == null) back.model.load()
            is Screen.Reader -> if (back.model.problem != null) back.model.start(back.model.place)
            else -> Unit
        }
    }

    fun pop() {
        if (stack.size <= 1) return
        pushing = false
        val left = stack.removeAt(stack.lastIndex)
        // 从网页打完卡回来，日历要跟上。
        if (left is Screen.Web && stack.last() is Screen.Sign) { refreshTop(); me.refresh() }
    }

    fun welcome() {
        signedIn = true
        while (stack.last() is Screen.Login || stack.last() is Screen.WebLogin) pop()
        home.refresh()
        me.refresh()
        if (manga.problem != null) manga.refresh()
        if (novel.problem != null) novel.refresh()
        // 回到刚才要求登录的页面时自动重试。
        refreshTop()
        toast("登录成功")
    }

    /** 论坛链接尽量用原生页面打开，其余用内置网页，站外交给浏览器。 */
    fun open(url: String, title: String = "") {
        val trusted = Session.trusted(Uri.parse(url).host)
        val thread = ForumParser.threadId(url)
        val board = ForumParser.query(url, "fid").takeIf { "mod=forumdisplay" in url } ?: Regex("/forum-(\\d+)-").find(url)?.groupValues?.get(1)
        val uid = ForumParser.query(url, "uid").takeIf { "mod=space&" in url } ?: Regex("/space-uid-(\\d+)").find(url)?.groupValues?.get(1)
        val section = ForumParser.query(url, "do").takeIf { "mod=space&" in url }
        val blog = ForumParser.query(url, "id").takeIf { section == "blog" }
        val album = ForumParser.query(url, "id").takeIf { section == "album" }
        val friend = ForumParser.query(url, "touid").takeIf { section == "pm" }
        val account = ForumParser.query(url, "ac").takeIf { "mod=spacecp" in url }
        when {
            !trusted || "mod=attachment" in url -> openExternal(context, url)
            "goto=findpost" in url -> {
                // 引用的楼层已加载就直接滚过去，否则问论坛在第几页。
                val post = ForumParser.query(url, "pid")
                val current = (stack.last() as? Screen.ThreadView)?.model
                if (current != null && post != null && current.scrollTo(post)) return
                scope.launch {
                    try {
                        val place = Forum.locate(url) ?: throw IOException("找不到这个楼层")
                        openThread(place.thread, "", place.page, place.post)
                    } catch (error: IOException) {
                        toast(error.message)
                    }
                }
            }
            thread != null -> openThread(thread, title,
                (ForumParser.query(url, "page") ?: Regex("thread-\\d+-(\\d+)-").find(url)?.groupValues?.get(1))?.toIntOrNull() ?: 1)
            board != null -> openBoard(Board(board, "版块"))
            blog != null && uid != null -> push { Screen.BlogView(it, BlogModel(uid, blog, title, scope)) }
            friend != null -> push { Screen.Chat(it, ChatModel(friend, title.ifBlank { "私信" }, scope)) }
            section == "pm" -> push { Screen.Dialogs(it, PagedModel("私信", "", scope, Dialog::uid) { _, page -> Forum.dialogs(page) }) }
            section == "favorite" -> push { Screen.Favorites(it, PagedModel("论坛收藏", "", scope, Favorite::id) { _, page -> Forum.favorites(page) }) }
            album != null -> push { Screen.AlbumView(it, PagedModel(title.ifBlank { "相册" }, mobile(url), scope, { picture -> picture }, Forum::album)) }
            section == "album" && "picid=" !in url -> push { Screen.Albums(it, PagedModel(title.ifBlank { "相册" }, mobile(url), scope, Album::id, Forum::albums)) }
            account == "credit" -> push { Screen.Credits(it, PagedModel("积分记录", Forum.creditUrl, scope, { entry -> entry }, Forum::credits)) }
            "id=zqlj_sign" in url -> push { Screen.Sign(it, PagedModel("每日签到", Forum.creditUrl, scope, { entry -> entry }, Forum::credits)) }
            account == "avatar" -> push { Screen.Avatar(it) }
            account == "profile" -> push { Screen.ProfileEdit(it, ProfileEditModel(scope)) }
            section in feeds -> push { Screen.FeedView(it, FeedModel(title.ifBlank { feeds.getValue(section!!) }, mobile(url), null, scope)) }
            uid != null && (section == null || section == "profile") -> push { Screen.SpaceView(it, ProfileModel(uid, scope)) }
            else -> push { Screen.Web(it, url, title.ifBlank { "百合会" }) }
        }
    }

    val actions = Actions(::open, { if (signedIn) writing = it else login() }, { id -> push { Screen.Editor(it, EditorModel(id, store, scope)) } },
        { confirming = it }, ::login, { url, title -> push { Screen.Web(it, url, title) } })

    // 有新提醒时「我的」上出现红点。
    LaunchedEffect(signedIn) { if (signedIn) me.checkUnread() }
    val unread = signedIn && me.overview?.let { it.notices + it.messages > 0 } == true

    BackHandler(stack.size > 1 || tab != Tab.Forum) { if (stack.size > 1) pop() else tab = Tab.Forum }

    CompositionLocalProvider(LocalGlass provides store.glass) { Box(Modifier.fillMaxSize().background(Theme.colors.paper)) {
        AnimatedContent(top, Modifier.fillMaxSize(), transitionSpec = {
            val direction = if (pushing) 1 else -1
            // 进出阅读器用淡入，不和封面放大的动画抢方向。
            if (initialState is Screen.Reader || targetState is Screen.Reader) fadeIn(tween(260)) togetherWith fadeOut(tween(220))
            else (slideInHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) { it * direction / 3 } + fadeIn(tween(220))) togetherWith
                (slideOutHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) { -it * direction / 4 } + fadeOut(tween(160)))
        }, contentKey = { it.serial }, label = "页面") { screen ->
            val padding = PaddingValues(top = statusTop + if (screen == Screen.Tabs) 12.dp else 68.dp, bottom = navBottom + 100.dp)
            Box(Modifier.fillMaxSize().background(Theme.colors.paper)) {
                when (screen) {
                    Screen.Tabs -> TabHost(tab) { current ->
                        holder.SaveableStateProvider(current.name) {
                            when (current) {
                                Tab.Forum -> HomePage(home, store, padding, ::openBoard, { open(it) }, ::resume, signedIn, ::login) { push { Screen.Search(it) } }
                                Tab.Manga, Tab.Novel -> LibraryPage(if (current == Tab.Manga) manga else novel, current == Tab.Novel, store, padding,
                                    { openThread(it.id, it.title) }, ::resume, { push { Screen.Search(it) } }, ::login)
                                Tab.Shelf -> ShelfPage(store, padding, ::resume)
                                Tab.Me -> MePage(me, store, padding, signedIn, actions) { push { Screen.Settings(it) } }
                            }
                        }
                    }
                    is Screen.BoardView -> BoardScreen(screen.model, store, padding, ::openBoard, { openThread(it.id, it.title) }, ::login)
                    is Screen.ThreadView -> ThreadScreen(screen.model, store, padding, { open(it) }, ::login, actions::openUser, { post ->
                        // 一楼就是主题本身，直接回复整帖。
                        val quoted = post?.takeIf { it.floor != "1" }
                        actions.write(Draft(quoted?.let { "回复 ${it.author}" } ?: "回复帖子", "友善地说点什么",
                            Forum.replyUrl(screen.model.head?.boardId.orEmpty(), screen.model.id, quoted?.id), {
                            toast("已回复")
                            screen.model.replied()
                        }, photos = true))
                    }, { comic ->
                        val thread = screen.model
                        val owner = thread.owner
                        if (owner != null) push { number ->
                            Screen.Reader(number, ReaderModel(thread.id, thread.title, owner, comic, scope).apply {
                                if (thread.firstPage == 1 && (store.placeOf(thread.id)?.page ?: 1) == 1) seed(thread.ownPosts)
                            })
                        }
                    }, PostTools.Actions(
                        vote = { options -> Forum.vote(screen.model.id, options); toast("投票成功") },
                        renew = screen.model::renew,
                        reply = { actions.write(Draft("回复帖子", "回复后就能看到隐藏内容", Forum.replyUrl(screen.model.head?.boardId.orEmpty(), screen.model.id, null), {
                            toast("已回复")
                            screen.model.replied()
                        }, photos = true)) },
                        rate = { post -> if (signedIn) judging = Judging(screen.model, post, true) else login() },
                        ratings = { post -> judging = Judging(screen.model, post, false) },
                        comment = { post -> actions.write(Draft("点评 ${post.author}", "写一句短评", Forum.commentUrl(screen.model.id, post.id), {
                            toast("已点评")
                            screen.model.renew(post)
                        })) },
                    )) { viewing = it }
                    is Screen.Reader -> if (screen.model.comic) ComicReader(screen.model, store, statusTop, navBottom, ::pop,
                        { text -> push { Screen.FeedView(it, FeedModel("“$text”", "", text, scope)) } }, ::login, { open(it) }) { viewing = it }
                    else NovelReader(screen.model, store, statusTop, navBottom, ::pop, ::login, { open(it) }) { viewing = it }
                    is Screen.Dialogs -> DialogsScreen(screen.model, padding, actions)
                    is Screen.Chat -> ChatScreen(screen.model, store, padding, actions) { viewing = it }
                    is Screen.Favorites -> FavoritesScreen(screen.model, padding, actions)
                    is Screen.Credits -> CreditsScreen(screen.model, me.data?.stats.orEmpty(), padding, actions)
                    is Screen.Albums -> AlbumsScreen(screen.model, padding, actions)
                    is Screen.AlbumView -> AlbumScreen(screen.model, padding, actions) { viewing = it }
                    is Screen.ProfileEdit -> ProfileEditScreen(screen.model, padding, actions, me.data) {
                        toast("资料已保存")
                        me.refresh()
                        if (stack.last() === screen) pop()
                    }
                    is Screen.Avatar -> AvatarScreen(me.data?.avatar, me.data?.name.orEmpty(), padding) {
                        toast("头像已更新")
                        me.refresh()
                        if (stack.last() === screen) pop()
                    }
                    is Screen.AlbumUpload -> AlbumUploadScreen(screen.model, padding) {
                        toast("照片已放进相册")
                        if (stack.last() === screen) { pop(); refreshTop() }
                    }
                    is Screen.Sign -> SignScreen(screen.model, padding, actions)
                    is Screen.Compose -> ComposeScreen(screen.model, padding, actions) {
                        toast("帖子已发表")
                        if (stack.last() === screen) { pop(); refreshTop() }
                    }
                    is Screen.SpaceView -> SpaceScreen(screen.model, padding, actions)
                    is Screen.FeedView -> FeedScreen(screen.model, store, padding, actions)
                    is Screen.BlogView -> BlogScreen(screen.model, store, padding, actions, { viewing = it }) {
                        toast("已删除")
                        if (stack.last() === screen) { pop(); refreshTop() }
                    }
                    is Screen.Editor -> EditorScreen(screen.model, padding, actions) {
                        toast(if (screen.model.id == null) "日志已发表" else "日志已保存")
                        if (stack.last() === screen) { pop(); refreshTop() }
                    }
                    is Screen.Web -> SitePage(screen.url, screen.title, padding)
                    is Screen.Search -> SearchScreen(padding) { text -> push { Screen.FeedView(it, FeedModel("“$text”", "", text, scope)) } }
                    is Screen.Settings -> SettingsScreen(store, padding, signedIn, login = ::login) {
                        Session.signOut { signedIn = false; me.show(null); home.refresh() }
                    }
                    is Screen.Login -> SignInScreen(padding, { push { Screen.WebLogin(it) } }, done = ::welcome)
                    is Screen.WebLogin -> LoginScreen(padding, ::welcome)
                }
                // 内容滚到状态栏下面时渐隐，不和时间、电量叠在一起。
                val paper = Theme.colors.paper
                val bare = screen is Screen.Reader
                if (!bare) Box(Modifier.fillMaxWidth().height(statusTop + 14.dp).background(
                    Brush.verticalGradient(0f to paper, 0.7f to paper.copy(alpha = 0.92f), 1f to paper.copy(alpha = 0f))))
                if (screen != Screen.Tabs && !bare) Row(Modifier.padding(start = 14.dp, top = statusTop + 8.dp)) {
                    RoundButton(Glyph.Back, "返回", store.glass, onClick = ::pop)
                }
                if (screen is Screen.BoardView && signedIn) RoundButton(Glyph.Pen, "发帖", store.glass,
                    Modifier.align(Alignment.TopEnd).padding(end = 14.dp, top = statusTop + 8.dp)) {
                    val board = screen.model.board.let { it.copy(name = screen.model.head?.name?.ifBlank { null } ?: it.name) }
                    push { Screen.Compose(it, ComposeModel(board, store, scope)) }
                }
                // 只有自己的相册能传照片。
                val shown = when (screen) { is Screen.Albums -> screen.model.url; is Screen.AlbumView -> screen.model.url; else -> null }
                val mine = me.data?.uid?.takeIf { it.isNotBlank() && shown != null && ForumParser.query(shown, "uid") == it }
                if (mine != null) RoundButton(Glyph.Image, "传照片", store.glass, Modifier.align(Alignment.TopEnd).padding(end = 14.dp, top = statusTop + 8.dp)) {
                    val target = (screen as? Screen.AlbumView)?.let { view -> Album(mine, ForumParser.query(view.model.url, "id").orEmpty(), view.model.title, "") }
                    val known = (stack.lastOrNull { it is Screen.Albums } as? Screen.Albums)?.model?.entries.orEmpty().filter { it.uid == mine }
                    push { Screen.AlbumUpload(it, AlbumUploadModel((listOfNotNull(target) + known).distinctBy { album -> album.id }, target, store, scope)) }
                }
                if (screen is Screen.ThreadView) RoundButton(Glyph.More, "更多操作", store.glass,
                    Modifier.align(Alignment.TopEnd).padding(end = 14.dp, top = statusTop + 8.dp)) { menu = screen.model }
            }
        }

        AnimatedVisibility(top == Screen.Tabs, Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(tween(200)) + slideInVertically(spring(stiffness = Spring.StiffnessMediumLow)) { it },
            exit = fadeOut(tween(150)) + slideOutVertically { it }) {
            Dock(tab, store.glass, unread, Modifier.padding(bottom = navBottom + 12.dp)) {
                tab = it
                if (it == Tab.Me && signedIn) scope.launch { me.checkUnread() }
            }
        }
        // 看大图时背景是黑色，状态栏图标换成白色。
        val window = (context as? ComponentActivity)?.window
        val reading = (top as? Screen.Reader)?.model
        val darkIcons = viewing == null && if (reading == null) !Theme.colors.dark else !reading.comic && !store.paper.dark
        LaunchedEffect(darkIcons) {
            if (window != null) WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = darkIcons
                isAppearanceLightNavigationBars = darkIcons
            }
        }
        writing?.let { draft -> WriteSheet(draft, store, scope) { writing = null } }
        ReaderHero.Overlay()
        menu?.let { thread ->
            MenuSheet(thread.title, listOf(
                MenuItem("收藏到论坛账号", Glyph.Star) {
                    if (!signedIn) login() else scope.launch {
                        toast(try { Forum.send(Forum.favoriteUrl(thread.id), "input[name=favoritesubmit]", emptyMap()); "已收藏到论坛账号" } catch (error: IOException) { error.message })
                    }
                },
                MenuItem(if (thread.reversed) "按时间顺序看" else "从最新回复看起", Glyph.Clock) { thread.reverse() },
                MenuItem("复制链接", Glyph.Note) {
                    context.getSystemService(android.content.ClipboardManager::class.java)
                        .setPrimaryClip(android.content.ClipData.newPlainText("帖子链接", "${ForumHost}thread-${thread.id}-1-1.html"))
                    toast("链接已复制")
                },
                MenuItem("在浏览器中打开", Glyph.Globe) { openExternal(context, Forum.threadUrl(thread.id)) },
            )) { menu = null }
        }
        judging?.let { request ->
            if (request.rating) RateSheet(request, scope, { judging = null }) { toast("评分成功"); request.model.renew(request.post) }
            else RatingsSheet(request) { judging = null }
        }
        confirming?.let { request -> ConfirmSheet(request, scope) { confirming = null } }
        viewing?.let { request -> ImageViewer(request, statusTop) { viewing = null } }
        HintBar(hint, store.glass, Modifier.align(Alignment.TopCenter).padding(top = statusTop + 10.dp)) { hint = null }
    } }
}

internal fun openExternal(context: Context, url: String) {
    val uri = Uri.parse(url)
    if (uri.scheme !in listOf("http", "https", "mailto")) return
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
        .onFailure { Toast.makeText(context, "没有可以打开链接的应用", Toast.LENGTH_SHORT).show() }
}

/** 操作结果的提示，从顶部滑入，两秒后收起。 */
@Composable
private fun HintBar(text: String?, glass: Boolean, modifier: Modifier, done: () -> Unit) {
    var shown by remember { mutableStateOf("") }
    LaunchedEffect(text) { if (text != null) { shown = text; delay(2200); done() } }
    AnimatedVisibility(text != null, modifier, enter = slideInVertically(spring(dampingRatio = 0.8f, stiffness = 420f)) { -it * 2 }, exit = slideOutVertically(tween(220)) { -it * 2 }) {
        GlassPanel(glass, 22.dp, Modifier.padding(horizontal = 24.dp), veil = Veil.Thick) {
            Label(text ?: shown, 14, weight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp).semantics { liveRegion = LiveRegionMode.Polite })
        }
    }
}

/** 底部悬浮导航，选中的底色在标签之间弹性滑动。 */
@Composable
private fun Dock(tab: Tab, glass: Boolean, unread: Boolean, modifier: Modifier = Modifier, select: (Tab) -> Unit) {
    GlassPanel(glass, 33.dp, modifier.padding(horizontal = 14.dp).widthIn(max = 380.dp).fillMaxWidth().height(66.dp)) {
        BoxWithConstraints(Modifier.matchParentSize().padding(5.dp)) {
            val slot = maxWidth / Tab.entries.size
            val offset by animateDpAsState(slot * tab.ordinal, spring(dampingRatio = 0.72f, stiffness = 480f), label = "选中位置")
            Box(Modifier.offset(x = offset).width(slot).fillMaxHeight()
                .background(if (glass && !Theme.colors.dark) Color.White.copy(alpha = 0.62f) else Theme.colors.chestnut.copy(alpha = if (glass) 0.22f else 0.15f), RoundedCornerShape(28.dp)))
            Row(Modifier.fillMaxSize()) {
                Tab.entries.forEach { item ->
                    val tint by animateColorAsState(if (item == tab) Theme.colors.chestnut else if (glass) Theme.colors.ink else Theme.colors.muted, tween(180), label = "标签色")
                    Column(Modifier.weight(1f).fillMaxHeight().pressable(Role.Tab, item.title, item == tab, 0.9f) { select(item) },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Box {
                            Symbol(item.glyph, tint, size = 23.dp)
                            if (unread && item == Tab.Me) Box(Modifier.align(Alignment.TopEnd).size(8.dp).background(Theme.colors.coral, RoundedCornerShape(50)))
                        }
                        Label(item.title, 11, tint, FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

/** 打开过的标签页保留在内存里，切换时只做淡入和轻微上移。 */
@Composable
private fun TabHost(selected: Tab, content: @Composable (Tab) -> Unit) {
    val opened = remember { mutableStateListOf(selected) }
    if (selected !in opened) opened.add(selected)
    Box(Modifier.fillMaxSize()) {
        opened.forEach { tab ->
            key(tab) {
                val active = tab == selected
                val shown by animateFloatAsState(if (active) 1f else 0f,
                    if (active) tween(220, easing = LinearOutSlowInEasing) else tween(140), label = "标签")
                Box(Modifier.fillMaxSize().zIndex(if (active) 1f else 0f).graphicsLayer {
                    alpha = shown
                    translationY = (1f - shown) * 18.dp.toPx()
                    // 藏起来的页面移出屏幕，不参与点按和读屏。
                    if (shown == 0f) translationX = size.width * 2
                }) { content(tab) }
            }
        }
    }
}
