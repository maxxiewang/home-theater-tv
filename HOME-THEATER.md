# 家庭影视 Home Theater · 第一版

基于 FongMi/TV（GPL-3.0）二次开发。保留上游 Android TV 的影视墙、分类、跨站搜索、收藏、播放功能；本版新增 NAS 片源管理后台以及自有影视库接口。项目仅接入你有权访问和播放的内容，不内置不明在线片源。

## NAS 版本（可单独运行，和现有 FongMi/TV 兼容）

1. 使用 NAS Docker 的项目功能。若从仓库自行构建，在 `source-manager` 目录使用 `compose.yaml`；若已发布 GHCR 镜像，使用 `compose.nas.yaml`。
2. 复制 `source-manager/.env.example` 为同目录 `.env`。必须设定独立的 ADMIN_PASSWORD（至少 12 字符），填写实际 NAS 的局域网 URL（端口 3083），MEDIA_PATH 指向自己拥有或有权播放的影视目录。不要把 .env 提交到仓库。
3. 执行 `docker compose up -d --build`（本地构建）或 `docker compose -f compose.nas.yaml up -d`（已发布镜像）。默认 3083，容器内 8080；不修改其他服务。若端口冲突，另选宿主机端口，并更新 TV_BASE_URL。
4. 浏览器进入 `http://<NAS地址>:3083/`，用户名 admin、密码即 ADMIN_PASSWORD。复制页面上的电视配置 URL。不要在公网上暴露本服务，URL 中包含保密的只读令牌。HTTP Basic 认证仅适合可信局域网；需要外部访问应通过私有 VPN 或 HTTPS 且启用访问控制。
5. 在电视 FongMi/TV 的设置 → 点播配置中填入该 URL。影视库自动扫描只读目录；按文件夹分类、按文件名搜索、显示同名海报，测试过 HTTP Range/HEAD/直连点播接口（实际播放仍需用电视试验）。
6. 管理后台输入授权 HTTP 接口，或导入一份 CatVod/TVBox JSON，将各源启用、禁用、排序，保存后重新加载电视配置。配置优先级不会自动覆盖电视端曾选择的默认源。默认只接受 type 0/1/4 和授权 HTTP(S) 直播列表。后台不替你下载站点或者执行脚本。
7. 本地文件按独立媒体条目展示；暂不自动合并剧集，也不在线抓取简介和海报。已有 NAS 影视库可立即使用。高级 type 3 动态脚本需要审查并另行显式启用，第一版默认关闭（第三方代码在电视端可以具有应用权限）。

## 可独立构建的电视 Lite 预览

为避免上游专有 AAR 阻塞首次测试，仓库增加 [tv-lite](tv-lite/README.md)。它是使用标准 Media3 的轻量电视客户端，独立包名，支持本后台及 type 0 XML、type 1/4 JSON 来源、影视墙、分类、跨源搜索、线路和点播。原版 FongMi 二开代码仍保留。Lite 构建见 GitHub Actions 的 Home Theater Lite APK。

## 电视 APK 改动

- 独立包名 `com.maxxiewang.hometheater`，版本 0.1.0，应用名称「家庭影视」，不会覆盖上游应用。
- 不再显示来源配置下发的 `notice` 宣传提示；真正的错误、权限及安全提示保留。不会自动弹出上游升级对话框；用户主动点版本才检查本仓库 Releases。
- 增加电视版「刷新片源」按钮。其他原有播放功能未重写。
- **本版不能保证第三方视频内容无广告**；不绕过授权或平台的广告/访问控制。
- 上游采用定制 Media3 等本地 `app/libs/lib-*.aar`，仓库有意忽略这些文件，现有源码不能单独构建完整 Android APK。目前尚没有经过审核、与当前代码匹配的官方 AAR 包。不要用随机网盘二进制，更不要通过关闭签名验证来绕开限制。
- GitHub Actions 的 NAS 镜像和 Android 编译为独立 job。Android 变量 `TV_AAR_BUNDLE_URL`（HTTPS、可信来源）与 `TV_AAR_BUNDLE_SHA256`（64 位 SHA256）均设定后才可进行完整编译；也可手动触发，缺依赖时明确失败。匹配上游 SDK 37、JDK 21，通过 `bash gradlew :app:assembleLeanbackDebug` 生成两种 ARM ABI APK。debug 签名仅作首次测试，后续正式发布需长期保存独立签名密钥；第三方运行时模块也必须使用匹配签名，现有安全校验保留。当前尚未编译或在电视上验证 Android 版本。

## 本地测试

```bash
cd source-manager
python3 smoke_checks.py
```

测试覆盖身份验证、配置令牌、编辑并发、源顺序/禁用及持久化、远程脚本默认拒绝、分类/搜索/详情/播放接口、图片和 Range 下载、禁止访问越界媒体。NAS 配置和 Android APK 分离，更新源配置不需重打包。

上游文档：<https://fongmi.github.io/TV/>。许可证见 LICENSE.md。


## 0.2 聚合点播升级

参考 [FongMi/TV 的 SiteApi](https://github.com/FongMi/TV/blob/fongmi/app/src/main/java/com/fongmi/android/tv/api/SiteApi.java) 的搜索、详情、播放契约，以及 [Meow TV](https://github.com/upchr/meow) 的统一来源管理思想。本项目采用原生 TV 客户端并发请求经用户授权的接口，不执行未知来源 JAR/JS/Python。

- 后台「合并兼容点播源」可从已获授权的配置 JSON 筛出绝对 HTTP(S) 的 0/1/4 接口，保留原有配置；拒绝脚本、扩展、代理或重复项，预览跳过项，手动保存才生效。
- Lite 0.2 新增 MacCMS RSS XML、兼容 XML 的 videolist 详情请求；从 8 个并发工作线程搜索，逐源呈现首屏结果，最多 300 项，每源最多 40 项，45 秒截止，显示成功与超时数量。同片名不同来源保留，方便换线。搜索覆盖不等于全站全部分页。
- 后台可选启用 Internet Archive 公版标记默片目录（由上传者声明公版，不是对每个版本的独立权利认证；播放前核对）。固定 archive.org 的目录/详情 JSON API，只匹配 silent_films 集合与公版标记；电视直连外部媒体，NAS 不下载或转发视频。英文标题/作者检索；不提供最新商业影视库。若网络不通、项目受限或无 MP4，可能无法播放。
- 不支持网页嗅探、DRM 绕过、未知脚本或账号凭据注入。商用平台的片库、会员、授权和广告不能由公开元数据 API 自动解决。

配置：更新 NAS 镜像后，在 3083 的后台勾选「启用开放档案馆」，或导入你有权播放的源配置；保存后在电视刷新。旧 Lite 可以使用新增 Archive JSON 适配器，新 APK 才能使用 XML 与增量搜索。

## 0.3 首页推荐墙

- 默认进入「推荐首页」，并发读取最多 24 个来源首页（无首页条目时尝试首个分类），每个来源一行、逐步呈现。它是来源推荐，不是假装得到全网热门排名。每个来源的目录访问结果在「片源状态」中列出（成功/错误/超时、耗时及条数）；这不是媒体播放实测。
- 「搜索范围」可以选择所有可搜索源或某一个来源。点击影片照常进入线路/剧集；TMDB 元数据卡片则明确显示“查找片源”，支持按中文译名或原名跨源搜索。
- 可选「开放经典电影」8 部 Wikimedia Commons 公版标记的历史电影，保留档案页，数据取自官方 API video metadata（仅核验目录、权利标签及链接，不上传或下载视频内容）。后台可关闭。另有可选 Internet Archive 公版标记默片。授权标签不能替代对具体版本的权利确认；经典影片库并非最新商业电影。
- 可选 TMDB 热榜：在 NAS Compose 的 source-manager → environment 中添加 `TMDB_READ_TOKEN: "你的 API Read Access Token"`，申请入口 https://www.themoviedb.org/settings/api 。重建容器后，TV 刷新源。服务端请求每日 trending/movie 和 trending/tv，zh-CN，15 分钟缓存（故障时可标记缓存）；不向 TV 返回 token。TMDB 只有元数据与海报，没有电影流，用户必须通过自己的授权片源查找。
- TMDB 指南 https://developer.themoviedb.org/reference/trending-movies 与 https://developer.themoviedb.org/reference/trending-tv 。本项目未使用付费 API，TMDB 热榜需用户免费申请自己的 token（个人非商业用途，须遵循 TMDB 条款）。This product uses the TMDB API but is not endorsed or certified by TMDB.

完整商业片库与可持续网络源由用户授权的接口决定；未验证的第三方 JAR/JS 不会在 NAS 执行。


### 从已有网络点播配置导入

后台「导入现有配置」支持粘贴 JSON、选择本地配置文件，或在浏览器中直接读取一个获授权的 HTTPS 配置地址。只读取至多 2 MB JSON，不发送 NAS 登录凭据、不跟随重定向、不执行脚本、不由 NAS 代请求任意 URL。读取后手动点击「合并兼容点播源」，查看跳过项，再保存。若跨域受限，下载 JSON 后导入。客户端可以查询这些兼容源中提供的当日综艺、电视剧等频道，实际内容和播放权利取决于源提供者。

## 0.4 最新电影、剧集、综艺

新增电视首页「精选 / 电影 / 剧集 / 综艺」导航，独立请求各来源的对应分类。兼容常见 MacCMS 目录结构，优先实际子类（例如“大陆综艺”，而不是经常没有影片的父类“综艺”），最多尝试三个合适子类；保留各来源独立结果、按其提供的更新时间排序，未提供时间不伪造。每源显示首页首行，用户也可进入片源详情或全源搜索。未配置 TMDB 时仍可使用各实际接口的最新更新目录。经典电影默认关闭（现有明确启用的不取消）。

网络片源配置与 APK 分离；NAS 管理员从有权使用的 HTTPS JSON 配置或本地文件导入，启用对应 type 0/1/4 来源，不需要重新打包。不存在仅凭目录返回就认定正片可播放的保证，也未将未经验证授权的社区站点设为内置来源。

## 0.5 独立电视端（暂不调整 NAS）

用户可直接在 APK 导入授权点播订阅，包含多仓选择、U盘 JSON、手动接口、上次成功配置缓存；无需 NAS。影片以标题、年份和媒介类别归并，详情页统一多个来源的线路/集数，“更多片源”查找严格匹配作品，本地记录观看进度及同集失败回退。见 [tv-lite](tv-lite/README.md)。保持 NAS 之前镜像及配置兼容。本版本的电视 APK 单独构建发布；未修改 source-manager。

## 0.6 独立点播体验补齐
手机扫码配置、收藏与更新检查、自动下一集、单片跳过片头片尾及倍速、电视端 TMDB 元数据、筛选、扩展 JSON 配置和媒体请求兼容性。仅改电视 APK，NAS 和直播暂不变。详见 [tv-lite/README.md](tv-lite/README.md)。
