# 家庭影视 Lite · Android TV 预览版

这是同仓库中不依赖 FongMi 私有构建 AAR 的独立测试客户端，使用公开 Android Media3，**不是原版 FongMi 的全部功能移植**。面向 Android 7.0+ 的电视遥控器。

- 推荐首页：精选、电影、剧集、综艺分类入口，优先实际类别并按来源更新时间排序；从已启用来源逐源加载首页精选，提供片源目录状态与搜索范围筛选。可选 TMDB 热榜卡片查找现有片源（无媒体流）。
- 局域网 NAS 统一配置地址；支持 type 0 XML、type 1 JSON 直连、type 4 HTTP adapter，其他源会明确跳过。
- 片源切换、分类、翻页、海报网格、并发跨源搜索（逐源显示、首页、最多 300 项）、详情和线路/剧集选择、直接媒体播放。
- 支持 NAS HTTP Range、MP4/MKV/HLS/DASH（实际编码和电视硬解支持决定能否播放）。无内置广告 SDK、弹窗推广或第三方脚本运行时。不会绕过媒体访问控制。
- 尚不支持上游 type 3 脚本、直播、网盘专用解析、进阶字幕与音效、自动更新。图片无海报时使用占位图。
- 进入设置后输入源后台复制的完整 URL；刷新同一地址即可获取最新片源，不用重装。
- Debug 预览 APK 仅供首次功能测试，安装不同签名时必须先卸载旧 debug 版；正式签名需独立保存。与 FongMi 完整二开版本包名不同，互不覆盖。

构建：JDK 17，Android SDK 35，Gradle 8.9，`gradle -p tv-lite :app:testDebugUnitTest :app:assembleDebug`。

### 无 Maven 依赖的备用安装包
同目录 `build-platform.sh` 使用 Android SDK 的 aapt2、javac、d8 和 apksigner 构建；仅替换播放器为 Android 自带 VideoView。保留相同的目录、影视墙和接口代码，不依赖远程 Maven 仓库。它是另一款测试包 `com.maxxiewang.hometheater.lite.platform`，播放能力取决于设备内置解码器，不等同于 Media3/HLS/DASH 的完整支持。
