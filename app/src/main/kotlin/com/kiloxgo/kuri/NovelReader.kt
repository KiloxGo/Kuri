package com.kiloxgo.kuri

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class Paper(val title: String, val sheet: Color, val ink: Color, val dark: Boolean) {
    Cream("奶油", Color(0xFFF8F0DF), Color(0xFF3A2A1E), false), White("素白", Color(0xFFFCFBF8), Color(0xFF2A2624), false),
    Green("草木", Color(0xFFDFE9D6), Color(0xFF26351F), false), Night("夜读", Color(0xFF16120F), Color(0xFFBFB09C), true)
}

/** 分好的一页。item 和 at 是页首在章节里的位置，用来在改字号后找回原处。 */
internal class NovelPage(val item: Int, val at: Int, val titled: Boolean, val pieces: List<Piece>) {
    /** head 表示这一块是段落开头，要缩进。 */
    class Piece(val block: Block, val head: Boolean)
}

/** 把一章按屏幕高度切成页。measure 量出一段文字的排版；图片独占一页。 */
internal fun paginate(paragraphs: List<Block>, height: Int, gap: Int, titleHeight: Int, measure: (Block.Text, Boolean) -> TextLayoutResult): List<NovelPage> {
    val pages = mutableListOf<NovelPage>()
    var pieces = mutableListOf<NovelPage.Piece>()
    var used = titleHeight
    var start = 0 to 0
    fun flush(next: Pair<Int, Int>) {
        if (pieces.isNotEmpty() || pages.isEmpty()) pages += NovelPage(start.first, start.second, pages.isEmpty(), pieces)
        pieces = mutableListOf()
        used = 0
        start = next
    }
    paragraphs.forEachIndexed { index, block ->
        if (block !is Block.Text) {
            if (pieces.isNotEmpty() || pages.isEmpty()) flush(index to 0)
            pieces += NovelPage.Piece(block, true)
            flush(index + 1 to 0)
            return@forEachIndexed
        }
        val length = block.plain().length
        var at = 0
        while (at < length) {
            val rest = if (at == 0) block else block.slice(at, length)
            val layout = measure(rest, at == 0)
            if (used + layout.size.height <= height) {
                pieces += NovelPage.Piece(rest, at == 0)
                used += layout.size.height + gap
                break
            }
            val line = (0 until layout.lineCount).lastOrNull { used + layout.getLineBottom(it) <= height } ?: -1
            if (line < 0) {
                // 一行都放不下：换页；空白页也放不下就硬放，避免死循环。
                if (pieces.isEmpty() && used == 0) { pieces += NovelPage.Piece(rest, at == 0); flush(index + 1 to 0); break }
                flush(index to at)
                continue
            }
            val cut = layout.getLineEnd(line).coerceAtLeast(1)
            pieces += NovelPage.Piece(rest.slice(0, cut), at == 0)
            at += cut
            flush(index to at)
        }
    }
    if (pieces.isNotEmpty() || pages.isEmpty()) flush(0 to 0)
    return pages
}

internal fun pageOf(pages: List<NovelPage>, place: Place): Int =
    pages.indexOfLast { it.item < place.item || it.item == place.item && it.at <= place.at }.coerceAtLeast(0)

private sealed interface NovelRow {
    val section: Section
    data class Head(override val section: Section) : NovelRow
    data class Line(override val section: Section, val index: Int) : NovelRow
}

private fun NovelRow.key() = when (this) { is NovelRow.Head -> "${section.id}:head"; is NovelRow.Line -> "${section.id}:$index" }

/** 小说阅读器：只留楼主的长楼层，一层一章。可翻页或滚动，纸色、字号、行距、字体都能调。 */
@Composable
internal fun NovelReader(model: ReaderModel, store: KuriStore, top: Dp, bottom: Dp, back: () -> Unit, login: () -> Unit, openLink: (String) -> Unit, view: (Viewing) -> Unit) {
    val work = remember(model.title) { Work.of(model.title) }
    val paper = store.paper
    val ui = if (paper.dark) Theme.dark else Theme.light
    val palette = ui.copy(ink = paper.ink, card = paper.sheet)
    val size = store.novelSize
    val family = if (store.novelSerif) FontFamily.Serif else FontFamily.Default
    val style = TextStyle(color = paper.ink, fontSize = size.sp, lineHeight = (size * store.novelSpacing).sp, fontFamily = family, textAlign = TextAlign.Justify)
    val indent = style.copy(textIndent = TextIndent((size * 2).sp))
    val titleStyle = style.copy(fontSize = (size + 8).sp, lineHeight = ((size + 8) * 1.4f).sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Start)
    LaunchedEffect(model) { if (model.lastPage == 0 && !model.loading) model.start(store.placeOf(model.id) ?: Place()) }
    LaunchedEffect(Unit) { ReaderHero.ready = true }

    val sections by rememberUpdatedState(model.sections)
    // 一进来就是正文，工具栏点中间再出现。
    var chrome by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    var directory by remember { mutableStateOf(false) }
    var hint by remember { mutableStateOf<String?>("点屏幕中间打开菜单".takeIf { store.placeOf(model.id) == null }) }
    val scope = rememberCoroutineScope()
    val turner = remember(model) { PageTurner() }
    val paged = store.novelPaged
    val index = sections.indexOfFirst { it.id == model.place.post }.coerceAtLeast(0)
    val section = sections.getOrNull(index)
    Immersive(!chrome)

    fun move(to: Section, item: Int, at: Int) { model.place = Place(to.page, to.id, item, at, to.title) }
    LaunchedEffect(model.place) { if (model.place.post.isNotBlank() && model.lastPage > 0) store.savePlace(model.id, model.place) }
    LaunchedEffect(index, sections.size) {
        if (sections.isEmpty()) return@LaunchedEffect
        if (index >= sections.size - 2) model.more()
        if (index == 0) model.previous()
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(paper.sheet)) {
        val density = LocalDensity.current
        val side = 26.dp
        val head = top + 18.dp
        val foot = bottom + 36.dp
        val wide = constraints.maxWidth - with(density) { side.roundToPx() } * 2
        val tall = constraints.maxHeight - with(density) { head.roundToPx() + foot.roundToPx() }
        val gap = with(density) { (size * 0.55f).dp.roundToPx() }
        val measurer = rememberTextMeasurer(0)
        val cache = remember(model, size, store.novelSpacing, family, wide, tall) { mutableStateMapOf<String, List<NovelPage>>() }

        fun measureTitle(text: String) = measurer.measure(text, titleStyle, constraints = Constraints(maxWidth = wide)).size.height + gap * 3
        // 先排当前章，再排前后两章，翻到边上时已经就绪。
        LaunchedEffect(paged, index, sections, cache) {
            if (!paged) return@LaunchedEffect
            listOf(index, index + 1, index - 1).mapNotNull(sections::getOrNull).filter { it.id !in cache }.forEach { target ->
                cache[target.id] = withContext(Dispatchers.Default) {
                    paginate(target.paragraphs, tall, gap, measureTitle(target.title)) { block, first ->
                        measurer.measure(styled(block, palette, {}), if (first) indent else style, constraints = Constraints(maxWidth = wide))
                    }
                }
            }
        }
        fun pageAt(offset: Int): Pair<Section, Int>? {
            val now = sections.getOrNull(index) ?: return null
            val pages = cache[now.id] ?: return null
            val number = pageOf(pages, model.place) + offset
            return when {
                number in pages.indices -> now to number
                number < 0 -> sections.getOrNull(index - 1)?.let { before -> cache[before.id]?.let { before to it.lastIndex } }
                else -> sections.getOrNull(index + 1)?.let { after -> cache[after.id]?.let { after to 0 } }
            }
        }
        turner.can = { forward -> pageAt(if (forward) 1 else -1) != null }
        turner.move = { forward -> pageAt(if (forward) 1 else -1)?.let { (target, number) -> cache.getValue(target.id)[number].let { move(target, it.item, it.at) } } }

        val tap by rememberUpdatedState { x: Float, width: Int ->
            val zone = when { !paged || section == null -> 0; x < width / 3f -> -1; x > width * 2 / 3f -> 1; else -> 0 }
            if (zone == 0) chrome = !chrome
            else {
                chrome = false
                val forward = zone == 1
                when {
                    pageAt(zone) != null -> scope.launch { turner.turn(forward) }
                    if (forward) model.hasMore || index < sections.lastIndex else model.firstPage > 1 || index > 0 -> {
                        hint = "还在加载，稍等一下"
                        if (forward) model.more() else model.previous()
                    }
                    else -> hint = if (forward) "已经读到最新了" else "已经是开头"
                }
            }
        }

        Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { tap(it.x, this.size.width) } }) {
            val problem = model.problem
            when {
                section == null && problem != null -> Box(Modifier.align(Alignment.Center)) { ReaderProblem(problem, ui, login) { model.open(model.place.page) } }
                section == null && model.lastPage > 0 -> Label("这里没有可读的正文", 15, ui.muted, modifier = Modifier.align(Alignment.Center))
                section == null || paged && cache[section.id] == null -> Waiting(Wait.Book, Modifier.align(Alignment.Center), ink = ui.chestnut, caption = ui.muted)
                paged -> PaperPages(turner, false, paper.sheet, Modifier.fillMaxSize(), pageKey = { offset -> pageAt(offset)?.let { (target, number) -> "${target.id}:$number" } }) { offset ->
                    val (target, number) = pageAt(offset) ?: return@PaperPages
                    val pages = cache.getValue(target.id)
                    val page = pages[number]
                    Box(Modifier.fillMaxSize().background(paper.sheet)) {
                        Column(Modifier.fillMaxSize().padding(start = side, end = side, top = head, bottom = foot), verticalArrangement = Arrangement.spacedBy(with(density) { gap.toDp() })) {
                            // 标题下面留两倍段距，加上排列自带的一倍，与分页时量的高度一致。
                            if (page.titled) BasicText(target.title, Modifier.padding(bottom = with(density) { (gap * 2).toDp() }), titleStyle)
                            page.pieces.forEach { piece ->
                                when (val block = piece.block) {
                                    is Block.Text -> BasicText(remember(block, paper) { styled(block, palette, openLink) }, style = if (piece.head) indent else style)
                                    is Block.Image -> Thumb(block.url, postWidth, Modifier.weight(1f).fillMaxWidth().pressable(description = "查看大图") {
                                        view(Viewing(listOf(block.url), 0, androidx.compose.ui.geometry.Rect.Zero)) }, fit = true) { ImageWaiting() }
                                    else -> Unit
                                }
                            }
                        }
                        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = side, end = side, bottom = bottom + 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Label(target.title, 11, ui.muted, lines = 1, modifier = Modifier.weight(1f))
                            Label("${number + 1} / ${pages.size}", 11, ui.muted)
                        }
                    }
                }
                else -> NovelScroll(model, sections, head, foot, side, with(density) { gap.toDp() }, ui, titleStyle, indent, palette, openLink, view) { to, item -> move(to, item, 0) }
            }

            val drop = spring<androidx.compose.ui.unit.IntOffset>(dampingRatio = 0.9f, stiffness = 500f)
            AnimatedVisibility(chrome, Modifier.align(Alignment.TopStart), enter = fadeIn(tween(180)) + slideInVertically(drop) { -it / 3 },
                exit = fadeOut(tween(150)) + slideOutVertically(tween(180)) { -it / 3 }) {
                ReaderTop(work.name, section?.title.orEmpty(), ui, store.glass, top, back) { }
            }
            AnimatedVisibility(chrome && section != null, Modifier.align(Alignment.BottomCenter), enter = fadeIn(tween(180)) + slideInVertically(drop) { it / 3 },
                exit = fadeOut(tween(150)) + slideOutVertically(tween(180)) { it / 3 }) {
                GlassPanel(store.glass, 29.dp, Modifier.padding(bottom = bottom + 14.dp).height(58.dp), ui) {
                    Row(Modifier.height(58.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        fun go(step: Int) { sections.getOrNull(index + step)?.let { model.open(it.page, Place(it.page, it.id, 0, 0, it.title), it.page in model.firstPage..model.lastPage) } ?: run { hint = if (step > 0) "后面没有了" else "前面没有了" } }
                        BarItem("上一章", ui.ink, null) { go(-1) }
                        BarItem("目录", ui.ink, null) { directory = true }
                        BarItem("排版", ui.ink, null) { settings = true }
                        BarItem("下一章", ui.ink, null) { go(1) }
                    }
                }
            }
            Hint(hint, Modifier.align(Alignment.Center)) { hint = null }
        }
    }
    if (settings) Sheet(false, { settings = false }) { NovelSettings(store) }
    if (directory) Sheet(false, { directory = false }) { close ->
        Directory(model) { page, target -> close(); model.open(page, target, target != null && page in model.firstPage..model.lastPage) }
    }
}

@Composable
private fun NovelScroll(model: ReaderModel, sections: List<Section>, head: Dp, foot: Dp, side: Dp, gap: Dp, ui: Palette, titleStyle: TextStyle, indent: TextStyle,
    palette: Palette, openLink: (String) -> Unit, view: (Viewing) -> Unit, read: (Section, Int) -> Unit) {
    val list = remember(model) { LazyListState() }
    val rows by rememberUpdatedState(remember(sections) {
        sections.flatMap { section -> listOf(NovelRow.Head(section)) + section.paragraphs.indices.map { NovelRow.Line(section, it) } }
    })
    var ready by remember(model) { mutableIntStateOf(-1) }
    LaunchedEffect(model.jump) {
        val place = model.place
        val target = rows.indexOfFirst { it.section.id == place.post && (if (place.item == 0) it is NovelRow.Head else it is NovelRow.Line && it.index == place.item) }
        list.scrollToItem(target.coerceAtLeast(0))
        ready = model.jump
        // 往前补章节时列表按 key 留在原处，这里只跟着看得见的第一段走。
        snapshotFlow { list.layoutInfo.visibleItemsInfo.firstOrNull { it.offset + it.size > 0 }?.key }.collect { key ->
            rows.firstOrNull { it.key() == key }?.let { read(it.section, (it as? NovelRow.Line)?.index ?: 0) }
        }
    }
    LoadMore(list, sections.size) { if (ready >= 0) model.more() }
    LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(side, head, side, foot + 40.dp), verticalArrangement = Arrangement.spacedBy(gap)) {
        items(rows, { it.key() }, { it::class }) { row ->
            when (row) {
                is NovelRow.Head -> Column(Modifier.padding(top = gap * 3, bottom = gap), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    BasicText(row.section.title, style = titleStyle)
                    Box(Modifier.size(34.dp, 3.dp).background(ui.coral, pillShape))
                }
                is NovelRow.Line -> when (val block = row.section.paragraphs[row.index]) {
                    is Block.Text -> BasicText(remember(block, palette) { styled(block, palette, openLink) }, style = indent)
                    else -> BlockView(block, 0.72f, 16, openLink) { url, bounds -> view(Viewing(listOf(url), 0, bounds)) }
                }
            }
        }
        item("end") {
            val problem = model.problem
            when {
                problem != null -> ReaderProblem(problem, ui, {}) { model.more() }
                model.hasMore -> MoreDots()
                else -> Label("已经读到最新了", 13, ui.muted, modifier = Modifier.fillMaxWidth().padding(28.dp), align = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun NovelSettings(store: KuriStore) {
    val colors = Theme.colors
    Label("排版", 18, weight = FontWeight.Bold)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Paper.entries.forEach { item ->
            Column(Modifier.weight(1f).pressable(description = "纸色：${item.title}", chosen = store.paper == item) { store.updateNovel(paper = item) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.fillMaxWidth().height(52.dp).clip(smallShape).background(item.sheet)
                    .border(if (store.paper == item) 2.5.dp else 1.dp, if (store.paper == item) colors.coral else colors.line, smallShape), contentAlignment = Alignment.Center) {
                    Label("文", 18, item.ink, FontWeight.SemiBold)
                }
                Label(item.title, 12, if (store.paper == item) colors.ink else colors.muted)
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Label("字号", 13, colors.muted, FontWeight.SemiBold, Modifier.weight(1f))
        listOf("减小" to -1, "增大" to 1).forEachIndexed { index, (name, step) ->
            if (index == 1) Label("${store.novelSize}", 17, weight = FontWeight.Bold)
            Box(Modifier.size(42.dp).clip(CircleShape).background(colors.raised).pressable(description = "${name}字号") { store.updateNovel(size = store.novelSize + step) },
                contentAlignment = Alignment.Center) { Label(if (step < 0) "A−" else "A+", 14, weight = FontWeight.Bold) }
        }
    }
    Options("行距", listOf(1.6f, 1.85f, 2.15f).zip(listOf("紧凑", "舒适", "宽松")) { value, name -> name to (store.novelSpacing == value) }) {
        store.updateNovel(spacing = listOf(1.6f, 1.85f, 2.15f)[it])
    }
    Options("字体", listOf("宋体" to store.novelSerif, "黑体" to !store.novelSerif)) { store.updateNovel(serif = it == 0) }
    Options("阅读方式", listOf("翻页" to store.novelPaged, "垂直滚动" to !store.novelPaged)) { store.updateNovel(paged = it == 0) }
}

/** 目录：已加载的页列出章节，没加载的页点一下载入。 */
@Composable
private fun Directory(model: ReaderModel, open: (Int, Place?) -> Unit) {
    val colors = Theme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Label("目录", 18, weight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (model.pages > 1) Label("共 ${model.pages} 页", 13, colors.muted)
    }
    if (model.pages > 1) LazyRow(state = rememberLazyListState((model.place.page - 3).coerceAtLeast(0)), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // 「只看楼主」的分页，每页二十层。
        items((1..model.pages).toList(), { it }) { page -> Chip("第 $page 页", page == model.place.page) { open(page, null) } }
    }
    val state = rememberLazyListState((model.sections.indexOfFirst { it.id == model.place.post } - 2).coerceAtLeast(0))
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp), state) {
        items(model.sections, { it.id }) { section ->
            val active = section.id == model.place.post
            Row(Modifier.fillMaxWidth().clip(smallShape).background(if (active) colors.coral.copy(alpha = 0.12f) else Color.Transparent)
                .pressable { open(section.page, Place(section.page, section.id, 0, 0, section.title)) }.padding(horizontal = 12.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Label(section.title, 15, if (active) colors.coral else colors.ink, if (active) FontWeight.SemiBold else FontWeight.Normal, lines = 1, modifier = Modifier.weight(1f))
                Label("${compact(Section.lengthOf(section.post).toString())} 字", 12, colors.muted)
            }
        }
    }
}
