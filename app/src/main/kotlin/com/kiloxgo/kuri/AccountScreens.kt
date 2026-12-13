package com.kiloxgo.kuri

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.io.IOException

/** 分页列表页共用的骨架：标题、内容、加载和空白状态。 */
@Composable
private fun <H, E> PagedPage(model: PagedModel<H, E>, padding: PaddingValues, wait: Wait, empty: Pair<String, String>, actions: Actions, content: LazyListScope.() -> Unit) {
    LaunchedEffect(model) { if (model.head == null && !model.loading) model.refresh() }
    LoadMore(model.list, model.entries.size, model::more)
    LazyColumn(Modifier.fillMaxSize(), model.list, PaddingValues(16.dp, padding.calculateTopPadding(), 16.dp, padding.calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(11.dp)) {
        item("title") { PageTitle(model.title) }
        content()
        val problem = model.problem
        when {
            problem != null -> item("problem") { ProblemView(problem, model::retry, actions.login) }
            model.entries.isEmpty() && (model.head == null || model.loading) -> item("wait") { Waiting(wait) }
            model.hasMore -> item("more") { MoreDots() }
            model.entries.isEmpty() -> item("empty") { Pondering(empty.first, empty.second) }
        }
    }
}

@Composable
private fun <H, E> TabRow(tabs: List<FeedTab>, model: PagedModel<H, E>) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(tabs, { it.name }) { tab -> Chip(tab.name, if (tabs.any { it.url == model.url }) tab.url == model.url else tab.active) { model.select(tab.url) } }
    }
}

@Composable
internal fun DialogsScreen(model: PagedModel<Unit, Dialog>, padding: PaddingValues, actions: Actions) {
    PagedPage(model, padding, Wait.Mail, "还没有私信" to "在别人的空间里点「发私信」，就能开始聊天。", actions) {
        itemsIndexed(model.entries, { _, item -> item.uid }) { index, item ->
            Row(Modifier.fillMaxWidth().rise(index).clip(cardShape).background(Theme.colors.card)
                .pressable(depth = 0.98f) { actions.open(Forum.chatUrl(item.uid), item.name) }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                Avatar(Forum.avatarUrl(item.uid), item.name, 48)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Label(item.name, 16, weight = FontWeight.SemiBold, lines = 1, modifier = Modifier.weight(1f))
                        Label(item.time, 12, Theme.colors.muted, lines = 1)
                    }
                    Label(item.text, 14, Theme.colors.muted, lines = 1)
                }
                if (item.unread) Box(Modifier.size(9.dp).background(Theme.colors.coral, CircleShape))
            }
        }
    }
}

/** 聊天。自己的消息靠右，隔了一阵的消息之间标出时间。 */
@Composable
internal fun ChatScreen(model: ChatModel, store: KuriStore, padding: PaddingValues, actions: Actions, view: (Viewing) -> Unit) {
    LaunchedEffect(model) { if (model.data == null && !model.loading) model.refresh() }
    val colors = Theme.colors
    val data = model.data
    val key = "pm:${model.uid}"
    var text by remember { mutableStateOf(store.draft(key).let { TextFieldValue(it, TextRange(it.length)) }) }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    var barHeight by remember { mutableStateOf(0) }
    val messages = data?.messages.orEmpty()
    // 列表倒过来排：最新的在底部，键盘弹出时也贴着输入框。
    LaunchedEffect(messages.lastOrNull()?.id) { list.animateScrollToItem(0) }
    Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding() - 60.dp).imePadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 72.dp, end = 16.dp).heightIn(min = 46.dp).pressable(description = "打开 ${model.name} 的空间") { actions.openUser(model.uid) },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Avatar(Forum.avatarUrl(model.uid), model.name, 34)
            Label(model.name, 17, weight = FontWeight.SemiBold, lines = 1)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val problem = model.problem
            when {
                data == null && problem != null -> ProblemView(problem, model::refresh, actions.login)
                data == null -> Waiting(Wait.Mail, Modifier.align(Alignment.Center))
                messages.isEmpty() -> Pondering("还没有聊过", "写第一句话吧。", modifier = Modifier.align(Alignment.Center))
                else -> LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(16.dp, 16.dp, 16.dp, with(LocalDensity.current) { barHeight.toDp() } + 10.dp), reverseLayout = true, verticalArrangement = Arrangement.spacedBy(9.dp, Alignment.Bottom)) {
                    itemsIndexed(messages.asReversed(), { _, item -> item.id }) { index, item ->
                        val own = item.uid == data.self
                        val before = messages.getOrNull(messages.lastIndex - index - 1)
                        Column(Modifier.fillMaxWidth().animateItem(), horizontalAlignment = if (own) Alignment.End else Alignment.Start) {
                            if (before == null || item.at - before.at > 600) Label(item.time, 11, colors.muted,
                                modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 9.dp))
                            Column(Modifier.widthIn(max = 290.dp).clip(RoundedCornerShape(18.dp, 18.dp, if (own) 5.dp else 18.dp, if (own) 18.dp else 5.dp))
                                .background(if (own) colors.chestnut.copy(alpha = 0.2f) else colors.card).padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                item.blocks.forEach { BlockView(it, 1.4f, 15, actions::openLink) { url, bounds -> view(Viewing(listOf(url), 0, bounds)) } }
                            }
                        }
                    }
                    if (model.hasEarlier) item("earlier") {
                        if (model.loading) MoreDots() else Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TextAction("更早的消息", onClick = model::earlier) }
                    }
                }
            }
            // 输入栏悬浮在消息上面，列表底部留出同样的高度。
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().onSizeChanged { barHeight = it.height }) {
                error?.let { Label(it, 13, colors.coral, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) }
                if (data != null) GlassPanel(store.glass, 29.dp, Modifier.navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth()) { Row(Modifier.fillMaxWidth().padding(7.dp), verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(22.dp)).background(if (store.glass) colors.card.copy(alpha = 0.55f) else colors.raised.copy(alpha = 0.55f)).padding(horizontal = 16.dp, vertical = 9.dp)) {
                        Field(text, "说点什么", 16, Modifier.fillMaxWidth().heightIn(max = 130.dp)) { if (!sending) { text = it; store.saveDraft(key, it.text) } }
                    }
                    val ready = text.text.isNotBlank() && !sending
                    PrimaryButton(if (sending) "发送中" else "发送", filled = ready) {
                        if (!ready) return@PrimaryButton
                        sending = true
                        error = null
                        scope.launch {
                            try {
                                Forum.send(Forum.messageUrl(model.uid), SpaceParser.messageForm, mapOf("message" to text.text.trim()))
                                store.saveDraft(key, "")
                                text = TextFieldValue("")
                                model.refresh()
                            } catch (problem: IOException) {
                                error = problem.message ?: "发送失败"
                            } finally { sending = false }
                        }
                    }
                } }
            }
        }
    }
}

@Composable
internal fun FavoritesScreen(model: PagedModel<Unit, Favorite>, padding: PaddingValues, actions: Actions) {
    PagedPage(model, padding, Wait.Book, "网站上还没有收藏" to "打开帖子，从右上角的菜单可以收藏到论坛账号。", actions) {
        itemsIndexed(model.entries, { _, item -> item.id }) { index, item ->
            Column(Modifier.fillMaxWidth().rise(index).clip(cardShape).background(Theme.colors.card)
                .pressable(depth = 0.98f) { actions.open(Forum.threadUrl(item.thread), item.title) }.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Label(item.title, 16, weight = FontWeight.SemiBold, lines = 2)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Label(listOf(item.author, "${item.time} 收藏").filter { it.isNotBlank() }.joinToString(" · "), 12, Theme.colors.muted, lines = 1, modifier = Modifier.weight(1f))
                    Stat(Glyph.Chat, item.replies)
                    TextAction("取消收藏", Theme.colors.coral) {
                        actions.confirm(Confirm("取消收藏这个帖子？", item.title, "取消收藏", model::refresh) {
                            Forum.send(Forum.unfavoriteUrl(item.id), "input[name*=delete]", emptyMap())
                        })
                    }
                }
            }
        }
    }
}

/** 积分：按月分组的流水。 */
@Composable
internal fun CreditsScreen(model: PagedModel<List<FeedTab>, CreditEntry>, stats: List<Pair<String, String>>, padding: PaddingValues, actions: Actions) {
    val colors = Theme.colors
    PagedPage(model, padding, Wait.Nut, "没有积分记录" to "签到、发帖和回帖都会留下记录。", actions) {
        if (stats.isNotEmpty()) item("stats") {
            Row(Modifier.fillMaxWidth().clip(cardShape).background(colors.chestnut).padding(vertical = 18.dp)) {
                stats.forEach { (name, value) ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Label(value.removeSuffix("点").trim(), 22, colors.paper, FontWeight.Bold, lines = 1)
                        Label(name, 12, colors.paper.copy(alpha = 0.8f))
                    }
                }
            }
        }
        model.head?.takeIf { it.isNotEmpty() }?.let { tabs -> item("tabs") { TabRow(tabs, model) } }
        model.entries.groupBy { it.time.substringBeforeLast('-') }.forEach { (month, rows) ->
            item("month:$month") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Label(month.replace("-", " 年 ") + " 月", 13, colors.muted, FontWeight.SemiBold, Modifier.padding(start = 4.dp, top = 6.dp))
                    Column(Modifier.fillMaxWidth().clip(cardShape).background(colors.card).padding(vertical = 6.dp)) {
                        rows.forEach { row ->
                            Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Label(row.name, 15, weight = FontWeight.Medium, lines = 1)
                                    Label(row.time.substringAfterLast('-').replace(" ", " 日 "), 12, colors.muted)
                                }
                                Label(row.change, 15, if ('-' in row.change) colors.coral else colors.green, FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AlbumsScreen(model: PagedModel<List<FeedTab>, Album>, padding: PaddingValues, actions: Actions) {
    PagedPage(model, padding, Wait.Lens, "这里还没有相册" to "过些时候再来看看吧。", actions) {
        model.head?.takeIf { it.isNotEmpty() }?.let { tabs -> item("tabs") { TabRow(tabs, model) } }
        itemsIndexed(model.entries.chunked(2), { _, row -> row.first().id }) { index, row ->
            Row(Modifier.rise(index), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { album ->
                    Column(Modifier.weight(1f).pressable { actions.open(Forum.spaceUrl(album.uid, "album") + "&id=${album.id}", album.name) }, verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Thumb(album.cover, 540, Modifier.fillMaxWidth().aspectRatio(1f).clip(cardShape)) { ImageWaiting() }
                        Label(album.name, 14, weight = FontWeight.Medium, lines = 1, modifier = Modifier.padding(horizontal = 4.dp))
                    }
                }
                if (row.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun AlbumScreen(model: PagedModel<String, String>, padding: PaddingValues, actions: Actions, view: (Viewing) -> Unit) {
    PagedPage(model, padding, Wait.Lens, "相册是空的" to "主人还没有放照片。", actions) {
        itemsIndexed(model.entries.chunked(3), { _, row -> row.first() }) { _, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { url ->
                    Thumb(url, 360, Modifier.weight(1f).aspectRatio(1f).clip(smallShape).pressable(description = "查看大图") {
                        view(Viewing(model.entries, model.entries.indexOf(url), Rect.Zero))
                    }) { ImageWaiting() }
                }
                repeat(3 - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

/** 编辑资料。 */
@Composable
internal fun ProfileEditScreen(model: ProfileEditModel, padding: PaddingValues, actions: Actions, me: Profile? = null, done: () -> Unit) {
    var choosing by remember { mutableStateOf<FormItem?>(null) }
    LaunchedEffect(model) { if (model.items == null && !model.loading) model.load() }
    val colors = Theme.colors
    val items = model.items
    val problem = model.problem
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp, padding.calculateTopPadding(), 16.dp, padding.calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PageTitle("编辑资料")
        if (items == null) { if (problem != null) ProblemView(problem, model::load, actions.login) else Waiting(Wait.Pen); return@Column }
        Row(Modifier.fillMaxWidth().clip(cardShape).background(colors.card).pressable(depth = 0.98f) { actions.open(Forum.avatarFormUrl, "换头像") }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Label("头像", 13, colors.muted, FontWeight.SemiBold, Modifier.weight(1f))
            TallAvatar(me?.avatar, me?.name.orEmpty(), 48)
            Symbol(Glyph.Next, colors.muted, Modifier.padding(start = 12.dp), 14.dp)
        }
        items.forEach { item ->
            Column(Modifier.fillMaxWidth().clip(cardShape).background(colors.card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (item.region != null) {
                    Label(item.label, 13, colors.muted, FontWeight.SemiBold)
                    val place = model.region(item.region) ?: item.hint
                    Row(Modifier.fillMaxWidth().pressable(description = "选择${item.label}") { choosing = item }, verticalAlignment = Alignment.CenterVertically) {
                        Label(place.ifBlank { "没有填写" }, 16, if (place.isBlank()) colors.muted.copy(alpha = 0.7f) else colors.ink, modifier = Modifier.weight(1f))
                        Symbol(Glyph.Next, colors.muted, size = 14.dp)
                    }
                } else if (item.options.isNotEmpty()) Options(item.label, item.options.map { it.name to (it.value == model.value(item.name)) }) { model.set(item.name, item.options[it].value) }
                else {
                    var text by remember(item) { mutableStateOf(TextFieldValue(model.value(item.name))) }
                    Label(item.label, 13, colors.muted, FontWeight.SemiBold)
                    Field(text, item.hint.ifBlank { "没有填写" }, 16, Modifier.fillMaxWidth().heightIn(min = if (item.long) 72.dp else 0.dp), single = !item.long) {
                        text = it; model.set(item.name, it.text)
                    }
                }
                if (item.privacy != null) LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(listOf("0" to "公开", "1" to "好友可见", "3" to "保密")) { (value, name) ->
                        val active = model.value(item.privacy) == value
                        Label(name, 12, if (active) colors.green else colors.muted, if (active) FontWeight.Bold else FontWeight.Normal,
                            Modifier.pressable(chosen = active) { model.set(item.privacy, value) }.padding(vertical = 4.dp))
                    }
                }
            }
        }
        if (problem != null) Label(problem.message, 13, colors.coral)
        PrimaryButton(if (model.loading) "保存中…" else "保存", Modifier.fillMaxWidth(), filled = model.changes.isNotEmpty() && !model.loading) { if (model.changes.isNotEmpty()) model.save(done) }
    }
    choosing?.let { item -> RegionSheet("选择${item.label}", { choosing = null }) { model.setRegion(item.region.orEmpty(), it) } }
}

/** 发新帖：分类、标题、正文。 */
@Composable
internal fun ComposeScreen(model: ComposeModel, padding: PaddingValues, actions: Actions, done: () -> Unit) {
    LaunchedEffect(model) { if (model.types == null && !model.loading) model.load() }
    val types = model.types
    val problem = model.problem
    val colors = Theme.colors
    if (types == null) {
        Box(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) { if (problem != null) ProblemView(problem, model::load, actions.login) else Waiting(Wait.Pen) }
        return
    }
    var title by remember(model) { mutableStateOf(TextFieldValue(model.title)) }
    var body by remember(model) { mutableStateOf(TextFieldValue(model.body, TextRange(model.body.length))) }
    Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()).imePadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Label("发到 ${model.board.name}", 13, colors.chestnut, FontWeight.SemiBold)
            Field(title, "标题", 24, Modifier.fillMaxWidth(), FontWeight.Bold) { title = it; model.editTitle(it.text.replace("\n", "")) }
            Field(body, "正文", 17, Modifier.fillMaxWidth().heightIn(min = if (model.polling) 120.dp else 300.dp)) { body = it; model.editBody(it.text) }
            if (model.polling) PollEditor(model)
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(colors.card).navigationBarsPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (problem != null) Label(problem.message, 13, colors.coral)
            PhotoBar(model.tray, body) { body = it; model.editBody(it.text) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Label("附上投票", 15, modifier = Modifier.weight(1f))
                Toggle("附上投票", model.polling, model::togglePoll)
            }
            if (types.isNotEmpty()) {
                Label("选一个分类", 12, colors.muted, FontWeight.SemiBold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(types, { it.value }) { Chip(it.name, model.type == it.value) { model.type = it.value } } }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Label(if (model.tray.busy) "图片还在上传" else "没发出去的内容会留作草稿", 12, colors.muted, modifier = Modifier.weight(1f))
                val valid = model.title.isNotBlank() && model.body.isNotBlank() && (types.isEmpty() || model.type != "0") && !model.tray.busy && !model.tray.failed && (!model.polling || model.choices.size >= 2)
                PrimaryButton(if (model.loading) "发表中…" else "发表", filled = valid && !model.loading) { if (valid) model.publish(done) }
            }
        }
    }
}

/** 一列操作，从底部弹出。 */
internal class MenuItem(val name: String, val glyph: Glyph, val run: () -> Unit)

@Composable
internal fun MenuSheet(title: String, entries: List<MenuItem>, closed: () -> Unit) {
    Sheet(false, closed) { close ->
        Label(title, 15, Theme.colors.muted, FontWeight.SemiBold, lines = 1)
        entries.forEach { item ->
            Row(Modifier.fillMaxWidth().clip(smallShape).pressable { close(); item.run() }.padding(vertical = 12.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Symbol(item.glyph, Theme.colors.chestnut, size = 21.dp)
                Label(item.name, 16, weight = FontWeight.Medium, align = TextAlign.Start)
            }
        }
    }
}
