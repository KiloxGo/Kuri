package com.kiloxgo.kuri

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.io.IOException

private class ComicPage(val url: String, val section: Section, val item: Int)

private val widths = listOf(1f, 0.86f, 0.72f)

/**
 * 漫画阅读器：楼主发的图连成一本。翻页或垂直滚动，点两侧翻页、点中间收起工具栏，长按放大。
 * 操作方式与 Komics 一致。
 */
@Composable
internal fun ComicReader(model: ReaderModel, store: KuriStore, top: Dp, bottom: Dp, back: () -> Unit, search: (String) -> Unit, login: () -> Unit, open: (String) -> Unit = {}, view: (Viewing) -> Unit) {
    val work = remember(model.title) { Work.of(model.title) }
    val ui = Theme.dark
    LaunchedEffect(model) { if (model.lastPage == 0 && !model.loading) model.start(store.placeOf(model.id) ?: Place()) }
    val pages by rememberUpdatedState(remember(model.sections) {
        model.sections.flatMap { section -> section.images.mapIndexed { index, url -> ComicPage(url, section, index) } }
    })
    val total = pages.size
    var current by remember(model) { mutableIntStateOf(0) }
    var placed by remember(model) { mutableIntStateOf(-1) }
    var chrome by remember { mutableStateOf(true) }
    var settings by remember { mutableStateOf(false) }
    var hint by remember { mutableStateOf<String?>(null) }
    val list = remember(model) { LazyListState() }
    val turner = remember(model) { PageTurner() }
    val scope = rememberCoroutineScope()
    val paged = store.comicPaged
    val rtl = store.comicRtl
    val width = widths[store.comicWidth]
    Immersive(!chrome)

    // 图到了就跳到上次读的那一页；切换模式时停在同一页。
    LaunchedEffect(model.jump, total > 0, paged) {
        if (total == 0) return@LaunchedEffect
        if (placed != model.jump) {
            pages.indexOfFirst { it.section.id == model.place.post && it.item == model.place.item }.takeIf { it >= 0 }?.let { current = it }
            placed = model.jump
        }
        if (!paged) {
            list.scrollToItem(current)
            snapshotFlow { list.firstVisibleItemIndex }.collect { current = it }
        }
    }
    turner.can = { forward -> if (forward) current < total else current > 0 }
    turner.move = { forward -> current += if (forward) 1 else -1 }
    LaunchedEffect(current, total) {
        val page = pages.getOrNull(current.coerceAtMost(total - 1)) ?: return@LaunchedEffect
        if (placed < 0) return@LaunchedEffect
        model.place = Place(page.section.page, page.section.id, page.item, label = "第 ${current.coerceAtMost(total - 1) + 1} / $total 页")
        store.savePlace(model.id, model.place)
        if (current >= total - 4) model.more()
    }
    // 预读后面四页，翻到时直接显示。
    LaunchedEffect(model) {
        snapshotFlow { current to pages.size }.collectLatest { (from, _) ->
            coroutineScope { pages.drop(from + 1).take(4).forEach { page -> launch { try { Images.load(page.url, postWidth) } catch (_: IOException) { } } } }
        }
    }
    LaunchedEffect(total) { pages.firstOrNull()?.let { store.saveCover(work, it.url) } }

    fun seek(target: Int) { if (paged) current = target.coerceIn(0, total) else scope.launch { list.scrollToItem(target) } }
    val chapters = remember(model.sections) { chapterLinks(model.sections, model.id) }
    val end: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Label("这一话读完了", 22, ui.ink, FontWeight.Bold)
            Label(listOf(work.name, work.chapter).filter { it.isNotBlank() }.joinToString(" "), 14, ui.muted, align = androidx.compose.ui.text.style.TextAlign.Center)
            if (chapters.isNotEmpty()) LazyRow(Modifier.padding(vertical = 8.dp), rememberLazyListState(chapters.lastIndex), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(chapters) { _, span ->
                    Label(span.text.trim(), 15, ui.ink, FontWeight.SemiBold, Modifier.clip(pillShape).background(ui.raised).pressable { open(span.link!!) }.padding(horizontal = 16.dp, vertical = 9.dp))
                }
            }
            PrimaryButton("看看大家怎么说", Modifier.padding(top = 8.dp), onClick = back)
            PrimaryButton("搜索其他话数", filled = false) { search(work.name) }
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(paged) {
        detectTapGestures(onLongPress = {
            // 分页时按画面里的位置放大，滚动时从屏幕中央放大。
            val page = pages.getOrNull(current) ?: return@detectTapGestures
            val bitmap = Images.cached(page.url, postWidth) ?: return@detectTapGestures
            view(Viewing(pages.map { it.url }, current, fitRect(bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1), size.toSize(), width)))
        }) { tap ->
            val zone = when { !paged || total == 0 -> 0; tap.x < size.width / 3f -> -1; tap.x > size.width * 2 / 3f -> 1; else -> 0 }
            if (zone == 0) { chrome = !chrome; return@detectTapGestures }
            chrome = false
            val forward = (zone == 1) == store.comicTapRight
            if (forward && current >= total) hint = "已经是最后一页" else if (!forward && current == 0) hint = "已经是第一页"
            else scope.launch { turner.turn(forward) }
        }
    }) {
        val problem = model.problem
        when {
            total == 0 && problem != null -> Box(Modifier.align(Alignment.Center)) { ReaderProblem(problem, ui, login) { model.start(model.place) } }
            total == 0 && !model.loading && model.lastPage > 0 -> Label("楼主没有发图", 15, ui.muted, modifier = Modifier.align(Alignment.Center))
            total == 0 -> Waiting(Wait.Book, Modifier.align(Alignment.Center), ink = ui.chestnut, caption = ui.muted)
            paged -> PaperPages(turner, rtl, Color(0xFFF6F4F0), Modifier.fillMaxSize(),
                pageKey = { offset -> (current + offset).takeIf { it in 0..total } },
                bounds = { offset, size ->
                    // 按记住的宽高比算，图片被内存回收或还没载入时也只翻画面，不带黑边。
                    pages.getOrNull(current + offset)?.let { fitRect(Images.ratio(it.url) ?: blankRatio, size, width) } ?: Rect(Offset.Zero, size)
                }) { offset ->
                val number = current + offset
                Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                    val page = pages.getOrNull(number)
                    if (page != null) ComicImage(page.url, number + 1, Modifier.fillMaxWidth(width), true, ui, offset == 0) else end()
                }
            }
            else -> LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(top = top, bottom = bottom + 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                itemsIndexed(pages, { _, page -> "${page.section.id}:${page.item}" }) { index, page -> ComicImage(page.url, index + 1, Modifier.fillMaxWidth(width), false, ui) }
                item("end") { if (model.hasMore) MoreDots() else end() }
            }
        }

        val drop = spring<androidx.compose.ui.unit.IntOffset>(dampingRatio = 0.9f, stiffness = 500f)
        AnimatedVisibility(chrome, Modifier.align(Alignment.TopStart), enter = fadeIn(tween(180)) + slideInVertically(drop) { -it / 3 },
            exit = fadeOut(tween(150)) + slideOutVertically(tween(180)) { -it / 3 }) {
            ReaderTop(work.name, if (total == 0) work.chapter else "${(current + 1).coerceAtMost(total)} / $total 页", ui, store.glass, top, back) {
                RoundButton(Glyph.Gear, "阅读设置", store.glass, colors = ui) { settings = true }
            }
        }
        AnimatedVisibility(chrome && total > 1 && paged, Modifier.align(Alignment.BottomCenter), enter = fadeIn(tween(180)) + slideInVertically(drop) { it / 3 },
            exit = fadeOut(tween(150)) + slideOutVertically(tween(180)) { it / 3 }) {
            GlassPanel(store.glass, 24.dp, Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = bottom + 10.dp).height(84.dp), ui) {
                Thumbnails(pages, current, false, rtl, Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp)), ui, ::seek)
            }
        }
        AnimatedVisibility(chrome && total > 1 && !paged, Modifier.align(Alignment.CenterEnd), enter = fadeIn(tween(180)) + slideInHorizontally(drop) { it / 2 },
            exit = fadeOut(tween(150)) + slideOutHorizontally(tween(180)) { it / 2 }) {
            GlassPanel(store.glass, 22.dp, Modifier.padding(end = 10.dp, top = top + 76.dp, bottom = bottom + 30.dp).width(62.dp).fillMaxHeight(), ui) {
                Thumbnails(pages, current, true, false, Modifier.fillMaxSize().clip(RoundedCornerShape(22.dp)), ui, ::seek)
            }
        }
        Hint(hint, Modifier.align(Alignment.Center)) { hint = null }
        if (settings) Sheet(false, { settings = false }) {
            Label("漫画阅读设置", 18, weight = FontWeight.Bold)
            Options("阅读方式", listOf("翻页" to paged, "垂直滚动" to !paged)) { store.updateComic(paged = it == 0) }
            if (paged) {
                Options("翻页方向", listOf("从右到左" to rtl, "从左到右" to !rtl)) { store.updateComic(rtl = it == 0) }
                Options("点按翻到下一页", listOf("点左侧" to !store.comicTapRight, "点右侧" to store.comicTapRight)) { store.updateComic(tapRight = it == 1) }
            }
            Options("页面宽度", widths.mapIndexed { index, value -> "${(value * 100).toInt()}%" to (store.comicWidth == index) }) { store.updateComic(width = it) }
            Label("长按画面可以放大查看", 12, Theme.colors.muted)
        }
    }
}

/** 汉化组常在正文里列出各话的链接，读完一话可以直接跳过去。 */
internal fun chapterLinks(sections: List<Section>, current: String): List<Span> = sections.flatMap { it.post.blocks }.filterIsInstance<Block.Text>()
    .flatMap { it.spans }.filter { span -> span.text.trim().length in 1..12 && span.link?.let(ForumParser::threadId).let { it != null && it != current } }
    .distinctBy { ForumParser.threadId(it.link!!) }

/** 图片还没载入时占位框的宽高比。 */
private const val blankRatio = 0.7f

private fun fitRect(ratio: Float, size: Size, width: Float): Rect {
    val wide = minOf(size.width * width, size.height * ratio)
    val shown = Size(wide, wide / ratio)
    return Rect(Offset((size.width - shown.width) / 2f, (size.height - shown.height) / 2f), shown)
}

/** 两种阅读器共用的顶栏：返回、标题和右侧按钮。 */
@Composable
internal fun ReaderTop(title: String, detail: String, ui: Palette, glass: Boolean, top: Dp, back: () -> Unit, actions: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = top + 8.dp, start = 14.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        RoundButton(Glyph.Back, "返回", glass, colors = ui, onClick = back)
        GlassPanel(glass, 23.dp, Modifier.weight(1f).height(46.dp), ui) {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Label(title, 13, ui.ink, FontWeight.SemiBold, lines = 1)
                if (detail.isNotBlank()) Label(detail, 11, ui.muted, lines = 1)
            }
        }
        actions()
    }
}

@Composable
internal fun ReaderProblem(problem: Problem, ui: Palette, login: () -> Unit, retry: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Label(problem.message, 15, ui.muted)
        if (problem.needsLogin) PrimaryButton("去登录", onClick = login) else PrimaryButton("再试一次", onClick = retry)
    }
}

/** 一行标题加几个单选。 */
@Composable
internal fun Options(title: String, items: List<Pair<String, Boolean>>, pick: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Label(title, 13, Theme.colors.muted, FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth().clip(pillShape).background(Theme.colors.raised).padding(4.dp)) {
            items.forEachIndexed { index, (name, active) ->
                Box(Modifier.weight(1f).clip(pillShape).background(if (active) Theme.colors.chestnut else Color.Transparent)
                    .pressable(androidx.compose.ui.semantics.Role.RadioButton, chosen = active) { pick(index) }.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                    Label(name, 14, if (active) Theme.colors.paper else Theme.colors.ink, if (active) FontWeight.SemiBold else FontWeight.Normal, lines = 1)
                }
            }
        }
    }
}

@Composable
private fun ComicImage(url: String, number: Int, modifier: Modifier, fit: Boolean, ui: Palette, lead: Boolean = true) {
    var bitmap by remember(url) { mutableStateOf(Images.cached(url, postWidth)) }
    var failed by remember(url) { mutableStateOf<String?>(null) }
    var attempt by remember(url) { mutableIntStateOf(0) }
    val instant = remember(url) { bitmap != null }
    LaunchedEffect(url, attempt) {
        failed = null
        if (bitmap == null) try { bitmap = Images.load(url, postWidth) } catch (error: IOException) { failed = error.message ?: "图片加载失败" }
    }
    LaunchedEffect(lead, bitmap != null, failed) { if (lead && (bitmap != null || failed != null)) ReaderHero.ready = true }
    val alpha by animateFloatAsState(if (bitmap != null) 1f else 0f, tween(if (instant) 0 else 220), label = "页面淡入")
    val image = bitmap
    if (image != null) Image(image.asImageBitmap(), "第 $number 页", (if (fit) modifier.fillMaxHeight() else modifier.aspectRatio(image.width.toFloat() / image.height.coerceAtLeast(1)))
        .graphicsLayer { this.alpha = alpha }, contentScale = if (fit) ContentScale.Fit else ContentScale.FillWidth)
    else Box(modifier.aspectRatio(Images.ratio(url) ?: blankRatio), contentAlignment = Alignment.Center) {
        val message = failed
        if (message == null) Waiting(Wait.Book, text = "第 $number 页", ink = ui.chestnut, caption = ui.muted)
        else Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Label("第 $number 页：$message", 13, ui.muted)
            TextAction("重新加载", ui.chestnut) { attempt++ }
        }
    }
}

/** 缩略图条：当前页描边并保持居中，点按跳页。 */
@Composable
private fun Thumbnails(pages: List<ComicPage>, current: Int, vertical: Boolean, reverse: Boolean, modifier: Modifier, ui: Palette, seek: (Int) -> Unit) {
    val state = rememberLazyListState((current - 3).coerceAtLeast(0))
    LaunchedEffect(current) { state.animateScrollToItem((current - state.layoutInfo.visibleItemsInfo.size.coerceAtLeast(1) / 2).coerceAtLeast(0)) }
    val item: @Composable (Int, ComicPage) -> Unit = { index, page ->
        val active = index == current
        val scale by animateFloatAsState(if (active) 1f else 0.86f, spring(stiffness = 600f), label = "缩略图")
        Thumb(page.url, 160, Modifier.size(42.dp, 60.dp).graphicsLayer { scaleX = scale; scaleY = scale }.clip(RoundedCornerShape(6.dp))
            .border(2.dp, if (active) ui.coral else Color.Transparent, RoundedCornerShape(6.dp)).pressable(description = "跳到第 ${index + 1} 页") { seek(index) }) {
            Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) { Label("${index + 1}", 11, ui.muted) }
        }
    }
    val key = { _: Int, page: ComicPage -> "${page.section.id}:${page.item}" }
    if (vertical) LazyColumn(modifier, state, PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        itemsIndexed(pages, key) { index, page -> item(index, page) }
    } else LazyRow(modifier, state, PaddingValues(horizontal = 12.dp), reverse, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        itemsIndexed(pages, key) { index, page -> item(index, page) }
    }
}
