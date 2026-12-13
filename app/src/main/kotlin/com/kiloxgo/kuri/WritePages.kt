package com.kiloxgo.kuri

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.IOException

/** 一段待发的短文字：回帖、评论、留言、记录。url 是带有 message 文本框的网页。 */
internal class Draft(val title: String, val hint: String, val url: String, val done: () -> Unit, val field: String = "message",
    val marker: String = SpaceParser.messageForm, val optional: Boolean = false, val action: String = "发送",
    /** 可以附图，例如回帖。 */
    val photos: Boolean = false)

/** 需要再确认一次的操作。 */
internal class Confirm(val title: String, val text: String, val action: String, val done: () -> Unit, val run: suspend () -> Unit)

@Composable
internal fun Field(value: TextFieldValue, hint: String, size: Int, modifier: Modifier = Modifier, weight: FontWeight = FontWeight.Normal,
    single: Boolean = false, search: (() -> Unit)? = null, change: (TextFieldValue) -> Unit) {
    BasicTextField(value, change, modifier.semantics { contentDescription = hint },
        textStyle = TextStyle(color = Theme.colors.ink, fontSize = size.sp, lineHeight = (size * 1.6f).sp, fontWeight = weight),
        singleLine = single, cursorBrush = SolidColor(Theme.colors.coral),
        keyboardOptions = if (search != null) KeyboardOptions(imeAction = ImeAction.Search) else KeyboardOptions.Default,
        keyboardActions = KeyboardActions(onSearch = { search?.invoke() })) { inner ->
        Box {
            if (value.text.isEmpty()) Label(hint, size, Theme.colors.muted.copy(alpha = 0.7f), weight)
            inner()
        }
    }
}

/** 从底部弹出的面板，带遮罩和退场动画。busy 时点遮罩和返回键都不关闭。 */
@Composable
internal fun Sheet(busy: Boolean, closed: () -> Unit, content: @Composable (close: () -> Unit) -> Unit) {
    val state = remember { MutableTransitionState(false).apply { targetState = true } }
    val blocked by rememberUpdatedState(busy)
    fun close() { if (!blocked) state.targetState = false }
    LaunchedEffect(state.isIdle, state.currentState) { if (state.isIdle && !state.currentState) closed() }
    BackHandler(onBack = ::close)
    AnimatedVisibility(state, Modifier.fillMaxSize(), enter = fadeIn(tween(200)), exit = fadeOut(tween(180))) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (LocalGlass.current) 0.18f else 0.45f)).pointerInput(Unit) { detectTapGestures { close() } })
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(state, enter = slideInVertically(spring(dampingRatio = 0.86f, stiffness = 420f)) { it }, exit = slideOutVertically(tween(220)) { it }) {
            GlassPanel(LocalGlass.current, 32.dp, Modifier.navigationBarsPadding().imePadding().padding(start = 10.dp, end = 10.dp, bottom = 8.dp).fillMaxWidth()
                .pointerInput(Unit) { detectTapGestures { } }, veil = Veil.Thick) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) { content { state.targetState = false } }
            }
        }
    }
}

@Composable
internal fun WriteSheet(draft: Draft, store: KuriStore, scope: CoroutineScope, send: suspend (Draft, String, Map<String, String>) -> Unit = { item, text, pictures ->
    Forum.send(item.url, item.marker, pictures + (item.field to text))
}, closed: () -> Unit) {
    var text by remember { mutableStateOf(store.draft(draft.url).let { TextFieldValue(it, TextRange(it.length)) }) }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    val tray = remember { if (draft.photos) PhotoTray(draft.url, store, scope, draft.url, Forum::attach) else null }
    Sheet(sending, closed) { close ->
        LaunchedEffect(Unit) { focus.requestFocus() }
        Label(draft.title, 18, weight = FontWeight.Bold, lines = 1)
        Box(Modifier.fillMaxWidth().clip(smallShape).background(Theme.colors.raised.copy(alpha = 0.55f)).padding(14.dp)) {
            Field(text, draft.hint, 16, Modifier.fillMaxWidth().heightIn(min = 96.dp, max = 260.dp).focusRequester(focus)) {
                if (!sending) { text = it; store.saveDraft(draft.url, it.text) }
            }
        }
        if (tray != null) PhotoBar(tray, text) { if (!sending) { text = it; store.saveDraft(draft.url, it.text) } }
        error?.let { Label(it, 13, Theme.colors.coral) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label("没发出去的内容会留作草稿", 12, Theme.colors.muted, modifier = Modifier.weight(1f))
            val ready = !sending && (draft.optional || text.text.isNotBlank()) && tray?.busy != true && tray?.failed != true
            PrimaryButton(if (sending) "发送中…" else draft.action, filled = ready) {
                if (!ready) return@PrimaryButton
                sending = true
                error = null
                scope.launch {
                    try {
                        val (content, pictures) = tray?.finish(text.text.trim(), "\n") ?: (text.text.trim() to emptyMap())
                        send(draft, content, pictures)
                        store.saveDraft(draft.url, "")
                        tray?.clear()
                        close()
                        draft.done()
                    } catch (problem: IOException) {
                        error = problem.message ?: "发送失败"
                        sending = false
                    }
                }
            }
        }
    }
}

@Composable
internal fun ConfirmSheet(request: Confirm, scope: CoroutineScope, closed: () -> Unit) {
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    Sheet(busy, closed) { close ->
        Label(request.title, 19, weight = FontWeight.Bold)
        Label(request.text, 14, Theme.colors.muted)
        error?.let { Label(it, 13, Theme.colors.coral) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton("取消", Modifier.weight(1f), filled = false) { if (!busy) close() }
            PrimaryButton(if (busy) "请稍候…" else request.action, Modifier.weight(1f)) {
                if (busy) return@PrimaryButton
                busy = true
                error = null
                scope.launch {
                    try {
                        request.run()
                        close()
                        request.done()
                    } catch (problem: IOException) {
                        error = problem.message ?: "操作失败"
                        busy = false
                    }
                }
            }
        }
    }
}

private val privacies = listOf(Choice("0", "所有人可见"), Choice("1", "好友可见"), Choice("3", "仅自己可见"))

/** 写日志。整页只有标题和正文，选项收在底部。 */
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
    var body by remember(model) { mutableStateOf(TextFieldValue(model.body, TextRange(model.body.length))) }
    val colors = Theme.colors
    Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()).imePadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Field(title, "标题", 26, Modifier.fillMaxWidth(), FontWeight.Bold, single = true) { title = it; model.editTitle(it.text) }
            Field(body, "今天发生了什么？", 17, Modifier.fillMaxWidth().heightIn(min = 320.dp)) { body = it; model.editBody(it.text) }
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(colors.card).navigationBarsPadding()
            .padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (problem != null) Label(problem.message, 13, colors.coral)
            if (model.marks.isNotEmpty()) Label("方括号里是原文的图片和样式，留着就不会丢", 12, colors.muted)
            PhotoBar(model.tray, body) { body = it; model.editBody(it.text) }
            if (model.kinds.size > 1) LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(model.kinds, { it.value }) { Chip(it.name, model.kind == it.value) { model.kind = it.value } }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // 指定好友和密码可见要填额外内容，这里只保留原设置。
                if (privacies.none { it.value == model.privacy }) item { Chip("保持原来的隐私设置", true) { } }
                else items(privacies, { it.value }) { Chip(it.name, model.privacy == it.value) { model.privacy = it.value } }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Toggle("发送动态", model.feed) { model.feed = it }
                Label("发送动态", 14, modifier = Modifier.weight(1f))
                val valid = model.title.isNotBlank() && model.body.isNotBlank() && !model.tray.busy && !model.tray.failed
                PrimaryButton(if (model.loading) "发表中…" else if (model.id == null) "发表" else "保存", filled = valid && !model.loading) {
                    if (valid) model.publish(done)
                }
            }
        }
    }
}

@Composable
internal fun SearchScreen(padding: PaddingValues, search: (String) -> Unit) {
    var text by remember { mutableStateOf(TextFieldValue("")) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    fun go() { if (text.text.isNotBlank()) search(text.text.trim()) }
    Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding(), start = 16.dp, end = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PageTitle("搜索帖子")
        Row(Modifier.fillMaxWidth().clip(cardShape).background(Theme.colors.card).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Symbol(Glyph.Search, Theme.colors.muted, size = 19.dp)
            Field(text, "作品、作者或关键字", 16, Modifier.weight(1f).focusRequester(focus), single = true, search = ::go) { text = it }
            PrimaryButton("搜索", onClick = ::go)
        }
    }
}
