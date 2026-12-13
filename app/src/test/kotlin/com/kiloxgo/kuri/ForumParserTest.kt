package com.kiloxgo.kuri

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class ForumParserTest {
    @Test fun homeGroupsAndBanners() {
        val home = ForumParser.home(Fixtures.home)
        assertEquals(listOf("江湖", "庙堂"), home.groups.map { it.name })
        assertEquals(Board("5", "動漫區", "动画与漫画讨论", 592), home.groups[0].boards[0])
        assertEquals("https://bbs.yamibo.com/data/i16.gif", home.groups[1].boards[0].icon)
        assertEquals("100", ForumParser.threadId(home.banners.single().link))
    }

    @Test fun boardThreadsAndPaging() {
        val board = ForumParser.board(Fixtures.board)
        assertEquals(1 to 1436, board.page to board.pages)
        assertEquals(listOf("90", "556", "571", "583", "597"), board.threads.map { it.id })
        assertTrue(board.threads[0].pinned)
        val item = board.threads[1]
        assertEquals("投票", item.badge)
        assertEquals("栗子馒头", item.author)
        assertEquals("动画讨论", item.type)
        assertEquals("7228", item.views)
        assertEquals(4, board.sorts.size)
        assertEquals("52", board.children.single().id)
    }

    @Test fun threadContent() {
        val thread = ForumParser.thread(Fixtures.thread)
        assertEquals("冬天适合重温的百合动画，来聊聊你的片单", thread.title)
        assertEquals("动画讨论", thread.type)
        assertEquals("5", thread.boardId)
        assertEquals("531", thread.replies)
        assertEquals(27, thread.pages)
        assertEquals("1001", thread.ownerId)
        // 点评也是 .plc，不能算成楼层。
        assertEquals(listOf("1", "2", "3"), thread.posts.map { it.floor })
        val first = thread.posts[0]
        assertEquals("2026-12-12 21:01", first.time)
        assertEquals("18 人评分 · 积分 +63", first.rating)
        assertEquals(Comment("夜航船", "先收藏了，周末慢慢看", "2026-12-12 22:00"), first.comments.single())
        assertEquals(listOf(Block.Notice::class, Block.Text::class, Block.Image::class, Block.Text::class, Block.Poll::class),
            first.blocks.map { it::class })
        val text = first.blocks[1] as Block.Text
        assertTrue(text.spans.any { it.bold && it.text == "节奏慢一点、画面干净" })
        assertTrue(text.spans.any { it.link == "https://example.com/list" })
        assertEquals("https://bbs.yamibo.com/data/attachment/forum/a.png", (first.blocks[2] as Block.Image).url)
        val reply = thread.posts[1].blocks
        assertEquals("栗子馒头 发表于 2026-12-12 21:01\n节奏慢一点、画面干净的最好", (reply[0] as Block.Quote).text)
        // 表情留在文字行内。
        assertEquals("https://bbs.yamibo.com/static/image/smiley/x/1.gif", (reply.single { it is Block.Text } as Block.Text).spans.last().smiley)
    }

    @Test fun lazyAttachmentOutsideMessage() {
        val post = ForumParser.thread("""<div class="plc" id="pid9"><div class="message">正文</div>
<div class="img_one"><img id="aimg_9" src="static/image/common/none.gif" zoomfile="data/attachment/forum/z.jpg"></div></div>""").posts.single()
        assertEquals("https://bbs.yamibo.com/data/attachment/forum/z.jpg", (post.blocks[1] as Block.Image).url)
    }

    @Test fun noticePageIsAnError() {
        assertEquals("查无此区", assertThrows(ForumNotice::class.java) { ForumParser.board(Fixtures.notice) }.message)
    }

    /** 用真实页面检查：-Pkuri.live=<目录>。页面不随仓库保存。 */
    @Test fun livePages() {
        val dir = System.getProperty("kuri.live")?.let(::File)
        assumeTrue(dir != null)
        val home = ForumParser.home(File(dir, "bbs.html").readText())
        println("HOME ${home.groups} banners=${home.banners.size}")
        val board = ForumParser.board(File(dir, "f.html").readText())
        println("BOARD ${board.name} ${board.page}/${board.pages} threads=${board.threads.size} types=${board.types.size} " +
            "images=${board.threads.sumOf { it.images.size }}")
        val normal = board.threads.filter { !it.pinned }
        assertTrue(normal.isNotEmpty() && normal.all { it.title.isNotBlank() && it.author.isNotBlank() && it.replies.isNotBlank() })
        listOf("t.html", "t2.html", "t3.html").forEach { name ->
            val thread = ForumParser.thread(File(dir, name).readText())
            println("THREAD ${thread.title} ${thread.page}/${thread.pages} floors=${thread.posts.map { it.floor }} " +
                "blocks=${thread.posts.flatMap { it.blocks }.groupingBy { it::class.simpleName }.eachCount()}")
            thread.posts.filter { it.floor.isBlank() || it.blocks.isEmpty() || it.time.isBlank() }.forEach { println("THREAD bad: $it") }
            assertTrue(thread.posts.isNotEmpty() && thread.posts.all { it.floor.isNotBlank() && it.time.isNotBlank() })
        }
    }

    private fun blocks(html: String) = ForumParser.blocks(org.jsoup.Jsoup.parseBodyFragment(html, ForumHost).body())

    @Test fun openPoll() {
        val poll = blocks(PostFixtures.poll).single() as Block.Poll
        assertTrue(poll.open)
        assertEquals(2, poll.limit)
        assertEquals(505, poll.voters)
        assertEquals(listOf("35215", "35216"), poll.options.map { it.id })
        assertEquals("先堆雪人", poll.options[0].text)
        assertEquals(0.6f, poll.options[0].share!!, 0.001f)
        assertEquals(303, poll.options[0].votes)
        assertEquals("https://bbs.yamibo.com/data/attachment/forum/a.jpg.thumb.jpg", poll.options[1].image)
        assertEquals(listOf("还剩 121 天 55 分钟", "此为公开投票，其他人可看到您的投票项目"), poll.notes)
        val form = SpaceParser.form(PostFixtures.poll, "input[name^=pollanswers]")
        assertEquals(listOf("formhash"), form.fields.map { it.first })
        assertTrue("action=votepoll" in form.action && "tid=575822" in form.action)
    }

    @Test fun closedPoll() {
        val poll = blocks("""<div class="poll cl"><form><div class="poll_txt">单选投票 , 投票后结果可见, 共有 39 人参与投票</div><div class="poll_txt">投票已经结束</div>
<div class="poll_box"><p><label>1.没有</label></p><span class="xi1">该投票已经关闭或者过期，不能投票</span></div></form></div>""").single() as Block.Poll
        assertEquals(false, poll.open)
        assertEquals(1, poll.limit)
        assertEquals(null, poll.options[0].share)
        assertEquals(listOf("投票已经结束", "投票后才能看到结果", "该投票已经关闭或者过期，不能投票"), poll.notes)
    }

    @Test fun postParts() {
        val parts = blocks(PostFixtures.parts)
        val fold = parts[0] as Block.Collapse
        assertEquals("答案在这里", fold.title)
        assertEquals(listOf(Block.Locked::class, Block.Image::class), fold.blocks.map { it::class })
        assertEquals("a = 1\n  b = 2", (parts[1] as Block.Code).text)
        assertEquals("https://player.example.com/v?id=1", (parts[2] as Block.Media).url)
        // 折叠里的图片也算进整帖图片。
        assertEquals(1, parts.flat.count { it is Block.Image })
    }

    @Test fun rating() {
        val form = PostTools.rateForm(PostFixtures.rate)
        assertEquals(RateForm("score1", listOf("+5", "+1"), listOf("我很赞同")), form)
        assertEquals(listOf(Rating("白茶", "+2", time = "2026-11-26 04:27")), PostTools.ratings(PostFixtures.ratings))
        SpaceParser.requireDialog("<root><![CDATA[<script>succeedhandle_kuri('a', '感谢您的参与', {});</script>]]></root>")
        assertEquals("抱歉，您不能给自己发表的帖子评分", org.junit.Assert.assertThrows(ForumNotice::class.java) {
            SpaceParser.requireDialog("<root><![CDATA[抱歉，您不能给自己发表的帖子评分<script>errorhandle_kuri('抱歉，您不能给自己发表的帖子评分', {});</script>]]></root>") }.message)
        org.junit.Assert.assertThrows(ForumNotice::class.java) { SpaceParser.requireDialog("<root><![CDATA[]]></root>") }
    }
}
