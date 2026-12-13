package com.kiloxgo.kuri

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

/** 原文里的一个标签。用对象本身区分，两个写法相同的段落不会混在一起。 */
internal class Tag(val name: String, val open: String) {
    val block get() = name in blocks

    companion object {
        val blocks = setOf("p", "div", "blockquote", "center", "h1", "h2", "h3", "h4", "h5", "h6", "section", "article")
    }
}

/** 样式相同的一段文字。atom 是表情这类不能拆开的内容，显示成一个符号，保存时写回原样。 */
internal data class Run(val text: String, val stack: List<Tag> = emptyList(), val atom: String? = null)

internal enum class Style(val title: String, val tag: String, val names: Set<String>) {
    Bold("粗体", "strong", setOf("b", "strong")),
    Italic("斜体", "em", setOf("i", "em")),
    Underline("下划线", "u", setOf("u")),
    Strike("删除线", "s", setOf("s", "strike", "del")),
}

@Stable
internal sealed class Piece(val id: Int)

/** 一段连续的文字。runs 拼起来始终等于 value 里的文字。 */
internal class Words(id: Int, runs: List<Run> = emptyList()) : Piece(id) {
    var runs by mutableStateOf(runs)
    var value by mutableStateOf(TextFieldValue(runs.joinToString("") { it.text }))
    val text get() = value.text
}

/** 独占一行的图片；raw 表示表格、列表这类不在这里编辑的内容。 */
internal class Figure(id: Int, val html: String, val url: String?, val photo: Photo?, val raw: Boolean, val stack: List<Tag>,
    val glueBefore: Boolean = false, var glueAfter: Boolean = false) : Piece(id)

/**
 * 日志正文。论坛存的是 HTML，这里拆成文字和图片交替排列，首尾都是文字。
 * 没动过的标签原样保留，保存时再拼回去。
 */
@Stable
internal class Diary(private val changed: () -> Unit = {}) {
    val pieces = mutableStateListOf<Piece>()
    var focused by mutableStateOf<Words?>(null)
        private set
    var selected by mutableStateOf<Figure?>(null)
        private set
    /** 光标处切换了样式，还没输入文字。 */
    private var pending by mutableStateOf<List<Tag>?>(null)
    private var serial = 0

    val empty get() = pieces.all { it is Words && it.text.isBlank() }
    val photos get() = pieces.mapNotNull { (it as? Figure)?.photo }

    init { pieces += Words(serial++) }

    // ---- 读取 ----

    fun read(html: String, photo: (Int) -> Photo? = { null }) {
        val out = mutableListOf<Piece>()
        var runs = mutableListOf<Run>()
        // 图片后面的第一个换行属于图片这一行，不算进文字。
        var after = false
        fun lineStart() = runs.lastOrNull()?.text?.endsWith('\n') ?: true
        fun add(text: String, stack: List<Tag>, atom: String? = null) {
            if (text.isEmpty()) return
            if (after) (out.last() as Figure).glueAfter = true
            after = false
            runs.append(Run(text, stack, atom))
        }
        fun figure(stack: List<Tag>, html: String, url: String?, photo: Photo?, raw: Boolean) {
            val glue = after || runs.isNotEmpty() && !lineStart()
            if (runs.isNotEmpty() && !glue) runs = runs.slice(0, runs.sumOf { it.text.length } - 1).toMutableList()
            out += Words(serial++, runs)
            runs = mutableListOf()
            out += Figure(serial++, html, url, photo, raw, stack, glue)
            after = true
        }
        fun walk(node: Node, stack: List<Tag>) {
            val tag = node.nodeName()
            when {
                node is TextNode -> {
                    val blank = node.wholeText.all { it == ' ' || it == '\t' || it == '\r' || it == '\n' }
                    if (!(blank && (after || lineStart()))) add(node.wholeText.replace(Regex("[\r\n]+"), "").replace('\u00a0', ' ').replace(leftover, ""), stack)
                }
                node !is Element -> Unit
                tag == "br" -> if (after) after = false else runs.append(Run("\n", stack))
                tag == "img" && node.hasAttr("data-photo") -> node.attr("data-photo").toIntOrNull()?.let(photo)?.let { figure(stack, "", null, it, false) }
                tag == "img" && "static/image/smiley" in node.attr("src") -> add(Smile, stack, node.outerHtml().trim())
                tag == "img" -> figure(stack, node.outerHtml().trim(), node.absUrl("src").ifBlank { null }, null, false)
                tag in whole -> figure(stack, node.outerHtml().trim(), null, null, true)
                else -> {
                    val own = Tag(tag, node.shallowClone().outerHtml().trim().substringBeforeLast("</"))
                    if (own.block) {
                        after = false
                        if (!lineStart()) runs.append(Run("\n", stack))
                    }
                    node.childNodes().forEach { walk(it, stack + own) }
                    if (own.block) {
                        after = false
                        if (!lineStart()) runs.append(Run("\n", stack + own))
                    }
                }
            }
        }
        val document = Jsoup.parseBodyFragment(html, ForumHost)
        document.outputSettings().prettyPrint(false)
        document.body().childNodes().forEach { walk(it, emptyList()) }
        val length = runs.joinToString("") { it.text }.trimEnd('\n').length
        out += Words(serial++, runs.slice(0, length))
        pieces.clear()
        pieces += out
        focused = null
        selected = null
        pending = null
    }

    // ---- 写出 ----

    private class Line(val blocks: List<Tag>, val runs: List<Run>, val figure: Figure?, val glue: Boolean)

    private fun lines(): List<Line> {
        val out = mutableListOf<Line>()
        pieces.forEachIndexed { index, piece ->
            when (piece) {
                is Figure -> out += Line(piece.stack.filter { it.block }, emptyList(), piece, piece.glueBefore)
                is Words -> {
                    val source = if (index == pieces.lastIndex) piece.runs.slice(0, piece.text.trimEnd('\n').length) else piece.runs
                    if (source.isEmpty()) return@forEachIndexed
                    var glue = (pieces.getOrNull(index - 1) as? Figure)?.glueAfter == true
                    var line = mutableListOf<Run>()
                    var last = emptyList<Tag>()
                    fun flush(stack: List<Tag>) {
                        out += Line((line.firstOrNull()?.stack ?: stack).filter { it.block }, line, null, glue)
                        line = mutableListOf()
                        glue = false
                    }
                    source.forEach { run ->
                        run.text.split('\n').forEachIndexed { part, text ->
                            if (part > 0) flush(run.stack)
                            if (text.isNotEmpty()) line += run.copy(text = text)
                        }
                        last = run.stack
                    }
                    flush(last)
                }
            }
        }
        return out
    }

    /** picture 给出配图的写法，返回空表示跳过。 */
    fun write(picture: (Photo) -> String?): String {
        val html = StringBuilder()
        var open = emptyList<Tag>()
        fun to(stack: List<Tag>) {
            val same = open.zip(stack).takeWhile { it.first === it.second }.size
            open.drop(same).asReversed().forEach { html.append("</${it.name}>") }
            stack.drop(same).forEach { html.append(it.open) }
            open = stack
        }
        val all = lines()
        all.forEachIndexed { index, line ->
            fun full(run: Run) = if (run.stack.filter { it.block } == line.blocks) run.stack else line.blocks + run.stack.filter { !it.block }
            val first = line.runs.firstOrNull()?.let(::full) ?: line.figure?.stack ?: line.blocks
            val previous = all.getOrNull(index - 1)
            if (previous != null && previous.blocks == line.blocks && !line.glue) {
                to(open.zip(first).takeWhile { it.first === it.second }.map { it.first })
                html.append("<br />")
            }
            if (line.figure != null) {
                val code = line.figure.photo?.let(picture) ?: line.figure.html
                if (code.isNotEmpty()) { to(line.figure.stack); html.append(code) }
            } else if (line.runs.isEmpty()) {
                // 段落边界会吃掉空行，补一个换行撑住。
                if (all.getOrNull(index + 1)?.blocks != line.blocks) { to(line.blocks); html.append("<br />") }
            } else line.runs.forEachIndexed { at, run ->
                to(full(run))
                html.append(run.atom ?: escape(run.text, at == 0))
            }
        }
        to(emptyList())
        return html.toString()
    }

    /** 草稿里的配图只记编号，图片本身由 PhotoTray 保存。 */
    fun draft() = write { "<img data-photo=\"${it.number}\">" }

    private fun escape(text: String, start: Boolean): String {
        val html = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("  ", "&nbsp; ")
        return if (start && html.startsWith(' ')) "&nbsp;" + html.drop(1) else html
    }

    // ---- 编辑 ----

    fun focus(words: Words) {
        if (focused !== words) pending = null
        focused = words
        selected = null
    }

    fun edit(words: Words, next: TextFieldValue) {
        val old = words.text
        val text = next.text
        if (old == text) {
            if (next.selection != words.value.selection) { pending = null; selected = null }
            words.value = plain(next)
            return
        }
        var head = old.commonPrefixWith(text).length
        if (head > 0 && old[head - 1].isHighSurrogate()) head--
        var tail = old.substring(head).commonSuffixWith(text.substring(head)).length
        if (tail > 0 && old[old.length - tail].isLowSurrogate()) tail--
        val inserted = text.substring(head, text.length - tail)
        val runs = words.runs.slice(0, head).toMutableList()
        if (inserted.isNotEmpty()) {
            runs.append(Run(inserted, pending ?: words.stackAt(head)))
            pending = null
        }
        words.runs.slice(old.length - tail, old.length).forEach { runs.append(it) }
        words.runs = runs
        words.value = plain(next)
        selected = null
        changed()
    }

    private fun plain(value: TextFieldValue) = TextFieldValue(AnnotatedString(value.text), value.selection, value.composition)

    /** 光标处新输入的文字用什么样式。 */
    private fun Words.stackAt(at: Int): List<Tag> {
        val before = runs.at(at - 1)
        val next = runs.at(at)
        if (before == null) return next?.stack.orEmpty().filter { it.name != "a" }
        if (text[at - 1] == '\n' && next != null && text[at] != '\n') return next.stack.filter { it.name != "a" }
        // 在链接末尾接着写，不再算链接。
        return before.stack.filter { tag -> tag.name != "a" || next?.stack?.any { it === tag } == true }
    }

    fun active(style: Style): Boolean {
        val words = focused ?: return false
        val range = words.value.selection
        if (range.collapsed) return (pending ?: words.stackAt(range.min)).any { it.name in style.names }
        return words.runs.slice(range.min, range.max).let { runs -> runs.isNotEmpty() && runs.all { run -> run.stack.any { it.name in style.names } } }
    }

    fun toggle(style: Style) {
        val words = focused ?: return
        val range = words.value.selection
        val remove = active(style)
        val tag = Tag(style.tag, "<${style.tag}>")
        fun change(stack: List<Tag>) = if (remove) stack.filter { it.name !in style.names } else if (stack.any { it.name in style.names }) stack else stack + tag
        if (range.collapsed) {
            pending = change(pending ?: words.stackAt(range.min))
            return
        }
        val runs = words.runs.slice(0, range.min).toMutableList()
        words.runs.slice(range.min, range.max).forEach { runs.append(it.copy(stack = change(it.stack))) }
        words.runs.slice(range.max, words.text.length).forEach { runs.append(it) }
        words.runs = runs
        changed()
    }

    /** 在光标处插入图片，光标移到图片后面。 */
    fun insert(photos: List<Photo>) {
        if (photos.isEmpty()) return
        val words = focused?.takeIf { it in pieces } ?: pieces.last() as Words
        val at = if (focused === words) words.value.selection.max else words.text.length
        val stack = (words.runs.at(at - 1) ?: words.runs.at(at))?.stack.orEmpty().filter { it.block }
        val before = words.text.substring(0, at).removeSuffix("\n").length
        val after = if (words.text.startsWith("\n", at)) at + 1 else at
        val index = pieces.indexOf(words)
        val fresh = mutableListOf<Piece>(Words(serial++, words.runs.slice(0, before)))
        photos.forEachIndexed { order, photo ->
            if (order > 0) fresh += Words(serial++)
            fresh += Figure(serial++, "", null, photo, false, stack)
        }
        val rest = Words(serial++, words.runs.slice(after, words.text.length))
        fresh += rest
        pieces.removeAt(index)
        pieces.addAll(index, fresh)
        rest.value = rest.value.copy(selection = TextRange.Zero)
        focus(rest)
        changed()
    }

    fun select(figure: Figure) { selected = if (selected === figure) null else figure }

    /** 在图片后面的行首退格：先选中图片，再退一次才删除。返回被删掉的图片。 */
    fun backspace(words: Words): Figure? {
        val figure = pieces.getOrNull(pieces.indexOf(words) - 1) as? Figure ?: return null
        if (selected !== figure) { selected = figure; return null }
        remove(figure)
        return figure
    }

    fun remove(figure: Figure) {
        val index = pieces.indexOf(figure)
        if (index < 1) return
        val before = pieces[index - 1] as Words
        val after = pieces[index + 1] as Words
        val runs = before.runs.toMutableList()
        if (before.text.isNotEmpty() && after.text.isNotEmpty()) runs.append(Run("\n", before.runs.last().stack))
        after.runs.forEach { runs.append(it) }
        val merged = Words(serial++, runs)
        merged.value = merged.value.copy(selection = TextRange(before.text.length))
        repeat(3) { pieces.removeAt(index - 1) }
        pieces.add(index - 1, merged)
        focus(merged)
        changed()
    }

    companion object {
        const val Smile = "🙂"
        private val whole = setOf("table", "iframe", "video", "audio", "embed", "object", "hr", "ul", "ol", "pre")

        /** 0.1.0 会把这样的记号误存进正文，读到时去掉。 */
        val leftover = Regex("\\[/?(?:段落|粗体|斜体|下划线|删除线|链接|引用|样式|原样|原图)\\d+]")

        /** 0.1.0 的草稿是带记号的纯文字。 */
        fun upgrade(text: String): String = text.replace(leftover, "").let(SpaceParser::toHtml)
            .replace(Regex("\\[图(\\d+)]")) { "<img data-photo=\"${it.groupValues[1]}\">" }
    }
}

/** 取第 index 个字所在的一段。 */
private fun List<Run>.at(index: Int): Run? {
    if (index < 0) return null
    var start = 0
    for (run in this) { start += run.text.length; if (index < start) return run }
    return null
}

private fun List<Run>.slice(from: Int, to: Int): List<Run> {
    var start = 0
    return mapNotNull { run ->
        val begin = (from - start).coerceIn(0, run.text.length)
        val end = (to - start).coerceIn(0, run.text.length)
        start += run.text.length
        if (end <= begin) null else if (end - begin == run.text.length) run else Run(run.text.substring(begin, end), run.stack)
    }
}

private fun MutableList<Run>.append(run: Run) {
    val last = lastOrNull()
    if (last != null && last.atom == null && run.atom == null && last.stack == run.stack) set(lastIndex, last.copy(text = last.text + run.text)) else add(run)
}

/** 写日志和改日志。 */
internal class EditorModel(val id: String?, private val store: KuriStore, scope: kotlinx.coroutines.CoroutineScope) : PageModel(scope) {
    var ready by mutableStateOf(false)
        private set
    var title by mutableStateOf("")
        private set
    var kinds by mutableStateOf<List<Choice>>(emptyList())
        private set
    var kind by mutableStateOf("0")
    var privacy by mutableStateOf("0")
    var feed by mutableStateOf(true)
    /** 论坛上的内容。改回原样就不留草稿，以后打开仍以论坛为准。 */
    private var start = ""
    private var startTitle = ""
    private val key = "blog:${id ?: "new"}"
    val tray = PhotoTray(key, store, scope, Forum.blogFormUrl(null), 1080) { ticket, picture ->
        Forum.uploadPicture(ticket, picture).let { done ->
            Images.put(done.second, postWidth, picture.preview)
            UploadParser.inBlog(done)
        }
    }
    val diary: Diary = Diary { text().let { store.saveDraft("$key:html", if (it == start) "" else it) } }
    private fun text(): String = diary.draft()

    fun load() = launch { show(Forum.blogForm(id)) }

    fun show(form: SiteForm) {
        val original = form["message"].orEmpty()
        val old = store.draft("$key:body")
        diary.read(original)
        start = text()
        startTitle = form["subject"].orEmpty()
        diary.read(when {
            store.draft("$key:html").isNotBlank() -> store.draft("$key:html")
            // 旧草稿里带着原文记号的已经还原不了，用论坛上的原文。
            old.isNotBlank() && (id == null || !Diary.leftover.containsMatchIn(old)) -> Diary.upgrade(old)
            else -> original
        }) { number -> tray.photos.firstOrNull { it.number == number } }
        title = store.draft("$key:title").ifBlank { startTitle }
        kinds = form.choices["classid"].orEmpty().filter { it.value.all(Char::isDigit) }
            .map { if (it.value == "0") it.copy(name = "不分类") else it }
        kind = form["classid"] ?: "0"
        privacy = form["friend"] ?: "0"
        feed = form["makefeed"] != null
        ready = true
    }

    fun editTitle(value: String) { title = value; store.saveDraft("$key:title", if (value == startTitle) "" else value) }

    fun addPhotos(context: Context, uris: List<Uri>) = diary.insert(tray.add(context, uris))

    fun remove(figure: Figure) { diary.remove(figure); forget(figure) }
    fun backspace(words: Words) { diary.backspace(words)?.let(::forget) }
    private fun forget(figure: Figure) { figure.photo?.let(tray::remove) }

    private val used get() = diary.photos
    val waiting get() = used.any { it.done == null && it.error == null }
    val valid get() = title.isNotBlank() && !diary.empty && used.all { it.done != null }

    /** 正文和随图片提交的表单项。 */
    fun content(): Pair<String, Map<String, String>> =
        diary.write { it.done?.code } to used.mapNotNull { it.done?.fields }.fold(emptyMap()) { all, next -> all + next }

    fun publish(done: () -> Unit) {
        if (loading || !valid) return
        launch {
            val (html, pictures) = content()
            Forum.send(Forum.blogFormUrl(id), "input[name=blogsubmit]", pictures + mapOf("subject" to title.trim(), "message" to html,
                "classid" to kind, "friend" to privacy, "makefeed" to if (feed) "1" else null))
            listOf("title", "body", "html").forEach { store.saveDraft("$key:$it", "") }
            tray.clear()
            done()
        }
    }
}
