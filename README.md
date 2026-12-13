# Kuri

百合会论坛（bbs.yamibo.com）的第三方 Android 客户端，用原生界面看帖、看漫画、读小说、写日志。

[下载最新版](https://github.com/KiloxGo/Kuri/releases/latest) · [反馈问题](https://github.com/KiloxGo/Kuri/issues)

> Kuri 是个人作品，与百合会官方无关。帖子、漫画和小说的版权归原作者所有，应用不存储也不转发这些内容。

| 论坛 | 漫画 | 小说 |
| --- | --- | --- |
| ![论坛首页](docs/home-light.png) | ![漫画标签页](docs/manga.png) | ![小说标签页](docs/novels.png) |
| **帖子** | **阅读器** | **我的** |
| ![帖子，深色](docs/thread-dark.png) | ![小说阅读器](docs/novel.png) | ![个人页](docs/me.png) |

截图里的内容是测试数据。

## 安装

需要 Android 11 或更高版本。从 [Releases](https://github.com/KiloxGo/Kuri/releases/latest) 下载 APK 安装即可。漫画、文学等版块只对论坛会员开放，登录后才能看到。

## 功能

- **论坛**：头图带标题，版块一行一个并显示今日新帖，排序与分类筛选，原生发帖和回帖，可以配图
- **漫画、小说**：独立标签页，从标题里拆出作品、作者、汉化组和话数，按书封排列
- **漫画阅读器**：纸质翻页或垂直滚动，左右方向、点按方向、页宽可调，缩略图跳页，长按放大，读完可跳到楼主列出的其他话
- **小说阅读器**：只留楼主的长楼层，一层一章；翻页或滚动，四种纸色，字号、行距、字体可调，有目录
- **帖子**：投票（单选、多选、看结果）、评分、点评、折叠内容、代码、回复可见、视频链接、引用、表情和附图；只看楼主、倒序、按页跳转、回复、收藏到论坛账号；发帖可附投票
- **柔光玻璃**：只在 HyperOS 4 及以上且系统提供原生材质时启用，其他系统显示纯色
- **大图**：从帖子原位放大，左右滑动看整帖图片，双指或双击缩放
- **书架**：本地收藏和浏览记录，接着上次的位置往下读
- **我的**：资料、日志、记录、主题、相册、留言板、好友、提醒、私信、论坛收藏、积分记录、编辑资料，全部是原生页面；可以换头像、改地区、新建相册和传照片
- **日志**：阅读、评论、写作、配图、编辑、删除，可选分类和隐私；原文里的图片和样式在编辑时显示为方括号记号，保存时还原
- **签到**：原生日历显示打卡记录；打卡本身有人机验证，要在论坛网页里亲手点
- **登录**：原生登录页，账号密码只提交给论坛，不保存；遇到验证码时改用论坛网页登录
- **外观**：浅色、深色、正文字号

## 构建

需要 JDK 21 或更高版本、Android SDK Platform 36 和 Build Tools 36.1.0。在 `local.properties` 里设置 `sdk.dir`，然后：

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest   # 解析测试，并把页面截图写到 app/build/screenshots
```

`release` 构建默认用本机的调试签名，自己编译的版本不能直接覆盖安装 Releases 里的版本。

## 隐私

- 应用只连接论坛和帖子里引用的图片，没有统计、广告和自建服务器
- 密码不保存；登录状态是论坛的 Cookie，留在本机，也不参与系统备份
- 书架、浏览记录、草稿和设置都只存在本机

## 代码

| 文件 | 内容 |
| --- | --- |
| `Forum.kt` | 数据类型和 Discuz 手机版 HTML 解析 |
| `Space.kt` | 空间、日志、提醒等页面和表单的解析 |
| `Account.kt` | 私信、收藏、积分、相册、资料的接口解析，以及作品标题拆分 |
| `Network.kt` | 请求、登录 Cookie、图片缓存 |
| `Models.kt` `ReaderModel.kt` | 各页面的数据和加载状态 |
| `Reader.kt` `ComicReader.kt` `NovelReader.kt` | 纸质翻页和两种阅读器 |
| `PostParts.kt` | 投票、评分、点评、折叠、代码等帖内组件 |
| `Publish.kt` | 图片压缩和上传、配图栏、日志正文的记号转换 |
| `AccountEdit.kt` | 登录、签到日历、换头像、选地区、传照片 |
| `LibraryPages.kt` `AccountScreens.kt` `Loading.kt` | 漫画小说标签页、个人功能页面、等待动画 |
| `ForumPages.kt` `ThreadScreen.kt` `SpacePages.kt` `WritePages.kt` `SecondaryPages.kt` | 界面 |
| `Style.kt` | 配色、图标和基础组件 |

## 致谢

- [MiGlassKit](https://github.com/KiloxGo/MiGlassKit)（MIT），源码在 `third_party/`
- OkHttp、jsoup、Jetpack Compose

## 许可证

代码以 [GPL-3.0](LICENSE) 发布：可以自由使用、修改和分发，分发修改版时要以同样的许可证公开源码。

- `third_party/` 里的 MiGlassKit 仍按它自己的 [MIT 许可证](third_party/MiGlassKit-NOTICE)
- 应用图标和应用内的人物插画不在 GPL-3.0 的授权范围内，分发修改版时请换成自己的
