package com.kiloxgo.kuri

import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 标题里拆出来的作品信息。论坛标题的惯例是「【汉化组】[作者]作品名 话数（更新说明）」。 */
internal data class Work(val name: String, val author: String = "", val group: String = "", val chapter: String = "", val note: String = "") {
    companion object {
        private val lead = Regex("^\\s*[\\[【［（(「]([^\\]】］）)」]{1,40})[\\]】］）)」]\\s*")
        private val tail = Regex("\\s*[（(【\\[]([^（(【\\[]*?(?:更新|完|[\\d一二三四五六七八九十百]+\\s*[话話章])[^（(【\\[]*?)[）)】\\]]\\s*$")
        private val number = Regex("[\\s　]*((?:第\\s*)?[\\d.]+\\s*[话話章回卷]|第\\s*[\\d.一二三四五六七八九十百]+\\s*[话話章回卷]|(?<=\\s)\\d{1,4}(?:\\.\\d+)?)\\s*$")
        private val team = Regex("汉化|漢化|翻|译|譯|授权|猫咪阳台|嵌|代发")
        private val kind = Regex("^(长篇|中篇|短篇|長篇|web版|WEB版|合集|转载|轉載|原创|原創)$")

        fun of(title: String): Work {
            var rest = title.trim()
            val tags = mutableListOf<String>()
            while (true) {
                val match = lead.find(rest) ?: break
                // 整个标题都在括号里时留下最后一段当名字。
                if (match.value.length >= rest.length) break
                tags += match.groupValues[1].trim()
                rest = rest.substring(match.range.last + 1)
            }
            var note = ""
            tail.find(rest)?.takeIf { it.range.first > 0 }?.let { note = it.groupValues[1].trim(); rest = rest.substring(0, it.range.first) }
            var chapter = ""
            number.find(rest)?.takeIf { it.range.first > 0 }?.let { chapter = it.groupValues[1].trim(); rest = rest.substring(0, it.range.first) }
            if (chapter.isNotEmpty() && chapter.all { it.isDigit() || it == '.' }) chapter = "第 $chapter 话"
            val group = tags.firstOrNull { team.containsMatchIn(it) }.orEmpty()
            val author = tags.lastOrNull { it != group && !team.containsMatchIn(it) && !kind.matches(it) }.orEmpty()
            return Work(rest.trim().trim('-', '—', ' ', '　').ifBlank { title.trim() }, author, group, chapter, note)
        }
    }
}

internal data class Overview(val counts: Map<String, Int>, val notices: Int, val messages: Int)

/** 一个私信会话，或会话里的一条消息。 */
internal data class Dialog(val uid: String, val name: String, val text: String, val time: String, val unread: Boolean)
internal data class Message(val id: String, val uid: String, val blocks: List<Block>, val at: Long, val time: String)
internal data class Conversation(val self: String, val messages: List<Message>, val page: Int)

internal data class Favorite(val id: String, val thread: String, val title: String, val author: String, val replies: String, val time: String)

/** 论坛自带的手机接口（/api/mobile，JSON）。返回里含登录凭据，只取需要的字段，不记录原文。 */
internal object AccountParser {
    private fun variables(json: String): JSONObject {
        val root = try { JSONObject(json) } catch (_: org.json.JSONException) { throw ForumNotice("论坛接口暂时不可用") }
        val data = root.optJSONObject("Variables") ?: throw ForumNotice("论坛接口暂时不可用")
        if (data.optString("member_uid", "0") == "0") throw LoginRequired()
        return data
    }

    /** PHP 的空数组和对象在 JSON 里会互换，两种都当列表读。 */
    private fun rows(data: JSONObject): List<JSONObject> = when (val list = data.opt("list")) {
        is JSONArray -> List(list.length()) { list.optJSONObject(it) }.filterNotNull()
        is JSONObject -> list.keys().asSequence().toList().mapNotNull { list.optJSONObject(it) }
        else -> emptyList()
    }

    private fun JSONObject.text(vararg names: String): String =
        names.firstNotNullOfOrNull { name -> if (isNull(name)) null else optString(name).trim().ifBlank { null } }.orEmpty()

    private fun plain(html: String) = Jsoup.parse(html).text()

    private val clock = DateTimeFormatter.ofPattern("yyyy-M-d HH:mm").withZone(ZoneId.of("Asia/Shanghai"))
    private fun time(value: String): String = value.toLongOrNull()?.let { clock.format(Instant.ofEpochSecond(it)) } ?: plain(value)

    fun overview(json: String): Overview {
        val data = variables(json)
        val space = data.optJSONObject("space") ?: JSONObject()
        val notice = data.optJSONObject("notice") ?: JSONObject()
        return Overview(listOf("blogs", "doings", "threads", "posts", "friends", "albums").associateWith { space.optInt(it, 0) },
            notice.optInt("newprompt", 0), notice.optInt("newpm", 0))
    }

    private fun pages(data: JSONObject, fallback: Int) =
        data.optInt("perpage", fallback).coerceAtLeast(1).let { (data.optInt("count", 0) + it - 1) / it }.coerceAtLeast(1)

    fun dialogs(json: String): Pair<List<Dialog>, Int> { val data = variables(json); return rows(data).map {
        Dialog(it.text("touid", "msgtoid", "authorid"), plain(it.text("tousername", "msgfrom", "author", "lastauthor")),
            plain(it.text("message", "lastsummary", "subject")), time(it.text("lastdateline", "dateline", "lastupdate")),
            it.text("isnew", "new") == "1")
    }.filter { it.uid.isNotBlank() && it.uid != "0" } to pages(data, 15) }

    fun conversation(json: String): Conversation {
        val data = variables(json)
        val messages = rows(data).map {
            val at = it.text("dateline").toLongOrNull() ?: 0
            Message(it.text("pmid").ifBlank { "$at|${it.text("message").hashCode()}" }, it.text("msgfromid", "authorid"),
                ForumParser.blocks(Jsoup.parseBodyFragment(it.text("message", "subject").replace("\n", "<br>"), ForumHost).body()), at, time(it.text("dateline")))
        }
        return Conversation(data.text("member_uid"), messages.sortedBy { it.at }, data.optInt("page", 1))
    }

    private const val attachments = "${ForumHost}data/attachment/forum/"

    /** 列表接口里每个帖子的第一张附图。 */
    fun covers(json: String): Map<String, String> {
        val list = variables(json).optJSONArray("forum_threadlist") ?: return emptyMap()
        return (0 until list.length()).mapNotNull { list.optJSONObject(it) }.mapNotNull { row ->
            val pictures = row.optJSONArray("attachmentImagePreviewList") ?: return@mapNotNull null
            val path = (0 until pictures.length()).firstNotNullOfOrNull { pictures.optJSONObject(it)?.takeIf { item -> item.optString("remote", "0") == "0" }?.text("attachment")?.ifBlank { null } }
            path?.let { row.optString("tid") to attachments + it }
        }.toMap()
    }

    /** 首楼里的第一张图，先看正文，再看附件。 */
    fun cover(json: String): String? {
        val post = variables(json).optJSONArray("postlist")?.optJSONObject(0) ?: return null
        val inline = ForumParser.blocks(Jsoup.parseBodyFragment(post.optString("message"), ForumHost).body()).firstNotNullOfOrNull { (it as? Block.Image)?.url }
        val files = post.optJSONObject("attachments")
        return inline ?: files?.keys()?.asSequence()?.toList()?.sortedBy { it.toLongOrNull() ?: 0 }?.mapNotNull { files.optJSONObject(it) }
            ?.firstOrNull { it.optString("isimage", "0") != "0" && it.optString("remote", "0") == "0" }?.let { attachments + it.optString("attachment") }
    }

    fun favorites(json: String): Pair<List<Favorite>, Int> {
        val data = variables(json)
        return rows(data).map {
            Favorite(it.text("favid"), it.text("id"), plain(it.text("title")), plain(it.text("author")), it.text("replies"), time(it.text("dateline")))
        }.filter { it.thread.isNotBlank() } to pages(data, 20)
    }
}

internal data class CreditEntry(val name: String, val detail: String, val change: String, val time: String)
internal data class CreditPage(val tabs: List<FeedTab>, val entries: List<CreditEntry>, val page: Int, val pages: Int)

internal data class Album(val uid: String, val id: String, val name: String, val cover: String)
internal data class AlbumPage(val name: String, val tabs: List<FeedTab>, val albums: List<Album>, val pictures: List<String>, val page: Int, val pages: Int)

/** 资料表单里的一项。options 不为空时是单选；privacy 是对应的可见范围字段。 */
internal data class FormItem(val name: String, val label: String, val hint: String, val options: List<Choice>, val privacy: String?, val long: Boolean,
    /** 地区字段的前缀（birth 或 reside），此时 hint 是现在的地区；其他字段为空。 */
    val region: String? = null)

internal object AccountPages {
    fun credits(html: String): CreditPage {
        val doc = ForumParser.document(html)
        val (page, pages) = ForumParser.paging(doc)
        return CreditPage(
            tabs = doc.select("a[href*='ac=credit'][href*='op=log']").map { FeedTab(it.text().trim(), it.absUrl("href"), it.hasClass("mon") || it.parent()?.hasClass("mon") == true) }
                .filter { it.name in listOf("全部", "收入", "支出") }.distinctBy { it.name },
            entries = doc.select("li:has(.mtime):has(.xi1)").map { row ->
                val top = row.selectFirst("p")
                CreditEntry(top?.selectFirst("span")?.text().orEmpty(), row.selectFirst(".txt")?.text().orEmpty(),
                    top?.select("> span")?.getOrNull(1)?.text().orEmpty(), row.selectFirst(".mtime")?.text().orEmpty())
            },
            page = page, pages = pages,
        )
    }

    fun albums(html: String): AlbumPage {
        val doc = ForumParser.document(html)
        val (page, pages) = ForumParser.paging(doc)
        val links = doc.select(".album_pic a[href]")
        fun image(link: org.jsoup.nodes.Element) = link.selectFirst("img")?.absUrl("src").orEmpty()
        return AlbumPage(
            name = doc.selectFirst(".albumname")?.text().orEmpty(),
            tabs = doc.select(".dhnv a[href]").map { FeedTab(it.text().trim(), it.absUrl("href"), it.hasClass("mon")) },
            albums = links.mapNotNull { link ->
                val href = link.attr("href")
                val id = ForumParser.query(href, "id") ?: return@mapNotNull null
                Album(ForumParser.query(href, "uid").orEmpty(), id, link.text(), image(link))
            },
            // 列表给的是缩略图，去掉后缀就是原图。
            pictures = links.filter { "picid=" in it.attr("href") }.map { image(it).removeSuffix(".thumb.jpg") }.filter { it.isNotBlank() }.distinct(),
            page = page, pages = pages,
        )
    }

    fun profileItems(html: String): List<FormItem> = ForumParser.document(html).select("tr[id^=tr_]").mapNotNull { row ->
        val cell = row.selectFirst("td[id^=td_]") ?: return@mapNotNull null
        // 地区是多级联动，单独用选择面板。已经填过时网页只显示文字和一个「修改」链接。
        cell.selectFirst("[id$=districtbox]")?.let { box ->
            val prefix = box.id().removeSuffix("districtbox")
            return@mapNotNull FormItem("${prefix}country", row.selectFirst("th")?.text().orEmpty(), cell.ownText().replace(Regex("[(（)）\\u00A0]"), " ").trim(),
                emptyList(), row.selectFirst("select[name^=privacy]")?.attr("name"), false, prefix)
        }
        val inputs = cell.select("input[type=text], textarea, select")
        val input = inputs.singleOrNull() ?: return@mapNotNull null
        FormItem(input.attr("name"), row.selectFirst("th")?.text().orEmpty(), cell.selectFirst("p.d")?.text().orEmpty(),
            input.select("option").map { Choice(it.attr("value"), it.text()) }, row.selectFirst("select[name^=privacy]")?.attr("name"),
            input.normalName() == "textarea")
    }
}
