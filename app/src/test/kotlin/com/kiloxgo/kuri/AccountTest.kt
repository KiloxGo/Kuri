package com.kiloxgo.kuri

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** 接口结构取自论坛，内容是虚构的。 */
internal object AccountFixtures {
    fun json(variables: String, uid: String = "7") = """{"Version":"4","Variables":{"member_uid":"$uid","notice":{"newpush":"0","newpm":"2","newprompt":"3","newmypost":"0"},$variables}}"""

    val chat = json(""""list":[{"plid":"1","pmid":"12","msgfromid":"7","msgfrom":"栗子","message":"好呀，周六见","dateline":"1796735600"},
        {"plid":"1","pmid":"11","msgfromid":"8","msgfrom":"馒头","message":"周末一起去看雪吗？","dateline":"1796730000"}],"count":"12","perpage":"5","page":"3"""")

    val credits = """<html><body><ul><li class="mon"><a href="home.php?mod=spacecp&amp;ac=credit&amp;op=log&amp;mobile=2">全部</a></li><li><a href="home.php?mod=spacecp&amp;ac=credit&amp;op=log&amp;income=1&amp;mobile=2">收入</a></li>
<li><a href="home.php?mod=spacecp&amp;ac=credit&amp;op=log&amp;income=-1&amp;mobile=2">支出</a></li><li><a href="home.php?mod=spacecp&amp;ac=credit&amp;op=rule&amp;mobile=2">积分规则</a></li></ul>
<ul><li class="cl"><p class="flex-box"><span> 天天打卡</span> <span>对象 <span class="xi1">+2</span></span></p><p class="flex-box"><span class="txt"> 天天打卡</span> <span class="mtime">2026-12-13 16:29</span></p></li>
<li class="cl"><p class="flex-box"><span>附件下载</span> <span>对象 <span class="xi1">-1</span></span></p><p class="flex-box"><span class="txt">下载</span> <span class="mtime">2026-11-23 18:45</span></p></li></ul></body></html>"""

    val album = """<html><body><div class="album_view"><div class="albumname z">雪天</div></div><ul><li><div class="album_pic c"><a href="home.php?mod=space&amp;uid=7&amp;do=album&amp;picid=5&amp;mobile=2"><img src="data/attachment/album/202612/13/a.jpg.thumb.jpg" alt=""></a></div></li></ul></body></html>"""
    val albums = """<html><body><div class="dhnv"><a href="home.php?mod=space&amp;do=album&amp;view=me&amp;mobile=2" class="flex mon">我的相册</a></div><ul><li><div class="album_pic c"><a href="home.php?mod=space&amp;uid=7&amp;do=album&amp;id=22&amp;mobile=2"><img src="data/cover.jpg"><p>雪天</p></a></div></li></ul></body></html>"""

    private fun privacy(name: String) = """<td class="p"><select name="privacy[$name]"><option value="0" selected>公开</option><option value="1">好友可见</option><option value="3">保密</option></select></td>"""
    val edit = """<html><body><form action="home.php?mod=spacecp&amp;ac=profile&amp;op=base" method="post"><input type="hidden" name="formhash" value="abcd1234"><table>
<tr id="tr_bio"><th>自我介绍</th><td id="td_bio"><textarea name="bio">喜欢雪天</textarea><p class="d"></p></td>${privacy("bio")}</tr>
<tr id="tr_gender"><th>性别</th><td id="td_gender"><select name="gender"><option value="0" selected>保密</option><option value="1">男</option><option value="2">女</option></select></td>${privacy("gender")}</tr>
<tr id="tr_birthcity"><th>出生地</th><td id="td_birthcity"><div id="birthdistrictbox"><select name="birthcountry"><option value="">-国家或地区-</option></select></div></td>${privacy("birthcity")}</tr>
<tr id="tr_lookingfor"><th>交友目的</th><td id="td_lookingfor"><input type="text" name="lookingfor" value=""><p class="d">希望在网站找到什么样的朋友</p></td>${privacy("lookingfor")}</tr>
</table><input type="hidden" name="profilesubmit" value="true"></form></body></html>"""
}

@RunWith(RobolectricTestRunner::class)
class AccountTest {
    @Test fun titles() {
        fun check(title: String, name: String, author: String, group: String, chapter: String, note: String = "") =
            assertEquals(title, Work(name, author, group, chapter, note), Work.of(title))
        check("【提灯汉化组】[晚野]我推的V是我的学生 15.1", "我推的V是我的学生", "晚野", "提灯汉化组", "第 15.1 话")
        check("【霜月汉化组】[蓬餅] 雪天的男人 第 103 话", "雪天的男人", "蓬餅", "霜月汉化组", "第 103 话")
        check("[个人翻译][长篇][羽田]一周一次的那些事（2026.12.13更新至第437话）", "一周一次的那些事", "羽田", "个人翻译", "", "2026.12.13更新至第437话")
        check("《热可可》-醉醺醺的日常", "《热可可》-醉醺醺的日常", "", "", "")
        check("【个翻】【馒头】热可可与围巾。【12.11第十七话】", "热可可与围巾。", "馒头", "个翻", "", "12.11第十七话")
        // 整个标题都在括号里时不能拆成空的。
        check("【通知】", "【通知】", "", "", "")
        check("2026", "2026", "", "", "")
    }

    @Test fun overviewAndLogin() {
        val value = AccountParser.overview(AccountFixtures.json(""""space":{"blogs":"8","posts":"7"}"""))
        assertEquals(8, value.counts["blogs"])
        assertEquals(3 to 2, value.notices to value.messages)
        assertThrows(LoginRequired::class.java) { AccountParser.overview(AccountFixtures.json(""""space":{}""", "0")) }
        assertThrows(ForumNotice::class.java) { AccountParser.overview("<html>防护页</html>") }
    }

    @Test fun messages() {
        // PHP 的列表有时是对象。
        val (dialogs, pages) = AccountParser.dialogs(AccountFixtures.json(""""list":{"3":{"touid":"8","tousername":"馒头","message":"周六见 &lt;3","lastdateline":"1796735600","isnew":"1"}},"count":"16","perpage":"15""""))
        assertEquals("8", dialogs.single().uid)
        assertEquals("周六见 <3", dialogs.single().text)
        assertTrue(dialogs.single().unread)
        assertEquals(2, pages)
        val chat = AccountParser.conversation(AccountFixtures.chat)
        // 旧的在前，新的在后。
        assertEquals(listOf("11", "12"), chat.messages.map { it.id })
        assertEquals("7" to 3, chat.self to chat.page)
        assertTrue(AccountParser.conversation(AccountFixtures.json(""""list":[],"count":null,"page":"0"""")).messages.isEmpty())
    }

    @Test fun favorites() {
        val (items, pages) = AccountParser.favorites(AccountFixtures.json(""""list":[{"favid":"3","id":"571","title":"初雪","author":"栗子","replies":"4","dateline":"1796735600"}],"count":"21","perpage":"20""""))
        assertEquals("571", items.single().thread)
        assertEquals(2, pages)
    }

    @Test fun creditsAndAlbums() {
        val credits = AccountPages.credits(AccountFixtures.credits)
        assertEquals(listOf("全部", "收入", "支出"), credits.tabs.map { it.name })
        assertEquals(listOf("对象 +2", "对象 -1"), credits.entries.map { it.change })
        assertEquals("2026-12-13 16:29", credits.entries.first().time)
        assertEquals("22", AccountPages.albums(AccountFixtures.albums).albums.single().id)
        val album = AccountPages.albums(AccountFixtures.album)
        assertEquals("雪天", album.name)
        assertEquals("https://bbs.yamibo.com/data/attachment/album/202612/13/a.jpg", album.pictures.single())
        assertTrue(album.albums.isEmpty())
    }

    @Test fun profileForm() {
        val form = SpaceParser.form(AccountFixtures.edit, "input[name=profilesubmit]")
        val items = AccountPages.profileItems(AccountFixtures.edit)
        assertEquals(listOf("bio", "gender", "birthcountry", "lookingfor"), items.map { it.name })
        assertEquals("privacy[gender]", items[1].privacy)
        assertEquals("birth", items[2].region)
        assertEquals("privacy[birthcity]", items[2].privacy)
        assertEquals("喜欢雪天", form["bio"])
        // 改一项时其余字段原样带回。
        val sent = form.with(mapOf("lookingfor" to "书友"))
        assertEquals("喜欢雪天", sent["bio"])
        assertEquals("abcd1234", sent["formhash"])
        SpaceParser.requireSuccess("<script>parent.show_success('资料更新成功');</script>", "a", "a")
        assertEquals("长度超出限制", assertThrows(ForumNotice::class.java) {
            SpaceParser.requireSuccess("<script>parent.show_error('bio', '长度超出限制');</script>", "a", "a") }.message)
    }

    @Test fun districts() {
        val xml = "<?xml version=\"1.0\"?><root><![CDATA[<select name=\"birthcountry\"><option value=\"\">-</option><option did=\"1\" value=\"中国\">中国</option></select>" +
            "<select name=\"birthprovince\"><option value=\"\">-</option><option did=\"3\" value=\"河北省\">河北省</option></select>]]></root>"
        assertEquals(listOf(District("1", "中国")), DistrictParser.options(xml, 0))
        assertEquals(listOf(District("3", "河北省")), DistrictParser.options(xml, 1))
        assertTrue(DistrictParser.options(xml, 2).isEmpty())
    }

    @Test fun uploads() {
        assertEquals(Ticket("7", "0123456789abcdef0123456789abcdef"), UploadParser.ticket("uploadformdata:{uid:\"7\", hash:\"0123456789abcdef0123456789abcdef\"}"))
        assertEquals(Ticket("7", "ab12"), UploadParser.ticket("post_params: {\"uid\" : \"7\", \"hash\":\"ab12\"}"))
        assertThrows(ForumNotice::class.java) { UploadParser.ticket("<p>没有权限</p>") }
        val sent = UploadParser.attachment("DISCUZUPLOAD|1|0|88|1|202612/13/a.jpg|image.jpg|0")
        assertEquals("[attachimg]88[/attachimg]", sent.code)
        assertEquals(setOf("attachnew[88][description]"), sent.fields.keys)
        assertEquals("图片分辨率太高", assertThrows(ForumNotice::class.java) { UploadParser.attachment("DISCUZUPLOAD|1|13|0|0||a.jpg|0") }.message)
        assertEquals("https://bbs.yamibo.com/uc_server/index.php?m=user&a=rectavatar&base64=yes",
            Forum.avatarTarget("data('stl_src,https://bbs.yamibo.com/uc_server/index.php?m=user&a=rectavatar&base64=yes,avatar')"))
    }

    @Test fun signDays() {
        fun row(name: String, time: String) = CreditEntry(name, "", "", time)
        val days = SignLog.days(listOf(row("天天打卡", "2026-12-12 08:00"), row("天天打卡", "2026-12-11 23:10"), row("发表回复", "2026-12-10 09:00"), row("天天打卡", "2026-12-9 09:00")))
        assertEquals(3, days.size)
        assertEquals(2, SignLog.streak(days, java.time.LocalDate.of(2026, 12, 13)))
        assertEquals(0, SignLog.streak(days, java.time.LocalDate.of(2026, 12, 14)))
    }

    @Test fun avatarPath() = assertEquals("https://bbs.yamibo.com/uc_server/data/avatar/000/12/34/56_avatar_middle.jpg", Forum.avatarUrl("123456"))

    private fun post(id: String, vararg blocks: Block) = Post(id, id, "栗子", "7", null, "", blocks.toList())

    @Test fun sections() {
        val text = Block.Text(listOf(Span("第一章 雪\n\n　　早上推开窗，"), Span("屋顶", bold = true), Span("白了。\n  第二段")))
        val section = Section(post("1", text), 1)
        assertEquals("第一章 雪", section.title)
        assertEquals(listOf("早上推开窗，屋顶白了。", "第二段"), section.paragraphs.map { (it as Block.Text).plain() })
        assertTrue((section.paragraphs[0] as Block.Text).spans[1].bold)
        assertEquals("窗，屋", (section.paragraphs[0] as Block.Text).slice(4, 7).plain())
        assertFalse(Section(post("2", Block.Text(listOf(Span("只有一段")))), 1).paragraphs.isEmpty())
    }

    @Test fun chapters() {
        val text = Block.Text(listOf(Span("01", link = "${ForumHost}thread-100-1-1.html"), Span(" "), Span("02", link = "${ForumHost}forum.php?mod=viewthread&tid=200"),
            Span("03", link = "${ForumHost}thread-300-1-1.html"), Span("官网", link = "https://example.com/")))
        assertEquals(listOf("01", "02"), chapterLinks(listOf(Section(post("1", text), 1)), "300").map { it.text })
    }

    @Test fun places() {
        val pages = listOf(NovelPage(0, 0, true, emptyList()), NovelPage(0, 120, false, emptyList()), NovelPage(3, 0, false, emptyList()))
        assertEquals(0, pageOf(pages, Place()))
        assertEquals(1, pageOf(pages, Place(item = 0, at = 200)))
        assertEquals(1, pageOf(pages, Place(item = 2)))
        assertEquals(2, pageOf(pages, Place(item = 9)))
        assertNull(Boards.writings.find { it == "30" })
    }
}
