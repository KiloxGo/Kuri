package com.kiloxgo.kuri

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.FormElement

/** 日志、记录、留言、评论、提醒、好友在网页里是同一种列表，统一成一种条目。 */
internal data class Entry(
    val id: String,
    val uid: String = "",
    val name: String = "",
    val avatar: String? = null,
    val time: String = "",
    val title: String = "",
    val tag: String = "",
    val blocks: List<Block> = emptyList(),
    val link: String? = null,
    /** 以下三项是网站给出的表单地址，没有权限时为空。 */
    val reply: String? = null,
    val edit: String? = null,
    val delete: String? = null,
)

internal data class FeedTab(val name: String, val url: String, val active: Boolean)

internal data class FeedPage(
    val tabs: List<FeedTab>,
    val subs: List<FeedTab>,
    val entries: List<Entry>,
    val threads: List<ThreadItem>,
    /** 页面上能直接发表，例如记录和留言板。 */
    val canPost: Boolean,
    val page: Int,
    val pages: Int,
)

internal data class Profile(
    val uid: String,
    val name: String,
    val avatar: String?,
    val group: String,
    val stats: List<Pair<String, String>>,
    val details: List<Pair<String, String>>,
    val signature: String,
    /** 加好友的地址，已经是好友或看自己时为空。 */
    val befriend: String?,
)

internal data class BlogPage(
    val id: String,
    val title: String,
    val tag: String,
    val uid: String,
    val author: String,
    val avatar: String?,
    val time: String,
    val views: String,
    val replies: String,
    val blocks: List<Block>,
    val comments: List<Entry>,
    val edit: String?,
    val delete: String?,
    val page: Int,
    val pages: Int,
)

internal data class Reaction(val id: String, val name: String, val count: Int, val image: String, val link: String)
internal data class Reactor(val uid: String, val name: String, val avatar: String?, val reaction: String)
internal data class Reactions(val items: List<Reaction>, val people: List<Reactor>)

internal data class Choice(val value: String, val name: String)

/** 网页表单：隐藏字段原样带回，只替换用户填的那几项。 */
internal data class SiteForm(val action: String, val fields: List<Pair<String, String>>, val choices: Map<String, List<Choice>>) {
    operator fun get(name: String): String? = fields.firstOrNull { it.first == name }?.second

    /** 值为 null 表示去掉这一项，例如取消勾选。 */
    fun with(values: Map<String, String?>): SiteForm =
        copy(fields = fields.filter { it.first !in values } + values.mapNotNull { (name, value) -> value?.let { name to it } })
}

internal object SpaceParser {
    const val messageForm = "textarea[name=message]"

    fun feed(html: String): FeedPage {
        val doc = ForumParser.document(html)
        val rows = doc.select(".threadlist > ul > li, #notice_ul > ul > li, #friend_ul > ul > li")
        val (threads, others) = rows.partition { it.selectFirst("a[href*='mod=viewthread'] .threadlist_tit") != null }
        val (page, pages) = ForumParser.paging(doc)
        return FeedPage(
            tabs = doc.select(".dhnv a[href]").map { FeedTab(it.text().trim(), it.absUrl("href"), it.hasClass("mon")) },
            subs = doc.select("#dhnavs_li a[href]").map { FeedTab(it.text().trim(), it.absUrl("href"), it.parent()?.hasClass("mon") == true) },
            entries = others.mapNotNull(::entry).distinctBy { it.id },
            threads = threads.mapNotNull(ForumParser::threadItem).distinctBy { it.id },
            canPost = doc.selectFirst("form $messageForm") != null,
            page = page,
            pages = pages,
        )
    }

    private fun entry(row: Element): Entry? {
        fun link(selector: String) = row.selectFirst(selector)?.absUrl("href")?.ifBlank { null }
        val notice = row.hasAttr("notice")
        val body = row.selectFirst(".mbody, .do_comment, .mtxt, .threadlist_mes, blockquote")
        val heading = row.selectFirst(".threadlist_tit")
        val person = row.selectFirst(".mmc") ?: row.selectFirst(".mtit a[href*='uid=']:not(.mico)")
        val face = row.selectFirst("a.mimg, .mimg a")
        // 记录下面的回复在第二个 do_comment 里。
        val answers = row.select(".do_comment").drop(1).mapNotNull { more ->
            val copy = more.clone()
            copy.select("[style*=display:none], .doing_listgl, a.dialog").remove()
            ForumParser.lines(copy).ifBlank { null }?.let { Block.Quote(it) }
        }
        val blocks = body?.let(ForumParser::blocks).orEmpty() + answers
        val target = when {
            heading != null -> row.select("a[href]").lastOrNull { it.selectFirst(".threadlist_tit, blockquote") != null }?.absUrl("href")
            notice -> body?.select("a[href]")?.map { it.absUrl("href") }?.lastOrNull { "do=" in it || "goto=" in it || ForumParser.threadId(it) != null }
            else -> null
        }
        if (blocks.isEmpty() && heading == null && person == null) return null
        val uid = (person ?: face)?.let { ForumParser.query(it.attr("href"), "uid") } ?: face?.let { ForumParser.query(it.attr("href"), "uid") }
        val time = row.selectFirst(".mtime span, .mtit > span")?.text().orEmpty()
        val id = row.attr("notice").ifBlank { null }
            ?: row.selectFirst("[id^=comment_]")?.id()?.removePrefix("comment_")?.ifBlank { null }
            ?: link("a[href*='doid=']")?.let { ForumParser.query(it, "doid") }
            ?: "${target.orEmpty()}|$uid|$time|${blocks.hashCode()}"
        return Entry(
            id = id,
            uid = uid.orEmpty(),
            name = person?.text().orEmpty(),
            avatar = row.selectFirst(".mimg img")?.absUrl("src")?.ifBlank { null },
            time = time,
            title = heading?.let { it.selectFirst("em")?.text() ?: it.ownText() }?.trim().orEmpty(),
            tag = heading?.selectFirst("span")?.text()?.trim('[', ']', ' ').orEmpty(),
            blocks = blocks,
            link = target,
            reply = link("a[href*='op=docomment'], a[href*='op=reply']"),
            edit = link("a[href*='ac=blog'][href*='op=edit']"),
            delete = link("a[href*='op=delete']"),
        )
    }

    fun profile(html: String): Profile {
        val doc = ForumParser.document(html)
        val info = doc.selectFirst(".userinfo") ?: throw ForumNotice("这个空间暂时看不了")
        val rows = info.select(".myinfo_list li").filter { it.selectFirst("b") == null }
            .map { it.ownText().trim() to it.selectFirst("span")?.text().orEmpty().trim() }
        fun value(name: String) = rows.firstOrNull { it.first == name }?.second.orEmpty()
        return Profile(
            uid = value("UID"),
            name = info.selectFirst(".name")?.text().orEmpty(),
            avatar = info.selectFirst(".avatar_m img")?.absUrl("src")?.ifBlank { null },
            group = value("用户组"),
            stats = info.select(".user_box li").map { it.ownText().trim() to it.selectFirst("span")?.text().orEmpty() },
            details = rows.filter { it.first !in listOf("用户组", "最新记录") && it.second.isNotBlank() && it.second != "-" },
            signature = value("最新记录"),
            befriend = info.selectFirst("a[href*='ac=friend'][href*='op=add']")?.absUrl("href"),
        )
    }

    fun blog(id: String, html: String): BlogPage {
        val doc = ForumParser.document(html)
        val message = doc.selectFirst(".plc .message") ?: throw ForumNotice("这篇日志暂时看不了")
        val heading = doc.selectFirst(".view_tit")
        val author = doc.selectFirst(".plc .authi .mtit .z a")
        val time = doc.selectFirst(".plc .authi .mtime")
        val stats = time?.select(".y em")
        val (page, pages) = ForumParser.paging(doc)
        return BlogPage(
            id = id,
            title = heading?.ownText()?.trim().orEmpty(),
            tag = heading?.selectFirst("em")?.text()?.trim('[', ']', ' ').orEmpty(),
            uid = author?.let { ForumParser.query(it.attr("href"), "uid") }.orEmpty(),
            author = author?.text().orEmpty(),
            avatar = doc.selectFirst(".plc .avatar img")?.absUrl("src")?.ifBlank { null },
            time = time?.ownText()?.trim().orEmpty(),
            views = stats?.getOrNull(0)?.text().orEmpty(),
            replies = stats?.getOrNull(1)?.text().orEmpty(),
            blocks = ForumParser.blocks(message),
            comments = doc.select(".doing_list_box > ul > li").mapNotNull(::entry),
            edit = doc.selectFirst(".threadlist_foot a[href*='op=edit']")?.absUrl("href"),
            delete = doc.selectFirst(".threadlist_foot a[href*='op=delete']")?.absUrl("href"),
            page = page,
            pages = pages,
        )
    }

    fun reactions(text: String): Reactions {
        val doc = ForumParser.document(unwrap(text))
        return Reactions(doc.select("a[href*='ac=click'][href*='op=add']").map { link ->
            Reaction(ForumParser.query(link.attr("href"), "clickid").orEmpty(), link.ownText().trim(), link.selectFirst("em")?.text()?.toIntOrNull() ?: 0,
                link.selectFirst("img")?.absUrl("src").orEmpty(), link.absUrl("href"))
        }, doc.select("#trace_ul li").mapNotNull { row ->
            val name = row.selectFirst("p a") ?: return@mapNotNull null
            val uid = Regex("uid[-=](\\d+)").find(name.attr("href"))?.groupValues?.get(1) ?: return@mapNotNull null
            Reactor(uid, name.text(), row.selectFirst(".avt img")?.absUrl("src")?.ifBlank { null }, row.selectFirst(".avt a")?.attr("title").orEmpty())
        })
    }

    /** 表态成功时论坛走的也是报错回调，只能看文字。 */
    fun requireReacted(text: String) {
        val notice = Jsoup.parse(unwrap(text)).apply { select("script, style, h3, button").remove() }.text().trim()
        if (listOf("成功", "完成").none { it in notice }) throw ForumNotice(notice.take(120).ifBlank { "论坛没有确认结果，请先刷新看看" })
    }

    /** 找到包含 marker 的表单。 */
    fun form(html: String, marker: String): SiteForm {
        val doc = ForumParser.document(html)
        val form = doc.select("form").firstOrNull { it.selectFirst(marker) != null } as? FormElement
            ?: throw ForumNotice(doc.selectFirst("#messagetext")?.text()?.ifBlank { null } ?: "论坛没有给出可填写的表单，可能没有权限")
        val ignored = form.select("input[type=submit], input[type=file], button").map { it.attr("name") }.toSet()
        // 文本框要保留原始换行，formData 会把空白合并。
        val areas = form.select("textarea").associate { it.attr("name") to it.wholeText() }
        val action = form.absUrl("action")
        return SiteForm(
            action = if (Regex("[?&]mobile=").containsMatchIn(action)) action else action + (if ('?' in action) "&" else "?") + "mobile=2",
            fields = form.formData().filter { it.key() !in ignored }.map { it.key() to (areas[it.key()] ?: it.value()) },
            choices = form.select("select").associate { select ->
                select.attr("name") to select.select("option").map { Choice(it.attr("value"), it.text()) }
            },
        )
    }

    /** 隐私拦截页只有电脑版，手机版会说成「无手机页面」。 */
    fun noMobilePage(notice: String?) = notice != null && "无手机页面" in notice
    fun isPrivate(desktop: String) = Jsoup.parse(desktop).select("#ct h2").any { "隐私设置" in it.text() && "不能访问" in it.text() }

    /** 提示页上的文字。 */
    fun notice(html: String): String? = Jsoup.parse(html, ForumHost).selectFirst(".jump_c, #messagetext")
        ?.let { it.selectFirst("p")?.text()?.ifBlank { null } ?: it.text() }?.ifBlank { null }

    /** 弹窗接口把页面包在 XML 的 CDATA 里。 */
    fun unwrap(text: String): String = if ("<![CDATA[" in text) text.substringAfter("<![CDATA[").substringBeforeLast("]]>") else text

    /** 弹窗接口的结果是一段提示，或一段调用成功、失败回调的脚本。 */
    fun requireDialog(text: String) {
        val html = unwrap(text)
        Regex("errorhandle_\\w*\\(\\s*'((?:[^'\\\\]|\\\\.)*)'").find(html)?.let { throw ForumNotice(Jsoup.parse(it.groupValues[1]).text().ifBlank { "提交失败" }) }
        if ("succeedhandle_" in html) return
        val notice = Jsoup.parse(html).apply { select("script, style").remove() }.text().trim()
        val failed = listOf("抱歉", "对不起", "失败", "不能", "无法").any { it in notice }
        if (failed || listOf("成功", "感谢", "完成").none { it in notice }) throw ForumNotice(notice.take(120).ifBlank { "论坛没有确认结果，请先刷新看看" })
    }

    /** 提交后论坛会跳走或给出提示页。没有明确成功就当作失败，界面保留草稿。 */
    fun requireSuccess(html: String, posted: String, final: String) {
        // 资料表单提交到隐藏框架，结果是一段脚本。
        if ("parent.show_success(" in html) return
        if ("parent.show_error(" in html) throw ForumNotice(Regex("show_error\\([^,]*,\\s*['\"]([^'\"]*)").find(html)?.groupValues?.get(1)?.ifBlank { null } ?: "有一项资料不符合要求，没有保存")
        val notice = Jsoup.parse(html, ForumHost).selectFirst(".jump_c, #messagetext")
        if (notice == null) {
            if (final == posted) throw ForumNotice("论坛没有确认结果，请先刷新看看是否已经发出")
            return
        }
        val text = notice.selectFirst("p")?.text().orEmpty().ifBlank { notice.text() }
        val failed = listOf("抱歉", "对不起", "失败", "不成功", "未能").any { it in text }
        if (failed || listOf("成功", "完成", "审核").none { it in text }) throw ForumNotice(text.ifBlank { "提交失败" })
    }

    fun toHtml(text: String): String = text.trimEnd().replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("  ", "&nbsp; ").replace("\r\n", "\n").replace("\n", "<br />")
}
