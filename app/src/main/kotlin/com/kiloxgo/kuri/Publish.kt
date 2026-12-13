package com.kiloxgo.kuri

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import java.io.ByteArrayOutputStream
import java.io.IOException

/** 准备好上传的图片。 */
internal class Picture(val bytes: ByteArray, val name: String, val type: String, val preview: Bitmap)

/** 传图要带的身份校验，由论坛的发表页面给出。 */
internal data class Ticket(val uid: String, val hash: String)

/** 已传好的图。code 是发表时写进正文的内容，fields 是要一起提交的表单项。 */
internal data class Uploaded(val code: String, val fields: Map<String, String>)

internal object Pictures {
    /** 论坛单张上限 5 MB。 */
    private const val limit = 5120 * 1024

    fun decode(context: Context, uri: Uri, longest: Int): Bitmap = try {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val side = maxOf(info.size.width, info.size.height)
            if (side > longest) decoder.setTargetSize((info.size.width * longest.toLong() / side).toInt().coerceAtLeast(1),
                (info.size.height * longest.toLong() / side).toInt().coerceAtLeast(1))
        }
    } catch (error: Exception) {
        throw IOException("这张图片打不开", error)
    }

    /** 重新编码成 JPEG，顺便去掉照片里的拍摄地点等信息。动图保持原样。 */
    suspend fun read(context: Context, uri: Uri): Picture = withContext(Dispatchers.IO) {
        if (context.contentResolver.getType(uri) == "image/gif") {
            val bytes = try {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            } catch (error: Exception) {
                throw IOException("这张图片打不开", error)
            } ?: throw IOException("这张图片打不开")
            if (bytes.size > limit) throw IOException("动图不能超过 5 MB")
            return@withContext Picture(bytes, "image.gif", "image/gif", decode(context, uri, 240))
        }
        val full = decode(context, uri, 4096)
        var quality = 92
        var bytes = jpeg(full, quality)
        while (bytes.size > limit && quality > 40) { quality -= 12; bytes = jpeg(full, quality) }
        if (bytes.size > limit) throw IOException("图片太大，论坛不接受")
        val scale = 240f / maxOf(full.width, full.height, 240)
        Picture(bytes, "image.jpg", "image/jpeg",
            Bitmap.createScaledBitmap(full, (full.width * scale).toInt().coerceAtLeast(1), (full.height * scale).toInt().coerceAtLeast(1), true))
    }

    /** JPEG 没有透明，先垫一层白底。 */
    fun jpeg(source: Bitmap, quality: Int): ByteArray {
        val flat = if (!source.hasAlpha()) source else Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888).also {
            Canvas(it).apply { drawColor(android.graphics.Color.WHITE); drawBitmap(source, 0f, 0f, null) }
        }
        return ByteArrayOutputStream().also { flat.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()
    }
}

/** 解析传图接口的返回。 */
internal object UploadParser {
    private val pass = Regex("""uid["']?\s*:\s*["']?(\d+)["']?\s*,\s*["']?hash["']?\s*:\s*["']([0-9a-zA-Z]+)["']""")
    private val reasons = mapOf(1 to "不支持这种图片格式", 2 to "图片太大，论坛不接受", 3 to "图片超过了你所在用户组的上限", 4 to "不支持这种图片格式",
        5 to "图片太大，论坛不接受", 6 to "今天能传的附件已经用完了", 7 to "只能传图片", 8 to "论坛没能保存这张图片", 9 to "论坛没有收到图片",
        10 to "论坛拒绝了这次上传", 11 to "今天能传的附件大小已经用完了", 12 to "文件名里有敏感词", 13 to "图片分辨率太高")

    fun ticket(html: String): Ticket = pass.find(html)?.let { Ticket(it.groupValues[1], it.groupValues[2]) }
        ?: throw ForumNotice("你所在的用户组不能在这里传图")

    /** 形如 DISCUZUPLOAD|1|0|附件编号|1|路径|文件名|限制。第三段是状态码，0 表示成功。 */
    fun attachment(text: String): Uploaded {
        val parts = Jsoup.parse(text).text().substringAfter("DISCUZUPLOAD", "").split('|')
        val status = parts.getOrNull(2)?.toIntOrNull() ?: throw ForumNotice("图片上传失败")
        val id = parts.getOrNull(3).orEmpty()
        if (status != 0 || id.toLongOrNull()?.let { it > 0 } != true) throw ForumNotice(reasons[status] ?: "图片上传失败")
        return Uploaded("[attachimg]$id[/attachimg]", mapOf("attachnew[$id][description]" to ""))
    }

    /** 相册接口返回 JSON，这里取图片编号和原图地址。 */
    fun picture(text: String): Pair<String, String> {
        val data = try {
            JSONObject(text.substring(text.indexOf('{').coerceAtLeast(0)))
        } catch (_: org.json.JSONException) {
            throw ForumNotice("图片上传失败")
        }
        val id = data.optString("picid")
        if (id.toLongOrNull()?.let { it > 0 } != true) throw ForumNotice("论坛没有接受这张图片")
        val url = data.optString("bigimg").ifBlank { data.optString("url") }
        return id to (if (url.startsWith("http")) url else ForumHost + url.removePrefix("./").removePrefix("/"))
    }

    /** 日志里插入的图片。 */
    fun inBlog(picture: Pair<String, String>) =
        Uploaded("<img src=\"${picture.second.replace("&", "&amp;").replace("\"", "")}\">", mapOf("picids[${picture.first}]" to picture.first))
}

@Stable
internal class Photo(val number: Int, val uri: Uri?, done: Uploaded? = null) {
    val mark get() = "[图$number]"
    var preview by mutableStateOf<Bitmap?>(null)
    var done by mutableStateOf(done)
    var error by mutableStateOf<String?>(null)
}

/**
 * 正文配图。图片选好就上传，正文里只放「[图1]」这样的记号，发表时换成论坛认的写法。
 * 传好的图随草稿一起保存，重新打开还在。page 是能取到上传凭据的发表页面。
 */
@Stable
internal class PhotoTray(private val key: String, private val store: KuriStore, private val scope: CoroutineScope, private val page: String,
    private val send: suspend (Ticket, Picture) -> Uploaded) {
    val photos = mutableStateListOf<Photo>()
    private var ticket: Ticket? = null
    private val line = Mutex()
    val busy get() = photos.any { it.done == null && it.error == null }
    val failed get() = photos.any { it.error != null }

    init {
        runCatching {
            val saved = JSONArray(store.draft("$key:photos").ifBlank { "[]" })
            repeat(saved.length()) { index ->
                val item = saved.getJSONObject(index)
                val fields = item.getJSONObject("fields")
                photos += Photo(item.getInt("number"), null, Uploaded(item.getString("code"), fields.keys().asSequence().associateWith { fields.getString(it) }))
            }
        }
    }

    private fun save() {
        val all = JSONArray()
        photos.forEach { photo ->
            photo.done?.let { all.put(JSONObject().put("number", photo.number).put("code", it.code).put("fields", JSONObject(it.fields))) }
        }
        store.saveDraft("$key:photos", if (all.length() == 0) "" else all.toString())
    }

    /** 返回新图片的记号，由界面插到光标处。 */
    fun add(context: Context, uris: List<Uri>): List<String> {
        val first = (photos.maxOfOrNull { it.number } ?: 0) + 1
        val added = uris.mapIndexed { index, uri -> Photo(first + index, uri) }
        photos += added
        added.forEach { upload(context, it) }
        return added.map { it.mark }
    }

    fun upload(context: Context, photo: Photo) {
        val uri = photo.uri ?: return
        photo.error = null
        // 一张一张传，不挤占论坛的连接。
        scope.launch {
            line.withLock {
                if (photo !in photos) return@withLock
                try {
                    val picture = Pictures.read(context.applicationContext, uri)
                    photo.preview = picture.preview
                    val pass = ticket ?: Forum.ticket(page).also { ticket = it }
                    photo.done = send(pass, picture)
                    if (photo in photos) save()
                } catch (error: IOException) {
                    photo.error = error.message ?: "图片上传失败"
                }
            }
        }
    }

    fun remove(photo: Photo) { photos -= photo; save() }

    fun clear() { photos.clear(); save() }

    /** 把记号换成真正的图片；没写进正文的图放在最后。 */
    fun finish(text: String, separator: String): Pair<String, Map<String, String>> {
        var out = text
        val fields = LinkedHashMap<String, String>()
        photos.forEach { photo ->
            val image = photo.done ?: return@forEach
            out = if (photo.mark in out) out.replace(photo.mark, image.code) else out + separator + image.code
            fields += image.fields
        }
        return out to fields
    }
}

/** 在光标处插入图片记号，前后各换一行。 */
internal fun TextFieldValue.insert(marks: List<String>): TextFieldValue {
    if (marks.isEmpty()) return this
    val at = selection.max.coerceIn(0, text.length)
    val piece = (if (at == 0 || text[at - 1] == '\n') "" else "\n") + marks.joinToString("\n") + "\n"
    return TextFieldValue(text.substring(0, at) + piece + text.substring(at), TextRange(at + piece.length))
}

internal fun TextFieldValue.without(mark: String): TextFieldValue {
    val next = text.replace("$mark\n", "").replace(mark, "")
    return TextFieldValue(next, TextRange(selection.max.coerceAtMost(next.length)))
}

/** 选图按钮和已选图片。点图片把记号插到光标处，点右上角移除。 */
@Composable
internal fun PhotoBar(tray: PhotoTray, value: TextFieldValue, change: (TextFieldValue) -> Unit) {
    val colors = Theme.colors
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(12)) { uris ->
        if (uris.isNotEmpty()) change(value.insert(tray.add(context, uris)))
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
        item("add") {
            Box(Modifier.size(58.dp).clip(smallShape).background(colors.raised).pressable(description = "添加图片") {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }, contentAlignment = Alignment.Center) { Symbol(Glyph.Image, colors.chestnut, size = 24.dp) }
        }
        items(tray.photos, { it.number }) { photo ->
            val failed = photo.error != null
            Box(Modifier.size(58.dp).animateItem().clip(smallShape).background(colors.raised)
                .pressable(description = if (failed) "重新上传图 ${photo.number}" else "插入图 ${photo.number}") {
                    if (failed) tray.upload(context, photo) else if (photo.mark !in value.text) change(value.insert(listOf(photo.mark)))
                }, contentAlignment = Alignment.Center) {
                photo.preview?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                val waiting = photo.done == null && !failed
                if (waiting) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.3f)))
                Label(if (failed) "重试" else if (waiting) "上传中" else "图${photo.number}", 11, Color.White, FontWeight.SemiBold,
                    Modifier.align(Alignment.BottomStart).padding(3.dp).clip(pillShape).background(if (failed) colors.coral else Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 6.dp, vertical = 1.dp), lines = 1)
                Box(Modifier.align(Alignment.TopEnd).padding(3.dp).size(20.dp).background(Color.Black.copy(alpha = 0.55f), CircleShape)
                    .pressable(description = "移除图 ${photo.number}") { tray.remove(photo); change(value.without(photo.mark)) },
                    contentAlignment = Alignment.Center) { Symbol(Glyph.Close, Color.White, size = 10.dp) }
            }
        }
    }
    tray.photos.firstNotNullOfOrNull { it.error }?.let { Label(it, 12, colors.coral) }
}

/**
 * 日志正文在网站里是 HTML。编辑时换行照常显示，图片和样式写成「[原图1]」「[样式2]…[/样式2]」这样的记号，
 * 保存时按记号还原成原来的标签，不丢格式。
 */
internal object Markup {
    class Marked(val text: String, val marks: Map<String, String>)

    private val names = mapOf("b" to "粗体", "strong" to "粗体", "i" to "斜体", "em" to "斜体", "u" to "下划线", "s" to "删除线", "strike" to "删除线",
        "del" to "删除线", "a" to "链接", "p" to "段落", "div" to "段落", "blockquote" to "引用")

    /** 这些标签里面不拆开，整块保留。 */
    private val whole = setOf("table", "iframe", "video", "audio", "embed", "object", "hr", "ul", "ol", "pre")

    fun read(html: String): Marked {
        val text = StringBuilder()
        val marks = LinkedHashMap<String, String>()
        fun mark(name: String, value: String) = "$name${marks.size + 1}".also { marks[it] = value }
        fun walk(node: Node) {
            val tag = node.nodeName()
            when {
                node is TextNode -> text.append(node.wholeText.replace(Regex("[\r\n]+"), "").replace(' ', ' '))
                node !is Element -> Unit
                tag == "br" -> text.append('\n')
                tag == "img" -> text.append("[${mark("原图", node.outerHtml().trim())}]")
                tag in whole -> text.append("[${mark("原样", node.outerHtml().trim())}]")
                tag in setOf("p", "div") && node.attributesSize() == 0 -> {
                    if (text.isNotEmpty() && !text.endsWith('\n')) text.append('\n')
                    node.childNodes().forEach(::walk)
                    if (!text.endsWith('\n')) text.append('\n')
                }
                // 空的样式标签没有内容可保留。
                node.text().isBlank() && node.selectFirst("img, " + whole.joinToString()) == null -> node.childNodes().forEach(::walk)
                else -> {
                    val name = mark(names[tag] ?: "样式", node.shallowClone().outerHtml().trim().substringBeforeLast("</"))
                    text.append("[$name]")
                    node.childNodes().forEach(::walk)
                    text.append("[/$name]")
                }
            }
        }
        val document = Jsoup.parseBodyFragment(html)
        document.outputSettings().prettyPrint(false)
        document.body().childNodes().forEach(::walk)
        return Marked(text.toString().trimEnd(), marks)
    }

    fun write(text: String, marks: Map<String, String>): String {
        var html = SpaceParser.toHtml(text)
        marks.forEach { (name, value) ->
            val open = "[$name]"
            val close = "[/$name]"
            html = when {
                name.startsWith("原") -> html.replace(open, value)
                // 记号只剩一半时去掉样式，保留文字。
                open in html && html.indexOf(close) > html.indexOf(open) ->
                    html.replace(open, value).replace(close, "</${value.drop(1).takeWhile { it.isLetterOrDigit() }}>")
                else -> html.replace(open, "").replace(close, "")
            }
        }
        return html
    }
}
