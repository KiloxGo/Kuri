package com.kiloxgo.kuri

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope

/** 阅读模式里的位置：「只看楼主」的第几页、哪一层、第几张图或第几段、段内第几个字。 */
internal data class Place(val page: Int = 1, val post: String = "", val item: Int = 0, val at: Int = 0, val label: String = "")

/** 楼主的一层就是一章。 */
internal class Section(val post: Post, val page: Int) {
    val id get() = post.id
    val images: List<String> = post.blocks.flat.filterIsInstance<Block.Image>().map { it.url }
    val title: String
    /** 小说正文按段拆开，滚动和分页都以段为单位。 */
    val paragraphs: List<Block>

    init {
        val all = post.blocks.flat.flatMap { block ->
            when (block) {
                is Block.Text -> paragraphs(block)
                is Block.Quote -> listOf(Block.Text(listOf(Span(block.text))))
                is Block.Image -> listOf(block)
                else -> emptyList()
            }
        }
        val head = (all.firstOrNull() as? Block.Text)?.plain().orEmpty()
        val named = head.length in 1..40 && all.size > 1
        title = if (named) head else "第 ${post.floor} 楼"
        paragraphs = if (named) all.drop(1) else all
    }

    companion object {
        fun lengthOf(post: Post) = post.blocks.flat.filterIsInstance<Block.Text>().sumOf { text -> text.spans.sumOf { it.text.length } }
    }
}

internal fun Block.Text.plain() = spans.filter { it.smiley == null }.joinToString("") { it.text }

/** 截取一段文字，保留样式。 */
internal fun Block.Text.slice(from: Int, to: Int): Block.Text {
    var start = 0
    return Block.Text(spans.mapNotNull { span ->
        val begin = (from - start).coerceIn(0, span.text.length)
        val end = (to - start).coerceIn(0, span.text.length)
        start += span.text.length
        if (end > begin) span.copy(text = span.text.substring(begin, end)) else null
    })
}

internal fun paragraphs(block: Block.Text): List<Block.Text> {
    val text = Block.Text(block.spans.filter { it.smiley == null })
    val plain = text.plain()
    val out = mutableListOf<Block.Text>()
    var start = 0
    while (start <= plain.length) {
        val end = plain.indexOf('\n', start).let { if (it < 0) plain.length else it }
        var from = start
        var to = end
        // 段首空格各家写法不同，统一去掉，由排版缩进。
        while (from < to && (plain[from].isWhitespace() || plain[from] == '　')) from++
        while (to > from && (plain[to - 1].isWhitespace() || plain[to - 1] == '　')) to--
        if (to > from) out += text.slice(from, to)
        start = end + 1
    }
    return out
}

/** 阅读模式只取楼主的楼层，跳过讨论。 */
internal class ReaderModel(val id: String, val title: String, val owner: String, val comic: Boolean, scope: CoroutineScope) : PageModel(scope) {
    var sections by mutableStateOf<List<Section>>(emptyList())
        private set
    var pages by mutableStateOf(1)
        private set
    var firstPage by mutableStateOf(1)
        private set
    var lastPage by mutableStateOf(0)
        private set
    /** 每次整体换位置时加一，界面据此重新定位。 */
    var jump by mutableStateOf(0)
        private set
    var place by mutableStateOf(Place())
    val hasMore get() = lastPage < pages

    /** 帖子页已经加载好的楼层先拿来显示，不用等网络。 */
    fun seed(posts: List<Post>) { if (sections.isEmpty()) sections = pick(posts, 1) }

    fun start(from: Place) {
        place = from
        if (comic) launch {
            // 漫画从头编页码，补齐到上次读到的那一页。
            var all = emptyList<Section>()
            var page = 0
            do {
                val data = Forum.thread(id, page + 1, owner)
                page++
                pages = data.pages
                all = (all + pick(data.posts, page)).distinctBy { it.id }
            } while (page < minOf(from.page, pages))
            lastPage = page
            if (all.map { it.id } != sections.map { it.id }) sections = all
            if (from.page > 1) jump++
        } else open(from.page)
    }

    /** local 表示目标章节已经在内存里，只换位置。 */
    fun open(page: Int, at: Place? = null, local: Boolean = false) {
        if (at != null) place = at
        if (local) jump++ else load(page)
    }

    private fun load(page: Int) = launch {
        val data = Forum.thread(id, page, owner)
        show(data)
        jump++
    }

    fun show(data: ThreadPage) {
        pages = data.pages
        firstPage = data.page
        lastPage = data.page
        sections = pick(data.posts, data.page)
        if (sections.none { it.id == place.post }) place = Place(data.page, sections.firstOrNull()?.id.orEmpty())
    }

    fun more() {
        if (loading || lastPage == 0 || !hasMore) return
        launch {
            val data = Forum.thread(id, lastPage + 1, owner)
            lastPage++
            pages = data.pages
            sections = (sections + pick(data.posts, lastPage)).distinctBy { it.id }
        }
    }

    fun previous() {
        if (loading || problem != null || firstPage <= 1) return
        launch {
            val data = Forum.thread(id, firstPage - 1, owner)
            firstPage--
            sections = (pick(data.posts, firstPage) + sections).distinctBy { it.id }
        }
    }

    private fun pick(posts: List<Post>, page: Int): List<Section> {
        val own = posts.filter { it.authorId == owner }
        if (comic) return own.filter { post -> post.blocks.flat.any { it is Block.Image } }.map { Section(it, page) }
        // 楼主的短回复是聊天，不算章节。全是短的就都留下。
        val long = own.filter { Section.lengthOf(it) >= 200 }
        return long.ifEmpty { own }.map { Section(it, page) }
    }
}

/** 通用的分页列表：网站收藏、积分、相册、私信。url 可以切换，例如收入和支出。 */
internal class Paged<H, E>(val head: H, val entries: List<E>, val pages: Int)

internal class PagedModel<H, E>(val title: String, url: String, scope: CoroutineScope, private val id: (E) -> Any,
    private val fetch: suspend (String, Int) -> Paged<H, E>) : PageModel(scope) {
    var url by mutableStateOf(url)
        private set
    var head by mutableStateOf<H?>(null)
        private set
    var entries by mutableStateOf<List<E>>(emptyList())
        private set
    private var page = 0
    private var pages = 1
    val list = androidx.compose.foundation.lazy.LazyListState()
    val hasMore get() = page < pages

    fun refresh() = launch { show(fetch(url, 1)) }

    fun show(data: Paged<H, E>) {
        head = data.head
        entries = data.entries
        page = 1
        pages = data.pages
    }

    fun more() {
        if (loading || page == 0 || !hasMore) return
        launch {
            val next = fetch(url, page + 1)
            page++
            pages = next.pages
            entries = (entries + next.entries).distinctBy(id)
        }
    }

    fun retry() = if (page == 0) refresh() else more()

    fun select(value: String) {
        url = value
        entries = emptyList()
        page = 0
        refresh()
    }
}

/** 和一个人的私信往来。论坛把最新的排在最后一页，往上翻加载更早的。 */
internal class ChatModel(val uid: String, val name: String, scope: CoroutineScope) : PageModel(scope) {
    var data by mutableStateOf<Conversation?>(null)
        private set
    val hasEarlier get() = (data?.page ?: 1) > 1

    fun refresh() = launch { data = Forum.conversation(uid, 0) }
    fun show(value: Conversation) { data = value }

    fun earlier() {
        val now = data ?: return
        if (loading || !hasEarlier) return
        launch {
            val before = Forum.conversation(uid, now.page - 1)
            data = now.copy(messages = (before.messages + now.messages).distinctBy { it.id }, page = now.page - 1)
        }
    }
}

/** 编辑资料：表单由论坛给出，改过的值才覆盖。 */
internal class ProfileEditModel(scope: CoroutineScope) : PageModel(scope) {
    var items by mutableStateOf<List<FormItem>?>(null)
        private set
    private var original = emptyMap<String, String>()
    var changes by mutableStateOf<Map<String, String>>(emptyMap())
        private set

    fun load() = launch { val (form, rows) = Forum.profileForm(); show(form, rows) }

    fun show(form: SiteForm, rows: List<FormItem>) {
        original = form.fields.toMap()
        items = rows
    }

    /** 地区的五级一起改，没选到的级别清空。 */
    fun setRegion(prefix: String, names: List<String>) {
        changes = changes + DistrictParser.levels.mapIndexed { index, level -> prefix + level to names.getOrElse(index) { "" } }
    }

    /** 刚选的地区；没有改过时为空。 */
    fun region(prefix: String): String? =
        if ("${prefix}country" !in changes) null else DistrictParser.levels.mapNotNull { changes[prefix + it]?.ifBlank { null } }.joinToString(" ")

    fun value(name: String) = changes[name] ?: original[name].orEmpty()
    fun set(name: String, value: String) { changes = changes + (name to value) }

    fun save(done: () -> Unit) {
        if (loading) return
        launch { Forum.send(Forum.profileFormUrl, "input[name=profilesubmit]", changes); done() }
    }
}

/** 发新帖。 */
internal class ComposeModel(val board: Board, private val store: KuriStore, scope: CoroutineScope) : PageModel(scope) {
    var types by mutableStateOf<List<Choice>?>(null)
        private set
    var type by mutableStateOf("0")
    private val key = "thread:${board.id}"
    var title by mutableStateOf(store.draft("$key:title"))
        private set
    var body by mutableStateOf(store.draft("$key:body"))
        private set

    private val url = "${ForumHost}forum.php?mod=post&action=newthread&fid=${board.id}&mobile=2"

    val tray = PhotoTray(key, store, scope, url, send = Forum::attach)

    /** 附带的投票。 */
    var polling by mutableStateOf(store.draft("$key:poll").isNotBlank())
        private set
    val options = androidx.compose.runtime.mutableStateListOf<String>().apply { addAll(store.draft("$key:poll").split('\n').let { if (it.size < 2) listOf("", "") else it }) }
    var limit by mutableStateOf(1)
    var days by mutableStateOf("")
    var secret by mutableStateOf(false)
    var overt by mutableStateOf(false)
    val choices get() = options.map { it.trim() }.filter { it.isNotEmpty() }

    fun togglePoll(value: Boolean) { polling = value; savePoll() }
    fun editOption(index: Int, value: String) { options[index] = value.replace("\n", " "); savePoll() }
    fun addOption() { options += ""; savePoll() }
    fun removeOption(index: Int) { options.removeAt(index); limit = limit.coerceAtMost(choices.size.coerceAtLeast(1)); savePoll() }
    private fun savePoll() = store.saveDraft("$key:poll", if (polling) options.joinToString("\n").ifBlank { "\n " } else "")

    fun pollFields(): Map<String, String?> = mapOf("maxchoices" to "${limit.coerceIn(1, choices.size.coerceAtLeast(1))}", "expiration" to days.filter(Char::isDigit),
        "visibilitypoll" to "1".takeIf { secret }, "overt" to "1".takeIf { overt })

    fun load() = launch { show(Forum.form(url, "input[name=topicsubmit]")) }
    fun show(form: SiteForm) { types = form.choices["typeid"].orEmpty().filter { it.value != "0" && it.value.isNotBlank() } }

    fun editTitle(value: String) { title = value; store.saveDraft("$key:title", value) }
    fun editBody(value: String) { body = value; store.saveDraft("$key:body", value) }

    fun publish(done: () -> Unit) {
        if (loading) return
        launch {
            val (text, pictures) = tray.finish(body.trim(), "\n")
            Forum.send(if (polling) "$url&special=1" else url, "input[name=topicsubmit]", pictures + (if (polling) pollFields() else emptyMap()) + mapOf("subject" to title.trim(), "message" to text) +
                if (types.isNullOrEmpty()) emptyMap() else mapOf("typeid" to type), if (polling) choices.map { "polloption[]" to it } else emptyList())
            store.saveDraft("$key:title", "")
            store.saveDraft("$key:body", "")
            store.saveDraft("$key:poll", "")
            tray.clear()
            done()
        }
    }
}
