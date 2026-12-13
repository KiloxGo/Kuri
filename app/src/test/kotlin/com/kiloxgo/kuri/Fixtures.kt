package com.kiloxgo.kuri

/** 按手机版模板结构手写的示例页面，内容均为虚构。 */
internal object Fixtures {
    val home = """<html><body><div class="yami-swiper"><div class="swiper-slide">
<a href="https://bbs.yamibo.com/thread-100-1-1.html"><img src="data/attachment/block/a.jpg"></a></div></div>
<div class="forumlist cl"><div class="subforumshow cl" href="#sub-forum_2"><h2><a>江湖</a></h2></div>
<div id="sub-forum_2" class="sub-forum mlist1 cl"><ul>
<li><a href="forum.php?mod=forumdisplay&amp;fid=5&amp;mobile=2" class="murl"><p class="mtit">動漫區<span class="mnum">今日 592</span></p><p class="mtxt">动画与漫画讨论</p></a></li>
<li><a href="forum.php?mod=forumdisplay&amp;fid=1030&amp;mobile=2" class="murl"><p class="mtit">示例漫画区<span class="mnum">今日 87</span></p><p class="mtxt">一起看漫画</p></a></li>
<li><a href="forum.php?mod=forumdisplay&amp;fid=1049&amp;mobile=2" class="murl"><p class="mtit">示例文学区<span class="mnum">今日 143</span></p><p class="mtxt">原创与翻译小说</p></a></li></ul></div>
<div class="subforumshow cl" href="#sub-forum_14"><h2><a>庙堂</a></h2></div>
<div id="sub-forum_14" class="sub-forum mlist1 cl"><ul>
<li><span class="micon"><a href="forum.php?mod=forumdisplay&amp;fid=16"><img src="data/i16.gif"></a></span>
<a href="forum.php?mod=forumdisplay&amp;fid=16&amp;mobile=2" class="murl"><p class="mtit">管理版</p><p class="mtxt">站务与公告</p></a></li></ul></div>
</div></body></html>"""

    private fun row(id: Int, title: String, author: String, text: String, type: String, badge: String = "") = """<li class="list">
<div class="threadlist_top cl"><a href="home.php?mod=space&amp;uid=$id" class="mimg"><img src="https://bbs.yamibo.com/uc_server/data/avatar/noavatar.svg"></a>
<div class="muser"><h3><a class="mmc">$author</a></h3><span class="mtime">2026-12-12 21:0${id % 10}</span></div></div>
<a href="forum.php?mod=viewthread&amp;tid=$id&amp;extra=page%3D1&amp;mobile=2"><div class="threadlist_tit cl">$badge<em >$title</em></div></a>
<a href="forum.php?mod=viewthread&amp;tid=$id&amp;mobile=2"><div class="threadlist_mes cl">$text ...</div></a>
<div class="threadlist_foot cl"><ul><li class="mr"><a>#$type</a></li><li><i class="dm-eye-fill"></i>${id * 13}</li><li><i class="dm-chat-s-fill"></i>${id % 90}</li></ul></div></li>"""

    private fun filter(name: String, extra: String) =
        """<li><a href="forum.php?mod=forumdisplay&amp;fid=5$extra&amp;mobile=2">$name</a></li>"""

    val board = """<html><body><div class="header cl"><h2>動漫區</h2></div>
<div id="dhnav_li"><ul>${filter("全部", "")}${filter("最新", "&amp;filter=lastpost")}${filter("热门", "&amp;filter=heat")}${filter("精华", "&amp;filter=digest")}</ul></div>
<div id="dhnavs_li"><ul>${filter("动画讨论", "&amp;filter=typeid&amp;typeid=400")}${filter("漫画讨论", "&amp;filter=typeid&amp;typeid=401")}${filter("轻小说", "&amp;filter=typeid&amp;typeid=515")}</ul></div>
<div class="forumlist"><div class="sub-forum mlist4"><ul><li><a href="forum.php?mod=forumdisplay&fid=52&amp;mobile=2" class="murl"><p class="mtit">萌战专版</p></a></li></ul></div></div>
<div class="threadlist cl"><ul><li class="list_top"><a href="forum.php?mod=announcement&amp;id=17"><span class="micon">公告</span>欢迎</a></li>
<li class="list_top"><a href="forum.php?mod=viewthread&amp;tid=90&amp;mobile=2"><span class="micon">置顶</span><em style="color:red">新人须知与版规</em></a></li>
${row(556, "冬天适合重温的百合动画，来聊聊你的片单", "栗子馒头", "外面下雪了，泡好茶想找几部老番慢慢看，大家有什么推荐吗？", "动画讨论", "<span class=\"micon\">ͶƱ</span>")}
${row(571, "这一话的分镜真的太会了", "夜航船", "两个人隔着车窗对视的那一页，我来回看了好多遍。", "漫画讨论")}
${row(583, "有没有人一起读完这套轻小说", "白茶", "刚看完第三卷，后劲好大，想找人一起讨论。", "轻小说")}
${row(597, "整理了一份今年冬季的新番时间表", "南瓜汤", "按播出日期排好了，漏掉的欢迎在楼里补充。", "动画讨论")}</ul></div>
<div class="pg"><strong>1</strong><label><span title="共 1436 页"> / 1436 页</span></label></div></body></html>"""

    private fun post(id: Int, floor: Int, author: String, body: String, extra: String = "", stats: String = "") = """<div class="plc cl" id="pid$id">
<div class="avatar"><img src="https://bbs.yamibo.com/uc_server/data/avatar/noavatar.svg" /></div><div class="display pi">
<ul class="authi"><li class="mtit"><span class="y">$floor<sup>#</sup></span><span class="z"><a href="home.php?mod=space&amp;uid=$id&amp;mobile=2">$author</a></span></li>
<li class="mtime">$stats 2026-12-12 21:0$floor</li></ul><div class="message">$body</div>$extra</div></div>"""

    val thread = """<html><body><div class="header cl"><h2><a href="forum.php?mod=forumdisplay&fid=5&&amp;mobile=2">動漫區</a></h2></div>
<div id="nav-more-menu"><a href="forum.php?mod=viewthread&amp;tid=556&amp;page=1&amp;authorid=1001&amp;mobile=2">只看楼主</a></div>
<div class="viewthread"><div class="view_tit"><em>[动画讨论]</em> 冬天适合重温的百合动画，来聊聊你的片单</div>
${post(1001, 1, "栗子馒头", """<div class="postmessage"><i class="pstatus"> 本帖最后由 栗子馒头 于 2026-12-12 21:30 编辑 </i><br />
<br />
外面下雪了，泡好茶想找几部老番慢慢看。<br />
<br />
我先来：<strong>节奏慢一点、画面干净</strong>的最好，<font color="Green">日常向</font>也可以。片单放在<a href="https://example.com/list">这里</a>。<br />
<a href="data/attachment/forum/a.png" class="orange" />
<img id="aimg_1" src="data/attachment/forum/a.png" alt="1.png" loading="lazy" />
</a><br />大家随意补充。</div><div class="poll cl"><form><div class="poll_txt">单选投票, 共有 2953 人参与投票</div><div class="poll_box">
<p><label>1.日常系</label></p><p><label>2.校园恋爱</label></p></div></form></div>""",
        """<div id="comment_1001"><div class="plc p0 cl" id="commentdetail_8"><ul class="authi"><li class="mtit"><span class="z"><a>夜航船</a></span></li>
<li class="mtime"><em></em>发表于 2026-12-12 22:00</li><li class="mtxt mt5">先收藏了，周末慢慢看</li></ul></div></div>
<div id="ratelog_1001"><ul class="post_box"><li><a>参与人数 <span class="xi1">18</span></a> 积分 <i><span class="xi1">+63</span></i></li></ul></div>""",
        """<span class="y"><em>117612</em><em>531</em></span>""")}
${post(1002, 2, "白茶", """<div class="quote"><blockquote><font color="#999999">栗子馒头 发表于 2026-12-12 21:01</font><br />
<font color="#999999">节奏慢一点、画面干净的最好</font></blockquote></div><br />
那一定要看冬天海边的那一部，配乐特别安静。<img src="static/image/smiley/x/1.gif" smilieid="1" />""")}
${post(1003, 3, "南瓜汤", "附议楼上，第二遍看会注意到很多小动作。")}
</div><div class="pg"><strong>1</strong><label><span title="共 27 页"> / 27 页</span></label></div></body></html>"""

    val notice = """<html><body><div class="jump_c"><p>查无此区</p></div></body></html>"""
}

/** 按论坛真实结构写的帖内组件，文字是编的。 */
internal object PostFixtures {
    val poll = """<div class="poll cl"><form id="poll" method="post" action="forum.php?mod=misc&amp;action=votepoll&amp;fid=5&amp;tid=575822&amp;pollsubmit=yes&amp;quickforward=yes&amp;mobile=2">
<input type="hidden" name="formhash" value="abcd1234"><div class="poll_txt">多选投票: ( 最多可选 2 项 ), 共有 505 人参与投票</div><div class="poll_txt">
距结束还有:
121 天 55 分钟
</div><div class="poll_box"><p><input type="checkbox" id="option_1" name="pollanswers[]" value="35215"><label for="option_1">1.先堆雪人</label><em class="y">60.00% (303票)</em></p><hr class="l">
<p><a class="mimg vm"><img src="data/attachment/forum/a.jpg.thumb.jpg"></a><input type="checkbox" id="option_2" name="pollanswers[]" value="35216"><label for="option_2">2.回屋里喝热可可，顺便把昨天没看完的那一话看完</label><em class="y">40.00% (202票)</em></p>
<input type="submit" name="pollsubmit" id="pollsubmit" value="提交"><span class="xg2">此为公开投票，其他人可看到您的投票项目</span></div></form></div>"""

    val parts = """<div class="showcollapse_box"><div class="showcollapse_title">答案在这里</div><div class="showcollapse_content"><div class="locked">栗子，如果您要查看本帖隐藏内容请<a href="forum.php?mod=post&amp;action=reply&amp;tid=1">回复</a></div>
<img src="https://bbs.yamibo.com/data/attachment/forum/b.jpg"><div class="showcollapse_gather">收起</div></div></div>
<div class="blockcode"><div><ol><li>a = 1</li><li>  b = 2</li></ol></div><em>复制代码</em></div><iframe src="https://player.example.com/v?id=1"></iframe>"""

    val rate = """<?xml version="1.0"?><root><![CDATA[<div><form id="rateform" method="post" action="forum.php?mod=misc&amp;action=rate&amp;ratesubmit=yes&amp;inajax=1"><input type="hidden" name="formhash" value="abcd1234">
<input type="text" name="score1" value="0"><select id="rate1"><option>0</option><option>+5</option><option>+1</option></select><input type="text" name="reason"><select id="reason"><option value=""></option><option value="我很赞同">我很赞同</option></select>
<input type="checkbox" name="sendreasonpm"><button name="ratesubmit" type="submit" value="true">确定</button></form></div>]]></root>"""

    val ratings = """<root><![CDATA[<ul class="post_box cl"><li><div>积分</div><div>用户名</div><div>时间</div></li><li><div>积分 +2 点</div><div>白茶</div><div>2026-11-26 04:27</div></li></ul>]]></root>"""
}
