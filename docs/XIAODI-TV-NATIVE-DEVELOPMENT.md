# 小迪影视：完整 FongMi 原生客户端开发分支

## 目标
以 FongMi 原生 Android TV (Leanback) 为主线候选，保留原有遥控器焦点、跨站搜索、搜索联想/历史/热词、拼音键盘、语音、手机搜索、收藏与历史、播放器音轨/字幕/弹幕、ExoPlayer 和 MPV、以及 CatVod 片源体系。不用 WebView 代替原生电视界面。不修改 NAS 或直播功能。

## 本轮验证
- tv-lite 的独立 TV 首页和详情重构：大图精选、侧栏、横向内容分组、原生焦点；去重与分类、热榜识别、搜索和播放接口保留。
- 用 Android 35 API stub（仅编译用途）、官方 Media3 1.6.1 AAR 内 classes.jar 和 ECJ 编译全部 tv-lite Java；22 项 JUnit 通过；未构建 APK，未在雷鸟真机渲染。
- 完整 `app` 原生候选：只修改首启预置配置、小迪影视名称、原生 Leanback 分类横向轨道、搜索输入联想的300ms防抖和过期响应防护。原版的 SearchActivity、SiteApi、CollectActivity、VideoActivity、播放器和运行时保持原样。用户自行保存的配置优先。
- 原生 HomeShelf 分类的 1 项 JUnit 通过，资源 XML 解析通过，内置配置与原 Lite 四个公开目录一致。完整 app 未成功编译，不能视为可安装或功能实测。

## 全量构建依赖缺口
本次基线为用户仓库 fongmi 分支 54663a43671dc74aacee2bc70af38c0e3f20a711。app/build.gradle 通过 app/libs/*.aar 引入定制库，仓库只有 hook-release.aar、tvbus-release.aar。FongMi 的 mpvplayer、FFmpeg decoder 与定制 Media3 等编译接口不在普通 Google Maven Media3 中。
- https://github.com/FongMi/TV/issues/778 — 上游公开编译缺少 mpvplayer、decoder-ffmpeg AAR 的问题。
- https://github.com/FongMi/media — 官方公开仓库当前 release 分支 2bc207851df311340767e913931ca7b28cab1794，未包含当前 TV 所需的 mpvplayer Java 模块；官方 TV、media、mpv-android 可见 Releases 没有配套 AAR。Release 仓库提供的是应用及运行时模块，不应将运行时 APK 当编译 AAR。
- https://github.com/webhtv/webhtv/blob/main/third_party/media-lock.json — 社区旧 FongMi 5.6 基线，记录了 Media3 1.11-alpha01 分支和源码锁定/补丁；不是本次 5.9.x 原版的已确认兼容依赖。可作为源码审计参考，不直接引入其二进制。
- https://github.com/FongMi/mpv-android 与 https://github.com/FongMi/FFmpeg — 原生构建源码候选，须匹配当前 Media3 JNI/Java API 才能使用；仅核对仓库并不意味着可构建。

需要先找到或从可核验源码重建匹配版本的 Media3 和 MPV/FFmpeg 依赖，完整原生 app 才能执行 :app:compileLeanbackDebugJavaWithJavac 及现有测试。不能用随机 AAR、假接口/占位实现或关闭校验伪装编译成功。用户要求本轮仅修改与测试，不启动 APK/GHCR 发布。

## 实际依赖源码树比对
对社区锁定分支 `media/release-1.11.0-alpha01-fongmi` 做了浅克隆，仅检索源码树，HEAD 已核对为 `e3e922d5c01bc0b564849940fe589daf37360d15`。当前 TV 的 216 个去重 Media3 import 中，111 个能按 Java/Kotlin 源文件名对应，105 个未直接对应（嵌套类、生成类或源码路径差异可能影响计数；不是编译错误计数）。缺项包括 MpvPlayer、MpvAndroidOptions、ChapterNavigation、DecoderMode、DolbyVisionOutputPolicy、FfmpegMotionInterpolationController 等原版定制接口。不能把该社区归档当作 5.9.x 的可替换 AAR。若无法取得当前完整定制依赖，应优先评估有可重现构建依赖的较早 FongMi 原生基线，而不是继续重复实现成熟客户端。
