package com.kiloxgo.kuri

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.io.IOException

private val privacies = listOf(Choice("0", "所有人可见"), Choice("1", "好友可见"), Choice("3", "仅自己可见"))

/** 写日志。图片直接显示在正文里，底部是一条格式栏，分类和隐私收在标题下面。 */
@Composable
internal fun EditorScreen(model: EditorModel, padding: PaddingValues, actions: Actions, done: () -> Unit) {
    LaunchedEffect(model) { if (!model.ready && !model.loading) model.load() }
    val problem = model.problem
    if (!model.ready) {
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding(), start = 16.dp, end = 16.dp)) {
            if (problem != null) ProblemView(problem, model::load, actions.login) else Waiting(Wait.Pen)
        }
        return
    }
    var title by remember(model) { mutableStateOf(TextFieldValue(model.title)) }
    var options by remember { mutableStateOf(false) }
    val colors = Theme.colors
    val diary = model.diary
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()).imePadding()) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)) {
                Field(title, "标题", 26, Modifier.fillMaxWidth(), FontWeight.Bold, single = true) { title = it; model.editTitle(it.text) }
                Row(Modifier.padding(top = 10.dp, bottom = 16.dp).clip(pillShape).background(colors.raised).pressable(description = "日志设置") { options = true }
                    .padding(horizontal = 13.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Label(listOfNotNull(model.kinds.firstOrNull { it.value == model.kind && it.value != "0" }?.name,
                        privacies.firstOrNull { it.value == model.privacy }?.name ?: "原来的隐私设置", "不发动态".takeIf { !model.feed }).joinToString(" · "), 13, colors.muted, FontWeight.Medium)
                    Symbol(Glyph.Next, colors.muted, size = 10.dp)
                }
                diary.pieces.forEachIndexed { index, piece ->
                    key(piece.id) {
                        when (piece) {
                            is Figure -> FigureView(model, piece)
                            is Words -> WordsView(model, piece, index > 0, index == diary.pieces.lastIndex)
                        }
                    }
                }
                // 点正文下方的空白，接着最后一行写。
                Box(Modifier.fillMaxWidth().height(220.dp).pointerInput(diary) { detectTapGestures {
                    (diary.pieces.last() as Words).let { last -> last.value = last.value.copy(selection = TextRange(last.text.length)); diary.focus(last) }
                } })
            }
            if (problem != null) Label(problem.message, 13, colors.coral, modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp))
            FormatBar(model)
        }
        PrimaryButton(if (model.loading) "发表中…" else if (model.waiting) "图片上传中" else if (model.id == null) "发表" else "保存",
            Modifier.align(Alignment.TopEnd).padding(top = padding.calculateTopPadding() - 60.dp, end = 14.dp), filled = model.valid && !model.loading) { model.publish(done) }
    }
    if (options) OptionSheet(model) { options = false }
}

/** 行首放一个看不见的字，这样在图片后面退格时输入法也会有动作。 */
private const val Guard = "​"

@Composable
private fun WordsView(model: EditorModel, words: Words, guarded: Boolean, last: Boolean) {
    val diary = model.diary
    val colors = Theme.colors
    val focused = diary.focused === words
    // 图片之间的空行平时收成一条窄缝，点一下展开来写字。
    if (words.text.isEmpty() && !focused && !last) {
        Box(Modifier.fillMaxWidth().height(if (guarded) 14.dp else 6.dp).pointerInput(words) { detectTapGestures { diary.focus(words) } }
            .semantics { contentDescription = "在图片之间写字" })
        return
    }
    val requester = remember { FocusRequester() }
    LaunchedEffect(focused) { if (focused) requester.requestFocus() }
    val shift = if (guarded) 1 else 0
    val value = words.value
    val shown = if (!guarded) value else TextFieldValue(Guard + value.text, TextRange(value.selection.start + 1, value.selection.end + 1),
        value.composition?.let { TextRange(it.start + 1, it.end + 1) })
    val runs = words.runs
    val styled = remember(runs, colors, shift) {
        val text = buildAnnotatedString {
            if (shift == 1) append(Guard)
            runs.forEach { run -> withStyle(look(run.stack, colors)) { append(run.text) } }
        }
        text
    }
    BasicTextField(shown, { next ->
        if (!guarded) diary.edit(words, next)
        else if (next.text.startsWith(Guard)) diary.edit(words, TextFieldValue(next.text.drop(1),
            TextRange((next.selection.start - 1).coerceAtLeast(0), (next.selection.end - 1).coerceAtLeast(0)),
            next.composition?.takeIf { it.max > 1 }?.let { TextRange((it.start - 1).coerceAtLeast(0), (it.end - 1).coerceAtLeast(0)) }))
        else if (next.text == words.text) model.backspace(words)
        else diary.edit(words, next.copy(text = next.text.replace(Guard, "")))
    }, Modifier.fillMaxWidth().padding(vertical = if (guarded) 4.dp else 0.dp).focusRequester(requester)
        .onFocusChanged { if (it.isFocused) diary.focus(words) }.semantics { contentDescription = "正文" },
        textStyle = TextStyle(color = colors.ink, fontSize = 17.sp, lineHeight = 29.sp), cursorBrush = SolidColor(colors.coral),
        visualTransformation = { source -> TransformedText(if (source.text == styled.text) styled else AnnotatedString(source.text), OffsetMapping.Identity) }) { inner ->
        Box {
            if (diary.empty && diary.pieces.size == 1) Label("今天发生了什么？", 17, colors.muted.copy(alpha = 0.7f))
            inner()
        }
    }
}

private val colorStyle = Regex("(?:^|[;\"'\\s])color\\s*[:=]\\s*[\"']?\\s*(#[0-9a-fA-F]{6}|[a-zA-Z]+)")

private fun look(stack: List<Tag>, colors: Palette): SpanStyle {
    fun has(style: Style) = stack.any { it.name in style.names }
    val link = stack.any { it.name == "a" }
    val marks = listOfNotNull(TextDecoration.Underline.takeIf { link || has(Style.Underline) }, TextDecoration.LineThrough.takeIf { has(Style.Strike) })
    // 深色背景下原文的深色字看不清，只在浅色下还原颜色。
    val tint = if (colors.dark) null else stack.asReversed().firstNotNullOfOrNull { tag ->
        colorStyle.find(tag.open)?.groupValues?.get(1)?.let { name -> runCatching { Color(android.graphics.Color.parseColor(name)) }.getOrNull() }
    }
    return SpanStyle(
        color = if (link) colors.green else tint ?: if (stack.any { it.name == "blockquote" }) colors.muted else Color.Unspecified,
        fontWeight = if (has(Style.Bold) || stack.any { it.name.length == 2 && it.name[0] == 'h' }) FontWeight.Bold else null,
        fontStyle = if (has(Style.Italic)) FontStyle.Italic else null,
        textDecoration = if (marks.isEmpty()) null else TextDecoration.combine(marks),
    )
}

@Composable
private fun FigureView(model: EditorModel, figure: Figure) {
    val colors = Theme.colors
    val context = LocalContext.current
    val chosen = model.diary.selected === figure
    val edge by animateColorAsState(if (chosen) colors.coral else Color.Transparent, label = "选中图片")
    val photo = figure.photo
    val url = figure.url ?: photo?.done?.code?.let { Regex("src=\"([^\"]+)\"").find(it)?.groupValues?.get(1)?.replace("&amp;", "&") }
    var loaded by remember(url) { mutableStateOf(url?.let { Images.cached(it, postWidth) }) }
    var failed by remember(url) { mutableStateOf(false) }
    LaunchedEffect(url) {
        if (url != null && loaded == null && photo?.preview == null) try { loaded = Images.load(url, postWidth) } catch (_: IOException) { failed = true }
    }
    val bitmap = photo?.preview ?: loaded
    val error = photo?.error
    Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).animateContentSize().clip(smallShape).border(2.5.dp, edge, smallShape).background(colors.raised)
        .pressable(description = if (error != null) "重新上传图片" else if (figure.raw) "原文内容" else "图片", chosen = chosen, depth = 0.99f) {
            if (error != null) model.tray.upload(context, photo) else model.diary.select(figure)
        }) {
        if (figure.raw) Label("这里是表格、列表或视频，会原样保留", 14, colors.muted, modifier = Modifier.padding(16.dp))
        else if (bitmap != null) Image(bitmap.asImageBitmap(), null, Modifier.fillMaxWidth().aspectRatio((bitmap.width.toFloat() / bitmap.height).coerceAtLeast(0.3f)),
            contentScale = ContentScale.Crop)
        else Box(Modifier.fillMaxWidth().aspectRatio(1.5f), contentAlignment = Alignment.Center) {
            if (failed) Label("图片没有加载出来，保存时会保留", 13, colors.muted) else ImageWaiting()
        }
        if (photo != null && photo.done == null) Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.38f)), contentAlignment = Alignment.Center) {
            Label(if (error != null) "$error\n点按重试" else "上传中…", 14, Color.White, FontWeight.SemiBold, align = androidx.compose.ui.text.style.TextAlign.Center)
        }
        Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(32.dp).background(Color.Black.copy(alpha = 0.5f), CircleShape)
            .pressable(description = if (figure.raw) "移除原文内容" else "移除图片", depth = 0.86f) { model.remove(figure) }, contentAlignment = Alignment.Center) {
            Symbol(Glyph.Close, Color.White, size = 13.dp)
        }
    }
}

@Composable
private fun FormatBar(model: EditorModel) {
    val colors = Theme.colors
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(12)) { uris -> if (uris.isNotEmpty()) model.addPhotos(context, uris) }
    Row(Modifier.fillMaxWidth().background(colors.card).navigationBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(46.dp).pressable(description = "添加图片", depth = 0.88f) {
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }, contentAlignment = Alignment.Center) { Symbol(Glyph.Image, colors.chestnut, size = 24.dp) }
        Box(Modifier.padding(horizontal = 6.dp).size(1.dp, 22.dp).background(colors.line))
        Style.entries.forEach { style ->
            val active = model.diary.active(style)
            Box(Modifier.size(46.dp).pressable(description = style.title, chosen = active, depth = 0.88f) { model.diary.toggle(style) }, contentAlignment = Alignment.Center) {
                if (active) Box(Modifier.size(36.dp).background(colors.chestnut.copy(alpha = 0.16f), smallShape))
                androidx.compose.foundation.text.BasicText(listOf("B", "I", "U", "S")[style.ordinal], style = TextStyle(
                    color = if (active) colors.chestnut else colors.ink, fontSize = 18.sp, fontWeight = if (style == Style.Bold) FontWeight.Black else FontWeight.Medium,
                    fontStyle = if (style == Style.Italic) FontStyle.Italic else null, fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                    textDecoration = when (style) { Style.Underline -> TextDecoration.Underline; Style.Strike -> TextDecoration.LineThrough; else -> null }))
            }
        }
        Label("自动存草稿", 12, colors.muted, modifier = Modifier.weight(1f).padding(end = 8.dp), align = androidx.compose.ui.text.style.TextAlign.End, lines = 1)
    }
}

@Composable
private fun OptionSheet(model: EditorModel, closed: () -> Unit) {
    val colors = Theme.colors
    Sheet(false, closed) {
        Label("日志设置", 18, weight = FontWeight.Bold)
        if (model.kinds.size > 1) {
            Label("分类", 13, colors.muted, FontWeight.SemiBold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(model.kinds, { it.value }) { Chip(it.name, model.kind == it.value) { model.kind = it.value } } }
        }
        Label("谁能看到", 13, colors.muted, FontWeight.SemiBold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // 指定好友和密码可见要填额外内容，这里只保留原设置。
            if (privacies.none { it.value == model.privacy }) item { Chip("保持原来的设置", true) { } }
            else items(privacies, { it.value }) { Chip(it.name, model.privacy == it.value) { model.privacy = it.value } }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label("在动态里告诉好友", 15, modifier = Modifier.weight(1f))
            Toggle("在动态里告诉好友", model.feed) { model.feed = it }
        }
    }
}

/** 日志表态：每种表态和人数，下面是表过态的人。自己的日志只能看。 */
@Composable
internal fun ReactionView(model: BlogModel, own: Boolean, actions: Actions, react: suspend (Reaction) -> Unit = { Forum.react(it) }) {
    val data = model.reactions ?: return
    val colors = Theme.colors
    val scope = rememberCoroutineScope()
    var sending by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxWidth().padding(top = 18.dp).clip(cardShape).background(colors.card).padding(horizontal = 8.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row {
            data.items.forEach { item ->
                val mine = model.reacted == item.id
                Column(Modifier.weight(1f).clip(smallShape).background(if (mine) colors.coral.copy(alpha = 0.13f) else Color.Transparent)
                    .then(if (own || model.reacted != null || sending != null) Modifier else Modifier.pressable(description = "表态：${item.name}", depth = 0.88f) {
                        sending = item.id
                        error = null
                        scope.launch {
                            try { react(item); model.react(item) }
                            catch (_: LoginRequired) { actions.login() }
                            catch (problem: IOException) { error = problem.message ?: "表态没有成功" }
                            finally { sending = null }
                        }
                    }).padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Thumb(item.image, 120, Modifier.size(32.dp), fit = true)
                    Label(item.name, 12, if (item.count > 0) colors.ink else colors.muted, lines = 1)
                    Label(if (sending == item.id) "…" else "${item.count}", 14, if (item.count > 0) colors.coral else colors.muted.copy(alpha = 0.6f), FontWeight.Bold)
                }
            }
        }
        error?.let { Label(it, 13, colors.coral, modifier = Modifier.padding(horizontal = 8.dp)) }
        if (data.people.isNotEmpty()) LazyRow(contentPadding = PaddingValues(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(data.people, { it.uid }) { person ->
                Row(Modifier.pressable(description = "${person.name}：${person.reaction}") { actions.openUser(person.uid) }, verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Avatar(person.avatar, person.name, 32)
                    Column {
                        Label(person.name, 13, weight = FontWeight.SemiBold, lines = 1)
                        Label(person.reaction, 11, colors.muted, lines = 1)
                    }
                }
            }
        }
    }
}
