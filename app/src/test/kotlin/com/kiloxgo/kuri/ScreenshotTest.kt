package com.kiloxgo.kuri

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper
import java.io.File

/** 用示例数据渲染主要页面，截图写到 app/build/screenshots。 */
@RunWith(RobolectricTestRunner::class)
class ScreenshotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val padding = PaddingValues(top = 68.dp, bottom = 100.dp)
    private lateinit var store: KuriStore

    @Before fun prepare() {
        Http.start(ApplicationProvider.getApplicationContext<Context>())
        store = KuriStore(ApplicationProvider.getApplicationContext())
        Images.put("https://bbs.yamibo.com/data/attachment/forum/a.png", 1080, sample(1080, 620))
        Images.put("https://bbs.yamibo.com/data/attachment/block/a.jpg", 1080, sample(1080, 490))
    }

    private fun sample(width: Int, height: Int) = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
        Canvas(this).drawRect(0f, 0f, width.toFloat(), height.toFloat(), Paint().apply {
            shader = LinearGradient(0f, 0f, width.toFloat(), height.toFloat(), 0xFFB9CFC0.toInt(), 0xFFF3C9A8.toInt(), Shader.TileMode.CLAMP)
        })
    }

    private fun shoot(name: String) {
        // 骨架动画不会停，时钟手动推进。
        rule.mainClock.advanceTimeBy(1200)
        ShadowLooper.idleMainLooper()
        rule.mainClock.advanceTimeByFrame()
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(Canvas(bitmap)) }
        val file = File(System.getProperty("kuri.shots") ?: "build/screenshots", "$name.png").apply { parentFile?.mkdirs() }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun render(dark: Boolean = false, content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) {
        rule.mainClock.autoAdvance = false
        Theme.use(dark)
        rule.setContent { Box(Modifier.fillMaxSize().background(Theme.colors.paper)) { content() } }
    }

    private fun home(dark: Boolean) {
        store.remember(ThreadRecord("571", "这一话的分镜真的太会了", page = 3, pages = 8, floor = "45", post = "1"))
        val page = ForumParser.home(Fixtures.home)
        page.banners.firstOrNull()?.let { store.saveBannerTitle(it.link, "2026 年度百合动画评选 · 投票开始") }
        val model = HomeModel(scope, store).apply { show(page) }
        render(dark) { HomePage(model, store, PaddingValues(top = 40.dp, bottom = 100.dp), {}, {}, {}, false, {}) }
    }

    private fun thread() = ThreadModel("556", "", 1, null, scope).apply { show(ForumParser.thread(Fixtures.thread)) }

    @Test fun homeLight() { home(false); shoot("home-light") }
    @Test fun homeDark() { home(true); shoot("home-dark") }

    @Test fun board() {
        val model = BoardModel(Board("5", "動漫區"), scope).apply { show(ForumParser.board(Fixtures.board)) }
        render { BoardScreen(model, store, padding, {}, {}, {}) }
        shoot("board")
    }

    @Test fun threadLight() {
        val model = thread()
        render { ThreadScreen(model, store, padding, {}, {}) {} }
        shoot("thread-light")
        rule.onNodeWithContentDescription("加入书架").performClick()
        rule.mainClock.advanceTimeBy(500)
        assertEquals("冬天适合重温的百合动画，来聊聊你的片单", store.shelf.single().title)
    }

    @Test fun threadDark() {
        val model = thread()
        render(true) { ThreadScreen(model, store, padding, {}, {}) {} }
        shoot("thread-dark")
    }

    @Test fun pageSheetAndViewer() {
        val model = thread()
        var viewing: Viewing? = null
        render { ThreadScreen(model, store, padding, {}, {}) { viewing = it } }
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithContentDescription("查看大图").performClick()
        rule.mainClock.advanceTimeBy(200)
        assertEquals(1, viewing?.images?.size)
        assertTrue(viewing!!.from.width > 0)
        rule.onNodeWithText("1 / 27 页").performClick()
        shoot("thread-pages")
    }

    @Test fun viewer() {
        val from = androidx.compose.ui.geometry.Rect(80f, 900f, 1000f, 1430f)
        render { ImageViewer(Viewing(listOf("https://bbs.yamibo.com/data/attachment/forum/a.png"), 0, from), 24.dp) {} }
        shoot("viewer")
    }

    @Test fun shelfEmpty() { render { ShelfPage(store, PaddingValues(top = 40.dp, bottom = 100.dp)) {} }; shoot("shelf") }
    @Test fun update() {
        assertEquals(Release("0.1.2", "$SourceUrl/releases/tag/v0.1.2"), Updates.parse("""{"tag_name":"v0.1.2","html_url":"$SourceUrl/releases/tag/v0.1.2"}"""))
        org.junit.Assert.assertThrows(java.io.IOException::class.java) { Updates.parse("<html>") }
        org.junit.Assert.assertThrows(java.io.IOException::class.java) { Updates.parse("""{"tag_name":"v9","html_url":"https://example.com/"}""") }
        render { SettingsScreen(store, padding, false, latest = { Release("9.0.0", "$SourceUrl/releases/tag/v9.0.0") }, login = {}) {} }
        rule.onNodeWithText("检查更新").performClick()
        repeat(2) { rule.waitForIdle(); rule.mainClock.advanceTimeBy(300) }
        shoot("update")
        rule.onNodeWithText("去下载").performClick()
        val opened = org.robolectric.Shadows.shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>()).nextStartedActivity
        assertEquals("$SourceUrl/releases/tag/v9.0.0", opened.dataString)
    }

    @Test fun privateSpace() { render { ProblemView(Problem("", private = true), {}, {}) }; shoot("private") }

    @Test fun settings() {
        render { SettingsScreen(store, padding, false, login = {}) {} }
        shoot("settings")
        rule.onNodeWithContentDescription("打开 GitHub 仓库").performClick()
        val opened = org.robolectric.Shadows.shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>()).nextStartedActivity
        assertEquals(SourceUrl, opened.dataString)
    }

    private val actions = Actions({ _, _ -> }, {}, {}, {}, {})

    @Test fun me() {
        val model = ProfileModel(null, scope).apply { show(SpaceParser.profile(SpaceFixtures.profile), Overview(mapOf("blogs" to 8, "posts" to 7), 3, 1)) }
        render { MePage(model, store, PaddingValues(top = 40.dp, bottom = 100.dp), true, actions) {} }
        shoot("me")
    }

    @Test fun spaceDark() {
        val model = ProfileModel("7", scope).apply { show(SpaceParser.profile(SpaceFixtures.profile)) }
        render(true) { SpaceScreen(model, padding, actions) }
        shoot("space-dark")
    }

    @Test fun blogList() {
        val model = FeedModel("日志", "", null, scope).apply { show(SpaceParser.feed(SpaceFixtures.blogs)) }
        render { FeedScreen(model, store, padding, actions) }
        shoot("blogs")
    }

    @Test fun blog() {
        val model = BlogModel("7", "21", "", scope).apply { show(SpaceParser.blog("21", SpaceFixtures.blog)); show(SpaceParser.reactions(SpaceFixtures.reactions)) }
        Images.put("https://bbs.yamibo.com/static/image/click/xianhua.gif", 120, sample(60, 60))
        render { BlogScreen(model, store, padding, actions, {}) {} }
        shoot("blog")
        rule.onNodeWithContentDescription("馒头：鲜花").assertExists()
    }

    @OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
    @Test fun editor() {
        Images.put("https://bbs.yamibo.com/a.jpg", postWidth, sample(1080, 620))
        val model = EditorModel("21", store, scope).apply {
            show(SpaceParser.form(SpaceFixtures.editor("早上推开窗，&lt;strong&gt;屋顶白了&lt;/strong&gt;。&lt;p align=&quot;center&quot;&gt;&lt;img src=&quot;https://bbs.yamibo.com/a.jpg&quot;&gt;&lt;/p&gt;想起去年。"), "input[name=blogsubmit]"))
        }
        assertEquals("3", model.privacy)
        render { EditorScreen(model, padding, actions) {} }
        rule.mainClock.advanceTimeBy(300)
        val last = model.diary.pieces.last() as Words
        rule.runOnUiThread { last.value = last.value.copy(selection = androidx.compose.ui.text.TextRange(last.text.length)); model.diary.focus(last) }
        repeat(2) { rule.waitForIdle(); rule.mainClock.advanceTimeBy(400) }
        rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("正文"))[1].performTextInput("雪还在下。")
        shoot("editor")
        assertEquals("想起去年。雪还在下。", last.text)
        // 草稿随写随存，图片原样留着。
        assertTrue(store.draft("blog:21:html").let { "雪还在下。" in it && "https://bbs.yamibo.com/a.jpg" in it && "<strong>屋顶白了</strong>" in it })
        // 改回原样就不留草稿。
        rule.runOnUiThread { model.diary.edit(last, last.value.copy(text = "想起去年。")) }
        assertEquals("", store.draft("blog:21:html"))
        rule.runOnUiThread { model.diary.edit(last, last.value.copy(text = "想起去年。雪还在下。")) }
        // 在图片后面的行首退格，选中图片；再退一次删除。
        rule.runOnUiThread { last.value = last.value.copy(selection = androidx.compose.ui.text.TextRange.Zero) }
        repeat(2) {
            repeat(2) { rule.waitForIdle(); rule.mainClock.advanceTimeBy(250) }
            rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("正文"))[1].performKeyInput { pressKey(androidx.compose.ui.input.key.Key.Backspace) }
            if (it == 0) assertTrue(model.diary.selected != null)
        }
        assertEquals("早上推开窗，屋顶白了。\n想起去年。雪还在下。", (model.diary.pieces.single() as Words).text)
    }

    /** 重新打开时，草稿里的配图还在原来的位置。 */
    @Test fun editorDraftPhotos() {
        store.saveDraft("blog:new:photos", org.json.JSONArray().put(org.json.JSONObject().put("number", 3).put("code", "<img src=\"https://bbs.yamibo.com/b.jpg\">")
            .put("fields", org.json.JSONObject().put("picids[9]", "9"))).toString())
        store.saveDraft("blog:new:html", "上面<br /><img data-photo=\"3\"><br />下面")
        store.saveDraft("blog:new:title", "雪")
        val model = EditorModel(null, store, scope).apply { show(SpaceParser.form(SpaceFixtures.editor(""), "input[name=blogsubmit]")) }
        assertTrue(model.valid)
        assertEquals("上面<br /><img src=\"https://bbs.yamibo.com/b.jpg\"><br />下面" to mapOf("picids[9]" to "9"), model.content())
        model.remove(model.diary.pieces[1] as Figure)
        assertEquals("上面<br />下面" to emptyMap<String, String>(), model.content())
        assertEquals("", store.draft("blog:new:photos"))
        listOf("html", "title").forEach { store.saveDraft("blog:new:$it", "") }
    }

    /** 已传好的图随草稿保存；没写进正文的图发表时放在最后。 */
    @Test fun photoDraft() {
        fun image(id: Int) = org.json.JSONObject().put("number", id).put("code", "[attachimg]$id[/attachimg]").put("fields", org.json.JSONObject().put("attachnew[$id][description]", ""))
        store.saveDraft("k:photos", org.json.JSONArray().put(image(1)).put(image(2)).toString())
        val tray = PhotoTray("k", store, scope, "u") { _, _ -> error("不应上传") }
        val (text, fields) = tray.finish("前[图2]后", "\n")
        assertEquals("前[attachimg]2[/attachimg]后\n[attachimg]1[/attachimg]", text)
        assertEquals(2, fields.size)
        val draft = Draft("回复", "写下回复", "k", {}, photos = true)
        render { WriteSheet(draft, store, scope, { _, _, _ -> }) {} }
        rule.mainClock.advanceTimeBy(600)
        shoot("write-photos")
        tray.clear()
        assertEquals("", store.draft("k:photos"))
    }

    @Test fun avatar() {
        val source = sample(900, 1200)
        val sizes = AvatarFrame(900, 1200, 1f, 2f, androidx.compose.ui.geometry.Offset(0f, 0f)).also { assertEquals(0f, it.left, 0.5f) }.cut(source)
            .map { android.util.Base64.decode(it, 0).let { data -> android.graphics.BitmapFactory.decodeByteArray(data, 0, data.size) }.let { image -> image.width to image.height } }
        assertEquals(listOf(200 to 200, 120 to 120, 48 to 48), sizes)
        render { AvatarScreen(null, "栗子", padding, source) {} }
        shoot("avatar")
    }

    @Test fun albumUpload() {
        val model = AlbumUploadModel(listOf(Album("7", "3", "雪天", "")), null, store, scope)
        render { AlbumUploadScreen(model, padding) {} }
        shoot("album-upload")
        model.name = " 冬天 "
        assertEquals(mapOf("albumop" to "creatalbum", "albumname" to "冬天", "friend" to "0"), model.fields())
        model.target = model.albums[0]
        assertEquals(mapOf("albumop" to "selectalbum", "albumid" to "3"), model.fields())
    }

    /** 失败时提示原因，密码不会写进草稿。 */
    @Test fun signIn() {
        var got: List<Any>? = null
        render { SignInScreen(padding, {}, { user, password, question, _ -> got = listOf(user, password.length, question); throw java.io.IOException("登录失败，您还可以尝试 4 次") }) {} }
        rule.onNodeWithContentDescription("用户名、邮箱或 UID").performTextInput("栗子")
        rule.onNodeWithContentDescription("密码").performTextInput("sample")
        rule.mainClock.advanceTimeBy(100)
        rule.onNodeWithText("登录").performClick()
        shoot("sign-in")
        assertEquals(listOf<Any>("栗子", 6, 0), got)
        rule.onNodeWithText("登录失败，您还可以尝试 4 次").assertExists()
    }

    @Test fun signCalendar() {
        val model = PagedModel<List<FeedTab>, CreditEntry>("每日签到", "u", scope, { it }, { _, _ -> error("不应联网") }).apply {
            show(Paged(emptyList(), listOf(12, 11, 10, 7, 3, 2, 1).map { CreditEntry("天天打卡", "", "", "2026-12-$it 08:00") }, 1))
        }
        render { SignScreen(model, padding, actions, java.time.LocalDate.of(2026, 12, 13)) }
        shoot("sign")
    }

    /** 发送失败时文字还在，成功后草稿清除并关闭。 */
    @Test fun writeSheet() {
        var attempts = 0
        var closed = false
        var done = false
        val draft = Draft("评论日志", "写下评论", "u", { done = true })
        render { WriteSheet(draft, store, scope, { _, _, _ -> if (attempts++ == 0) throw java.io.IOException("网络断开") }) { closed = true } }
        rule.mainClock.advanceTimeBy(600)
        rule.onNodeWithContentDescription("写下评论").performTextInput("这里也下雪了")
        rule.mainClock.advanceTimeBy(100)
        fun send() { rule.onNodeWithText("发送").performClick(); ShadowLooper.idleMainLooper(); rule.mainClock.advanceTimeBy(800); ShadowLooper.idleMainLooper(); rule.mainClock.advanceTimeBy(100) }
        send()
        rule.onNodeWithText("网络断开").assertExists()
        assertEquals("这里也下雪了", store.draft("u"))
        shoot("write")
        send()
        assertEquals(2, attempts)
        assertEquals("", store.draft("u"))
        assertTrue(done && closed)
    }

    private val shot = "https://bbs.yamibo.com/data/attachment/forum/p%d.png"

    private fun comic(): ReaderModel {
        (1..6).forEach { index -> listOf(1080, 540, 160).forEach { Images.put(shot.format(index), it, sample(1080, 1500)) } }
        return ReaderModel("30", "【雪见汉化组】[栗子]初雪 12", "7", true, scope).apply {
            show(ThreadPage("", "", "30", "漫画", "", "", listOf(Post("9", "1", "栗子", "7", null, "", (1..6).map { Block.Image(shot.format(it)) })), 1, 1))
        }
    }

    private val story = (1..40).joinToString("\n") { "第 $it 段。早上推开窗，对面屋顶已经白了，她把围巾绕了两圈，说今天要走到河边去看看，那里的芦苇应该也落了雪。" }

    private fun novel() = ReaderModel("55", "【个人翻译】[栗子]雪天（更新至第2话）", "7", false, scope).apply {
        show(ThreadPage("", "", "55", "小说", "", "", listOf(Post("21", "1", "栗子", "7", null, "", listOf(Block.Text(listOf(Span("第一话 初雪\n$story"))))),
            Post("22", "2", "栗子", "7", null, "", listOf(Block.Text(listOf(Span("第二话 河边\n$story")))))), 1, 1))
    }

    private fun settle(times: Int = 4) = repeat(times) { Thread.sleep(150); ShadowLooper.idleMainLooper(); rule.mainClock.advanceTimeBy(400) }

    @Test fun comicReader() {
        val model = comic()
        render { ComicReader(model, store, 30.dp, 10.dp, {}, {}, {}) {} }
        settle()
        shoot("comic")
        // 默认从右到左，点左侧翻到下一页。
        rule.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(width * 0.1f, height * 0.5f)) }
        settle()
        assertEquals(1, store.placeOf("30")?.item)
        assertEquals("第 2 / 6 页", store.placeOf("30")?.label)
        // 连点两次前进两页，不丢页。
        repeat(2) { rule.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(width * 0.1f, height * 0.5f)) }; rule.mainClock.advanceTimeBy(60) }
        settle()
        assertEquals(3, store.placeOf("30")?.item)
    }

    @Test fun comicScroll() {
        store.updateComic(paged = false)
        val model = comic()
        render { ComicReader(model, store, 30.dp, 10.dp, {}, {}, {}) {} }
        settle()
        shoot("comic-scroll")
        store.updateComic(paged = true)
    }

    /** 一页一页翻完第一章，内容一字不漏，再进入第二章。 */
    @Test fun novelReader() {
        val model = novel()
        render { NovelReader(model, store, 30.dp, 10.dp, {}, {}, {}) {} }
        settle(8)
        shoot("novel")
        var turns = 0
        while (model.place.post == "21" && turns++ < 60) {
            val before = model.place
            rule.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(width * 0.9f, height * 0.5f)) }
            settle(2)
            assertTrue("没有翻动：$before", model.place != before)
        }
        assertEquals("22", model.place.post)
        assertTrue(turns > 3)
        shoot("novel-next")
        store.updateNovel(paper = Paper.Night, paged = false)
        settle()
        shoot("novel-night")
        store.updateNovel(paper = Paper.Cream, paged = true)
    }

    @Test fun pagination() {
        render {
            val measurer = androidx.compose.ui.text.rememberTextMeasurer(0)
            androidx.compose.runtime.remember {
                val section = novel().sections.first()
                val style = androidx.compose.ui.text.TextStyle(fontSize = androidx.compose.ui.unit.TextUnit(19f, androidx.compose.ui.unit.TextUnitType.Sp))
                val pages = paginate(section.paragraphs, 700, 12, 90) { block, _ ->
                    measurer.measure(block.plain(), style, constraints = androidx.compose.ui.unit.Constraints(maxWidth = 500))
                }
                assertTrue(pages.size > 3)
                assertEquals(section.paragraphs.joinToString("") { (it as Block.Text).plain() },
                    pages.flatMap { it.pieces }.joinToString("") { (it.block as Block.Text).plain() })
                // 高度小得离谱时也要能结束。
                assertTrue(paginate(section.paragraphs.take(2), 3, 1, 0) { block, _ -> measurer.measure(block.plain(), style, constraints = androidx.compose.ui.unit.Constraints(maxWidth = 500)) }.isNotEmpty())
                true
            }
        }
        rule.mainClock.advanceTimeBy(100)
    }

    private fun library(novels: Boolean): BoardModel {
        val titles = if (novels) listOf("[个人翻译][长篇][栗子]一周一次去看雪的那些事（2026.12.13更新至第43话）", "【个翻】【馒头】热可可与围巾【12.11第十七话】", "【翻譯】[晚野]河边的芦苇")
            else listOf("【雪见汉化组】[栗子]初雪 12", "【霜月汉化组】[馒头] 围巾绕了两圈 第 103 话", "[晚野]《冬日选集2》-热可可的日常", "【雪见汉化组】[原作：栗子／漫画：馒头]与雪一同入眠 02")
        store.saveCover(Work.of("【雪见汉化组】[栗子]初雪 12"), shot.format(1))
        Images.put(shot.format(1), 540, sample(540, 760))
        Images.put(shot.format(1), 240, sample(240, 340))
        store.remember(ThreadRecord("1", titles[0], board = if (novels) "轻小说/译文区" else "中文百合漫画区", page = 1, pages = 2, floor = "1", post = "1"))
        return BoardModel(if (novels) Boards.novel else Boards.manga, scope).apply {
            show(BoardPage(if (novels) "轻小说/译文区" else "中文百合漫画区", listOf(BoardFilter("全部", Forum.boardUrl(board.id)), BoardFilter("最新", "a")),
                listOf(BoardFilter("長篇連載", "b"), BoardFilter("短篇漫畫", "c")), emptyList(),
                titles.mapIndexed { index, title -> ThreadItem("${index + 1}", title, author = "栗子", views = "1280", replies = "36") }, 1, 1))
        }
    }

    @Test fun manga() { val model = library(false); render { LibraryPage(model, false, store, PaddingValues(top = 40.dp, bottom = 100.dp), {}, {}, {}) {} }; shoot("manga") }
    @Test fun novels() { val model = library(true); render { LibraryPage(model, true, store, PaddingValues(top = 40.dp, bottom = 100.dp), {}, {}, {}) {} }; shoot("novels") }

    @Test fun chat() {
        val model = ChatModel("8", "馒头", scope).apply { show(AccountParser.conversation(AccountFixtures.chat)) }
        render { ChatScreen(model, store, padding, actions) {} }
        shoot("chat")
    }

    @Test fun credits() {
        val model = PagedModel<List<FeedTab>, CreditEntry>("积分记录", Forum.creditUrl, scope, { it }, Forum::credits)
        AccountPages.credits(AccountFixtures.credits).let { model.show(Paged(it.tabs, it.entries, 1)) }
        render { CreditsScreen(model, listOf("总积分" to "128", "积分" to "36 点", "对象" to "520"), padding, actions) }
        shoot("credits")
    }

    @Test fun profileEdit() {
        val model = ProfileEditModel(scope).apply { show(SpaceParser.form(AccountFixtures.edit, "input[name=profilesubmit]"), AccountPages.profileItems(AccountFixtures.edit)) }
        render { ProfileEditScreen(model, padding, actions) {} }
        rule.onNodeWithText("女").performClick()
        assertEquals("2", model.changes["gender"])
        shoot("profile-edit")
    }

    @Test fun waits() {
        render {
            androidx.compose.foundation.layout.Column { Wait.entries.chunked(2).forEach { row -> Row { row.forEach { Waiting(it, Modifier.weight(1f)) } } }; MoreDots() }
        }
        shoot("waits")
    }

    @Test fun diary() {
        val model = FeedModel("日志", "${ForumHost}home.php?do=blog", null, scope).apply { show(SpaceParser.feed(SpaceFixtures.blogs)) }
        render(true) { FeedScreen(model, store, padding, actions) }
        shoot("diary-dark")
    }

    /** 选满后不能再多选；提交带上选中的编号。 */
    @Test fun postParts() {
        val blocks = ForumParser.blocks(org.jsoup.Jsoup.parseBodyFragment(PostFixtures.poll + PostFixtures.parts, ForumHost).body())
        val post = Post("1", "2", "栗子", "7", null, "", blocks)
        var sent: List<String>? = null
        val tools = PostTools.Local(PostTools.Actions({ sent = it }, {}, {}, {}, {}, {}), post)
        render {
            androidx.compose.foundation.layout.Column(Modifier.padding(top = 60.dp, start = 16.dp, end = 16.dp).background(Theme.colors.card), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                blocks.forEach { BlockView(it, 1.4f, 16, {}, tools) { _, _ -> } }
            }
        }
        rule.mainClock.advanceTimeBy(300)
        rule.onNodeWithContentDescription("先堆雪人").performClick()
        rule.onNodeWithText("答案在这里").performClick()
        shoot("post-parts")
        rule.onNodeWithText("投票").performClick()
        ShadowLooper.idleMainLooper(); rule.mainClock.advanceTimeBy(200)
        assertEquals(listOf("35215"), sent)
    }

    @Test fun covers() {
        val names = listOf("晚野秋行《围炉百合夜话》", "雪天", "沉默寡言的我怎么会被超有人气的她缠上？", "Whisper Me a Love Song", "ラブー・ストーリー", "围巾绕了两圈")
        render {
            androidx.compose.foundation.layout.Column(Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp)) {
                listOf(44 to 60, 50 to 68, 72 to 100).forEach { (w, h) -> Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    names.take(if (w > 60) 4 else 6).forEach { BookCover(Work(it), null, Modifier.size(w.dp, h.dp), small = true) } } }
                Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) { listOf(0, 2, 3).forEach { BookCover(Work(names[it]), null, Modifier.size(112.dp, 152.dp)) } }
            }
        }
        shoot("covers")
        assertEquals("围炉百合夜话", slipTitle(names[0], 8))
        assertEquals("晚野", slipTitle("晚野，秋行的长长故事", 4))
    }

    @Test fun rateSheet() {
        val post = Post("1", "2", "栗子", "7", null, "", emptyList())
        var sent = ""
        render { RateSheet(Judging(ThreadModel("1", "", 1, null, scope), post, true), scope, {}, { _, _ -> PostTools.rateForm(PostFixtures.rate) }, { _, score, reason -> sent = score + reason }) {} }
        rule.mainClock.advanceTimeBy(800); ShadowLooper.idleMainLooper(); rule.mainClock.advanceTimeBy(300)
        rule.onNodeWithText("我很赞同").performClick()
        shoot("rate")
        rule.onNodeWithText("评分").performClick()
        ShadowLooper.idleMainLooper()
        assertEquals("+1我很赞同", sent)
    }

    /** 投票选项跟草稿一起保存。 */
    @Test fun composePoll() {
        val model = ComposeModel(Board("5", "動漫區"), store, scope).apply { show(SiteForm("", emptyList(), mapOf("typeid" to listOf(Choice("3", "杂谈"))))) }
        model.togglePoll(true)
        model.editOption(0, "堆雪人"); model.editOption(1, "喝热可可"); model.addOption()
        render { ComposeScreen(model, padding, actions) {} }
        shoot("compose-poll")
        assertEquals(listOf("堆雪人", "喝热可可"), ComposeModel(Board("5", "動漫區"), store, scope).choices)
        assertEquals("1", model.pollFields()["maxchoices"])
        model.togglePoll(false)
        assertEquals("", store.draft("thread:5:poll"))
    }

    /** 整个应用能启动，标签可以切换。 */
    @Test fun app() {
        render { KuriApp(store) }
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithContentDescription("书架").performClick()
        rule.mainClock.advanceTimeBy(800)
        rule.onNodeWithText("书架还是空的").assertExists()
        shoot("app")
    }

    @Test fun icon() {
        render {
            Row(Modifier.align(Alignment.Center)) {
                Box(Modifier.padding(8.dp).size(170.dp).clip(CircleShape).background(Color(0xFFF8EBD3)), contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.requiredSize(255.dp))
                }
                Box(Modifier.padding(8.dp).size(170.dp).clip(CircleShape).background(Color(0xFFD9E5CF)), contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.ic_launcher_monochrome), null, Modifier.requiredSize(255.dp), colorFilter = ColorFilter.tint(Color(0xFF2F4A2A)))
                }
                Box(Modifier.padding(8.dp).size(48.dp).clip(CircleShape).background(Color(0xFFF8EBD3)), contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.requiredSize(72.dp))
                }
            }
        }
        shoot("icon")
    }
}
