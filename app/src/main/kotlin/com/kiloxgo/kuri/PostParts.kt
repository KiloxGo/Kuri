package com.kiloxgo.kuri

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jsoup.Jsoup
import java.io.IOException

/** 评分表单：能给的分数和论坛预设的理由。 */
internal data class RateForm(val field: String, val scores: List<String>, val reasons: List<String>)

/** 楼层里的投票、评分、点评。 */
internal object PostTools {
    class Actions(val vote: suspend (List<String>) -> Unit, val renew: (Post) -> Unit, val reply: () -> Unit,
        val rate: (Post) -> Unit, val ratings: (Post) -> Unit, val comment: (Post) -> Unit)

    /** 某一层的操作。 */
    class Local(val actions: Actions, val post: Post)

    fun rateForm(text: String): RateForm {
        val html = SpaceParser.unwrap(text)
        val form = SpaceParser.form(html, "input[name^=score]")
        val options = Jsoup.parse(html).select("select option").map { it.attr("value").ifBlank { it.text() }.trim() }.filter { it.isNotBlank() }
        val (scores, reasons) = options.partition { Regex("[+-]?\\d+").matches(it) }
        return RateForm(form.fields.first { it.first.startsWith("score") }.first, scores.filter { it != "0" }, reasons)
    }

    fun ratings(text: String): List<Rating> = Jsoup.parse(SpaceParser.unwrap(text)).select(".post_box li").drop(1).mapNotNull { row ->
        val cells = row.children().map { it.text().trim() }
        if (cells.size < 3) null else Rating(cells[1], cells[0].removePrefix("积分").removeSuffix("点").trim(), time = cells[2])
    }
}

/** 正在评分（rating）或查看评分的楼层。 */
internal class Judging(val model: ThreadModel, val post: Post, val rating: Boolean)

/** 投票。看得到结果时，得票比例画成选项的底色；能投时点选项再提交。 */
@Composable
internal fun PollView(poll: Block.Poll, tools: PostTools.Local?, openLink: (String) -> Unit) {
    val colors = Theme.colors
    val scope = rememberCoroutineScope()
    var chosen by remember(poll) { mutableStateOf<List<String>>(emptyList()) }
    var sending by remember(poll) { mutableStateOf(false) }
    var error by remember(poll) { mutableStateOf<String?>(null) }
    val open = poll.open && tools != null
    val best = poll.options.maxOfOrNull { it.share ?: 0f } ?: 0f
    Column(Modifier.fillMaxWidth().clip(cardShape).background(if (tools?.post?.floor == "1") colors.card else colors.paper).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label(if (poll.limit > 1) "投票 · 最多选 ${poll.limit} 项" else "投票 · 选 1 项", 14, colors.coral, FontWeight.Bold, Modifier.weight(1f))
            Label("${poll.voters} 人参与", 12, colors.muted)
        }
        poll.options.forEach { option ->
            val active = option.id.isNotBlank() && option.id in chosen
            val share by animateFloatAsState(option.share ?: 0f, spring(stiffness = 90f), label = "得票")
            val tint = if (option.share != null && option.share == best && best > 0f) colors.coral.copy(alpha = 0.2f) else colors.chestnut.copy(alpha = 0.13f)
            val shape = RoundedCornerShape(14.dp)
            Row(Modifier.fillMaxWidth().clip(shape).background(colors.raised.copy(alpha = 0.55f)).drawBehind { drawRect(tint, size = Size(size.width * share, size.height)) }
                .then(if (active) Modifier.border(1.5.dp, colors.coral, shape) else Modifier)
                .then(if (open && !sending) Modifier.pressable(if (poll.limit > 1) Role.Checkbox else Role.RadioButton, option.text, active, 0.98f) {
                    error = null
                    chosen = when {
                        active -> chosen - option.id
                        poll.limit == 1 -> listOf(option.id)
                        chosen.size < poll.limit -> chosen + option.id
                        else -> { error = "最多选 ${poll.limit} 项"; chosen }
                    }
                } else Modifier).padding(horizontal = 12.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (open) Box(Modifier.size(20.dp).border(1.5.dp, if (active) colors.coral else colors.muted.copy(alpha = 0.6f), if (poll.limit > 1) RoundedCornerShape(6.dp) else CircleShape),
                    contentAlignment = Alignment.Center) {
                    if (active) Box(Modifier.size(11.dp).background(colors.coral, if (poll.limit > 1) RoundedCornerShape(3.dp) else CircleShape))
                }
                if (option.image != null) Thumb(option.image, 240, Modifier.size(52.dp).clip(smallShape).pressable(description = "查看选项图片") {
                    openLink(option.image.removeSuffix(".thumb.jpg"))
                }) { ImageWaiting() }
                Label(option.text, 15, modifier = Modifier.weight(1f))
                if (option.share != null) Column(horizontalAlignment = Alignment.End) {
                    Label("%.1f%%".format(option.share * 100), 13, colors.chestnut, FontWeight.Bold)
                    Label("${option.votes} 票", 11, colors.muted)
                }
            }
        }
        error?.let { Label(it, 13, colors.coral) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) { poll.notes.forEach { Label(it, 12, colors.muted) } }
            if (open) PrimaryButton(if (sending) "提交中…" else "投票", filled = chosen.isNotEmpty() && !sending) {
                if (chosen.isEmpty() || sending) return@PrimaryButton
                sending = true
                scope.launch {
                    try {
                        tools!!.actions.vote(chosen)
                        tools.actions.renew(tools.post)
                    } catch (_: LoginRequired) {
                        error = "登录后才能投票"
                    } catch (problem: IOException) {
                        error = problem.message ?: "没有投成功"
                    } finally { sending = false }
                }
            }
        }
    }
}

/** 楼主折叠起来的内容。 */
@Composable
internal fun CollapseView(block: Block.Collapse, content: @Composable (Block) -> Unit) {
    val colors = Theme.colors
    var open by rememberSaveable(block.title) { mutableStateOf(false) }
    val turn by animateFloatAsState(if (open) 90f else 0f, spring(stiffness = 500f), label = "展开")
    Column(Modifier.fillMaxWidth().clip(smallShape).background(colors.chestnut.copy(alpha = 0.09f)).animateContentSize(spring(dampingRatio = 0.9f, stiffness = 420f))) {
        Row(Modifier.fillMaxWidth().pressable(chosen = open, depth = 0.985f) { open = !open }.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Symbol(Glyph.Next, colors.chestnut, Modifier.graphicsLayer { rotationZ = turn }, 14.dp)
            Label(block.title, 15, colors.chestnut, FontWeight.SemiBold, Modifier.weight(1f))
        }
        if (open) Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { block.blocks.forEach { content(it) } }
    }
}

@Composable
internal fun CodeView(text: String) {
    val colors = Theme.colors
    val context = LocalContext.current
    var copied by remember(text) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clip(smallShape).background(colors.raised).padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label("代码", 12, colors.muted, modifier = Modifier.weight(1f))
            TextAction(if (copied) "已复制" else "复制") {
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("代码", text))
                copied = true
            }
        }
        BasicText(text, Modifier.horizontalScroll(rememberScrollState()),
            TextStyle(color = colors.ink, fontSize = 13.sp, lineHeight = 20.sp, fontFamily = FontFamily.Monospace))
    }
}

@Composable
internal fun LockedView(text: String, tools: PostTools.Local?) {
    val colors = Theme.colors
    Row(Modifier.fillMaxWidth().clip(smallShape).background(colors.green.copy(alpha = 0.1f)).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Label(if (tools == null) text else "这里有一段内容，回复后可见", 14, colors.green, FontWeight.Medium, Modifier.weight(1f))
        if (tools != null) TextAction("去回复", colors.green, tools.actions.reply)
    }
}

@Composable
internal fun MediaView(url: String, openLink: (String) -> Unit) {
    val colors = Theme.colors
    val host = remember(url) { android.net.Uri.parse(url).host.orEmpty().removePrefix("www.").removePrefix("player.") }
    Row(Modifier.fillMaxWidth().clip(smallShape).background(colors.raised).pressable(depth = 0.985f) { openLink(url) }.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Symbol(Glyph.Globe, colors.chestnut, size = 22.dp)
        Column(Modifier.weight(1f)) {
            Label("播放视频或音频", 15, weight = FontWeight.SemiBold)
            Label(host, 12, colors.muted, lines = 1)
        }
        Symbol(Glyph.Next, colors.muted, size = 13.dp)
    }
}

/** 给一层楼评分。 */
@Composable
internal fun RateSheet(request: Judging, scope: CoroutineScope, closed: () -> Unit, load: suspend (String, String) -> RateForm = Forum::rateForm,
    send: suspend (RateForm, String, String) -> Unit = { form, score, reason ->
        Forum.send(Forum.rateUrl(request.model.id, request.post.id), "input[name^=score]", mapOf(form.field to score, "reason" to reason))
    }, done: () -> Unit) {
    val colors = Theme.colors
    var form by remember { mutableStateOf<RateForm?>(null) }
    var score by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        try { form = load(request.model.id, request.post.id).also { score = it.scores.lastOrNull { value -> !value.startsWith("-") }.orEmpty() } }
        catch (problem: IOException) { error = problem.message ?: "现在不能评分" }
    }
    Sheet(sending, closed) { close ->
        Label("给 ${request.post.author} 评分", 18, weight = FontWeight.Bold, lines = 1)
        val data = form
        if (data == null) Box(Modifier.fillMaxWidth().padding(vertical = 20.dp), contentAlignment = Alignment.Center) { if (error == null) MoreDots() }
        else {
            if (data.scores.isEmpty()) Label("今天的评分次数已经用完", 14, colors.muted)
            else LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(data.scores) { Chip(it, score == it) { score = it } } }
            PlainLine(reason, "想说的话，可以不填") { reason = it }
            if (data.reasons.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(data.reasons) { Chip(it, reason == it) { reason = it } } }
        }
        error?.let { Label(it, 13, colors.coral) }
        if (data != null) PrimaryButton(if (sending) "提交中…" else "评分", Modifier.fillMaxWidth(), filled = score.isNotBlank() && !sending) {
            if (score.isBlank() || sending) return@PrimaryButton
            sending = true
            error = null
            scope.launch {
                try {
                    send(data, score, reason.trim())
                    sending = false
                    done()
                    close()
                } catch (problem: IOException) {
                    error = problem.message ?: "评分失败"
                } finally { sending = false }
            }
        }
    }
}

/** 谁评了分。理由来自帖子页，完整名单另外取。 */
@Composable
internal fun RatingsSheet(request: Judging, closed: () -> Unit) {
    val colors = Theme.colors
    var all by remember { mutableStateOf(request.post.ratings) }
    LaunchedEffect(Unit) {
        val reasons = request.post.ratings.associate { it.name to it.reason }
        try { Forum.ratings(request.model.id, request.post.id).takeIf { it.isNotEmpty() }?.let { list -> all = list.map { it.copy(reason = reasons[it.name].orEmpty()) } } } catch (_: IOException) { }
    }
    Sheet(false, closed) {
        Label(request.post.rating, 18, weight = FontWeight.Bold, lines = 1)
        LazyColumn(Modifier.heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            items(all) { item ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Label(item.name, 15, weight = FontWeight.SemiBold, lines = 1)
                        listOf(item.reason, item.time).filter { it.isNotBlank() }.joinToString(" · ").takeIf { it.isNotBlank() }?.let { Label(it, 12, colors.muted) }
                    }
                    Label(item.score, 16, colors.green, FontWeight.Bold)
                }
            }
        }
    }
}

/** 一行输入框，底色区分输入范围。 */
@Composable
internal fun PlainLine(value: String, hint: String, modifier: Modifier = Modifier, number: Boolean = false, change: (String) -> Unit) {
    val colors = Theme.colors
    Box(modifier.fillMaxWidth().clip(smallShape).background(colors.raised.copy(alpha = 0.6f)).padding(horizontal = 14.dp, vertical = 12.dp)) {
        if (value.isEmpty()) Label(hint, 15, colors.muted.copy(alpha = 0.75f))
        BasicTextField(value, change, Modifier.fillMaxWidth().semantics { contentDescription = hint }, singleLine = true,
            textStyle = TextStyle(color = colors.ink, fontSize = 15.sp), cursorBrush = SolidColor(colors.coral),
            keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default)
    }
}

/** 发帖时附带的投票。 */
@Composable
internal fun PollEditor(model: ComposeModel) {
    val colors = Theme.colors
    Column(Modifier.fillMaxWidth().clip(cardShape).background(colors.card).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Label("投票选项", 13, colors.coral, FontWeight.Bold)
        model.options.forEachIndexed { index, option ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PlainLine(option, "选项 ${index + 1}", Modifier.weight(1f)) { model.editOption(index, it) }
                if (model.options.size > 2) Box(Modifier.size(34.dp).pressable(description = "删除选项 ${index + 1}") { model.removeOption(index) }, contentAlignment = Alignment.Center) {
                    Symbol(Glyph.Close, colors.muted, size = 14.dp)
                }
            }
        }
        TextAction("再加一项") { model.addOption() }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label("最多能选", 14, modifier = Modifier.weight(1f))
            TextAction("减少") { if (model.limit > 1) model.limit-- }
            Label("${model.limit} 项", 15, colors.chestnut, FontWeight.Bold, Modifier.padding(horizontal = 10.dp))
            TextAction("增加") { if (model.limit < model.choices.size) model.limit++ }
        }
        PlainLine(model.days, "几天后结束，不填就一直开放", number = true) { model.days = it.filter(Char::isDigit).take(4) }
        Row(verticalAlignment = Alignment.CenterVertically) { Label("投票后才能看结果", 14, modifier = Modifier.weight(1f)); Toggle("投票后才能看结果", model.secret) { model.secret = it } }
        Row(verticalAlignment = Alignment.CenterVertically) { Label("公开每个人投了什么", 14, modifier = Modifier.weight(1f)); Toggle("公开每个人投了什么", model.overt) { model.overt = it } }
    }
}
