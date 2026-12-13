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

    val reactions = """<?xml version="1.0"?><root><![CDATA[<table class="atd"><tr><td><a href="home.php?mod=spacecp&amp;ac=click&amp;op=add&amp;clickid=1&amp;idtype=blogid&amp;id=21&amp;hash=ab"><img src="static/image/click/luguo.gif" alt="" /><br />路过</a></td>
<td><a href="home.php?mod=spacecp&amp;ac=click&amp;op=add&amp;clickid=4&amp;idtype=blogid&amp;id=21&amp;hash=ab"><div class="atdc"><div class="ac2"><em>2</em></div></div><img src="static/image/click/xianhua.gif" alt="" /><br />鲜花</a></td></tr></table>
<div id="trace_div"><ul id="trace_ul"><li><div class="avt"><a href="space-uid-8.html" title="鲜花"><img src="https://bbs.yamibo.com/a8.jpg"></a></div><p><a href="space-uid-8.html" title="馒头">馒头</a></p></li></ul></div>]]></root>"""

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
        assertEquals("第一行\n第二行", words(Diary().apply { read(form["message"]!!) }).single().text)
        assertNull(form["noreply"])
        assertNull(form["go"])
        val sent = form.with(mapOf("subject" to "大雪", "makefeed" to null))
        assertEquals("大雪", sent["subject"])
        assertNull(sent["makefeed"])
        assertEquals("3", sent["friend"])
        assertEquals(1, sent.fields.count { it.first == "subject" })
    }

    private fun words(diary: Diary) = diary.pieces.filterIsInstance<Words>()
    private fun roundTrip(html: String) = Diary().apply { read(html) }.write { null }.replace("<br />", "<br>")
    private fun Words.type(at: Int, text: String) = androidx.compose.ui.text.input.TextFieldValue(this.text.replaceRange(at, at, text), androidx.compose.ui.text.TextRange(at + text.length))

    @Test fun diaryKeepsOriginal() {
        listOf(
            "看<b>图</b><img src=\"a.jpg?x=1&amp;y=2\"><br><span style=\"color:red\">红<i>斜</i></span>",
            "甲<br><img src=\"https://bbs.yamibo.com/a.jpg\"><br>乙<br>丙<br><br>丁",
            "甲<div>乙</div><div>丙</div><div>丁</div>",
            "<p style=\"text-align:center\"><img src=\"a.jpg\"></p><p>后面</p>",
            "<div align=\"left\">第一段<br>第二行</div><div align=\"left\"><br></div><div align=\"left\">第三段</div>",
            "甲<br><br><p>乙</p>",
            "<img src=\"a.jpg\"><img src=\"b.jpg\"><br><img src=\"c.jpg\">",
            "笑<img src=\"static/image/smiley/x/1.gif\" smilieid=\"1\">脸",
            "表<table><tbody><tr><td>1</td></tr></tbody></table>格",
            "1 &lt; 2 &amp; 3",
        ).forEach { assertEquals(it, roundTrip(it)) }
        // 存成草稿再读回来也一样。
        val text = "今天 <3 & 开心\n\n  缩进一行"
        val diary = Diary().apply { read(SpaceParser.toHtml(text)) }
        assertEquals(text, words(diary).single().text)
        assertEquals(text, words(Diary().apply { read(diary.draft()) }).single().text)
    }

    /** 正文里任何时候都看不到记号；旧版误存进去的也去掉。 */
    @Test fun diaryHasNoMarks() {
        val diary = Diary().apply { read("前<p align=\"center\"><img src=\"a.jpg\"></p>后") }
        assertEquals(listOf("前", "后"), words(diary).map { it.text })
        assertEquals(1, diary.pieces.count { it is Figure })
        assertEquals("前<br>后", roundTrip("前<br>[段落2][原图3][/段落2]后"))
        assertEquals("甲<br /><img data-photo=\"2\"><br />乙", Diary.upgrade("甲\n[图2]\n[粗体1]乙[/粗体1]"))
    }

    @Test fun diaryEditing() {
        val diary = Diary().apply { read("早上<strong>下雪</strong>了") }
        val first = words(diary).single()
        diary.focus(first)
        // 接着粗体写还是粗体，改动不影响别处。
        diary.edit(first, first.type(4, "啦"))
        assertEquals("早上<strong>下雪啦</strong>了", diary.write { null })
        first.value = first.value.copy(selection = androidx.compose.ui.text.TextRange(2, 5))
        assertTrue(diary.active(Style.Bold))
        diary.toggle(Style.Bold)
        assertEquals("早上下雪啦了", diary.write { null })
        // 没选文字时先开斜体再写。
        first.value = first.value.copy(selection = androidx.compose.ui.text.TextRange(6))
        diary.toggle(Style.Italic)
        diary.edit(first, first.type(6, "！"))
        assertEquals("早上下雪啦了<em>！</em>", diary.write { null })

        // 在中间插图，再在后面接着写。
        first.value = first.value.copy(selection = androidx.compose.ui.text.TextRange(2))
        val photo = Photo(1, null, Uploaded("<img src=\"x.jpg\">", emptyMap()))
        diary.insert(listOf(photo, Photo(2, null, Uploaded("<img src=\"y.jpg\">", emptyMap()))))
        val rest = diary.focused!!
        diary.edit(rest, rest.type(0, "看，"))
        assertEquals("早上<br /><img src=\"x.jpg\"><br /><img src=\"y.jpg\"><br />看，下雪啦了<em>！</em>", diary.write { it.done?.code })
        assertEquals("早上<br /><img data-photo=\"1\"><br /><img data-photo=\"2\"><br />看，下雪啦了<em>！</em>", diary.draft())
        // 第一次退格只选中图片，第二次才删。
        assertNull(diary.backspace(rest))
        assertEquals(2, diary.photos.size)
        assertEquals(2, diary.backspace(rest)!!.photo!!.number)
        diary.remove(diary.pieces.first { it is Figure } as Figure)
        assertEquals("早上<br />看，下雪啦了<em>！</em>", diary.write { null })
    }

    /** 表情是两个编码单元，换成另一个表情时不能拆开。 */
    @Test fun diaryEmoji() {
        val diary = Diary().apply { read("笑🙂") }
        val first = words(diary).single()
        diary.edit(first, androidx.compose.ui.text.input.TextFieldValue("笑😀"))
        assertEquals("笑😀", first.runs.joinToString("") { it.text })
        assertEquals("笑😀", diary.write { null })
    }

    @Test fun versions() {
        assertTrue(Updates.newer("0.1.10", "0.1.9"))
        assertTrue(Updates.newer("0.2", "0.1.9"))
        assertTrue(!Updates.newer("0.1.1", "0.1.1"))
        assertTrue(!Updates.newer("0.1.0", "0.1.1"))
    }

    /** 隐私拦截页只有电脑版，手机版的提示要能认出来。 */
    @Test fun privateSpace() {
        val mobile = """<html><body><div class="jump_c"><p>您访问的页面无手机页面，是否进一步访问电脑版？</p></div></body></html>"""
        assertTrue(SpaceParser.noMobilePage(assertThrows(ForumNotice::class.java) { SpaceParser.feed(mobile) }.message))
        assertTrue(!SpaceParser.noMobilePage("没有权限"))
        assertTrue(SpaceParser.isPrivate("""<div id="ct"><h2 class="xs2">抱歉！由于 馒头 的隐私设置，您不能访问当前内容</h2></div>"""))
        // 日志里写到「隐私设置」不算。
        assertTrue(!SpaceParser.isPrivate("""<div id="ct"><h2>馒头的记录</h2><p>改了隐私设置，您不能访问当前内容</p></div>"""))
    }

    @Test fun reactions() {
        val data = SpaceParser.reactions(SpaceFixtures.reactions)
        assertEquals(listOf("路过" to 0, "鲜花" to 2), data.items.map { it.name to it.count })
        assertEquals("4", data.items[1].id)
        assertTrue(data.items[1].link.startsWith("https://bbs.yamibo.com/home.php?mod=spacecp&ac=click&op=add"))
        assertEquals(Reactor("8", "馒头", "https://bbs.yamibo.com/a8.jpg", "鲜花"), data.people.single())
        SpaceParser.requireReacted("<root><![CDATA[<h3><em>提示信息</em></h3><div class=\"c altw\"><div class=\"alert_error\">表态完成<script>errorhandle_x('表态完成', {'id':'21'});</script></div></div>]]></root>")
        assertEquals("抱歉，您尚未进行正常的表态操作", assertThrows(ForumNotice::class.java) {
            SpaceParser.requireReacted("<root><![CDATA[<h3><em>提示信息</em></h3><div><div class=\"alert_error\">抱歉，您尚未进行正常的表态操作</div></div><p><button><strong>确定</strong></button></p>]]></root>") }.message)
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
