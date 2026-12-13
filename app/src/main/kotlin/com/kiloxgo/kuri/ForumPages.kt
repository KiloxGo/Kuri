package com.kiloxgo.kuri

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.io.IOException
import kotlin.math.absoluteValue

/** 裁切填满的小图，失败或未加载时露出底下的内容。 */
@Composable
internal fun Thumb(url: String?, width: Int, modifier: Modifier = Modifier, fit: Boolean = false, below: @Composable () -> Unit = {}) {
    var bitmap by remember(url) { mutableStateOf(url?.let { Images.cached(it, width) }) }
    val instant = remember(url) { bitmap != null }
    // 默认头像是 SVG，直接用首字代替。
    LaunchedEffect(url) {
        if (bitmap == null && url != null && !url.endsWith(".svg")) bitmap = try { Images.load(url, width) } catch (_: IOException) { null }
    }
    val alpha by animateFloatAsState(if (bitmap != null) 1f else 0f, tween(if (instant) 0 else 260), label = "淡入")
    Box(modifier) {
        if (bitmap == null || alpha < 1f) below()
        bitmap?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha }, contentScale = if (fit) ContentScale.Fit else ContentScale.Crop) }
    }
}

/** 头像保持原来的宽高比，完整显示，只把四角磨圆。 */
@Composable
internal fun Avatar(url: String?, name: String, size: Int) {
    Box(Modifier.size(size.dp), contentAlignment = Alignment.Center) {
        AvatarImage(url, name, size) { ratio -> Modifier.aspectRatio(ratio, matchHeightConstraintsFirst = ratio < 1f) }
    }
}

/** 高度固定、宽度随原图的头像，方便和旁边的文字对齐。 */
@Composable
internal fun TallAvatar(url: String?, name: String, height: Int) =
    AvatarImage(url, name, height) { ratio -> Modifier.height(height.dp).width((height * ratio.coerceAtMost(1.8f)).dp) }

@Composable
private fun AvatarImage(url: String?, name: String, size: Int, shape: (Float) -> Modifier) {
    val width = if (size > 60) 400 else 160
    var bitmap by remember(url) { mutableStateOf(url?.let { Images.cached(it, width) }) }
    // 默认头像是 SVG，直接用首字代替。
    LaunchedEffect(url) {
        if (bitmap == null && url != null && !url.endsWith(".svg")) bitmap = try { Images.load(url, width) } catch (_: IOException) { null }
    }
    val ratio = bitmap?.let { (it.width.toFloat() / it.height.coerceAtLeast(1)).coerceIn(0.4f, 2.5f) } ?: 1f
    Box(shape(ratio).clip(RoundedCornerShape((size * 0.2f).dp)).background(Theme.colors.raised), contentAlignment = Alignment.Center) {
        val image = bitmap
        if (image != null) Image(image.asImageBitmap(), null, Modifier.fillMaxSize())
        else Label(name.take(1), size * 2 / 5, Theme.colors.chestnut, FontWeight.Bold)
    }
}

/** 空白和出错页：托腮的栗子。 */
@Composable
internal fun Pondering(title: String, text: String, action: String? = null, modifier: Modifier = Modifier, onAction: () -> Unit = {}) {
    Column(modifier.fillMaxWidth().padding(horizontal = 36.dp, vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(132.dp).clip(CircleShape).background(Theme.colors.raised), contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(190.dp).graphicsLayer { scaleX = 1.35f; scaleY = 1.35f })
        }
        Label(title, 18, weight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp), align = TextAlign.Center)
        Label(text, 14, Theme.colors.muted, align = TextAlign.Center)
        if (action != null) PrimaryButton(action, Modifier.padding(top = 8.dp), onClick = onAction)
    }
}

@Composable
internal fun ProblemView(problem: Problem, retry: () -> Unit, login: () -> Unit) {
    if (problem.needsLogin) Pondering("登录后才能进来", "这里只对论坛会员开放。", "去登录", onAction = login)
    else if (problem.private) Pondering("这里没有对你开放", "主人设置了谁能看到这一栏，加为好友后也许可以看。")
    else Pondering("没能打开", problem.message, "再试一次", onAction = retry)
}

@Composable
internal fun PageTitle(title: String, subtitle: String? = null) {
    Column(Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
        Label(title, 32, weight = FontWeight.Bold)
        if (subtitle != null) Label(subtitle, 14, Theme.colors.muted)
    }
}

/** 滚动到接近末尾时加载下一页。 */
@Composable
internal fun LoadMore(list: LazyListState, key: Any?, load: () -> Unit) {
    LaunchedEffect(list, key) {
        snapshotFlow {
            val info = list.layoutInfo
            info.totalItemsCount > 0 && (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - 6
        }.collect { if (it) load() }
    }
}

@Composable
internal fun SkeletonCard() {
    Column(Modifier.fillMaxWidth().clip(cardShape).background(Theme.colors.card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).clip(CircleShape).shimmer())
            Box(Modifier.size(90.dp, 12.dp).clip(pillShape).shimmer())
        }
        Box(Modifier.fillMaxWidth(0.85f).height(16.dp).clip(pillShape).shimmer())
        Box(Modifier.fillMaxWidth(0.55f).height(12.dp).clip(pillShape).shimmer())
    }
}

@Composable
internal fun HomePage(model: HomeModel, store: KuriStore, padding: PaddingValues, openBoard: (Board) -> Unit,
    openLink: (String) -> Unit, resume: (ThreadRecord) -> Unit, signedIn: Boolean, login: () -> Unit, search: () -> Unit = {}) {
    LaunchedEffect(model) { if (model.data == null && !model.loading) model.refresh() }
    val data = model.data
    LazyColumn(Modifier.fillMaxSize(), model.list, PaddingValues(16.dp, padding.calculateTopPadding(), 16.dp, padding.calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(9.dp)) {
        item("title") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) {
                    PageTitle("百合会", data?.let { home -> "今天大家写了 ${home.groups.sumOf { group -> group.boards.sumOf { it.today } }} 条" } ?: "论坛")
                }
                RoundButton(Glyph.Search, "搜索", store.glass, onClick = search)
                RoundButton(Glyph.Refresh, "刷新", store.glass) { model.refresh() }
            }
        }
        // 先占住轮播图的位置，载入后下面的卡片不会突然下移被点错。
        if (data == null && model.problem == null) item("banner") {
            Box(Modifier.fillMaxWidth().padding(bottom = 14.dp).aspectRatio(1.9f).clip(cardShape).shimmer())
        }
        if (data != null && data.banners.isNotEmpty()) item("banner") { Banners(data.banners, model.titles, openLink) }
        store.history.firstOrNull()?.let { last ->
            item("resume") { ResumeCard(last, store, Modifier.animateItem()) { resume(last) } }
        }
        val problem = model.problem
        if (data == null) {
            if (problem != null) item("problem") { ProblemView(problem, model::refresh, login) }
            else items(6, { "skeleton$it" }) { Box(Modifier.fillMaxWidth().height(62.dp).clip(RoundedCornerShape(18.dp)).shimmer()) }
        } else {
            if (problem != null) item("stale") { Label(problem.message, 13, Theme.colors.coral, modifier = Modifier.padding(horizontal = 4.dp)) }
            // 讨论区在前，站务两个版块收到最后一行。
            val (office, talk) = data.groups.flatMap { it.boards }.partition { it.id in listOf("16", "370") }
            if (talk.isNotEmpty()) {
                item("talk") { SectionTitle("讨论区", Modifier.padding(start = 4.dp, top = 8.dp), "今日新帖") }
                itemsIndexed(talk, { _, board -> "board:${board.id}" }) { index, board -> BoardRow(board, Modifier.rise(index)) { openBoard(board) } }
            }
            val more = (if (signedIn) Boards.hidden else emptyList()) + office
            if (more.isNotEmpty()) {
                item("more") { SectionTitle("更多分区", Modifier.padding(start = 4.dp, top = 8.dp)) }
                item("pills") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(more, { it.id }) { board ->
                            Row(Modifier.clip(RoundedCornerShape(16.dp)).background(Theme.colors.card).pressable { openBoard(board) }.padding(start = 9.dp, end = 16.dp, top = 9.dp, bottom = 9.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                BoardIcon(board, 32.dp)
                                Label(board.name, 14, weight = FontWeight.Medium, lines = 1)
                            }
                        }
                    }
                }
            }
            if (!signedIn) item("login") {
                Row(Modifier.fillMaxWidth().clip(cardShape).background(Theme.colors.raised).pressable(onClick = login).padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Label("登录后能看到更多版块", 16, weight = FontWeight.SemiBold)
                        Label("漫画、文学等版块只对会员开放", 13, Theme.colors.muted)
                    }
                    Symbol(Glyph.Next, Theme.colors.muted, size = 18.dp)
                }
            }
        }
    }
}

/** 头图加一条标题。标题到帖子里取，取到之前只显示图。 */
@Composable
private fun Banners(banners: List<Banner>, titles: Map<String, String>, open: (String) -> Unit) {
    val pager = rememberPagerState { banners.size }
    HorizontalPager(pager, pageSpacing = 10.dp) { index ->
        val banner = banners[index]
        val title = titles[banner.link]
        Column(Modifier.fillMaxWidth().aspectRatio(1.9f).graphicsLayer {
            val offset = ((pager.currentPage - index) + pager.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
            scaleY = 1f - offset * 0.06f
            alpha = 1f - offset * 0.3f
        }.clip(cardShape).background(Theme.colors.card).pressable(description = title ?: "头图 ${index + 1}") { open(banner.link) }) {
            Thumb(banner.image, 1080, Modifier.fillMaxWidth().weight(1f)) { ImageWaiting() }
            Row(Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(4.dp, 15.dp).background(Theme.colors.coral, pillShape))
                Label(title ?: "点开看看", 14, if (title == null) Theme.colors.muted else Theme.colors.ink, FontWeight.SemiBold, Modifier.weight(1f), lines = 1)
                if (banners.size > 1) Label("${index + 1}/${banners.size}", 12, Theme.colors.muted)
            }
        }
    }
}

@Composable
private fun ResumeCard(record: ThreadRecord, store: KuriStore, modifier: Modifier, open: () -> Unit) {
    val work = remember(record.title) { Work.of(record.title) }
    val book = record.board.isNotBlank() && listOf("漫画", "小说", "文學").any { it in record.board }
    Row(modifier.fillMaxWidth().clip(cardShape).background(Theme.colors.chestnut).pressable(onClick = open).padding(if (book) 10.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (book) BookCover(work, store.coverOf(work), Modifier.size(44.dp, 60.dp), small = true)
        Column(Modifier.weight(1f)) {
            Label("接着上次 · ${store.placeOf(record.id)?.label?.ifBlank { null } ?: record.place()}", 12, Theme.colors.paper.copy(alpha = 0.8f), lines = 1)
            Label(if (book) work.name else record.title, 16, Theme.colors.paper, FontWeight.SemiBold, lines = 1)
        }
        Symbol(Glyph.Next, Theme.colors.paper, size = 18.dp)
    }
}

internal fun ThreadRecord.place() = listOfNotNull(floor.takeIf { it.isNotBlank() }?.let { "$it 楼" }, "第 $page / $pages 页").joinToString(" · ")

/** 版块一行：图标、名字和简介、今日新帖。 */
@Composable
private fun BoardRow(board: Board, modifier: Modifier, open: () -> Unit) {
    val colors = Theme.colors
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.card).pressable(depth = 0.98f, onClick = open).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
        BoardIcon(board, 42.dp)
        Column(Modifier.weight(1f)) {
            Label(board.name, 16, weight = FontWeight.SemiBold, lines = 1)
            if (board.note.isNotBlank()) Label(board.note, 12, colors.muted, lines = 1)
        }
        if (board.today > 0) Label("${board.today}", 17, colors.chestnut, FontWeight.Bold)
        Symbol(Glyph.Next, colors.muted.copy(alpha = 0.6f), size = 13.dp)
    }
}

@Composable
internal fun BoardScreen(model: BoardModel, store: KuriStore, padding: PaddingValues, openBoard: (Board) -> Unit,
    openThread: (ThreadItem) -> Unit, login: () -> Unit) {
    LaunchedEffect(model) { if (model.head == null && !model.loading) model.refresh() }
    val head = model.head
    var showPinned by remember(model) { mutableStateOf(false) }
    val pinned = model.threads.filter { it.pinned }
    val threads = model.threads.filter { !it.pinned }
    LoadMore(model.list, model.threads.size, model::more)
    LazyColumn(Modifier.fillMaxSize(), model.list, PaddingValues(16.dp, padding.calculateTopPadding(), 16.dp, padding.calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item("title") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BoardIcon(model.board, 52.dp)
                Box(Modifier.weight(1f)) { PageTitle(head?.name?.ifBlank { null } ?: model.board.name, model.board.note.ifBlank { null }) }
            }
        }
        if (head != null) {
            // 当前分类不在排序里时，排序一行不高亮，反之亦然。
            if (head.sorts.isNotEmpty()) item("sorts") { Filters(head.sorts, model) }
            if (head.types.isNotEmpty()) item("types") { Filters(head.types, model) }
            if (head.children.isNotEmpty()) item("children") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(head.children, { it.id }) { child ->
                        Label("${child.name}  ›", 14, Theme.colors.green, FontWeight.SemiBold, Modifier.clip(pillShape)
                            .background(Theme.colors.green.copy(alpha = 0.12f)).pressable { openBoard(child) }.padding(horizontal = 14.dp, vertical = 8.dp))
                    }
                }
            }
        }
        if (pinned.isNotEmpty()) item("pinned") {
            Column(Modifier.fillMaxWidth().animateItem().clip(cardShape).background(Theme.colors.card)) {
                (if (showPinned) pinned else pinned.take(1)).forEach { item ->
                    Row(Modifier.fillMaxWidth().pressable { openThread(item) }.padding(horizontal = 16.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        Symbol(Glyph.Pin, Theme.colors.coral, size = 15.dp)
                        Label(item.title, 14, lines = 1)
                    }
                }
                if (pinned.size > 1) Label(if (showPinned) "收起" else "全部 ${pinned.size} 条置顶", 13, Theme.colors.muted,
                    modifier = Modifier.fillMaxWidth().pressable { showPinned = !showPinned }.padding(start = 40.dp, bottom = 12.dp))
            }
        }
        itemsIndexed(threads, { _, item -> item.id }) { index, item -> ThreadCard(item, store.recordOf(item.id) != null, Modifier.rise(index)) { openThread(item) } }
        val problem = model.problem
        when {
            problem != null -> item("problem") { ProblemView(problem, { if (head == null) model.refresh() else model.more() }, login) }
            head == null || model.loading && threads.isEmpty() -> items(5, { "skeleton$it" }) { SkeletonCard() }
            model.hasMore -> item("more") { MoreDots() }
            threads.isEmpty() -> item("empty") { Pondering("这里还没有帖子", "换个分类看看吧。") }
        }
    }
}

@Composable
internal fun Filters(filters: List<BoardFilter>, model: BoardModel, inset: androidx.compose.ui.unit.Dp = 0.dp) {
    LazyRow(contentPadding = PaddingValues(horizontal = inset), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(filters, { it.url }) { item -> Chip(item.name, item.url == model.url) { model.filter(item) } }
    }
}

@Composable
internal fun ThreadCard(item: ThreadItem, read: Boolean, modifier: Modifier, open: () -> Unit) {
    val colors = Theme.colors
    Column(modifier.fillMaxWidth().clip(cardShape).background(colors.card).pressable(depth = 0.98f, onClick = open).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Avatar(item.avatar, item.author, 28)
            Label(item.author, 13, weight = FontWeight.Medium, lines = 1, modifier = Modifier.weight(1f, fill = false))
            Label(item.time, 12, colors.muted, lines = 1)
        }
        // 看过的帖子标题变淡。
        Label(item.title, 17, if (read) colors.muted else colors.ink, FontWeight.SemiBold, lines = 3)
        if (item.excerpt.isNotBlank()) Label(item.excerpt, 14, colors.muted, lines = 2)
        if (item.images.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item.images.take(3).forEach { Thumb(it, 360, Modifier.weight(1f).aspectRatio(1f).clip(smallShape)) { ImageWaiting() } }
            repeat(3 - item.images.size.coerceAtMost(3)) { Box(Modifier.weight(1f)) }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            listOf(item.badge, item.type).filter { it.isNotBlank() }.forEachIndexed { index, text ->
                Label(text, 12, if (index == 0 && item.badge.isNotBlank()) colors.coral else colors.chestnut, FontWeight.Medium, lines = 1)
            }
            Box(Modifier.weight(1f))
            Stat(Glyph.Eye, item.views)
            Stat(Glyph.Chat, item.replies)
            Box(Modifier.width(0.dp))
        }
    }
}
