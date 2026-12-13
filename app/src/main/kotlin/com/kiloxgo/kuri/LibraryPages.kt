package com.kiloxgo.kuri

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.BasicText

internal val coverShape = RoundedCornerShape(topStart = 5.dp, bottomStart = 5.dp, topEnd = 14.dp, bottomEnd = 14.dp)

/** 版块编号是固定的。 */
internal object Boards {
    val manga = Board("30", "漫画")
    val novel = Board("55", "小说")
    /** 首页不直接列出的子版块。 */
    val hidden = listOf(Board("46", "原创图作"), Board("37", "漫画图源"), Board("52", "最萌专版"))
    val drawings = setOf("30", "46", "37", "13")
    val writings = setOf("55", "49")
}

private val inks = listOf(0xFF8C5A30, 0xFF3F7137, 0xFFB5503C, 0xFF4A6B7C, 0xFF7A5470, 0xFF9A7326, 0xFF5B6B3A, 0xFF8A4A56).map { Color(it) }

private fun inkOf(text: String) = inks[(text.hashCode() and 0x7FFFFFFF) % inks.size]

/** 小尺寸的书封圆角收窄，不然右边会削掉一大块。 */
private val smallCoverShape = RoundedCornerShape(topStart = 3.dp, bottomStart = 3.dp, topEnd = 8.dp, bottomEnd = 8.dp)

/** 书签上写的短名：有书名号取书名号里的，过长时在标点处断开。 */
internal fun slipTitle(name: String, limit: Int): String {
    val core = Regex("[《「『]([^》」』]+)[》」』]").find(name)?.groupValues?.get(1)?.trim()?.ifBlank { null } ?: name.trim()
    if (core.length <= limit) return core
    // 外文按整词截，横写的字窄，能多放一些。
    if (!core.cjk) return core.split(' ').runningReduce { all, word -> "$all $word" }.let { parts -> parts.lastOrNull { it.length <= limit * 2 } ?: parts.first().take(limit * 2) }
    val cut = core.split(Regex("[\\s　，,。.、：:！!？?~～|/（(—…·\\-]+")).firstOrNull { it.length >= 2 } ?: core
    return cut.take(limit)
}

private val CharSequence.cjk get() = count { it.code >= 0x2E80 } * 2 >= length

/** 没有配图时的书封：纯色布面贴一条题签，书名竖排。尺寸再小也只放得下的几个字。 */
@Composable
internal fun BookCover(work: Work, image: String?, modifier: Modifier = Modifier, small: Boolean = false) {
    val ink = inkOf(work.name.take(6))
    val measurer = rememberTextMeasurer()
    Thumb(image, if (small) 240 else 540, modifier.clip(if (small) smallCoverShape else coverShape)) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawRect(Brush.linearGradient(listOf(ink, ink.copy(alpha = 0.76f).over(Color(0xFF20140C)))))
            val light = Color.White.copy(alpha = 0.1f)
            when ((work.name.hashCode() ushr 4) % 3) {
                0 -> {
                    drawCircle(light, w * 0.36f, Offset(w * 0.86f, h * 0.84f))
                    drawCircle(light, w * 0.22f, Offset(w * 0.86f, h * 0.84f))
                }
                1 -> repeat(3) { row ->
                    val top = h * (0.74f + row * 0.1f)
                    drawPath(Path().apply {
                        moveTo(0f, top); cubicTo(w * 0.3f, top - h * 0.09f, w * 0.6f, top + h * 0.07f, w, top - h * 0.03f); lineTo(w, h); lineTo(0f, h); close()
                    }, light)
                }
                else -> repeat(5) { drawLine(light, Offset(w * (0.5f + it * 0.18f), h), Offset(w * (1f + it * 0.18f), h * 0.45f), w * 0.045f) }
            }
            drawRect(Color.Black.copy(alpha = 0.2f), Offset.Zero, Size(w * 0.06f, h))
            drawRect(Color.White.copy(alpha = 0.16f), Offset(w * 0.06f, 0f), Size((w * 0.012f).coerceAtLeast(1f), h))

            // 题签
            val limit = if (!small) 8 else if (w > 64.dp.toPx()) 6 else 4
            val name = slipTitle(work.name, limit)
            val vertical = name.cjk
            val room = h * if (small) 0.7f else 0.62f
            val font = if (vertical) minOf(w * (if (small) 0.25f else 0.15f), room / (name.length * 1.1f)) else minOf(w * (if (small) 0.2f else 0.12f), room / (name.length * 0.6f))
            val style = TextStyle(color = Color(0xFF35241A), fontSize = font.toSp(), lineHeight = font.toSp(), fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif)
            val wide = font * 1.75f
            val line = if (vertical) null else measurer.measure(name, style, maxLines = 1, softWrap = false)
            val tall = (if (line == null) name.length * font * 1.1f else minOf(line.size.width.toFloat(), room)) + font * 0.9f
            val left = if (small) (w * 1.06f - wide) / 2 else w * 0.14f
            val top = if (small) (h - tall) / 2 else h * 0.09f
            drawRect(Color.Black.copy(alpha = 0.16f), Offset(left + font * 0.08f, top + font * 0.1f), Size(wide, tall))
            drawRect(Color(0xFFFBF3E2), Offset(left, top), Size(wide, tall))
            drawRect(ink.copy(alpha = 0.55f), Offset(left + font * 0.16f, top + font * 0.16f), Size(wide - font * 0.32f, tall - font * 0.32f), style = Stroke((font * 0.05f).coerceAtLeast(1f)))
            if (line == null) name.forEachIndexed { index, char ->
                val glyph = measurer.measure("$char", style)
                val middle = Offset(left + wide / 2, top + font * 0.45f + font * 1.1f * (index + 0.5f))
                // 竖排时长音和破折号要转过来。
                rotate(if (char in "ー—–-~～…") 90f else 0f, middle) { drawText(glyph, topLeft = middle - Offset(glyph.size.width / 2f, glyph.size.height / 2f)) }
            } else clipRect(left, top + font * 0.3f, left + wide, top + tall - font * 0.3f) {
                val start = Offset(left + wide / 2, top + font * 0.45f)
                rotate(90f, start) { drawText(line, topLeft = start - Offset(0f, line.size.height / 2f)) }
            }
        }
    }
}

private fun Color.over(base: Color) = Color(red * alpha + base.red * (1 - alpha), green * alpha + base.green * (1 - alpha), blue * alpha + base.blue * (1 - alpha))

/** 「漫画」和「小说」标签页：作品优先，而不是帖子优先。 */
@Composable
internal fun LibraryPage(model: BoardModel, novels: Boolean, store: KuriStore, padding: PaddingValues, open: (ThreadItem) -> Unit,
    resume: (ThreadRecord) -> Unit, search: () -> Unit, login: () -> Unit) {
    LaunchedEffect(model) { if (model.head == null && !model.loading) model.refresh() }
    LoadMore(model.list, model.threads.size, model::more)
    val head = model.head
    val threads = model.threads.filter { !it.pinned }
    val name = head?.name?.ifBlank { null }
    val reading = store.history.filter { it.board.isNotBlank() && it.board == name }.take(8)
    LazyColumn(Modifier.fillMaxSize(), model.list, PaddingValues(0.dp, padding.calculateTopPadding(), 0.dp, padding.calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item("title") {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) { PageTitle(model.board.name, name) }
                RoundButton(Glyph.Search, "搜索", store.glass, onClick = search)
                RoundButton(Glyph.Refresh, "刷新", store.glass, onClick = model::refresh)
            }
        }
        if (reading.isNotEmpty()) item("reading") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("接着读", Modifier.padding(horizontal = 20.dp))
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(reading, { it.id }) { record ->
                        val work = remember(record.title) { Work.of(record.title) }
                        Row(Modifier.width(232.dp).clip(cardShape).background(Theme.colors.card).pressable { resume(record) }.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                            BookCover(work, store.coverOf(work), Modifier.size(50.dp, 68.dp), small = true)
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Label(work.name, 14, weight = FontWeight.SemiBold, lines = 2)
                                Label(work.chapter.ifBlank { record.place() }, 12, Theme.colors.chestnut, lines = 1)
                            }
                        }
                    }
                }
            }
        }
        if (head != null) {
            if (head.sorts.isNotEmpty()) item("sorts") { Filters(head.sorts, model, 16.dp) }
            if (head.types.isNotEmpty()) item("types") { Filters(head.types, model, 16.dp) }
        }
        if (novels) itemsIndexed(threads, { _, item -> item.id }) { index, item -> NovelRow(item, model, store, Modifier.padding(horizontal = 16.dp).rise(index)) { open(item) } }
        else itemsIndexed(threads.chunked(2), { _, row -> row.first().id }) { index, row ->
            Row(Modifier.padding(horizontal = 16.dp).rise(index), horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                row.forEach { item -> MangaTile(item, model, store, Modifier.weight(1f)) { open(item) } }
                if (row.size == 1) Box(Modifier.weight(1f))
            }
        }
        val problem = model.problem
        when {
            problem != null -> item("problem") { ProblemView(problem, { if (head == null) model.refresh() else model.more() }, login) }
            threads.isEmpty() && (head == null || model.loading) -> items(3) {
                Box(Modifier.padding(horizontal = 16.dp)) { if (novels) SkeletonCard() else SkeletonCovers() }
            }
            model.hasMore -> item("more") { MoreDots() }
            threads.isEmpty() -> item("empty") { Pondering("这一类还没有作品", "换个分类看看吧。") }
        }
    }
}

@Composable
internal fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: String = "") {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Box(Modifier.size(5.dp, 17.dp).background(Theme.colors.coral, pillShape))
        Label(text, 17, weight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (trailing.isNotBlank()) Label(trailing, 13, Theme.colors.muted)
    }
}

@Composable
private fun MangaTile(item: ThreadItem, model: BoardModel, store: KuriStore, modifier: Modifier, open: () -> Unit) {
    val work = remember(item.title) { Work.of(item.title) }
    val read = store.recordOf(item.id) != null
    val cover = model.covers[item.id]?.ifEmpty { null } ?: store.coverOf(work)
    LaunchedEffect(cover == null && model.needsCover(item.id)) { if (cover == null && model.needsCover(item.id)) model.findCover(item) }
    Column(modifier.pressable(depth = 0.97f, onClick = open), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box {
            BookCover(work, cover, Modifier.fillMaxWidth().aspectRatio(0.76f))
            if (work.chapter.isNotBlank()) Label(work.chapter, 12, Color(0xFFFFF8EC), FontWeight.Bold, Modifier.align(Alignment.BottomEnd).padding(8.dp)
                .clip(pillShape).background(Color.Black.copy(alpha = 0.45f)).padding(horizontal = 9.dp, vertical = 3.dp), lines = 1)
        }
        Label(work.name, 14, weight = FontWeight.SemiBold, lines = 2)
        Label(listOf(work.author, work.group.ifBlank { item.author }).filter { it.isNotBlank() }.joinToString(" · "), 12, Theme.colors.muted, lines = 1)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Stat(Glyph.Eye, item.views); Stat(Glyph.Chat, item.replies)
            if (read) Label("看过", 12, Theme.colors.green, FontWeight.SemiBold) }
    }
}

@Composable
private fun NovelRow(item: ThreadItem, model: BoardModel, store: KuriStore, modifier: Modifier, open: () -> Unit) {
    val work = remember(item.title) { Work.of(item.title) }
    val colors = Theme.colors
    val record = store.recordOf(item.id)
    Row(modifier.fillMaxWidth().clip(cardShape).background(colors.card).pressable(depth = 0.98f, onClick = open).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        BookCover(work, model.covers[item.id]?.ifEmpty { null } ?: store.coverOf(work), Modifier.size(72.dp, 100.dp), small = true)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Label(work.name, 16, weight = FontWeight.SemiBold, lines = 2)
            Label(listOf(work.author, work.group.ifBlank { item.author }).filter { it.isNotBlank() }.joinToString(" · "), 12, colors.muted, lines = 1)
            val status = listOf(work.chapter, work.note).filter { it.isNotBlank() }.joinToString(" · ")
            if (status.isNotBlank()) Label(status, 12, colors.green, FontWeight.Medium, lines = 1)
            Row(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Stat(Glyph.Eye, item.views); Stat(Glyph.Chat, item.replies)
                if (record != null) Label("读到 ${record.place()}", 12, colors.chestnut, FontWeight.Medium, lines = 1)
            }
        }
    }
}

/** 自己画的版块图标：一层淡色块加一层线条，每个版块一种颜色。 */
@Composable
internal fun BoardIcon(board: Board, size: Dp) {
    val tint = when (board.id) {
        "5", "52" -> Theme.colors.coral
        "33", "370" -> if (Theme.colors.dark) Color(0xFF8DB9CF) else Color(0xFF3D6F88)
        "13", "46", "37" -> if (Theme.colors.dark) Color(0xFFD6A6C6) else Color(0xFF8A4F78)
        "49", "55" -> Theme.colors.green
        "44" -> if (Theme.colors.dark) Color(0xFFE3C26F) else Color(0xFF94700F)
        else -> Theme.colors.chestnut
    }
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.32f)).background(tint.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size * 0.6f)) { board(board.id, tint) }
    }
}

private fun DrawScope.board(id: String, tint: Color) {
    val u = size.minDimension / 24f
    val pen = Stroke(1.9f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val soft = tint.copy(alpha = 0.3f)
    fun at(x: Float, y: Float) = Offset(x * u, y * u)
    fun box(x: Float, y: Float, w: Float, h: Float, r: Float, fill: Boolean = false) =
        if (fill) drawRoundRect(soft, at(x, y), Size(w * u, h * u), CornerRadius(r * u)) else drawRoundRect(tint, at(x, y), Size(w * u, h * u), CornerRadius(r * u), style = pen)
    fun path(vararg points: Pair<Float, Float>, close: Boolean = false, fill: Boolean = false) = Path().apply {
        points.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x * u, y * u) else lineTo(x * u, y * u) }
        if (close) close()
    }.let { if (fill) drawPath(it, soft) else drawPath(it, tint, style = pen) }
    fun dot(x: Float, y: Float, r: Float) = drawCircle(tint, r * u, at(x, y))
    when (id) {
        "5" -> { // 动漫：带天线的电视
            box(3f, 7.5f, 18f, 13f, 3.5f, true); box(3f, 7.5f, 18f, 13f, 3.5f)
            path(8f to 3f, 12f to 7.2f, 16f to 3f); path(10.3f to 11.2f, 14.6f to 14f, 10.3f to 16.8f, close = true)
        }
        "33" -> { // 海域：月亮和两道浪
            drawCircle(soft, 4.6f * u, at(16f, 7.4f)); drawCircle(tint, 4.6f * u, at(16f, 7.4f), style = pen)
            listOf(15f, 19.6f).forEach { y ->
                drawPath(Path().apply {
                    moveTo(2.5f * u, y * u)
                    repeat(3) { i -> val x = 2.5f + i * 6.33f; quadraticTo((x + 1.6f) * u, (y - 3f) * u, (x + 3.17f) * u, y * u); quadraticTo((x + 4.75f) * u, (y + 3f) * u, (x + 6.33f) * u, y * u) }
                }, tint, style = pen)
            }
        }
        "13" -> { // 贴图：叠着的两张画
            box(7f, 3f, 14f, 13f, 2.5f, true); box(3f, 7f, 15f, 14f, 2.8f); dot(7.6f, 11.6f, 1.4f)
            path(4.5f to 19f, 9.5f to 14.6f, 12f to 16.6f, 14.2f to 14.8f, 17f to 17.4f)
        }
        "49" -> { // 文学：羽毛笔
            drawPath(Path().apply { moveTo(20.5f * u, 3f * u); cubicTo(9f * u, 3.5f * u, 6f * u, 10f * u, 7.5f * u, 16.5f * u); cubicTo(15f * u, 17f * u, 20f * u, 12f * u, 20.5f * u, 3f * u); close() }, soft)
            drawPath(Path().apply { moveTo(20.5f * u, 3f * u); cubicTo(9f * u, 3.5f * u, 6f * u, 10f * u, 7.5f * u, 16.5f * u); cubicTo(15f * u, 17f * u, 20f * u, 12f * u, 20.5f * u, 3f * u); close() }, tint, style = pen)
            path(14.5f to 9f, 4f to 21f); path(11f to 21f, 19f to 21f)
        }
        "44" -> { // 游戏：手柄
            box(2.5f, 7f, 19f, 11.5f, 5.5f, true); box(2.5f, 7f, 19f, 11.5f, 5.5f)
            path(8f to 10.6f, 8f to 15f); path(5.8f to 12.8f, 10.2f to 12.8f); dot(15f, 14.2f, 1.2f); dot(18f, 11.4f, 1.2f)
        }
        "379" -> { // 影视：场记板
            box(3f, 9.5f, 18f, 11f, 2.5f, true); box(3f, 9.5f, 18f, 11f, 2.5f)
            path(3.4f to 9f, 20f to 4f); path(8f to 7.6f, 10.4f to 9.5f); path(13.2f to 6f, 15.6f to 9.5f)
        }
        "16" -> { // 管理：盾
            path(12f to 2.8f, 20f to 5.8f, 19.2f to 14f, 12f to 21.2f, 4.8f to 14f, 4f to 5.8f, close = true, fill = true)
            path(12f to 2.8f, 20f to 5.8f, 19.2f to 14f, 12f to 21.2f, 4.8f to 14f, 4f to 5.8f, close = true); path(8.4f to 11.6f, 11.2f to 14.4f, 15.8f to 9.2f)
        }
        "370" -> { // 指南：罗盘
            drawCircle(tint, 9f * u, at(12f, 12f), style = pen)
            path(16f to 8f, 13.6f to 13.6f, 8f to 16f, 10.4f to 10.4f, close = true, fill = true); path(16f to 8f, 13.6f to 13.6f, 8f to 16f, 10.4f to 10.4f, close = true)
        }
        "46" -> { path(4f to 20f, 5.2f to 14.8f, 16.5f to 3.5f, 20.5f to 7.5f, 9.2f to 18.8f, close = true, fill = true); path(4f to 20f, 5.2f to 14.8f, 16.5f to 3.5f, 20.5f to 7.5f, 9.2f to 18.8f, close = true) }
        "52" -> { // 萌战：奖杯
            path(7f to 3.5f, 17f to 3.5f, 16f to 12f, 12f to 14.5f, 8f to 12f, close = true, fill = true); path(7f to 3.5f, 17f to 3.5f, 16f to 12f, 12f to 14.5f, 8f to 12f, close = true)
            path(6.8f to 5.5f, 3.5f to 5.5f, 4.5f to 10f, 7.6f to 10.6f); path(17.2f to 5.5f, 20.5f to 5.5f, 19.5f to 10f, 16.4f to 10.6f); path(12f to 14.5f, 12f to 20f); path(8f to 20.4f, 16f to 20.4f)
        }
        else -> { // 其他：分格漫画页
            box(3.5f, 3.5f, 17f, 17f, 2.5f); box(3.5f, 3.5f, 8f, 17f, 2.5f, true); path(11.5f to 3.5f, 11.5f to 20.5f); path(11.5f to 12f, 20.5f to 12f)
        }
    }
}
