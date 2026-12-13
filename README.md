<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/hero-dark.png">
  <img src="docs/hero-light.png" alt="Kuri，百合会客户端：看帖，追漫画，读小说，写今天的日记">
</picture>

<br>

[![Release](https://img.shields.io/github/v/release/KiloxGo/Kuri?style=flat-square&label=%E4%B8%8B%E8%BD%BD&labelColor=35241A&color=8C5A30)](https://github.com/KiloxGo/Kuri/releases/latest)
![Android 11+](https://img.shields.io/badge/Android-11%2B-3F7137?style=flat-square&labelColor=35241A)
[![GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-C94F38?style=flat-square&labelColor=35241A)](LICENSE)

[下载](https://github.com/KiloxGo/Kuri/releases/latest) · [功能](#功能) · [隐私](#隐私) · [构建](#构建) · [反馈](https://github.com/KiloxGo/Kuri/issues)

</div>

Kuri 是[百合会论坛](https://bbs.yamibo.com)的 Android 客户端。它把论坛页面重新排成原生界面：漫画像书一样翻，小说只留正文，帖子里的投票和评分随手就能点。

<p align="center">
  <img src="docs/card-manga.png" width="49%" alt="漫画：按书封排列，标出作者和话数">
  <img src="docs/card-novel.png" width="49%" alt="小说：只留楼主写的章节，可调纸色、字号和行距">
</p>
<p align="center">
  <img src="docs/card-thread.png" width="49%" alt="帖子：投票、折叠和回复可见内容">
  <img src="docs/card-diary.png" width="49%" alt="空间：日志、相册、好友和私信">
</p>

## 功能

**漫画**　纸质翻页或垂直滚动，左右方向、点按方向和页宽可调。缩略图跳页，长按放大，读完接着看下一话。

**小说**　一层楼就是一章，自动生成目录。四种纸色，字号、行距、字体可调，记住读到哪一段。

**帖子**　投票、评分、点评、折叠、代码和「回复可见」。可以只看楼主、倒序、按页跳转，回帖和发帖都能配图。

**空间**　写日志时图片直接排在正文里，还能看到谁给日志表了态。也可以传照片、改资料，看好友、私信、提醒和留言板。

**外观**　浅色与深色。在 HyperOS 4 上，导航、按钮和面板可以换成系统原生的柔光玻璃。

## 安装

从 [Releases](https://github.com/KiloxGo/Kuri/releases/latest) 下载 APK，需要 Android 11 或更高版本。以后可以在设置里检查更新。

漫画、文学等版块只对论坛会员开放，登录后才能看到。签到和部分登录带有人机验证，要在应用内打开的论坛网页里亲手完成。

## 隐私

- 没有统计、广告和自建服务器，只连接论坛和帖子里引用的图片。点「检查更新」时会访问一次 GitHub。
- 密码只提交给论坛，不保存。登录状态留在本机，也不参与系统备份。
- 书架、浏览记录、草稿和设置都只存在本机。

## 构建

需要 JDK 21、Android SDK Platform 36 和 Build Tools 36.1.0。在 `local.properties` 里写好 `sdk.dir`，然后：

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

测试会把主要页面的截图写到 `app/build/screenshots`，本页的图片就是用它们排出来的，内容均为虚构。

自己编译的版本用的是你本机的签名，不能直接覆盖安装 Releases 里的版本。

<details>
<summary>代码结构</summary>

<br>

| 文件 | 内容 |
| --- | --- |
| `Forum.kt` `Space.kt` `Account.kt` | 数据类型，论坛页面、表单和接口的解析 |
| `Network.kt` | 请求、登录 Cookie、图片缓存 |
| `Models.kt` `ReaderModel.kt` `Store.kt` | 页面状态、阅读进度和本地设置 |
| `Reader.kt` `ComicReader.kt` `NovelReader.kt` | 纸质翻页和两种阅读器 |
| `ThreadScreen.kt` `PostParts.kt` | 帖子页，以及投票、评分、折叠等帖内组件 |
| `Publish.kt` `WritePages.kt` | 发帖、回复、图片压缩和上传 |
| `Diary.kt` `DiaryPages.kt` | 日志编辑器和日志表态 |
| `ForumPages.kt` `LibraryPages.kt` `SpacePages.kt` `AccountScreens.kt` `AccountEdit.kt` `SecondaryPages.kt` | 其余页面 |
| `Updates.kt` | 检查新版本 |
| `Style.kt` | 配色、图标、玻璃和基础组件 |

源码在 `app/src/main/kotlin/com/kiloxgo/kuri`，README 图片的排版在 `docs/src`。

</details>

## 致谢与许可

感谢 [MiGlassKit](https://github.com/KiloxGo/MiGlassKit)、[Jetpack Compose](https://developer.android.com/compose)、[OkHttp](https://square.github.io/okhttp/) 和 [jsoup](https://jsoup.org)。

代码以 [GPL-3.0](LICENSE) 发布，`third_party/` 里的 MiGlassKit 保留 [MIT 许可证](third_party/MiGlassKit-NOTICE)。应用图标和人物插画不在授权范围内，分发修改版时请换成自己的。

Kuri 是个人作品，与百合会官方无关。帖子、漫画和小说的版权归原作者所有。
