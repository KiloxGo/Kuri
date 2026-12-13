package com.kiloxgo.kuri

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.miglasskit.MiGlassSupport
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors

/** 看过或收藏的帖子，连同读到的位置。 */
internal data class ThreadRecord(
    val id: String,
    val title: String,
    val author: String = "",
    val board: String = "",
    val page: Int = 1,
    val pages: Int = 1,
    val post: String = "",
    val floor: String = "",
    val readAt: Long = 0,
)

internal enum class ThemeMode(val title: String) { System("跟随系统"), Light("浅色"), Dark("深色") }

/** 书架、浏览记录和设置。都放在 Compose 状态里，界面随修改自动刷新。 */
internal class KuriStore(context: Context) {
    private val prefs = context.getSharedPreferences("kuri", Context.MODE_PRIVATE)

    var shelf by mutableStateOf(read("shelf"))
        private set
    var history by mutableStateOf(read("history"))
        private set
    var theme by mutableStateOf(ThemeMode.entries.getOrElse(prefs.getInt("theme", 0)) { ThemeMode.System })
        private set
    var fontSize by mutableIntStateOf(prefs.getInt("font-size", 16).coerceIn(14, 22))
        private set
    private var wantsGlass by mutableStateOf(prefs.getBoolean("glass", true))
    /** 系统没有原生柔光材质时始终为 false。 */
    val glass get() = wantsGlass && MiGlassSupport.available

    fun updateTheme(value: ThemeMode) { theme = value; prefs.edit().putInt("theme", value.ordinal).apply() }
    fun updateFontSize(value: Int) { fontSize = value.coerceIn(14, 22); prefs.edit().putInt("font-size", fontSize).apply() }
    fun updateGlass(value: Boolean) { wantsGlass = value; prefs.edit().putBoolean("glass", value).apply() }

    var comicPaged by mutableStateOf(prefs.getBoolean("comic-paged", true))
        private set
    var comicRtl by mutableStateOf(prefs.getBoolean("comic-rtl", true))
        private set
    var comicTapRight by mutableStateOf(prefs.getBoolean("comic-tap-right", false))
        private set
    var comicWidth by mutableIntStateOf(prefs.getInt("comic-width", 0).coerceIn(0, 2))
        private set

    fun updateComic(paged: Boolean = comicPaged, rtl: Boolean = comicRtl, tapRight: Boolean = comicTapRight, width: Int = comicWidth) {
        comicPaged = paged; comicRtl = rtl; comicTapRight = tapRight; comicWidth = width
        prefs.edit().putBoolean("comic-paged", paged).putBoolean("comic-rtl", rtl).putBoolean("comic-tap-right", tapRight).putInt("comic-width", width).apply()
    }

    var paper by mutableStateOf(Paper.entries.getOrElse(prefs.getInt("novel-paper", 0)) { Paper.Cream })
        private set
    var novelSize by mutableIntStateOf(prefs.getInt("novel-size", 19).coerceIn(14, 30))
        private set
    var novelSpacing by mutableFloatStateOf(prefs.getFloat("novel-spacing", 1.85f))
        private set
    var novelSerif by mutableStateOf(prefs.getBoolean("novel-serif", true))
        private set
    var novelPaged by mutableStateOf(prefs.getBoolean("novel-paged", true))
        private set

    fun updateNovel(paper: Paper = this.paper, size: Int = novelSize, spacing: Float = novelSpacing, serif: Boolean = novelSerif, paged: Boolean = novelPaged) {
        this.paper = paper; novelSize = size.coerceIn(14, 30); novelSpacing = spacing; novelSerif = serif; novelPaged = paged
        prefs.edit().putInt("novel-paper", paper.ordinal).putInt("novel-size", novelSize).putFloat("novel-spacing", spacing)
            .putBoolean("novel-serif", serif).putBoolean("novel-paged", paged).apply()
    }

    private val writer = Executors.newSingleThreadExecutor()

    /** 阅读模式读到哪里，按帖子编号存，保留最近 300 个。 */
    private val places = LinkedHashMap<String, Place>().apply {
        runCatching {
            val all = JSONArray(prefs.getString("places", "[]"))
            repeat(all.length()) { index -> all.getJSONObject(index).let {
                put(it.getString("id"), Place(it.optInt("page", 1), it.optString("post"), it.optInt("item"), it.optInt("at"), it.optString("label")))
            } }
        }
    }
    fun placeOf(id: String): Place? = places[id]
    fun savePlace(id: String, place: Place) {
        if (places[id] == place) return
        places.remove(id)
        places[id] = place
        while (places.size > 300) places.remove(places.keys.first())
        val now = places.toList()
        // 每翻一页都会存，放到后台写，不占动画的时间。
        writer.execute {
            val all = JSONArray()
            now.forEach { (key, it) -> all.put(JSONObject().put("id", key).put("page", it.page).put("post", it.post).put("item", it.item).put("at", it.at).put("label", it.label)) }
            prefs.edit().putString("places", all.toString()).apply()
        }
    }

    /** 读过的作品用帖子里的第一张图当封面。同一部作品的不同话共用。 */
    private val covers = mutableStateMapOf<String, String>().apply {
        runCatching { JSONObject(prefs.getString("covers", "{}")!!).let { all -> all.keys().forEach { put(it, all.getString(it)) } } }
    }
    fun coverOf(work: Work): String? = covers[work.name]
    fun saveCover(work: Work, url: String) = saveCovers(listOf(work to url))
    fun saveCovers(found: List<Pair<Work, String>>) {
        val fresh = found.filter { it.first.name !in covers }
        if (fresh.isEmpty() || covers.size >= 3000) return
        fresh.forEach { (work, url) -> covers[work.name] = url }
        prefs.edit().putString("covers", JSONObject(covers.toMap()).toString()).apply()
    }

    /** 没发出去的文字。发表成功后删除。 */
    fun draft(key: String): String = prefs.getString("draft:$key", "").orEmpty()
    fun saveDraft(key: String, text: String) {
        prefs.edit().apply { if (text.isBlank()) remove("draft:$key") else putString("draft:$key", text) }.apply()
    }

    fun onShelf(id: String) = shelf.any { it.id == id }
    fun recordOf(id: String) = history.find { it.id == id } ?: shelf.find { it.id == id }

    fun toggleShelf(record: ThreadRecord) {
        shelf = if (onShelf(record.id)) shelf.filter { it.id != record.id } else listOf(record) + shelf
        write("shelf", shelf)
    }

    /** 更新阅读位置；书架保持原有顺序。 */
    fun remember(record: ThreadRecord) {
        history = (listOf(record) + history.filter { it.id != record.id }).take(300)
        write("history", history)
        if (onShelf(record.id)) {
            shelf = shelf.map { if (it.id == record.id) record else it }
            write("shelf", shelf)
        }
    }

    /** 首页头图对应的帖子标题，取过一次就记住。 */
    fun bannerTitle(link: String): String? = prefs.getString("banner:$link", null)
    fun saveBannerTitle(link: String, title: String) = prefs.edit().putString("banner:$link", title).apply()

    fun clearHistory() { history = emptyList(); write("history", history) }

    private fun read(key: String): List<ThreadRecord> = runCatching {
        val array = JSONArray(prefs.getString(key, "[]"))
        List(array.length()) { index ->
            val item = array.getJSONObject(index)
            ThreadRecord(item.getString("id"), item.getString("title"), item.optString("author"), item.optString("board"),
                item.optInt("page", 1), item.optInt("pages", 1), item.optString("post"), item.optString("floor"),
                item.optLong("readAt"))
        }
    }.getOrDefault(emptyList())

    private fun write(key: String, records: List<ThreadRecord>) {
        val array = JSONArray()
        records.forEach {
            array.put(JSONObject().put("id", it.id).put("title", it.title).put("author", it.author).put("board", it.board)
                .put("page", it.page).put("pages", it.pages).put("post", it.post).put("floor", it.floor).put("readAt", it.readAt))
        }
        prefs.edit().putString(key, array.toString()).apply()
    }
}
