package com.kiloxgo.kuri

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import java.io.IOException
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** 头像取景框：center 是框中心在原图里的位置（0..1），zoom 为 1 时框尽量铺满原图。 */
internal class AvatarFrame(private val imageWidth: Int, private val imageHeight: Int, val ratio: Float, val zoom: Float, center: Offset) {
    val width = minOf(imageWidth.toFloat(), imageHeight * ratio) / zoom
    val height = width / ratio
    val center = Offset(center.x.coerceIn(width / 2 / imageWidth, 1f - width / 2 / imageWidth), center.y.coerceIn(height / 2 / imageHeight, 1f - height / 2 / imageHeight))
    val left = this.center.x * imageWidth - width / 2
    val top = this.center.y * imageHeight - height / 2

    /** 裁出论坛要的大、中、小三张，返回 Base64。尺寸规则与网站的裁切页一致。 */
    fun cut(source: Bitmap): List<String> {
        val w = width.toInt().coerceIn(1, imageWidth)
        val h = height.toInt().coerceIn(1, imageHeight)
        val x = left.toInt().coerceIn(0, imageWidth - w)
        val y = top.toInt().coerceIn(0, imageHeight - h)
        val side = minOf(w, h)
        return listOf(pack(Bitmap.createBitmap(source, x, y, w, h), 200, 250), pack(Bitmap.createBitmap(source, x, y, w, h), 120, 120),
            pack(Bitmap.createBitmap(source, x + (w - side) / 2, y + (h - side) / 2, side, side), 48, 48))
    }

    private fun pack(part: Bitmap, maxWidth: Int, maxHeight: Int): String {
        val shrink = maxOf(part.width.toFloat() / maxWidth, part.height.toFloat() / maxHeight, 1f)
        val out = Bitmap.createBitmap((part.width / shrink).toInt().coerceAtLeast(1), (part.height / shrink).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        Canvas(out).apply {
            drawColor(android.graphics.Color.WHITE)
            drawBitmap(Bitmap.createScaledBitmap(part, out.width, out.height, true), 0f, 0f, null)
        }
        return Base64.encodeToString(Pictures.jpeg(out, 96), Base64.NO_WRAP)
    }
}

/** 换头像：选图、拖动和双指缩放取景，再上传。 */
@Composable
internal fun AvatarScreen(current: String?, name: String, padding: PaddingValues, sample: Bitmap? = null, done: () -> Unit) {
    val colors = Theme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var source by remember { mutableStateOf(sample) }
    var shape by remember { mutableIntStateOf(0) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var center by remember { mutableStateOf(Offset(0.5f, 0.5f)) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    fun reset() { zoom = 1f; center = Offset(0.5f, 0.5f) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch {
            error = null
            try {
                source = withContext(Dispatchers.IO) { Pictures.decode(context, uri, 1600) }
                reset()
            } catch (problem: IOException) { error = problem.message }
        }
    }
    fun pick() = picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp, padding.calculateTopPadding(), 16.dp, padding.calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth()) { PageTitle("换头像") }
        val image = source
        if (image == null) {
            TallAvatar(current, name, 150)
            Label("可以裁成方形，也可以保留原图比例", 14, colors.muted, align = TextAlign.Center)
            PrimaryButton("从相册选一张", onClick = ::pick)
        } else {
            val ratio = listOf((image.width.toFloat() / image.height).coerceIn(0.5f, 2f), 1f, 0.8f)[shape]
            val frame = AvatarFrame(image.width, image.height, ratio, zoom, center)
            val picture = remember(image) { image.asImageBitmap() }
            BoxWithConstraints(Modifier.fillMaxWidth().heightIn(max = 360.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.aspectRatio(ratio, matchHeightConstraintsFirst = maxWidth / ratio > 360.dp).clip(cardShape).background(colors.raised)
                    .semantics { contentDescription = "拖动调整位置，双指缩放" }
                    .pointerInput(image, ratio) {
                        detectTransformGestures { _, pan, pinch, _ ->
                            zoom = (zoom * pinch).coerceIn(1f, 6f)
                            val before = AvatarFrame(image.width, image.height, ratio, zoom, center)
                            val unit = before.width / size.width
                            center = AvatarFrame(image.width, image.height, ratio, zoom,
                                before.center - Offset(pan.x * unit / image.width, pan.y * unit / image.height)).center
                        }
                    }) {
                    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                        val k = size.width / frame.width
                        translate(-frame.left * k, -frame.top * k) { scale(k, k, Offset.Zero) { drawImage(picture) } }
                    }
                }
            }
            Label("拖动调整位置，双指缩放", 13, colors.muted)
            Options("形状", listOf("原图比例" to (shape == 0), "方形" to (shape == 1), "竖版" to (shape == 2))) { shape = it; reset() }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton("换一张", Modifier.weight(1f), filled = false) { if (!busy) pick() }
                PrimaryButton(if (busy) "上传中…" else "用作头像", Modifier.weight(1f), filled = !busy) {
                    if (busy) return@PrimaryButton
                    busy = true
                    error = null
                    scope.launch {
                        try {
                            Forum.changeAvatar(withContext(Dispatchers.Default) { frame.cut(image) })
                            done()
                        } catch (problem: IOException) {
                            error = problem.message ?: "上传失败"
                        } finally { busy = false }
                    }
                }
            }
        }
        error?.let { Label(it, 13, colors.coral) }
    }
}

/** 一级地区里的一项。id 用来取下一级。 */
internal data class District(val id: String, val name: String)

internal object DistrictParser {
    /** 资料表单里五级地区字段的后缀。 */
    val levels = listOf("country", "province", "city", "dist", "community")

    /** 接口返回到目前为止每一级的下拉框，取第 level 级；没有下一级时为空。 */
    fun options(xml: String, level: Int): List<District> {
        val html = xml.substringAfter("<![CDATA[", "").substringBeforeLast("]]>")
        return Jsoup.parse(html).select("select").getOrNull(level)?.select("option[did]").orEmpty()
            .map { District(it.attr("did"), it.attr("value")) }.filter { it.name.isNotBlank() }
    }
}

/** 逐级选择地区，可以停在任意一级。 */
@Composable
internal fun RegionSheet(title: String, closed: () -> Unit, pick: (List<String>) -> Unit) {
    val colors = Theme.colors
    var path by remember { mutableStateOf<List<District>>(emptyList()) }
    var choices by remember { mutableStateOf<List<District>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    Sheet(false, closed) { close ->
        LaunchedEffect(path, attempt) {
            choices = null
            error = null
            try {
                choices = if (path.size >= DistrictParser.levels.size) emptyList() else Forum.districts(path.map { it.id })
            } catch (problem: IOException) { error = problem.message }
        }
        Label(title, 18, weight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item("all") { Chip("重新选", path.isEmpty()) { path = emptyList() } }
                items(path.size) { index -> Chip(path[index].name, index == path.lastIndex) { path = path.take(index + 1) } }
            }
            if (path.isNotEmpty()) TextAction("就选这里") { pick(path.map { it.name }); close() }
        }
        val list = choices
        val problem = error
        Box(Modifier.fillMaxWidth().heightIn(min = 220.dp, max = 380.dp)) {
            when {
                problem != null -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    Label(problem, 14, colors.muted)
                    TextAction("再试一次") { attempt++ }
                }
                list == null -> Box(Modifier.align(Alignment.Center)) { MoreDots() }
                list.isEmpty() -> Label("已经是最细的一级", 14, colors.muted, modifier = Modifier.align(Alignment.Center))
                else -> LazyColumn {
                    items(list, { it.id }) { item ->
                        Row(Modifier.fillMaxWidth().clip(smallShape).pressable { path = path + item }.padding(horizontal = 8.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Label(item.name, 16, modifier = Modifier.weight(1f))
                            Symbol(Glyph.Next, colors.muted, size = 13.dp)
                        }
                    }
                }
            }
        }
    }
}

/** 传照片：照片先传到论坛，再一起归入选定或新建的相册。 */
internal class AlbumUploadModel(val albums: List<Album>, target: Album?, store: KuriStore, scope: CoroutineScope) : PageModel(scope) {
    /** 为空时新建相册。 */
    var target by mutableStateOf(target)
    var name by mutableStateOf("")
    var privacy by mutableStateOf("0")
    val tray = PhotoTray("album", store, scope, Forum.albumFormUrl) { ticket, picture ->
        val (id, url) = Forum.uploadPicture(ticket, picture)
        Uploaded(url, mapOf("title[$id]" to ""))
    }
    val valid get() = tray.photos.isNotEmpty() && !tray.busy && !tray.failed && (target != null || name.isNotBlank())

    fun fields(): Map<String, String> {
        val chosen = target
        return tray.finish("", "").second + (if (chosen != null) mapOf("albumop" to "selectalbum", "albumid" to chosen.id)
            else mapOf("albumop" to "creatalbum", "albumname" to name.trim(), "friend" to privacy))
    }

    fun save(done: () -> Unit) {
        if (loading || !valid) return
        launch {
            Forum.send(Forum.albumFormUrl, "input[name=albumsubmit]", fields())
            tray.clear()
            done()
        }
    }
}

@Composable
internal fun AlbumUploadScreen(model: AlbumUploadModel, padding: PaddingValues, done: () -> Unit) {
    val colors = Theme.colors
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(30)) { if (it.isNotEmpty()) model.tray.add(context, it) }
    var name by remember { mutableStateOf(TextFieldValue(model.name)) }
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp, padding.calculateTopPadding(), 16.dp, padding.calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PageTitle("传照片", "单张 5 MB 以内，会自动去掉拍摄地点")
        Column(Modifier.fillMaxWidth().clip(cardShape).background(colors.card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
            Label("放到哪个相册", 13, colors.muted, FontWeight.SemiBold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item("new") { Chip("新建相册", model.target == null) { model.target = null } }
                items(model.albums, { it.id }) { album -> Chip(album.name, model.target?.id == album.id) { model.target = album } }
            }
            if (model.target == null) {
                Field(name, "相册名字", 17, Modifier.fillMaxWidth(), FontWeight.SemiBold, single = true) { name = it; model.name = it.text }
                val ranges = listOf("0" to "所有人", "1" to "好友", "3" to "自己")
                Options("谁能看", ranges.map { (value, text) -> text to (model.privacy == value) }) { model.privacy = ranges[it].first }
            }
        }
        (listOf<Photo?>(null) + model.tray.photos).chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { photo ->
                    val cell = Modifier.weight(1f).aspectRatio(1f).clip(smallShape).background(colors.raised)
                    if (photo == null) Column(cell.pressable(description = "选照片") {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }, Arrangement.Center, Alignment.CenterHorizontally) {
                        Symbol(Glyph.Image, colors.chestnut, size = 28.dp)
                        Label("选照片", 13, colors.chestnut, FontWeight.SemiBold, Modifier.padding(top = 6.dp))
                    } else Box(cell) {
                        val preview = photo.preview
                        if (preview != null) Image(preview.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        else photo.done?.let { Thumb(it.code, 360, Modifier.fillMaxSize()) { ImageWaiting() } }
                        if (photo.error != null) Label("重试", 12, Color.White, FontWeight.SemiBold, Modifier.align(Alignment.Center).clip(pillShape).background(colors.coral)
                            .pressable { model.tray.upload(context, photo) }.padding(horizontal = 12.dp, vertical = 5.dp))
                        else if (photo.done == null) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.3f)), contentAlignment = Alignment.Center) { Label("上传中", 12, Color.White) }
                        Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(24.dp).background(Color.Black.copy(alpha = 0.55f), CircleShape)
                            .pressable(description = "移除照片 ${photo.number}") { model.tray.remove(photo) },
                            contentAlignment = Alignment.Center) { Symbol(Glyph.Close, Color.White, size = 11.dp) }
                    }
                }
                repeat(3 - row.size) { Box(Modifier.weight(1f)) }
            }
        }
        (model.problem?.message ?: model.tray.photos.firstNotNullOfOrNull { it.error })?.let { Label(it, 13, colors.coral) }
        PrimaryButton(if (model.loading) "保存中…" else if (model.tray.busy) "正在上传…" else "放进相册", Modifier.fillMaxWidth(),
            filled = model.valid && !model.loading) { model.save(done) }
    }
}

private val questions = listOf("没有设置", "母亲的名字", "爷爷的名字", "父亲出生的城市", "其中一位老师的名字", "个人计算机的型号", "最喜欢的餐馆名称", "驾驶执照最后四位数字")

/** 登录。账号密码只用来提交给论坛，不保存也不写草稿。 */
@Composable
internal fun SignInScreen(padding: PaddingValues, web: () -> Unit, signIn: suspend (String, String, Int, String) -> Unit = Forum::signIn, done: () -> Unit) {
    val colors = Theme.colors
    val scope = rememberCoroutineScope()
    var user by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var question by remember { mutableIntStateOf(0) }
    var answer by remember { mutableStateOf("") }
    var asking by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(24.dp, padding.calculateTopPadding(), 24.dp, padding.calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(13.dp)) {
        PageTitle("登录百合会", "账号密码直接交给论坛，Kuri 不保存")
        SignInLine(user, "用户名、邮箱或 UID", false, ContentType.Username) { if (!busy) user = it }
        SignInLine(password, "密码", true, ContentType.Password) { if (!busy) password = it }
        if (asking) {
            Label("安全提问", 13, colors.muted, FontWeight.SemiBold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(questions.size) { Chip(questions[it], question == it) { question = it } } }
            if (question > 0) SignInLine(answer, "答案", false, null) { if (!busy) answer = it }
        } else TextAction("账号设置了安全提问", colors.muted) { asking = true }
        error?.let { Label(it, 14, colors.coral) }
        val ready = user.isNotBlank() && password.isNotEmpty() && !busy
        PrimaryButton(if (busy) "登录中…" else "登录", Modifier.fillMaxWidth().padding(top = 6.dp), filled = ready) {
            if (!ready) return@PrimaryButton
            busy = true
            error = null
            scope.launch {
                try {
                    signIn(user.trim(), password, question, answer.trim())
                    password = ""
                    done()
                } catch (problem: IOException) {
                    error = problem.message ?: "登录失败"
                } finally { busy = false }
            }
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TextAction("登不上？用论坛网页登录", colors.muted, web) }
    }
}

@Composable
private fun SignInLine(value: String, hint: String, secret: Boolean, kind: ContentType?, change: (String) -> Unit) {
    val colors = Theme.colors
    Box(Modifier.fillMaxWidth().clip(smallShape).background(colors.card).padding(horizontal = 16.dp, vertical = 15.dp)) {
        if (value.isEmpty()) Label(hint, 16, colors.muted.copy(alpha = 0.7f))
        BasicTextField(value, change, Modifier.fillMaxWidth().semantics { contentDescription = hint; if (kind != null) contentType = kind }, singleLine = true,
            textStyle = TextStyle(color = colors.ink, fontSize = 16.sp), cursorBrush = SolidColor(colors.coral),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = if (secret) KeyboardType.Password else KeyboardType.Text),
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None)
    }
}

/** 从积分流水里认出打卡记录。 */
internal object SignLog {
    private val date = Regex("(\\d{4})-(\\d{1,2})-(\\d{1,2})")

    fun date(time: String): LocalDate? = date.find(time)?.destructured?.let { (year, month, day) ->
        runCatching { LocalDate.of(year.toInt(), month.toInt(), day.toInt()) }.getOrNull()
    }

    fun days(entries: List<CreditEntry>): Set<LocalDate> = entries.filter { "打卡" in it.name || "签到" in it.name }.mapNotNull { date(it.time) }.toSet()

    /** 连续天数。今天还没打卡时从昨天算起。 */
    fun streak(days: Set<LocalDate>, today: LocalDate): Int =
        generateSequence(if (today in days) today else today.minusDays(1)) { it.minusDays(1) }.takeWhile { it in days }.count()
}

/** 签到日历。论坛的打卡按钮有人机验证，只能由用户在网页里点。 */
@Composable
internal fun SignScreen(model: PagedModel<List<FeedTab>, CreditEntry>, padding: PaddingValues, actions: Actions,
    today: LocalDate = LocalDate.now(ZoneId.of("Asia/Shanghai"))) {
    LaunchedEffect(model) { if (model.head == null && !model.loading) model.refresh() }
    val colors = Theme.colors
    val days = remember(model.entries) { SignLog.days(model.entries) }
    val signed = today in days
    // 流水按时间倒序，一页不够一个月时接着取。
    LaunchedEffect(model.entries) {
        val oldest = model.entries.lastOrNull()?.let { SignLog.date(it.time) }
        if (model.hasMore && oldest != null && oldest >= today.withDayOfMonth(1)) model.more()
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp, padding.calculateTopPadding(), 16.dp, padding.calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PageTitle("每日签到", "${today.monthValue} 月 ${today.dayOfMonth} 日")
        val problem = model.problem
        if (model.head == null) {
            if (problem != null) ProblemView(problem, model::refresh, actions.login) else Waiting(Wait.Nut)
            return@Column
        }
        val month = YearMonth.from(today)
        Row(Modifier.fillMaxWidth().clip(cardShape).background(colors.chestnut).padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Label(if (signed) "今天打过卡了" else "今天还没打卡", 20, colors.paper, FontWeight.Bold)
                val streak = SignLog.streak(days, today)
                Label(if (streak > 1) "连续 $streak 天" else "这个月打了 ${days.count { YearMonth.from(it) == month }} 天", 13, colors.paper.copy(alpha = 0.8f))
            }
            Symbol(if (signed) Glyph.Check else Glyph.Coin, colors.paper, size = 34.dp)
        }
        Column(Modifier.fillMaxWidth().clip(cardShape).background(colors.card).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row { "一二三四五六日".forEach { Label("$it", 12, colors.muted, modifier = Modifier.weight(1f), align = TextAlign.Center) } }
            (List<Int?>(month.atDay(1).dayOfWeek.value - 1) { null } + (1..month.lengthOfMonth())).chunked(7).forEach { week ->
                Row {
                    week.forEach { day ->
                        val date = day?.let(month::atDay)
                        val marked = date != null && date in days
                        Box(Modifier.weight(1f).aspectRatio(1f).padding(3.dp).clip(CircleShape)
                            .background(if (marked) colors.green else if (date == today) colors.raised else Color.Transparent), contentAlignment = Alignment.Center) {
                            if (date != null) Label("$day", 14, if (marked) colors.paper else if (date > today) colors.muted.copy(alpha = 0.6f) else colors.ink,
                                if (marked || date == today) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                    repeat(7 - week.size) { Box(Modifier.weight(1f)) }
                }
            }
        }
        if (!signed) {
            PrimaryButton("去打卡", Modifier.fillMaxWidth()) { actions.web(Forum.signUrl, "点页面里的打卡按钮") }
            Label("论坛给打卡加了人机验证，要在它的页面里亲手点一下。点完返回，这里会自动更新。", 12, colors.muted)
        }
    }
}
