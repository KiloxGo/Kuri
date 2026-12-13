package com.kiloxgo.kuri

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

internal const val ForumHost = "https://bbs.yamibo.com/"

internal data class Board(
    val id: String,
    val name: String,
    val note: String = "",
    val today: Int = 0,
    val icon: String? = null,
)

internal data class BoardGroup(val name: String, val boards: List<Board>)

/** 首页轮播图。 */
internal data class Banner(val image: String, val link: String)

internal data class ForumHome(val groups: List<BoardGroup>, val banners: List<Banner>)

/** 版块里的排序或分类，url 由网站给出，翻页时附加 page。 */
internal data class BoardFilter(val name: String, val url: String)

internal data class ThreadItem(
    val id: String,
    val title: String,
    val pinned: Boolean = false,
    val badge: String = "",
    val author: String = "",
    val avatar: String? = null,
    val time: String = "",
    val excerpt: String = "",
    val type: String = "",
    val views: String = "",
    val replies: String = "",
    val images: List<String> = emptyList(),
)

internal data class BoardPage(
    val name: String,
    val sorts: List<BoardFilter>,
    val types: List<BoardFilter>,
    val children: List<Board>,
    val threads: List<ThreadItem>,
    val page: Int,
    val pages: Int,
)

/** 一段同样式的文字。color 是网页给出的颜色，显示前要按当前主题检查对比度。 */
internal data class Span(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val strike: Boolean = false,
    val color: Int? = null,
    val link: String? = null,
    /** 不为空时这一段是表情图片，text 只占一个字符。 */
    val smiley: String? = null,
)

/** 楼层正文被拆成一串块，列表按块懒加载，长图帖不会一次组合所有图片。 */
internal sealed interface Block {
    data class Text(val spans: List<Span>) : Block
    data class Quote(val text: String) : Block
    data class Image(val url: String) : Block
    data class Notice(val text: String) : Block
    data class Code(val text: String) : Block
    /** 回复后才能看的内容。 */
    data class Locked(val text: String) : Block
    data class Collapse(val title: String, val blocks: List<Block>) : Block
    /** 嵌入的视频或音频，点开交给网页播放。 */
    data class Media(val url: String) : Block
    /** open 表示现在可以投；limit 是最多能选几项；notes 是剩余时间、是否公开等说明。 */
    data class Poll(val options: List<PollOption>, val open: Boolean, val limit: Int, val voters: Int, val notes: List<String>) : Block
}

/** share 是得票比例 0..1，结果还看不到时为空。 */
internal data class PollOption(val id: String, val text: String, val share: Float? = null, val votes: Int = 0, val image: String? = null)

/** 折叠块展开后的内容，用来找图片和进入阅读模式。 */
internal val List<Block>.flat: List<Block>
    get() = flatMap { if (it is Block.Collapse) listOf(Block.Text(listOf(Span(it.title, bold = true)))) + it.blocks.flat else listOf(it) }

internal data class Rating(val name: String, val score: String, val reason: String = "", val time: String = "")

internal data class Comment(val author: String, val text: String, val time: String)

internal data class Post(
    val id: String,
    val floor: String,
    val author: String,
    val authorId: String,
    val avatar: String?,
    val time: String,
    val blocks: List<Block>,
    val comments: List<Comment> = emptyList(),
    val rating: String = "",
    val ratings: List<Rating> = emptyList(),
    /** 论坛允许对这一层评分、点评时才有。 */
    val canRate: Boolean = false,
    val canComment: Boolean = false,
)

internal data class ThreadPage(
    val title: String,
    val type: String,
    val boardId: String,
    val boardName: String,
    val views: String,
    val replies: String,
    val posts: List<Post>,
    val page: Int,
    val pages: Int,
    /** 楼主的用户编号，来自「只看楼主」链接，任何一页都有。 */
    val ownerId: String? = null,
)

/** 论坛返回的提示页，例如权限不足、帖子不存在。 */
internal class ForumNotice(message: String) : java.io.IOException(message)

/** 空间主人设了隐私，这一栏不对自己开放。重试没有用。 */
internal class PrivateSpace : java.io.IOException("对方的隐私设置不允许查看这里")

/** 把 Discuz 手机版 HTML 转成数据。不依赖 Android，可以直接单元测试。 */
internal object ForumParser {
    fun document(html: String): Document {
        val doc = Jsoup.parse(html, ForumHost)
        doc.selectFirst(".jump_c")?.let { throw ForumNotice(it.selectFirst("p")?.text().orEmpty().ifBlank { it.text() }) }
        return doc
    }

    fun home(html: String): ForumHome {
        val doc = document(html)
        val groups = doc.select(".forumlist .subforumshow[href]").mapNotNull { head ->
            val body = doc.getElementById(head.attr("href").removePrefix("#")) ?: return@mapNotNull null
            BoardGroup(head.selectFirst("h2")?.text().orEmpty(), boards(body)).takeIf { it.boards.isNotEmpty() }
        }
        val banners = doc.select(".yami-swiper .swiper-slide a").mapNotNull { link ->
            val image = link.selectFirst("img")?.absUrl("src").orEmpty()
            Banner(image, link.absUrl("href")).takeIf { image.isNotBlank() }
        }
        return ForumHome(groups, banners)
    }

    private fun boards(body: Element): List<Board> = body.select("li").mapNotNull { row ->
        val link = row.selectFirst("a.murl") ?: return@mapNotNull null
        val title = link.selectFirst(".mtit") ?: return@mapNotNull null
        val id = query(link.attr("href"), "fid") ?: Regex("forum-(\\d+)").find(link.attr("href"))?.groupValues?.get(1)
            ?: return@mapNotNull null
        Board(id, title.ownText().trim(), link.selectFirst(".mtxt")?.text().orEmpty(),
            number(title.selectFirst(".mnum")?.text()), row.selectFirst(".micon img")?.absUrl("src")?.ifBlank { null })
    }

    fun board(html: String): BoardPage {
        val doc = document(html)
        val (page, pages) = paging(doc)
        val threads = doc.select(".threadlist li.list_top, .threadlist li.list").mapNotNull(::threadItem)
        return BoardPage(
            name = doc.selectFirst(".header h2")?.text().orEmpty(),
            sorts = filters(doc, "#dhnav_li a"),
            types = filters(doc, "#dhnavs_li a"),
            children = doc.select(".forumlist .sub-forum").flatMap(::boards).distinctBy { it.id },
            threads = threads.distinctBy { it.id },
            page = page,
            pages = pages,
        )
    }

    private fun filters(doc: Document, selector: String) =
        doc.select(selector).map { BoardFilter(it.text().trim(), it.absUrl("href")) }.filter { it.name.isNotBlank() }

    fun threadItem(row: Element): ThreadItem? {
        val links = row.select("a[href]").filter { threadId(it.attr("href")) != null }
        val id = links.firstOrNull()?.let { threadId(it.attr("href")) } ?: return null
        val heading = row.selectFirst(".threadlist_tit") ?: links.first()
        val title = heading.selectFirst("em")?.text()?.trim().orEmpty().ifBlank { heading.ownText().trim() }
        val badge = heading.selectFirst(".micon")?.text().orEmpty()
        return ThreadItem(
            id = id,
            title = title,
            pinned = row.hasClass("list_top"),
            // 网站模板里「投票」二字本身是乱码（ͶƱ）。
            badge = if (badge.any { it in 'Ͱ'..'Ͽ' }) "投票" else badge,
            author = row.selectFirst(".mmc")?.text().orEmpty(),
            avatar = row.selectFirst(".mimg img")?.absUrl("src")?.ifBlank { null },
            time = row.selectFirst(".mtime")?.text().orEmpty(),
            excerpt = row.selectFirst(".threadlist_mes")?.text()?.trim()?.removeSuffix("...")?.trim().orEmpty(),
            type = row.selectFirst(".threadlist_foot .mr")?.text()?.removePrefix("#").orEmpty(),
            views = row.selectFirst(".dm-eye-fill")?.parent()?.text().orEmpty(),
            replies = row.selectFirst(".dm-chat-s-fill")?.parent()?.text().orEmpty(),
            images = row.select("img").filter { it.closest(".threadlist_top, .micon") == null }
                .mapNotNull(::imageUrl).filter { "/smiley/" !in it }.distinct(),
        )
    }

    fun thread(html: String): ThreadPage {
        val doc = document(html)
        val (page, pages) = paging(doc)
        val heading = doc.selectFirst(".view_tit")
        val board = doc.selectFirst(".header h2 a")
        val stats = doc.selectFirst(".plc[id^=pid] .authi .mtime .y")?.select("em")
        return ThreadPage(
            title = heading?.ownText()?.trim().orEmpty().ifBlank { heading?.text().orEmpty() },
            type = heading?.selectFirst("em")?.text()?.trim('[', ']', ' ').orEmpty(),
            boardId = board?.let { query(it.attr("href"), "fid") }.orEmpty(),
            boardName = board?.text().orEmpty(),
            views = stats?.getOrNull(0)?.text().orEmpty(),
            replies = stats?.getOrNull(1)?.text().orEmpty(),
            posts = doc.select(".plc[id^=pid]").map(::post),
            page = page,
            pages = pages,
            ownerId = doc.selectFirst("#nav-more-menu a[href*=authorid=]")?.let { query(it.attr("href"), "authorid") },
        )
    }

    private fun post(row: Element): Post {
        val head = row.selectFirst(".authi .mtit")
        val author = head?.selectFirst(".z a")
        val blocks = row.selectFirst(".message")?.let(::blocks).orEmpty().toMutableList()
        // 未插入正文的附件图列在正文后面。
        val known = blocks.filterIsInstance<Block.Image>().map { it.url }.toMutableSet()
        row.select("img[id^=aimg_], .img_one img, .img_list img, .pattl img").filter { it.closest(".message") == null }
            .mapNotNull(::imageUrl).forEach { if (known.add(it)) blocks += Block.Image(it) }
        val rating = row.selectFirst("[id^=ratelog_] .post_box li")?.select("span.xi1")?.map { it.text() }.orEmpty()
        return Post(
            id = row.id().removePrefix("pid"),
            floor = head?.selectFirst(".y")?.text()?.replace("#", "")?.trim().orEmpty(),
            author = author?.text() ?: head?.selectFirst(".z")?.text().orEmpty().ifBlank { "匿名" },
            authorId = author?.let { query(it.attr("href"), "uid") }.orEmpty(),
            avatar = row.selectFirst(".avatar img")?.absUrl("src")?.ifBlank { null },
            time = row.selectFirst(".authi .mtime")?.ownText()?.trim().orEmpty(),
            blocks = blocks,
            comments = row.select("[id^=commentdetail_]").map {
                Comment(it.selectFirst(".mtit .z")?.text().orEmpty(), it.selectFirst(".mtxt")?.text().orEmpty(),
                    it.selectFirst(".mtime")?.ownText()?.trim()?.removePrefix("发表于")?.trim().orEmpty())
            },
            rating = if (rating.size >= 2) "${rating[0]} 人评分 · 积分 ${rating[1]}" else "",
            ratings = ratings(row.select("[id^=ratelog_] .post_box li")),
            canRate = row.selectFirst(".threadlist_foot a[href*='action=rate']") != null,
            canComment = row.selectFirst(".threadlist_foot a[href*='action=comment']") != null,
        )
    }

    private fun ratings(rows: List<Element>): List<Rating> = rows.mapNotNull { row ->
        val name = row.selectFirst("a[href*='mod=space']")?.text() ?: return@mapNotNull null
        val cells = row.children()
        Rating(name, cells.getOrNull(1)?.text().orEmpty().replace(" ", ""), cells.getOrNull(2)?.text().orEmpty())
    }

    private fun poll(node: Element): Block.Poll {
        val lines = node.select(".poll_txt").map { it.text().trim() }
        val title = lines.firstOrNull().orEmpty()
        val options = node.select(".poll_box p").mapNotNull { row ->
            val label = row.selectFirst("label") ?: return@mapNotNull null
            val result = row.selectFirst("em")?.text().orEmpty()
            PollOption(row.selectFirst("input[name^=pollanswers]")?.attr("value").orEmpty(), label.text().replaceFirst(Regex("^\\d+\\.\\s*"), ""),
                Regex("([\\d.]+)%").find(result)?.groupValues?.get(1)?.toFloatOrNull()?.div(100f),
                number(Regex("(\\d+)\\s*票").find(result)?.value), row.selectFirst("img")?.let(::imageUrl))
        }
        val open = node.selectFirst("input[name=pollsubmit]") != null && options.any { it.id.isNotBlank() }
        val notes = lines.drop(1).map { it.replace("距结束还有:", "还剩").trim() } + listOfNotNull("投票后才能看到结果".takeIf { "投票后结果可见" in title }) +
            node.select(".poll_box > span").map { it.text().trim() }
        return Block.Poll(options, open, if ("多选" in title) number(Regex("最多可选\\s*(\\d+)").find(title)?.value).coerceAtLeast(1) else 1,
            number(Regex("(\\d+)\\s*人参与").find(title)?.value), notes.filter { it.isNotBlank() })
    }

    /** 深度优先遍历正文，连续文字合并成一块，图片、引用、投票各自成块。 */
    fun blocks(message: Element): List<Block> {
        val out = mutableListOf<Block>()
        val spans = mutableListOf<Span>()

        fun flush() {
            val merged = mutableListOf<Span>()
            spans.forEach { span ->
                val last = merged.lastOrNull()
                if (last != null && span.smiley == null && last.copy(text = "") == span.copy(text = "")) merged[merged.lastIndex] = last.copy(text = last.text + span.text)
                else merged += span
            }
            spans.clear()
            while (merged.isNotEmpty() && merged.first().text.isBlank()) merged.removeAt(0)
            while (merged.isNotEmpty() && merged.last().text.isBlank()) merged.removeAt(merged.lastIndex)
            if (merged.isEmpty()) return
            merged[0] = merged[0].let { it.copy(text = it.text.trimStart('\n', ' ')) }
            merged[merged.lastIndex] = merged.last().let { it.copy(text = it.text.trimEnd()) }
            out += Block.Text(merged.map { it.copy(text = it.text.replace(Regex("\n{3,}"), "\n\n")) })
        }

        fun newline() { if (spans.isNotEmpty() && !spans.last().text.endsWith("\n")) spans += Span("\n") }

        fun walk(node: Node, style: Span) {
            if (node is TextNode) {
                // 源码换行只是排版，真正的换行来自 br。
                val text = node.wholeText.replace(Regex("[\\r\\n\\t]+"), "").replace(' ', ' ')
                if (text.isNotEmpty()) spans += style.copy(text = text)
                return
            }
            if (node !is Element) return
            fun children(next: Span) = node.childNodes().forEach { walk(it, next) }
            fun standalone(block: Block?) { flush(); if (block != null) out += block }
            val tag = node.normalName()
            when {
                tag in setOf("script", "style", "input", "button", "select") -> Unit
                // 防采集的隐藏乱码。
                node.hasClass("jammer") || node.attr("style").replace(" ", "").contains("display:none") -> Unit
                node.hasClass("quote") || tag == "blockquote" ->
                    standalone(Block.Quote(lines(node)).takeIf { it.text.isNotBlank() })
                node.hasClass("locked") && node.selectFirst("a[href*='action=reply']") != null -> standalone(Block.Locked(node.text()))
                node.hasClass("showcollapse_box") -> standalone(Block.Collapse(node.selectFirst(".showcollapse_title")?.text().orEmpty().ifBlank { "展开内容" },
                    node.selectFirst(".showcollapse_content")?.clone()?.apply { select(".showcollapse_gather").remove() }?.let(::blocks).orEmpty()))
                node.hasClass("blockcode") -> standalone(Block.Code(node.select("li").joinToString("\n") { it.wholeText().trimEnd() }
                    .ifBlank { node.selectFirst("div")?.text().orEmpty() }))
                tag in setOf("iframe", "video", "audio", "embed") -> {
                    val url = node.absUrl("src").ifBlank { node.selectFirst("source")?.absUrl("src").orEmpty() }
                    standalone(if (url.startsWith("http")) Block.Media(url) else null)
                }
                node.hasClass("locked") || node.hasClass("pstatus") -> standalone(Block.Notice(node.text()))
                node.hasClass("poll") -> standalone(poll(node))
                tag == "br" -> spans += Span("\n")
                tag == "img" -> imageUrl(node)?.let { url ->
                    if ("/smiley/" in url) spans += Span("\uFFFC", smiley = url) else standalone(Block.Image(url))
                }
                tag == "a" -> {
                    val url = node.absUrl("href")
                    children(if (url.isBlank() || "data/attachment" in url) style else style.copy(link = url))
                }
                tag in setOf("b", "strong") -> children(style.copy(bold = true))
                tag in setOf("i", "em") -> children(style.copy(italic = true))
                tag in setOf("s", "strike", "del") -> children(style.copy(strike = true))
                tag == "font" && node.hasAttr("color") -> children(style.copy(color = color(node.attr("color")) ?: style.color))
                tag in setOf("p", "div", "li", "tr", "table", "ul", "ol", "h1", "h2", "h3") -> {
                    newline(); children(style); newline()
                }
                tag == "td" -> { children(style); spans += Span("  ") }
                else -> children(style)
            }
        }
        message.childNodes().forEach { walk(it, Span("")) }
        flush()
        return out
    }

    fun lines(node: Element): String {
        val copy = node.clone()
        copy.select("br").forEach { it.replaceWith(TextNode("\u0001")) }
        return copy.text().split('\u0001').map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
    }

    /** 懒加载图片的真实地址在 zoomfile 或 file 里，src 只是占位图。 */
    private fun imageUrl(image: Element): String? = listOf("zoomfile", "file", "data-src", "src")
        .firstNotNullOfOrNull { name -> image.absUrl(name).takeIf { it.startsWith("http") && "/none.gif" !in it } }
        ?.takeIf { "static/image/common/" !in it && "static/image/filetype/" !in it }
        ?.replaceFirst(Regex("^http://(?=[^/]*yamibo\\.com)"), "https://")

    fun paging(doc: Document): Pair<Int, Int> {
        val bar = doc.selectFirst(".pg") ?: return 1 to 1
        val page = number(bar.selectFirst("strong")?.text()).coerceAtLeast(1)
        return page to maxOf(page, number(bar.selectFirst("label span[title]")?.attr("title")))
    }

    fun threadId(url: String): String? = when {
        "mod=viewthread" in url -> query(url, "tid")
        else -> Regex("thread-(\\d+)-").find(url)?.groupValues?.get(1)
    }

    fun query(url: String, name: String): String? =
        Regex("[?&;]$name=([^&#]+)").find(url)?.groupValues?.get(1)

    private fun number(text: String?): Int = text?.filter(Char::isDigit)?.toIntOrNull() ?: 0

    private val named = mapOf("red" to 0xFF0000, "green" to 0x008000, "blue" to 0x0000FF, "purple" to 0x800080,
        "orange" to 0xFFA500, "gray" to 0x808080, "grey" to 0x808080, "pink" to 0xFFC0CB, "magenta" to 0xFF00FF,
        "deeppink" to 0xFF1493, "hotpink" to 0xFF69B4, "darkorange" to 0xFF8C00, "royalblue" to 0x4169E1,
        "teal" to 0x008080, "navy" to 0x000080, "sienna" to 0xA0522D, "dimgray" to 0x696969, "lime" to 0x00FF00)

    private fun color(value: String): Int? {
        val text = value.trim().lowercase()
        return named[text] ?: text.removePrefix("#").takeIf { it.length == 6 }?.toIntOrNull(16)
    }
}
