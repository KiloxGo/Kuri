package com.kiloxgo.kuri

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** 结构取自论坛手机版，内容是虚构的。 */
internal object SpaceFixtures {
    private fun face(uid: Int) = """<a href="home.php?mod=space&amp;uid=$uid&amp;do=profile&amp;mobile=2" class="avatar mimg z"><img src="https://bbs.yamibo.com/a$uid.jpg" class="user_avatar"></a>"""
    private fun head(uid: Int, name: String, id: Int, time: String, actions: String) = """<div class="threadlist_top cl">${face(uid)}<div class="muser cl"><h3>
<a href="home.php?mod=space&amp;uid=$uid&amp;do=profile&amp;mobile=2" id="author_$id" class="mmc">$name</a></h3><div class="mtime"><span>$time</span><div class="doing_listgl y">$actions</div></div></div></div>"""

    val profile = """<html><body><div class="userinfo"><div class="user_avatar"><div class="avatar_bg"><div class="avatar_m"><img src="https://bbs.yamibo.com/a7.jpg"></div>
<h2 class="name">栗子</h2></div></div><div class="user_box cl"><ul><li><span>128</span>总积分</li><li><span>36 点</span>积分</li><li><span>520</span>对象</li></ul></div>
<div class="myinfo_list_ico cl"><ul><li><a href="home.php?mod=spacecp&amp;ac=friend&amp;op=add&amp;uid=7&amp;mobile=2">加为好友</a></li></ul></div>
<div class="myinfo_list cl"><ul><li><b>个人资料</b></li><li>UID<span>7</span></li><li>用户组<span><font color="6E2B19">百合花蕾</font></span></li><li>性别<span>保密</span></li>
<li>生日<span>-</span></li><li>星座<span>天秤座</span></li><li>最新记录<span>今天也在想晚饭吃什么</span></li><li>在线时间<span>64 小时</span></li><li>注册时间<span>2024-3-1 20:00</span></li></ul></div></div></body></html>"""

    val blogs = """<html><body><div class="dhnv flex-box cl"><a href="home.php?mod=space&amp;do=blog&amp;view=we&amp;mobile=2" class="flex">好友的日志</a>
<a href="home.php?mod=space&amp;do=blog&amp;view=me&amp;mobile=2" class="flex mon">我的日志</a></div>
<div id="dhnavs_li"><ul><li class="swiper-slide"><a href="home.php?mod=space&amp;uid=7&amp;do=blog&amp;classid=3&amp;view=me&amp;mobile=2">日记</a></li></ul></div>
<div class="threadlist_box cl"><div class="threadlist cl"><ul><li class="list cl">${head(7, "栗子", 21, "2026-12-10 22:10",
        """<a href="home.php?mod=spacecp&amp;ac=blog&amp;blogid=21&amp;op=delete&amp;mobile=2" class="dialog">删除</a><a href="home.php?mod=spacecp&amp;ac=blog&amp;blogid=21&amp;op=edit&amp;mobile=2">编辑</a>""")}
<a href="home.php?mod=space&amp;uid=7&amp;do=blog&amp;id=21&amp;mobile=2"><div class="threadlist_tit cl"><span>[日记]</span>初雪</div><div class="threadlist_mes cl">早上推开窗，对面屋顶已经白了。 ...</div></a></li>
<li class="list cl">${head(7, "栗子", 20, "2026-12-3 21:00", "")}<a href="home.php?mod=space&amp;uid=7&amp;do=blog&amp;id=20&amp;mobile=2"><div class="threadlist_tit cl">热可可配方</div><div class="threadlist_mes cl">牛奶先温，再放可可粉。</div></a></li></ul></div></div></body></html>"""

    val blog = """<html><body><div class="viewthread"><div class="view_tit"><em>[<a href="#">日记</a>]</em>初雪</div><div class="plc cl"><div class="avatar"><img src="https://bbs.yamibo.com/a7.jpg"></div>
<div class="display pi pione"><ul class="authi"><li class="mtit"><span class="y"></span><span class="z"><a href="home.php?mod=space&amp;uid=7&amp;mobile=2">栗子</a></span></li>
<li class="mtime"><span class="y"><i class="dm-eye"></i><em>23</em><i class="dm-chat-s"></i><em>1</em></span>2026-12-10 22:10</li></ul><div class="message">早上推开窗，对面屋顶已经白了。<br><br>想起去年说好要一起看雪。</div></div>
<div class="threadlist_foot cl"><ul><li><a href="home.php?mod=spacecp&amp;ac=blog&amp;blogid=21&amp;op=edit&amp;mobile=2">编辑</a></li><li><a href="home.php?mod=spacecp&amp;ac=blog&amp;blogid=21&amp;op=delete&amp;mobile=2">删除</a></li></ul></div></div></div>
<div class="doing_list_box threadlist cl"><div class="txtlist"><div class="mtit cl">日志评论</div></div><ul><li>${head(8, "馒头", 99, "2026-12-11 09:00",
        """<a href="home.php?mod=spacecp&amp;ac=comment&amp;op=reply&amp;cid=99&amp;mobile=2" class="dialog">回复</a>""")}<div id="comment_99" class="do_comment">这里也下雪了</div></li></ul></div></body></html>"""

    val doing = """<html><body><form id="mood_addform" action="home.php?mod=spacecp&amp;ac=doing&amp;view=me"><textarea name="message"></textarea></form><div class="doing_list_box threadlist cl"><ul>
<li class="doing_list_li list cl">${head(7, "栗子", 0, "2026-12-9 08:00", """<a href="home.php?mod=spacecp&amp;ac=doing&amp;op=delete&amp;doid=5&amp;id=&amp;mobile=2">删除</a><a href="home.php?mod=spacecp&amp;ac=doing&amp;op=docomment&amp;doid=5&amp;id=0&amp;mobile=2">回复</a>""")}
<div id="comment_" class="do_comment">围巾织到一半</div><div class="do_comment"><div class="quote" style="display:none;"><span></span></div></div></li></ul></div></body></html>"""

    val notice = """<html><body><div class="dhnv flex-box cl"><a href="home.php?mod=space&amp;do=pm&amp;mobile=2" class="flex">我的消息</a><a href="home.php?mod=space&amp;do=notice&amp;mobile=2" class="flex mon">我的提醒</a></div>
<div id="notice_ul" class="imglist mt10 cl"><ul><li class="cl" notice="41"><span class="mimg"><a href="home.php?mod=space&amp;uid=8&amp;mobile=2"><img src="https://bbs.yamibo.com/a8.jpg"></a></span>
<p class="mtit"><a href="home.php?mod=spacecp&amp;ac=common&amp;op=ignore&amp;mobile=2" class="dialog mico">屏蔽</a><span>2026-12-11 09:00</span></p>
<p class="mbody"><a href="home.php?mod=space&amp;uid=8&amp;mobile=2">馒头</a>对您的日志<a href="home.php?mod=space&amp;uid=7&amp;do=blog&amp;id=21&amp;mobile=2">初雪</a>做了表态</p></li></ul></div></body></html>"""

    val people = """<html><body><div id="friend_ul" class="imglist mt10 cl"><ul><li><span class="mimg"><a href="home.php?mod=space&amp;uid=8&amp;mobile=2"><img src="https://bbs.yamibo.com/a8.jpg"></a></span>
<p class="mtit"><a href="home.php?mod=space&amp;do=pm&amp;subop=view&amp;touid=8&amp;mobile=2" class="mico">发消息</a><a href="home.php?mod=space&amp;uid=8&amp;mobile=2"><span>馒头</span></a></p><p class="mtxt">喜欢雪天</p></li></ul></div></body></html>"""

    fun editor(message: String, friend: String = "3") = """<html><body><form id="scbar" action="search.php"><input name="srchtxt"></form>
<form method="post" action="home.php?mod=spacecp&amp;ac=blog&amp;blogid=21" enctype="multipart/form-data"><input type="text" name="subject" value="初雪"><textarea name="message">$message</textarea>
<select name="classid"><option value="0">------</option><option value="3" selected>日记</option><option value="addoption">+新建分类</option></select>
<select name="friend"><option value="0">全站用户可见</option><option value="3"${if (friend == "3") " selected" else ""}>仅自己可见</option><option value="4"${if (friend == "4") " selected" else ""}>凭密码可见</option></select>
<input type="checkbox" name="noreply" value="1"><input type="checkbox" name="makefeed" value="1" checked><input type="file" name="Filedata"><button type="submit" name="go" value="1">保存</button>
<input type="hidden" name="blogsubmit" value="true"><input type="hidden" name="formhash" value="abcd1234"></form></body></html>"""
}

class SpaceParserTest {
    @Test fun profile() {
        val value = SpaceParser.profile(SpaceFixtures.profile)
        assertEquals("7", value.uid)
        assertEquals("栗子", value.name)
        assertEquals("百合花蕾", value.group)
        assertEquals(listOf("总积分" to "128", "积分" to "36 点", "对象" to "520"), value.stats)
        assertEquals("今天也在想晚饭吃什么", value.signature)
        // 没填的资料不显示。
        assertFalse(value.details.any { it.first == "生日" })
        assertTrue(value.befriend!!.contains("op=add"))
    }

    @Test fun blogList() {
        val feed = SpaceParser.feed(SpaceFixtures.blogs)
        assertEquals(listOf(false, true), feed.tabs.map { it.active })
        assertEquals("日记", feed.subs.single().name)
        assertFalse(feed.canPost)
        val (first, second) = feed.entries
        assertEquals("初雪", first.title)
        assertEquals("日记", first.tag)
        assertEquals("2026-12-10 22:10", first.time)
        assertEquals("21", ForumParser.query(first.link!!, "id"))
        assertTrue(first.edit != null && first.delete != null)
        assertNull(second.edit)
        assertEquals("", second.tag)
    }

    @Test fun blogWithComment() {
        val blog = SpaceParser.blog("21", SpaceFixtures.blog)
        assertEquals("初雪", blog.title)
        assertEquals("7", blog.uid)
        assertEquals("23" to "1", blog.views to blog.replies)
        assertEquals("早上推开窗，对面屋顶已经白了。\n\n想起去年说好要一起看雪。", (blog.blocks.single() as Block.Text).spans.single().text)
        val comment = blog.comments.single()
        assertEquals("馒头", comment.name)
        assertEquals("99", comment.id)
        assertTrue(comment.reply!!.contains("cid=99"))
    }

    @Test fun doingNoticeAndPeople() {
        val doing = SpaceParser.feed(SpaceFixtures.doing)
        assertTrue(doing.canPost)
        assertEquals("5", doing.entries.single().id)
        assertEquals(1, doing.entries.single().blocks.size)
        assertTrue(doing.entries.single().reply!!.contains("op=docomment"))

        val notice = SpaceParser.feed(SpaceFixtures.notice).entries.single()
        assertEquals("41", notice.id)
        assertEquals("8", notice.uid)
        assertEquals("21", ForumParser.query(notice.link!!, "id"))

        val person = SpaceParser.feed(SpaceFixtures.people).entries.single()
        assertEquals("馒头", person.name)
        assertEquals("8", person.uid)
        assertEquals("", person.time)
    }

    /** 保存日志时，没改的设置必须原样带回，尤其是隐私。 */
    @Test fun editingKeepsPrivacy() {
        val form = SpaceParser.form(SpaceFixtures.editor("第一行&lt;br /&gt;第二行"), "input[name=blogsubmit]")
        assertTrue(form.action.startsWith("https://bbs.yamibo.com/home.php?mod=spacecp&ac=blog&blogid=21"))
        assertEquals("3", form["friend"])
        assertEquals("3", form["classid"])
        assertEquals("abcd1234", form["formhash"])
        assertEquals("第一行\n第二行", Markup.read(form["message"]!!).text)
        assertNull(form["noreply"])
        assertNull(form["go"])
        val sent = form.with(mapOf("subject" to "大雪", "makefeed" to null))
        assertEquals("大雪", sent["subject"])
        assertNull(sent["makefeed"])
        assertEquals("3", sent["friend"])
        assertEquals(1, sent.fields.count { it.first == "subject" })
    }

    private fun roundTrip(html: String) = Markup.read(html).let { Markup.write(it.text, it.marks) }

    @Test fun markup() {
        val text = "今天 <3 & 开心\n\n  缩进一行"
        val plain = Markup.read(SpaceParser.toHtml(text))
        assertEquals(text, plain.text)
        assertTrue(plain.marks.isEmpty())
        assertEquals("甲\n乙", Markup.read("<p>甲</p><p>乙</p>").text)
        // 图片和样式用记号代替，保存时原样还原。
        val rich = "看<b>图</b><img src=\"a.jpg?x=1&amp;y=2\"><br /><span style=\"color:red\">红<i>斜</i></span>"
        val marked = Markup.read(rich)
        assertEquals("看[粗体1]图[/粗体1][原图2]\n[样式3]红[斜体4]斜[/斜体4][/样式3]", marked.text)
        assertEquals(rich, roundTrip(rich).replace("<br>", "<br />"))
        // 记号被删掉一半时只丢样式，不留下没闭合的标签。
        assertEquals("看图", Markup.write("看[粗体1]图", mapOf("粗体1" to "<b>")))
    }

    @Test fun submitResult() {
        fun page(text: String) = """<html><body><div class="jump_c"><p>$text</p></div></body></html>"""
        SpaceParser.requireSuccess(page("非常感谢，回复发布成功"), "a", "a")
        SpaceParser.requireSuccess("<html><body>跳转后的页面</body></html>", "a", "b")
        assertEquals("抱歉，您两次发表间隔少于 15 秒", assertThrows(ForumNotice::class.java) {
            SpaceParser.requireSuccess(page("抱歉，您两次发表间隔少于 15 秒"), "a", "a") }.message)
        assertThrows(ForumNotice::class.java) { SpaceParser.requireSuccess("<html><body>表单又出现了</body></html>", "a", "a") }
    }
}
