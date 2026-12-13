package com.kiloxgo.kuri

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** 页面能发起的动作，由 KuriApp 统一处理。 */
internal class Actions(
    /** 打开论坛链接；能用原生页面就用原生页面。 */
    val open: (url: String, title: String) -> Unit,
    val write: (Draft) -> Unit,
    val editBlog: (String?) -> Unit,
    val confirm: (Confirm) -> Unit,
    val login: () -> Unit,
    /** 只能在论坛网页里完成的事，例如签到。 */
    val web: (url: String, title: String) -> Unit = { _, _ -> },
) {
    fun openLink(url: String) = open(url, "")
    fun openUser(uid: String) { if (uid.isNotBlank()) open(Forum.spaceUrl(uid, "profile"), "") }
}

private class Shortcut(val name: String, val glyph: Glyph, val badge: Int = 0, val run: () -> Unit)

/** 自己和别人共用的空间内容。mine 不为空时是自己，带各项数量和未读数。 */
private fun LazyListScope.space(profile: Profile, mine: Overview?, actions: Actions) {
    val own = mine != null
    fun section(name: String, glyph: Glyph, path: String) =
        Shortcut(name, glyph) { actions.open(Forum.spaceUrl(profile.uid, path), if (own) name else "${profile.name}的$name") }
    fun site(name: String, glyph: Glyph, path: String, badge: Int = 0) = Shortcut(name, glyph, badge) { actions.open("$ForumHost$path&mobile=2", name) }
    item("profile") { ProfileHead(profile, mine, actions) }
    if (mine != null) {
        item("today") {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BigAction("写日志", "记下今天的事", Glyph.Pen, Theme.colors.coral, Modifier.weight(1f)) { actions.editBlog(null) }
                BigAction("每日签到", "领取对象积分", Glyph.Check, Theme.colors.green, Modifier.weight(1f)) { actions.open(Forum.signUrl, "每日签到") }
            }
        }
        item("social") {
            ShortcutCard("来往", listOf(site("私信", Glyph.Mail, "home.php?mod=space&do=pm", mine.messages),
                site("提醒", Glyph.Bell, "home.php?mod=space&do=notice", mine.notices),
                site("好友", Glyph.People, "home.php?mod=space&do=friend"), section("留言板", Glyph.Chat, "wall")))
        }
        item("works") {
            ShortcutCard("我写的", listOf(section("日志", Glyph.Note, "blog&view=me"), section("记录", Glyph.Clock, "doing&view=me"),
                section("主题", Glyph.Forum, "thread&view=me"), section("相册", Glyph.Image, "album&view=me")))
        }
        item("account") {
            Column(Modifier.fillMaxWidth().clip(cardShape).background(Theme.colors.card).padding(vertical = 6.dp)) {
                Entrance("论坛收藏", Glyph.Star) { actions.open("${ForumHost}home.php?mod=space&do=favorite&view=me&mobile=2", "论坛收藏") }
                Entrance("积分记录", Glyph.Coin) { actions.open(Forum.creditUrl, "积分记录") }
                Entrance("编辑资料", Glyph.Edit) { actions.open(Forum.profileFormUrl, "编辑资料") }
            }
        }
    } else {
        item("actions") {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PrimaryButton("发私信", Modifier.weight(1f)) { actions.open(Forum.chatUrl(profile.uid), profile.name) }
                profile.befriend?.let { url ->
                    PrimaryButton("加好友", Modifier.weight(1f), filled = false) {
                        actions.write(Draft("加 ${profile.name} 为好友", "附上一句话，可以不写", url, {}, "note", "input[name=addsubmit]", true, "发送申请"))
                    }
                }
            }
        }
        item("works") {
            ShortcutCard("TA 写的", listOf(section("日志", Glyph.Note, "blog&view=me"), section("记录", Glyph.Clock, "doing&view=me"),
                section("主题", Glyph.Forum, "thread&view=me"), section("相册", Glyph.Image, "album&view=me"), section("留言板", Glyph.Chat, "wall")))
        }
    }
    if (profile.details.isNotEmpty()) item("details") {
        Column(Modifier.fillMaxWidth().clip(cardShape).background(Theme.colors.card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
            Label("资料", 13, Theme.colors.muted, FontWeight.SemiBold)
            profile.details.forEach { (name, value) ->
                Row {
                    Label(name, 14, Theme.colors.muted, modifier = Modifier.weight(0.32f))
                    Label(value, 14, modifier = Modifier.weight(0.68f))
                }
            }
        }
    }
}

/** 头像完整显示，名字和数字排在旁边。 */
@Composable
private fun ProfileHead(profile: Profile, mine: Overview?, actions: Actions) {
    val colors = Theme.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // 头像定高，宽度随原图；名字和用户组两行合起来与头像等高，签名另起一行。
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(if (mine != null) Modifier.pressable(description = "换头像") { actions.open(Forum.avatarFormUrl, "换头像") } else Modifier) { TallAvatar(profile.avatar, profile.name, 72) }
            Column(Modifier.weight(1f).heightIn(min = 72.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Label(profile.name, 24, weight = FontWeight.Bold, lines = 1)
                if (profile.group.isNotBlank()) Label(profile.group, 12, colors.green, FontWeight.SemiBold,
                    Modifier.clip(pillShape).background(colors.green.copy(alpha = 0.13f)).padding(horizontal = 10.dp, vertical = 4.dp), lines = 1)
            }
        }
        if (profile.signature.isNotBlank()) Label(profile.signature, 14, colors.muted, lines = 2)
        Row(verticalAlignment = Alignment.Bottom) {
            val counts = mine?.counts.orEmpty().let { all -> listOf("日志" to "blogs", "回帖" to "posts").mapNotNull { (name, key) -> all[key]?.let { name to "$it" } } }
            (profile.stats + counts).forEach { (name, value) ->
                Column(Modifier.weight(1f).then(if (mine != null && (name to value) in profile.stats) Modifier.pressable(description = "积分记录") { actions.open(Forum.creditUrl, "积分记录") } else Modifier)) {
                    Label(value.removeSuffix("点").trim(), 20, weight = FontWeight.Bold, lines = 1)
                    Label(name, 12, colors.muted, lines = 1)
                }
            }
        }
    }
}

@Composable
private fun BigAction(title: String, detail: String, glyph: Glyph, tint: Color, modifier: Modifier, run: () -> Unit) {
    Row(modifier.clip(cardShape).background(tint.copy(alpha = 0.14f)).pressable(onClick = run).padding(horizontal = 15.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Symbol(glyph, tint, size = 26.dp)
        Column {
            Label(title, 16, weight = FontWeight.SemiBold, lines = 1)
            Label(detail, 12, Theme.colors.muted, lines = 1)
        }
    }
}

@Composable
private fun ShortcutCard(title: String, items: List<Shortcut>) {
    val colors = Theme.colors
    Column(Modifier.fillMaxWidth().clip(cardShape).background(colors.card).padding(top = 14.dp, bottom = 8.dp, start = 6.dp, end = 6.dp)) {
        Label(title, 13, colors.muted, FontWeight.SemiBold, Modifier.padding(start = 10.dp, bottom = 4.dp))
        Row {
            items.forEach { item ->
                Column(Modifier.weight(1f).pressable(depth = 0.9f, onClick = item.run).padding(vertical = 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box {
                        Symbol(item.glyph, colors.chestnut, Modifier.padding(horizontal = 9.dp, vertical = 3.dp), 25.dp)
                        if (item.badge > 0) Label(if (item.badge > 99) "99+" else "${item.badge}", 10, colors.paper, FontWeight.Bold,
                            Modifier.align(Alignment.TopEnd).background(colors.coral, pillShape).padding(horizontal = 5.dp), lines = 1)
                    }
                    Label(item.name, 12, weight = FontWeight.Medium, lines = 1)
                }
            }
        }
    }
}

@Composable
private fun Entrance(name: String, glyph: Glyph, run: () -> Unit) {
    Row(Modifier.fillMaxWidth().pressable(depth = 0.98f, onClick = run).padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Symbol(glyph, Theme.colors.chestnut, size = 21.dp)
        Label(name, 15, weight = FontWeight.Medium, modifier = Modifier.weight(1f))
        Symbol(Glyph.Next, Theme.colors.muted, size = 14.dp)
    }
}

@Composable
internal fun SpaceScreen(model: ProfileModel, padding: PaddingValues, actions: Actions) {
    LaunchedEffect(model) { if (model.data == null && !model.loading) model.refresh() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, padding.calculateTopPadding(), 16.dp, padding.calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val data = model.data
        val problem = model.problem
        when {
            data != null -> space(data, null, actions)
            problem != null -> item { ProblemView(problem, model::refresh, actions.login) }
            else -> item { Waiting(Wait.Nut) }
        }
    }
}

/** 「我的」标签页。 */
@Composable
internal fun MePage(model: ProfileModel, store: KuriStore, padding: PaddingValues, signedIn: Boolean, actions: Actions, settings: () -> Unit) {
    LaunchedEffect(model, signedIn) { if (signedIn && model.data == null && !model.loading) model.refresh() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, padding.calculateTopPadding(), 16.dp, padding.calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item("title") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) { PageTitle("我的") }
                if (signedIn) RoundButton(Glyph.Refresh, "刷新", store.glass, onClick = model::refresh)
                RoundButton(Glyph.Gear, "设置", store.glass, onClick = settings)
            }
        }
        val data = model.data
        val problem = model.problem
        when {
            !signedIn -> item("guest") { Pondering("还没有登录", "登录后可以写日志、看提醒、回帖和签到。", "登录论坛", onAction = actions.login) }
            data != null -> space(data, model.overview ?: Overview(emptyMap(), 0, 0), actions)
            problem != null -> item("problem") { ProblemView(problem, model::refresh, actions.login) }
            else -> items(3) { SkeletonCard() }
        }
    }
}

/** 日志、记录、留言、提醒、好友、主题、搜索结果共用的列表页。 */
@Composable
internal fun FeedScreen(model: FeedModel, store: KuriStore, padding: PaddingValues, actions: Actions) {
    LaunchedEffect(model) { if (model.head == null && !model.loading) model.refresh() }
    LoadMore(model.list, model.entries.size + model.threads.size, model::more)
    val head = model.head
    val none = model.entries.isEmpty() && model.threads.isEmpty()
    LazyColumn(Modifier.fillMaxSize(), model.list, PaddingValues(16.dp, padding.calculateTopPadding(), 16.dp, padding.calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(11.dp)) {
        item("title") { PageTitle(model.title) }
        if (head != null) {
            if (head.tabs.isNotEmpty()) item("tabs") { Tabs(head.tabs, model, actions) }
            if (head.subs.isNotEmpty()) item("subs") { Tabs(head.subs, model, actions) }
            if (head.canPost) item("post") {
                val wall = "do=wall" in model.url
                val title = if (wall) "写留言" else "更新记录"
                Row(Modifier.fillMaxWidth().clip(cardShape).background(Theme.colors.raised).pressable {
                    actions.write(Draft(title, if (wall) "说点什么吧" else "此刻在做什么、想什么？", model.url, model::refresh))
                }.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Symbol(Glyph.Pen, Theme.colors.chestnut, size = 18.dp)
                    Label(title, 15, Theme.colors.muted)
                }
            }
        }
        items(model.threads, { "thread:${it.id}" }) {
            ThreadCard(it, store.recordOf(it.id) != null, Modifier.animateItem()) { actions.open(Forum.threadUrl(it.id), it.title) }
        }
        itemsIndexed(model.entries, { _, item -> "entry:${item.id}" }) { index, item ->
            if (item.link?.contains("do=blog") == true && item.title.isNotBlank()) DiaryCard(item, Modifier.rise(index), actions, model::refresh)
            else EntryCard(item, store.fontSize, Modifier.rise(index), actions, model::refresh)
        }
        val problem = model.problem
        when {
            problem != null -> item("problem") { ProblemView(problem, model::retry, actions.login) }
            none && (head == null || model.loading) -> item("wait") { Waiting(waitFor(model)) }
            model.hasMore -> item("more") { MoreDots() }
            none -> item("empty") { Pondering("这里还是空的", "过些时候再来看看吧。") }
        }
    }
}

@Composable
private fun Tabs(tabs: List<FeedTab>, model: FeedModel, actions: Actions) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(tabs, { it.url }) { tab ->
            Chip(tab.name, tab.active) {
                if ("do=pm" in tab.url) actions.open(tab.url, tab.name) else model.select(tab)
            }
        }
    }
}

@Composable
internal fun EntryCard(entry: Entry, fontSize: Int, modifier: Modifier, actions: Actions, changed: () -> Unit) {
    val colors = Theme.colors
    val blog = entry.link?.takeIf { "do=blog" in it && entry.title.isNotBlank() }
    val target = entry.link ?: entry.uid.takeIf { entry.reply == null && it.isNotBlank() }?.let { Forum.spaceUrl(it, "profile") }
    Column(modifier.fillMaxWidth().clip(cardShape).background(colors.card)
        .then(if (target == null) Modifier else Modifier.pressable(depth = 0.98f) { actions.open(target, entry.title) }).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (entry.name.isNotBlank() || entry.avatar != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.pressable(description = "打开 ${entry.name} 的空间") { actions.openUser(entry.uid) }) { Avatar(entry.avatar, entry.name, 34) }
            Column(Modifier.weight(1f)) {
                if (entry.name.isNotBlank()) Label(entry.name, 14, weight = FontWeight.SemiBold, lines = 1)
                if (entry.time.isNotBlank()) Label(entry.time, 12, colors.muted, lines = 1)
            }
            if (entry.tag.isNotBlank()) Label(entry.tag, 12, colors.chestnut, FontWeight.Medium,
                Modifier.clip(pillShape).background(colors.raised).padding(horizontal = 10.dp, vertical = 3.dp))
        }
        if (entry.title.isNotBlank()) Label(entry.title, 17, weight = FontWeight.SemiBold, lines = 3)
        if (blog != null) entry.blocks.firstOrNull()?.let { Label(plain(it), 14, colors.muted, lines = 3) }
        else entry.blocks.forEach { block -> BlockView(block, 1.4f, (fontSize - 1).coerceAtLeast(14), actions::openLink) { url, _ -> actions.openLink(url) } }
        if (entry.reply != null || entry.edit != null || entry.delete != null) Row(Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.End)) {
            entry.reply?.let { url -> TextAction("回复") { actions.write(Draft("回复 ${entry.name}", "写下回复", url, changed)) } }
            if (blog != null && entry.edit != null) TextAction("编辑") { actions.editBlog(ForumParser.query(blog, "id")) }
            entry.delete?.let { url -> TextAction("删除", colors.coral) { actions.confirm(deletion(url, changed)) } }
        }
    }
}

private fun waitFor(model: FeedModel) = when {
    "do=notice" in model.url || "do=friend" in model.url -> Wait.Bell
    "do=blog" in model.url || "do=doing" in model.url -> Wait.Pen
    "mod=space" in model.url -> Wait.Nut
    else -> Wait.Lens
}

/** "2026-12-10 22:10" 拆成日和月。 */
private val datePattern = Regex("(\\d{4})-(\\d{1,2})-(\\d{1,2})")

/** 日志像日记本一样，左边是大大的日期。 */
@Composable
private fun DiaryCard(entry: Entry, modifier: Modifier, actions: Actions, changed: () -> Unit) {
    val colors = Theme.colors
    val date = datePattern.find(entry.time)?.groupValues
    val link = entry.link ?: return
    Row(modifier.fillMaxWidth().clip(cardShape).background(colors.card).pressable(depth = 0.98f) { actions.open(link, entry.title) }.padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.width(54.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (date != null) {
                Label(date[3].trimStart('0'), 34, colors.chestnut, FontWeight.Bold, serif = true)
                Label("${date[1]}.${date[2]}", 12, colors.muted, lines = 1)
            } else {
                Symbol(Glyph.Clock, colors.chestnut, size = 26.dp)
                Label(entry.time, 11, colors.muted, lines = 2)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Label(entry.title, 18, weight = FontWeight.Bold, lines = 2, serif = true)
            entry.blocks.firstOrNull()?.let { Label(plain(it), 14, colors.muted, lines = 3) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Label(listOf(entry.name, entry.tag).filter { it.isNotBlank() }.joinToString(" · "), 12, colors.muted, lines = 1, modifier = Modifier.weight(1f))
                if (entry.edit != null) TextAction("编辑") { actions.editBlog(ForumParser.query(link, "id")) }
                entry.delete?.let { url -> TextAction("删除", colors.coral) { actions.confirm(deletion(url, changed)) } }
            }
        }
    }
}

private fun deletion(url: String, done: () -> Unit) = Confirm("删除这条内容？", "会从论坛上永久删除，不能恢复。", "删除", done) {
    Forum.send(url, "input[name*=delete]", emptyMap())
}

private fun plain(block: Block): String = when (block) {
    is Block.Text -> block.spans.filter { it.smiley == null }.joinToString("") { it.text }
    is Block.Quote -> block.text
    else -> ""
}

@Composable
internal fun TextAction(text: String, color: Color = Theme.colors.chestnut, onClick: () -> Unit) {
    Label(text, 13, color, FontWeight.SemiBold, Modifier.pressable(onClick = onClick).padding(4.dp))
}

@Composable
internal fun BlogScreen(model: BlogModel, store: KuriStore, padding: PaddingValues, actions: Actions, view: (Viewing) -> Unit, deleted: () -> Unit) {
    LaunchedEffect(model) { if (model.data == null && !model.loading) model.refresh() }
    LoadMore(model.list, model.comments.size, model::more)
    val data = model.data
    val colors = Theme.colors
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), model.list, PaddingValues(16.dp, padding.calculateTopPadding(), 16.dp, padding.calculateBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item("title") {
                Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val date = data?.let { datePattern.find(it.time)?.groupValues }
                    if (data != null) Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (date != null) {
                            Label(date[3].trimStart('0'), 56, colors.chestnut, FontWeight.Bold, serif = true)
                            Label("${date[1]} 年 ${date[2].trimStart('0')} 月", 14, colors.muted, modifier = Modifier.padding(bottom = 13.dp).weight(1f))
                        }
                        if (data.tag.isNotBlank()) Label(data.tag, 12, colors.green, FontWeight.SemiBold,
                            Modifier.padding(bottom = 12.dp).clip(pillShape).background(colors.green.copy(alpha = 0.13f)).padding(horizontal = 10.dp, vertical = 4.dp))
                    }
                    Label(model.title, 27, weight = FontWeight.Bold, serif = true)
                    Box(Modifier.size(38.dp, 3.dp).background(colors.coral, pillShape))
                    if (data != null) Row(Modifier.pressable(description = "打开 ${data.author} 的空间") { actions.openUser(data.uid) },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Avatar(data.avatar, data.author, 36)
                        Column(Modifier.weight(1f)) {
                            Label(data.author, 14, weight = FontWeight.SemiBold, lines = 1)
                            Label(data.time, 12, colors.muted, lines = 1)
                        }
                        Stat(Glyph.Eye, data.views)
                        Stat(Glyph.Chat, data.replies)
                    }
                }
            }
            if (data != null) {
                val images = data.blocks.filterIsInstance<Block.Image>().map { it.url }
                items(data.blocks.size, { "block$it" }) { index ->
                    Box(Modifier.padding(horizontal = 4.dp)) {
                        BlockView(data.blocks[index], 1.4f, store.fontSize + 1, actions::openLink) { url, bounds ->
                            view(Viewing(images, images.indexOf(url).coerceAtLeast(0), bounds))
                        }
                    }
                }
                item("reactions") { ReactionView(model, data.edit != null, actions) }
                item("comments") {
                    SectionTitle(if (model.comments.isEmpty()) "还没有评论" else "评论", Modifier.padding(start = 4.dp, top = 22.dp), data.replies)
                }
                items(model.comments, { "comment:${it.id}" }) { EntryCard(it, store.fontSize, Modifier.animateItem(), actions, model::refresh) }
            }
            val problem = model.problem
            if (problem != null) item("problem") { ProblemView(problem, { if (data == null) model.refresh() else model.more() }, actions.login) }
            else if (data == null) item("wait") { Waiting(Wait.Pen) }
            else if (model.hasMore) item("more") { MoreDots() }
        }
        if (data != null) GlassPanel(store.glass, 29.dp, Modifier.align(Alignment.BottomCenter)
            .padding(bottom = padding.calculateBottomPadding() - 76.dp).height(58.dp)) {
            Row(Modifier.height(58.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                BarItem("评论", colors.ink, null) {
                    actions.write(Draft("评论日志", "写下评论", Forum.blogUrl(data.uid, data.id), model::refresh))
                }
                if (data.edit != null) BarItem("编辑", colors.ink, null) { actions.editBlog(data.id) }
                if (data.delete != null) BarItem("删除", colors.coral, null) { actions.confirm(deletion(data.delete, deleted)) }
            }
        }
    }
}
