package com.kiloxgo.kuri

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.io.IOException
import kotlin.math.roundToInt

/** 看大图的请求：从帖子里的位置放大出来。 */
internal data class Viewing(val images: List<String>, val index: Int, val from: Rect)

internal const val postWidth = 1080

@Composable
internal fun ThreadScreen(model: ThreadModel, store: KuriStore, padding: PaddingValues, openLink: (String) -> Unit,
    login: () -> Unit, openUser: (String) -> Unit = {}, reply: (Post?) -> Unit = {}, read: (comic: Boolean) -> Unit = {}, tools: PostTools.Actions? = null, view: (Viewing) -> Unit) {
    LaunchedEffect(model) { if (model.head == null && !model.loading) model.start() }
    // 停止滚动一小会儿后记录位置，离开页面时再记一次。
    LaunchedEffect(model, model.list.isScrollInProgress, model.rows) {
        if (!model.list.isScrollInProgress && !model.reversed) { delay(600); model.record()?.let(store::remember) }
    }
    DisposableEffect(model) { onDispose { if (!model.reversed) model.record()?.let(store::remember) } }
    LoadMore(model.list, model.rows.size, model::more)

    // 提前下载屏幕下方的几张图。
    LaunchedEffect(model) {
        snapshotFlow { model.rows to (model.list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) }
            .distinctUntilChanged().collectLatest { (rows, last) ->
                coroutineScope {
                    rows.asSequence().drop(last).take(60).filterIsInstance<ThreadRow.Body>().flatMap { listOf(it.block).flat }.filterIsInstance<Block.Image>()
                        .take(4).forEach { image -> launch { try { Images.load(image.url, postWidth) } catch (_: IOException) { } } }
                }
            }
    }

    var pageSheet by remember { mutableStateOf(false) }
    val head = model.head
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), model.list, PaddingValues(0.dp, padding.calculateTopPadding(), 0.dp, padding.calculateBottomPadding())) {
            item("title") {
                Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (head != null) Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        listOf(head.boardName to Theme.colors.chestnut, head.type to Theme.colors.green).filter { it.first.isNotBlank() }.forEach { (text, tint) ->
                            Label(text, 12, tint, FontWeight.SemiBold, Modifier.clip(pillShape).background(tint.copy(alpha = 0.13f)).padding(horizontal = 10.dp, vertical = 4.dp), lines = 1)
                        }
                    }
                    val kind = readKind(model)
                    if (kind != null) BookHead(model, kind == ReadKind.Comic, store, read)
                    else SelectionContainer { Label(model.title, 27, weight = FontWeight.Bold, serif = true) }
                    if (head != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Stat(Glyph.Eye, head.views)
                        Stat(Glyph.Chat, head.replies)
                    }
                    if (model.firstPage > 1) PrimaryButton(if (model.loading) "加载中…" else "加载前面的第 ${model.firstPage - 1} 页",
                        Modifier.padding(top = 6.dp), filled = false, onClick = model::previous)
                }
            }
            items(model.rows, { it.key }, { it::class }) { row ->
                // 一层楼由多项拼成，首尾项负责圆角和间距。
                val owner = model.isOwner(row.post)
                when (row) {
                    is ThreadRow.Head -> PostHead(row.post, owner, openUser)
                    is ThreadRow.Body -> Box(Modifier.sheet(row.post, owner).padding(vertical = if (row.post.leading) 7.dp else 5.dp)) {
                        BlockView(row.block, guessRatio(row.post), store.fontSize + if (row.post.leading) 1 else 0, openLink,
                            tools?.let { PostTools.Local(it, row.post) }) { url, bounds ->
                            val images = model.images
                            view(Viewing(images, images.indexOf(url).coerceAtLeast(0), bounds))
                        }
                    }
                    is ThreadRow.Foot -> PostFoot(row.post, owner, head?.replies.orEmpty(), tools) { reply(row.post) }
                }
            }
            val problem = model.problem
            when {
                problem != null -> item("problem") { ProblemView(problem, model::retry, login) }
                head == null -> item("wait") { Waiting(Wait.Book) }
                model.lastPage < model.pages -> item("more") { MoreDots() }
                else -> item("end") {
                    Label("到底了", 13, Theme.colors.muted, modifier = Modifier.fillMaxWidth().padding(24.dp),
                        align = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
        if (head != null) ThreadBar(model, store, Modifier.align(Alignment.BottomCenter).padding(bottom = padding.calculateBottomPadding() - 76.dp), { reply(null) }) { pageSheet = true }
        PageSheet(pageSheet, model, padding.calculateBottomPadding() - 76.dp) { pageSheet = false }
    }
}

/** 图片加载前的占位比例：参照同一层已加载的图，多图帖多半是竖版漫画页。 */
private fun guessRatio(post: Post): Float {
    val images = post.blocks.flat.filterIsInstance<Block.Image>()
    return images.firstNotNullOfOrNull { Images.ratio(it.url) } ?: if (images.size >= 3) 0.71f else 1.4f
}

/** 一楼是文章本身，直接铺在纸面上；后面的楼层是卡片，楼主的卡片左侧有一道红边。 */
private val Post.leading get() = floor == "1"

@Composable
private fun Modifier.sheet(post: Post, owner: Boolean, shape: RoundedCornerShape = RoundedCornerShape(0.dp)): Modifier {
    if (post.leading) return fillMaxWidth().padding(horizontal = 20.dp)
    val mark = Theme.colors.coral.copy(alpha = 0.75f)
    return fillMaxWidth().padding(horizontal = 12.dp).clip(shape).background(Theme.colors.card)
        .drawBehind { if (owner) drawRect(mark, size = Size(3.5.dp.toPx(), size.height)) }.padding(horizontal = 16.dp)
}

internal enum class ReadKind { Comic, Novel }

/** 能不能用阅读模式：看版块，也看楼主发了多少图、写了多长。 */
internal fun readKind(model: ThreadModel): ReadKind? {
    val own = model.ownPosts
    val board = model.head?.boardId
    val images = own.maxOfOrNull { post -> post.blocks.flat.count { it is Block.Image } } ?: 0
    val length = own.maxOfOrNull(Section::lengthOf) ?: 0
    return when {
        board in Boards.writings && length >= 200 -> ReadKind.Novel
        images >= 3 || board in Boards.drawings && images >= 1 -> ReadKind.Comic
        length >= 1500 -> ReadKind.Novel
        else -> null
    }
}

/** 作品帖的开头：书封、作者和「开始阅读」。 */
@Composable
private fun BookHead(model: ThreadModel, comic: Boolean, store: KuriStore, read: (Boolean) -> Unit) {
    val colors = Theme.colors
    val work = remember(model.title) { Work.of(model.title) }
    val cover = if (comic) model.ownPosts.firstNotNullOfOrNull { post -> post.blocks.flat.firstNotNullOfOrNull { (it as? Block.Image)?.url } } else null
    val place = store.placeOf(model.id)
    // 打开过的漫画，列表里就换成真封面。
    LaunchedEffect(cover) { if (cover != null) store.saveCover(work, cover) }
    var bounds by remember { mutableStateOf(Rect.Zero) }
    Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            BookCover(work, cover, Modifier.size(112.dp, 152.dp).onGloballyPositioned { bounds = Rect(it.positionInRoot(), it.size.toSize()) })
            Column(Modifier.weight(1f).heightIn(min = 152.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SelectionContainer { Label(work.name, 21, weight = FontWeight.Bold, serif = true, lines = 5) }
                if (work.author.isNotBlank()) Label(work.author, 14, colors.chestnut, FontWeight.Medium, lines = 1)
                if (work.group.isNotBlank()) Label(work.group, 12, colors.muted, lines = 2)
                listOf(work.chapter, work.note).filter { it.isNotBlank() }.joinToString(" · ").takeIf { it.isNotBlank() }?.let { Label(it, 13, colors.green, FontWeight.SemiBold, lines = 2) }
            }
        }
        PrimaryButton(if (place == null) "开始阅读" else "接着读 · ${place.label}", Modifier.fillMaxWidth()) {
            if (comic) ReaderHero.launch(cover?.let { Images.cached(it, 540) ?: Images.cached(it, postWidth) }, bounds)
            read(comic)
        }
    }
}

@Composable
private fun PostHead(post: Post, owner: Boolean, openUser: (String) -> Unit) {
    val colors = Theme.colors
    Row(Modifier.sheet(post, owner, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)).padding(top = if (post.leading) 8.dp else 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.pressable(description = "打开 ${post.author} 的空间") { if (post.authorId.isNotBlank()) openUser(post.authorId) }) {
            Avatar(post.avatar, post.author, if (post.leading) 46 else 38)
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Label(post.author, if (post.leading) 16 else 15, weight = FontWeight.SemiBold, lines = 1, modifier = Modifier.weight(1f, fill = false))
                if (owner) Label("楼主", 11, colors.coral, FontWeight.Bold,
                    Modifier.clip(pillShape).background(colors.coral.copy(alpha = 0.13f)).padding(horizontal = 7.dp, vertical = 2.dp))
            }
            Label(post.time, 12, colors.muted, lines = 1)
        }
        if (post.floor.isNotBlank() && !post.leading) Label(post.floor, 25, colors.chestnut.copy(alpha = 0.38f), FontWeight.Bold, serif = true)
    }
}

@Composable
private fun PostFoot(post: Post, owner: Boolean, replies: String, tools: PostTools.Actions?, reply: () -> Unit) {
    val colors = Theme.colors
    Column(Modifier.padding(bottom = 11.dp)) {
        Column(Modifier.sheet(post, owner, RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp)).padding(top = 5.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            if (post.comments.isNotEmpty()) Column(Modifier.fillMaxWidth().clip(smallShape).background(if (post.leading) colors.card else colors.paper).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)) {
                post.comments.forEach { comment ->
                    BasicText(buildAnnotatedString {
                        withStyle(SpanStyle(color = colors.chestnut, fontWeight = FontWeight.SemiBold)) { append(comment.author) }
                        append("  ${comment.text}")
                    }, style = TextStyle(color = colors.ink, fontSize = 13.sp, lineHeight = 19.sp))
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (post.rating.isNotBlank()) Row(Modifier.weight(1f).pressable(description = "查看评分") { tools?.ratings?.invoke(post) },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Symbol(Glyph.StarFilled, colors.green, size = 14.dp)
                    Label(post.rating, 12, colors.green, FontWeight.Medium, lines = 1)
                }
                else Box(Modifier.weight(1f))
                if (tools != null && post.canRate) TextAction("评分", colors.muted) { tools.rate(post) }
                if (tools != null && post.canComment) TextAction("点评", colors.muted) { tools.comment(post) }
                TextAction("回复", colors.muted, reply)
            }
        }
        if (post.leading) SectionTitle("大家的回复", Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp), replies)
    }
}

@Composable
internal fun BlockView(block: Block, guess: Float, fontSize: Int, openLink: (String) -> Unit,
    tools: PostTools.Local? = null, openImage: (String, Rect) -> Unit) {
    val colors = Theme.colors
    when (block) {
        is Block.Text -> RichText(block, fontSize, openLink)
        is Block.Quote -> {
            // 论坛引用的第一行通常是「某某 发表于 时间」，单独当作署名。
            val source = block.text.substringBefore('\n').takeIf { "发表于" in it && it.length < 60 }
            val text = if (source == null) block.text else block.text.substringAfter('\n', "")
            Row(Modifier.fillMaxWidth().clip(smallShape).background(colors.green.copy(alpha = 0.09f)).padding(start = 12.dp, end = 14.dp, top = 9.dp, bottom = 11.dp),
                horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Label("“", 34, colors.green.copy(alpha = 0.6f), FontWeight.Bold, Modifier.height(30.dp), serif = true)
                Column(Modifier.weight(1f).padding(top = 3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    if (source != null) Label(source.replace("发表于", "·"), 12, colors.green, FontWeight.SemiBold, lines = 1)
                    if (text.isNotBlank()) Label(text, (fontSize - 2).coerceAtLeast(13), colors.muted, lines = 8)
                }
            }
        }
        is Block.Image -> PostImage(block.url, guess, openImage)
        is Block.Notice -> Label(block.text, 12, colors.muted)
        is Block.Code -> CodeView(block.text)
        is Block.Locked -> LockedView(block.text, tools)
        is Block.Media -> MediaView(block.url, openLink)
        is Block.Collapse -> CollapseView(block) { BlockView(it, guess, fontSize, openLink, tools, openImage) }
        is Block.Poll -> PollView(block, tools, openLink)
    }
}

internal fun styled(block: Block.Text, colors: Palette, openLink: (String) -> Unit) = buildAnnotatedString {
    block.spans.forEach { span ->
        val style = SpanStyle(
            color = span.color?.let { readable(it, colors) } ?: Color.Unspecified,
            fontWeight = if (span.bold) FontWeight.Bold else null,
            fontStyle = if (span.italic) FontStyle.Italic else null,
            textDecoration = if (span.strike) TextDecoration.LineThrough else null,
        )
        if (span.smiley != null) appendInlineContent(span.smiley, "[表情]")
        else withStyle(style) {
            val link = span.link
            if (link == null) append(span.text)
            else withLink(LinkAnnotation.Clickable(link, TextLinkStyles(SpanStyle(color = colors.green, textDecoration = TextDecoration.Underline))) {
                openLink(link)
            }) { append(span.text) }
        }
    }
}

/** 正文文字，表情嵌在行内。 */
@Composable
private fun RichText(block: Block.Text, fontSize: Int, openLink: (String) -> Unit) {
    val colors = Theme.colors
    val urls = remember(block) { block.spans.mapNotNull { it.smiley }.distinct() }
    val loaded = remember(block) { mutableStateMapOf<String, Bitmap>().apply { urls.forEach { url -> Images.cached(url, 200)?.let { put(url, it) } } } }
    LaunchedEffect(block) {
        urls.filter { it !in loaded }.forEach { url -> launch { try { loaded[url] = Images.load(url, 200) } catch (_: IOException) { } } }
    }
    val inline = urls.associateWith { url ->
        val bitmap = loaded[url]
        // 论坛表情按 1 像素约 1sp 显示，过大的缩到两行高。
        val scale = if (bitmap == null) 1f else minOf(1f, 44f / bitmap.height, 120f / bitmap.width)
        val width = bitmap?.let { it.width * scale } ?: 32f
        val height = bitmap?.let { it.height * scale } ?: 32f
        InlineTextContent(Placeholder(width.sp, height.sp, PlaceholderVerticalAlign.TextCenter)) {
            if (bitmap != null) Image(bitmap.asImageBitmap(), "表情", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        }
    }
    SelectionContainer {
        BasicText(remember(block, colors) { styled(block, colors, openLink) }, inlineContent = inline,
            style = TextStyle(color = colors.ink, fontSize = fontSize.sp, lineHeight = (fontSize * 1.7f).sp))
    }
}

@Composable
private fun PostImage(url: String, guess: Float, open: (String, Rect) -> Unit) {
    var bitmap by remember(url) { mutableStateOf(Images.cached(url, postWidth)) }
    var failed by remember(url) { mutableStateOf<String?>(null) }
    var attempt by remember(url) { mutableIntStateOf(0) }
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val instant = remember(url) { bitmap != null }
    LaunchedEffect(url, attempt) {
        if (bitmap != null) return@LaunchedEffect
        failed = null
        try { bitmap = Images.load(url, postWidth) } catch (error: IOException) { failed = error.message ?: "图片加载失败" }
    }
    val alpha by animateFloatAsState(if (bitmap != null) 1f else 0f, tween(if (instant) 0 else 280), label = "图片淡入")
    val ratio = bitmap?.let { it.width.toFloat() / it.height } ?: Images.ratio(url) ?: guess
    Box(Modifier.fillMaxWidth().aspectRatio(ratio.coerceAtLeast(0.05f)).clip(smallShape)
        .onGloballyPositioned { bounds = Rect(it.positionInRoot(), it.size.toSize()) }
        .pressable(description = if (failed != null) "重新加载图片" else "查看大图", depth = 0.985f) {
            if (failed != null) attempt++ else if (bitmap != null) open(url, bounds)
        }) {
        if (alpha < 1f) Box(Modifier.fillMaxSize().background(Theme.colors.raised), contentAlignment = Alignment.Center) {
            if (failed == null) ImageWaiting()
            failed?.let { Label("$it\n点按重试", 13, Theme.colors.muted, align = androidx.compose.ui.text.style.TextAlign.Center) }
        }
        bitmap?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha }) }
    }
}

/** 底部工具条：只看楼主、页码、收藏。向下读时收起，往回滚时出现。 */
@Composable
private fun ThreadBar(model: ThreadModel, store: KuriStore, modifier: Modifier, reply: () -> Unit, openPages: () -> Unit) {
    val colors = Theme.colors
    var last by remember { mutableIntStateOf(0) }
    var visible by remember { mutableStateOf(true) }
    val position by remember(model) { derivedStateOf { model.list.firstVisibleItemIndex * 100_000 + model.list.firstVisibleItemScrollOffset } }
    LaunchedEffect(position) {
        if (position < last - 12 || model.list.firstVisibleItemIndex == 0) visible = true
        else if (position > last + 12) visible = false
        last = position
    }
    val saved = store.onShelf(model.id)
    AnimatedVisibility(visible, modifier, enter = fadeIn(tween(180)) + slideInVertically(spring(dampingRatio = 0.85f, stiffness = 450f)) { it },
        exit = fadeOut(tween(150)) + slideOutVertically(tween(200)) { it }) {
        GlassPanel(store.glass, 29.dp, Modifier.height(58.dp)) {
            Row(Modifier.fillMaxHeight().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (model.canFilterAuthor) BarItem("只看楼主", if (model.onlyAuthor != null) colors.coral else colors.ink, model.onlyAuthor != null) { model.toggleAuthor() }
                BarItem("回复", colors.ink, null, reply)
                BarItem("${currentPage(model)} / ${model.pages} 页", colors.ink, null, openPages)
                Box(Modifier.size(50.dp).pressable(description = if (saved) "移出书架" else "加入书架", chosen = saved, depth = 0.8f) {
                    model.record()?.let(store::toggleShelf)
                }, contentAlignment = Alignment.Center) {
                    Symbol(if (saved) Glyph.StarFilled else Glyph.Star, if (saved) colors.coral else colors.ink)
                }
            }
        }
    }
}

@Composable
private fun currentPage(model: ThreadModel): Int {
    val page by remember(model) { derivedStateOf { model.record()?.page ?: model.firstPage } }
    return page
}

@Composable
internal fun BarItem(text: String, color: Color, chosen: Boolean?, onClick: () -> Unit) {
    Box(Modifier.fillMaxHeight().pressable(chosen = chosen, depth = 0.92f, onClick = onClick).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
        Label(text, 14, color, FontWeight.SemiBold, lines = 1)
    }
}

/** 选页面板。 */
@Composable
private fun PageSheet(visible: Boolean, model: ThreadModel, bottom: Dp, close: () -> Unit) {
    androidx.activity.compose.BackHandler(visible, close)
    AnimatedVisibility(visible, Modifier.fillMaxSize(), enter = fadeIn(tween(200)), exit = fadeOut(tween(180))) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (LocalGlass.current) 0.18f else 0.45f)).pointerInput(Unit) { detectTapGestures { close() } })
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(visible, enter = slideInVertically(spring(dampingRatio = 0.86f, stiffness = 420f)) { it }, exit = slideOutVertically(tween(220)) { it }) {
            val current = currentPage(model)
            GlassPanel(LocalGlass.current, 32.dp, Modifier.padding(start = 10.dp, end = 10.dp, bottom = bottom.coerceAtLeast(8.dp)).fillMaxWidth()
                .pointerInput(Unit) { detectTapGestures { } }, veil = Veil.Thick) { Column(Modifier.padding(20.dp)) {
                Label("跳到第几页", 18, weight = FontWeight.Bold, modifier = Modifier.padding(bottom = 14.dp))
                LazyVerticalGrid(GridCells.Adaptive(58.dp), Modifier.heightIn(max = 320.dp), rememberLazyGridState((current - 8).coerceAtLeast(0)),
                    verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(model.pages) { index ->
                        val page = index + 1
                        Box(Modifier.height(46.dp).clip(smallShape).background(if (page == current) Theme.colors.chestnut else Theme.colors.raised)
                            .pressable { close(); model.open(page) }, contentAlignment = Alignment.Center) {
                            Label("$page", 15, if (page == current) Theme.colors.paper else Theme.colors.ink, FontWeight.Medium)
                        }
                    }
                }
            } }
        }
    }
}

/**
 * 大图浏览。图片从帖子里的位置放大到全屏，左右滑动看整帖图片；
 * 双指或双击缩放，单击关闭。返回时若还是同一张，就缩回原位。
 */
@Composable
internal fun ImageViewer(request: Viewing, topInset: Dp, close: () -> Unit) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(request.index) { request.images.size }
    var settled by remember { mutableStateOf(false) }
    val hero = remember { Images.cached(request.images[request.index], postWidth) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 300f))
        settled = true
    }
    fun dismiss() {
        if (!settled) return
        scope.launch {
            settled = false
            progress.animateTo(0f, tween(240))
            close()
        }
    }
    androidx.activity.compose.BackHandler(onBack = ::dismiss)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val screen = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        Canvas(Modifier.fillMaxSize()) { drawRect(Color.Black.copy(alpha = progress.value.coerceIn(0f, 1f))) }
        if (settled) {
            HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1, pageSpacing = 16.dp) { index ->
                ZoomImage(request.images[index], pager.currentPage == index, ::dismiss)
            }
            GlassPanel(LocalGlass.current, 17.dp, Modifier.align(Alignment.TopCenter).padding(top = topInset + 12.dp).height(34.dp), Theme.dark) {
                Label("${pager.currentPage + 1} / ${request.images.size}", 14, Color.White, FontWeight.SemiBold, Modifier.align(Alignment.Center).padding(horizontal = 15.dp))
            }
        } else if (hero != null && pager.currentPage == request.index) {
            val image = remember(hero) { hero.asImageBitmap() }
            Canvas(Modifier.fillMaxSize()) {
                val scale = minOf(screen.width / hero.width, screen.height / hero.height)
                val end = Size(hero.width * scale, hero.height * scale)
                val t = progress.value
                val left = lerp(request.from.left, (screen.width - end.width) / 2, t)
                val top = lerp(request.from.top, (screen.height - end.height) / 2, t)
                drawImage(image, dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                    dstSize = IntSize(lerp(request.from.width, end.width, t).roundToInt().coerceAtLeast(1),
                        lerp(request.from.height, end.height, t).roundToInt().coerceAtLeast(1)))
            }
        }
    }
}

@Composable
private fun ZoomImage(url: String, active: Boolean, close: () -> Unit) {
    var bitmap by remember(url) { mutableStateOf(Images.cached(url, postWidth)) }
    var failed by remember(url) { mutableStateOf(false) }
    var scale by remember(url) { mutableFloatStateOf(1f) }
    var offset by remember(url) { mutableStateOf(Offset.Zero) }
    LaunchedEffect(url) { if (bitmap == null) try { bitmap = Images.load(url, postWidth) } catch (_: IOException) { failed = true } }
    LaunchedEffect(active) { if (!active) { scale = 1f; offset = Offset.Zero } }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val screen = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        val image = bitmap
        val fit = if (image == null) Size.Zero else minOf(screen.width / image.width, screen.height / image.height)
            .let { Size(image.width * it, image.height * it) }
        fun bound(value: Offset, zoom: Float): Offset {
            val x = ((fit.width * zoom - screen.width) / 2).coerceAtLeast(0f)
            val y = ((fit.height * zoom - screen.height) / 2).coerceAtLeast(0f)
            return Offset(value.x.coerceIn(-x, x), value.y.coerceIn(-y, y))
        }
        // 长条图双击直接放到满宽。
        val zoomed = if (fit.width > 0f) maxOf(2.2f, screen.width / fit.width) else 2.2f
        Box(Modifier.fillMaxSize()
            .pointerInput(url, fit) {
                detectTapGestures(onTap = { close() }, onDoubleTap = { tap ->
                    if (scale > 1f) { scale = 1f; offset = Offset.Zero }
                    else {
                        scale = zoomed
                        offset = bound((Offset(size.width / 2f, size.height / 2f) - tap) * (zoomed - 1f), zoomed)
                    }
                })
            }
            .pointerInput(url, fit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        // 未放大时的单指滑动留给翻页。
                        if (event.changes.count { it.pressed } > 1 || scale > 1f) {
                            val next = (scale * event.calculateZoom()).coerceIn(1f, maxOf(5f, zoomed * 1.5f))
                            val focus = event.calculateCentroid().takeIf { it != Offset.Unspecified } ?: Offset(size.width / 2f, size.height / 2f)
                            val center = focus - Offset(size.width / 2f, size.height / 2f)
                            val moved = bound(center - (center - offset) * (next / scale) + event.calculatePan(), next)
                            // 平移到边缘后不再消费，继续滑就翻到下一张。
                            if (moved != offset || next != scale) event.changes.forEach { it.consume() }
                            offset = moved
                            scale = next
                        }
                    } while (event.changes.any { it.pressed })
                }
            }, contentAlignment = Alignment.Center) {
            if (image != null) Image(image.asImageBitmap(), null, Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y
            }) else if (failed) Label("图片加载失败", 14, Color.White) else Waiting(Wait.Nut, ink = Theme.dark.chestnut, caption = Theme.dark.muted)
        }
    }
}
