<div align="center">

<img src="app/src/main/res/mipmap-nodpi/ic_launcher_tv.png" width="320" alt="火幕 BBLL Fire" />

# 火幕 BBLL Fire

专为 Amazon Fire TV 适配的第三方哔哩哔哩客户端，非 BBLL、哔哩哔哩或 Amazon 官方版本

作者：[@cosekii](https://github.com/cosekii)

![Android](https://img.shields.io/badge/Android-5.0%2B-3DDC84?logo=android&logoColor=white)
![Platform](https://img.shields.io/badge/Platform-Android%20TV-00BFEF)
[![License](https://img.shields.io/badge/License-MITNC--1.0-red)](LICENSE)

[下载安装](#下载安装) · [功能特色](#功能特色) · [界面预览](#界面预览) · [自行构建](#自行构建)

</div>

> [!IMPORTANT]
> 本项目最初用于学习与研究。中国大陆地区的智能电视用户建议使用 [云视听小电视](https://app.bilibili.com/)。

火幕基于 [BBLLTV](https://github.com/leowang-evo/BBLLTV) 修改。BBLLTV 基于 [BBLL](https://github.com/xiaye13579/BBLL) 进行功能重建与电视适配，延续其大屏使用方式，并持续改进焦点导航、播放菜单、列表刷新和设置界面。

本项目可直接从源码构建，正常编译不依赖原 APK 或原 DEX。它是功能重建工程，并非原作者原始源码的逐字还原，也不是哔哩哔哩官方客户端。

## Fire TV 版说明

火幕由 [@cosekii](https://github.com/cosekii) 维护，只针对 Fire TV 适配和测试。测试设备是一台 Android 11 的 Fire TV（型号代码 AFTKRT），其他 Fire TV 和其他品牌的电视没有测过。

相对 BBLLTV 的主要改动：

- 修复海外 CDN 拒绝请求导致的“请求错误”（HTTP 403/567）。
- 分段并行下载视频，改善 4K 播放的流畅度。
- 手机投屏：支持 DLNA 投屏和分享链接，由电视用自己的登录账号取流播放。
- 直播断流后自动重连，主播未开播时给出提示。

**投屏没有配对验证。** 同一个 Wi-Fi 下的任何人都能控制播放，请只在信任的家庭网络里使用。

## 下载安装

火幕还没有公开的下载地址，请先按下文自行构建。

1. 将 APK 下载并传输到电视或安卓电视盒子。
2. 在设备上允许对应安装来源，打开 APK 完成安装。
3. 启动 **火幕**；需要使用动态、收藏、历史等账号功能时，按应用提示扫码登录。

应用内更新源尚未配置。覆盖安装需要保持相同包名与签名；自行编译的安装包与下载包是否兼容，取决于所用的构建及签名配置。

## 功能特色

| 功能 | 说明 |
| --- | --- |
| 大屏浏览 | 推荐、热门、分区排行，以及番剧和影视索引；适配遥控器焦点与长列表浏览。 |
| 搜索与动态 | 搜索视频、直播及用户，查看关注动态和 UP 主视频。 |
| 视频与剧集 | 视频播放、多 P 选集、番剧选集、上一集/下一集、互动视频分支与续播设置。 |
| 直播 | 推荐直播、分区浏览、直播间播放和可用画质选择。 |
| 播放设置 | 画质、编码、音轨、倍速、画面比例、字幕和弹幕设置。 |
| 账号功能 | 扫码登录、历史、收藏、追番、追剧和稍后观看。 |
| 电视操作 | 内容区返回顶部选项卡、详情返回保留浏览位置、播放菜单逐层返回。 |
| 偏好设置 | 播放与弹幕偏好、主题、封面质量、缓存管理，以及统一的电视选项弹窗。 |

可用内容、清晰度和音轨取决于账号权益、服务端返回及设备解码能力。

## 界面预览

### 首页与遥控器导航

[![首页与遥控器导航](docs/screenshots/home.png)](docs/screenshots/home.png)

### 浏览与播放

| 分区与排行榜 | 直播推荐 |
| --- | --- |
| [![分区与排行榜](docs/screenshots/category.png)](docs/screenshots/category.png) | [![直播推荐](docs/screenshots/live.png)](docs/screenshots/live.png) |

| 影视索引 | 视频播放与控制区 |
| --- | --- |
| [![影视索引](docs/screenshots/catalog.png)](docs/screenshots/catalog.png) | [![视频播放与控制区](docs/screenshots/player.png)](docs/screenshots/player.png) |

### 播放偏好与应用设置

| 播放器设置面板 | 播放偏好 |
| --- | --- |
| [![播放器设置面板](docs/screenshots/player-settings.png)](docs/screenshots/player-settings.png) | [![播放偏好](docs/screenshots/settings-play.png)](docs/screenshots/settings-play.png) |

| 弹幕偏好 | 关于应用 |
| --- | --- |
| [![弹幕偏好](docs/screenshots/settings-danmaku.png)](docs/screenshots/settings-danmaku.png) | [![关于应用](docs/screenshots/about.png)](docs/screenshots/about.png) |

点击图片可查看大图。截图来自改名前的 BBLLTV，名称、图标和部分界面与火幕不同。账号入口、本机“继续观看”和直播关注列表等个人信息已遮盖；未展示个人动态、收藏、历史、登录二维码或设备信息页面。内容及可用选项可能随版本、账号和平台接口变化。

## 遥控器操作

| 按键 | 操作 |
| --- | --- |
| 方向键 | 移动焦点、选择栏目或浏览列表。 |
| 确认键 | 打开内容、执行当前按钮或选择设置项。 |
| 返回键 | 关闭当前菜单或返回上一层。 |
| 首页内容区按返回 | 先回到当前顶部选项卡；已在顶部时，再按返回才进入退出确认。 |
| 播放时按返回 | 依次退出设置子菜单、设置面板、控制区和播放页。 |

以遥控器操作为主，鼠标或触屏可辅助使用。

## 兼容性

- 最低系统要求：**Android 5.0（API 21）**；这是构建声明，低版本实际兼容情况仍需在对应设备验证。
- 主要面向 Android TV、安卓智能电视和电视盒子。
- APK 包含 `armeabi-v7a`、`arm64-v8a`、`x86` 和 `x86_64` 原生库，兼顾 32 位电视系统与模拟器。
- 已有 Android 11 的 32 位雷鸟电视和 Android 16 模拟器验证记录；各版本的测试范围见[开发与验证说明](docs/DEVELOPMENT.md)。
- 日常使用不需要 Root。

## 常见问题

**为什么会员内容或高画质无法播放？**

火幕使用当前账号可获得的播放权限，不额外解锁会员、付费或地区受限内容。高分辨率、HDR、杜比和特定音轨还需要设备支持对应的解码及输出能力。

**出现“受到神秘力量干扰，请稍后再试”或请求受限怎么办？**

这类提示可能来自平台的请求限制或验证要求。可先在官方客户端确认同一账号、同一内容能否正常播放，再按应用提示完成登录或验证，稍后重试。官方端可播放，也不代表第三方客户端的接口请求一定会被放行；反馈时请附上具体错误码和复现步骤。

**电视处理器是 64 位，为什么系统仍需要 32 位支持？**

应用使用的架构由 Android 系统提供的 ABI 决定。64 位处理器也可能运行 32 位系统，本项目包含 `armeabi-v7a` 支持。

## 技术栈

- **界面与业务**：Java、AndroidX、RecyclerView、ViewPager2。
- **视频与弹幕**：Media3（ExoPlayer）、AkDanmaku。
- **网络与数据**：Retrofit、OkHttp、Gson、Protobuf Lite、RxJava。
- **图片与登录**：Glide、ZXing。

## 自行构建

环境要求：**JDK 21、Python 3、Android SDK Platform 36 和 Build Tools 36.0.0**。设置 `JAVA_HOME` 与 `ANDROID_HOME` 后，在项目根目录执行：

```sh
python3 tools/run_gradle.py :app:assembleDebug
```

输出：`app/build/outputs/apk/debug/app-debug.apk`。

脚本使用本机可用的 Gradle 9.5.0，或项目附带的 Gradle Wrapper。首次构建需要联网下载依赖，来源包括 Google Maven、Maven Central 和受限定的 JitPack 仓库。

需要非调试构建时：

```sh
python3 tools/run_gradle.py :app:assembleBenchmark
```

输出：`app/build/outputs/apk/benchmark/app-benchmark.apk`。该构建关闭调试，使用本机调试签名；若存在此前的本地验证密钥则沿用。它不等同于正式发布签名。

默认包名为 `io.github.cosekii.bbllfire`。仓库不包含签名私钥，首次构建会使用本机自动生成的调试密钥；已有本地验证密钥时可继续沿用，密钥不会被提交。正式分发需要自行配置并妥善保管发布密钥。构建参数、验证包覆盖安装、源码结构和测试命令见[开发文档](docs/DEVELOPMENT.md)。

## 反馈问题

请不要把火幕的问题提交到 BBLLTV。反馈时尽量提供：

- 应用版本、设备型号和 Android 版本。
- 进入问题页面的步骤、预期行为和实际结果。
- 错误提示或错误码；播放问题可附公开视频链接。
- 必要的截图或日志，并隐去账号凭据、Cookie、Token 和登录二维码。

代码改进也欢迎通过 Pull Request 提交；修改前可先查看[项目来源与许可](#项目来源与许可)及开发文档。

## 致谢

- [leowang-evo/BBLLTV](https://github.com/leowang-evo/BBLLTV)：火幕的直接上游。
- [xiaye13579/BBLL](https://github.com/xiaye13579/BBLL)：本项目的功能重建来源，感谢原作者的大屏界面与操作设计。
- AndroidX、Media3、AkDanmaku、Glide、OkHttp、Retrofit、RxJava、ZXing、PersistentCookieJar、ASimpleCache 等项目：提供播放器、界面、网络、弹幕与缓存组件。具体版本见[应用依赖](app/build.gradle)、[网络依赖](network/build.gradle)和[数据模型依赖](domain/build.gradle)。
- 提供设备测试、复现步骤和使用反馈的用户。

## 项目来源与许可

BBLLTV 有权按本条款授权的内容采用 [MIT + NO CLAUDE License（MITNC-1.0）](LICENSE)，许可证标识符为 `LicenseRef-MITNC-1.0`。

本项目包含基于 BBLL 恢复或重新实现的业务代码。涉及 BBLL 权利的部分仍受其适用授权约束。

第三方依赖及上游源码遵循各自许可证。ASimpleCache 的来源和许可记录见 [provenance.json](vendor/asimplecache/provenance.json) 与 [LICENSE](vendor/asimplecache/LICENSE)。火幕的图标和横幅由 [huomu_icon.py](docs/branding/huomu_icon.py) 生成。

火幕与哔哩哔哩、Amazon、BBLL 原作者及 BBLLTV 作者没有官方隶属关系。视频、账号及互动数据来自哔哩哔哩，使用时请遵守平台规则与内容授权。
