<div align="center">

<img src="app/src/main/res/mipmap-nodpi/ic_launcher_tv.png" width="320" alt="火幕 BBLL Fire" />

# 火幕 BBLL Fire

在 Fire TV、Android TV、Google TV、安卓电视和盒子上看哔哩哔哩<br>
免费开源的第三方客户端，用遥控器操作，支持弹幕和手机投屏

作者：[@cosekii](https://github.com/cosekii)

![Android](https://img.shields.io/badge/Android-5.0%2B-3DDC84?logo=android&logoColor=white)
![Platform](https://img.shields.io/badge/Platform-Fire%20TV%20%7C%20Android%20TV%20%7C%20Google%20TV-00BFEF)
[![License](https://img.shields.io/badge/License-MITNC--1.0-red)](LICENSE)

[为什么用火幕](#为什么用火幕) · [最近更新](#最近更新) · [下载安装](#下载安装) · [功能特色](#功能特色) · [界面预览](#界面预览) · [兼容性](#兼容性) · [常见问题](#常见问题)

![操作演示：浏览热门、切到番剧、打开剧集详情](docs/screenshots/demo.gif)

</div>

> [!IMPORTANT]
> 火幕是非官方版本，与 BBLL、哔哩哔哩和 Amazon 没有隶属关系，最初用于学习与研究。中国大陆地区的智能电视用户建议使用 [云视听小电视](https://app.bilibili.com/)。

火幕的代码已全部用 Kotlin 重写，专门为电视和遥控器设计。它从 [BBLLTV](https://github.com/leowang-evo/BBLLTV) 发展而来，布局、图标等资源大部分仍沿用上游，来源见[项目来源与许可](#项目来源与许可)。

## 为什么用火幕

- **适应海外网络。** 打开视频时，能同时发的请求一起发，并提前连好图片、片源和直播服务器，少等几次网络往返。一屏封面同时下载。自动连播时（在“播放完成后”里打开），下一集的地址在片尾就先问好。往下翻列表时，提前加载后面的内容。视频分段并行下载，减少 4K 播放时的缓冲。CDN 拒绝请求（HTTP 403、567）时自动处理，不会停在“请求错误”。
- **手机投屏用电视的账号取流。** 从手机的投屏按钮或分享链接发起，画质由电视上登录的账号决定，手机不用一直传视频。视频播完或失败后，也能在手机上重放或重试。
- **杜比视界和 HDR10 按原格式解码。** 已在 Fire TV 真机上逐个核对解码器和色彩格式，音轨支持杜比全景声和 FLAC。
- **出错时自己恢复。** 直播断流后自动重连，暂停或卡顿之后会追上现场；解码器被系统收走或出错时先自动重试，再换一种编码；网络恢复后接着播放；暂停太久、播放地址失效时，会换新地址接着放。
- **为电视设计的界面。** 顶部导航、大封面和清晰的焦点效果，在 720p、1080p 和 4K 电视上布局一致。浏览和设置页面不放屏幕返回按钮，用遥控器返回键回上一级。播放时，标题和时间在明亮的画面上也看得清。界面风格、文字粗细、强调色和动画都可以调整。
- **一家人各用各的账号。** 登录几个账号，在头像里切换，换回来不用再扫码。
- **在电视上也能参与讨论。** 看到哪里就在哪里发弹幕，也可以写评论、回复别人。不想用遥控器打字，可以在搜索页点“手机输入”，扫码后用手机打。
- **不想看的可以屏蔽。** 按 UP 主、标题关键词或弹幕关键词屏蔽。弹幕把字隔开写成“愚 人 节”，也能认出来。
- **照顾低配设备。** 支持 Android 5.0 及以上，安装包不到 10 MB。内存低于约 1.3 GB 时默认关闭模糊背景。
- **改动有测试把关。** 1027 个单元测试，代码行覆盖率不低于 95%。
- **不收集数据。** 应用不向开发者发送使用记录，登录信息也不会进入安卓系统备份。

火幕只为电视设计。需要其他选择时，可以看看这些开源项目：[BBLL-Revive](https://github.com/beidouchangxi/BBLL-Revive)（同样面向电视）、[myBV](https://github.com/mytv-android/myBV)（手机和电视通用）、[ATV-Bilibili-demo](https://github.com/yichengchen/ATV-Bilibili-demo)（Apple TV）。

**投屏没有配对验证。** 同一个 Wi-Fi 下的任何人都能控制播放，请只在信任的家庭网络里使用。

## 最近更新

- **0.3.33**：搜索出结果后焦点直接落在第一个视频，方向键经过搜索框不再弹出系统键盘（按确认才弹）。剧集长简介默认显示两行、按确认看全文，观看按钮和剧集不再被挤出屏幕；UP 主页按钮放大不再被裁边、位置固定；剧集“正序/倒序”按钮补上了按钮底色和聚焦放大。
- **0.3.32**：详情、设置等子页面去掉屏幕上的返回按钮，进入时焦点落在内容上；搜索时按返回键回到原来的搜索词，从视频标签打开的搜索页在出结果和按返回时不再弹出系统键盘。点赞、投币、收藏聚焦时显示文字，详情页和 UP 主页的方向键不再乱跳；关闭播放器设置后焦点回到原来的按钮；选集面板打开时当前集居中、不露出半截行，长标题滚动时集号不动。
- **0.3.31**：解码器被系统收走或出错后，会先自动重试接着播；设置里的开关按一下就切换，常用设置排在前面；播放器“更多”面板的按钮没选中时也看得清。

每一版的完整说明和测试情况见 [Releases](https://github.com/cosekii/bbll-fire/releases)。

## 下载安装

从 [Releases](https://github.com/cosekii/bbll-fire/releases/latest) 下载 `huomu-bbll-fire-*.apk`。所有设备使用同一个安装包。

**在 Fire TV 上安装：**

1. 在 Fire TV 的应用商店安装 **Downloader**。
2. 打开 **设置 > 我的 Fire TV > 开发者选项 > 安装未知应用**，允许 Downloader。如果没有“开发者选项”，先进入 **关于**，在设备名称上连按 7 次确认键。
3. 在 Downloader 里打开 `github.com/cosekii/bbll-fire/releases/latest`，下载 APK 并安装。

**用电脑安装：** 在电视上打开 ADB 调试，然后运行：

```sh
adb connect <电视的 IP>
adb install -r huomu-bbll-fire-0.3.33.apk
```

**其他安卓电视、盒子、手机和平板：** 把 APK 传到设备上，允许对应的安装来源后打开。

启动 **火幕** 后，需要动态、收藏、历史等账号功能时，按提示扫码登录。

新版本在 **设置 → 通用设置 → 检查更新** 里下载并安装，登录状态会保留。第一次需要在系统设置里允许火幕安装应用。装好后火幕会关闭，重新打开即可。连不上 GitHub 时，可以到 Releases 下载后覆盖安装；安卓 7.0 及更早的系统不认 GitHub 现在的证书，检查更新会说明原因并提示手动覆盖安装的办法。自行编译的安装包签名不同，不能覆盖 Releases 里的版本。

## 功能特色

| 功能 | 说明 |
| --- | --- |
| 大屏浏览 | 推荐、热门、每周必看、入站必刷、分区排行，以及番剧和影视索引；适配遥控器焦点与长列表浏览。可以按标题关键词或 UP 主屏蔽视频，也可以把常看的分区排到前面。 |
| 搜索与动态 | 搜索视频、直播及用户，视频可以按时长和发布时间筛选；出结果后焦点落在第一个视频，按返回回到原来的搜索词；方向键经过搜索框不弹系统键盘，按确认才打开输入。查看关注的人发的视频和图文动态（包括转发），以及某位 UP 主的全部视频和图文动态。 |
| 视频与剧集 | 视频播放、多 P 选集、合作视频的 UP 主列表、番剧选集、上一集/下一集、互动视频分支与续播设置。剧集简介默认两行、按确认展开或收起，观看按钮和剧集列表不会被长简介挤出屏幕。选集面板打开时当前集居中、不露出半截行，带滚动条，长标题滚动时集号不动。 |
| 直播 | 推荐直播、分区浏览、直播间播放和可用画质选择。显示直播弹幕，醒目留言是金色的，带金额和留言人的名字。 |
| 播放设置 | 画质、编码、音轨、倍速、画面比例、字幕和弹幕设置。视频有多种字幕时，可以同时显示两种语言。可以按关键词屏蔽弹幕。 |
| 弹幕与评论 | 播放器的“更多”里可以点赞、投币、收藏、一键三连和发弹幕，长按投币选数量，长按收藏选收藏夹，弹幕可选位置和颜色；“评论”里可以看评论、点赞、写评论和回复。未登录时只能看最热的几条评论，其他操作要登录。 |
| 视频章节 | UP 主分了章节的视频，进度条按章节分段，快进时显示章节名，点“章节”按钮选一段直接跳过去。 |
| UP 主页 | “搜索”按钮按关键词查找这位 UP 主的投稿；投稿可以只看某一年或某个月的；“合集”按钮列出 UP 主整理的合集和列表，点开就是里面的视频。按钮聚焦放大不裁边、位置固定；未登录点关注会先提示登录。 |
| 账号功能 | 扫码登录、历史（可以搜索）、收藏、订阅的合集、追番、追剧和稍后观看（长按视频加入）。关注的人可以按分组看。点头像可以添加和切换账号；屏蔽名单和播放设置由所有账号共用。 |
| 电视操作 | 进入详情、设置等子页面后焦点落在内容上，从详情页返回时保留原来的浏览位置；首页内容区按返回回到顶部选项卡；详情页和 UP 主页方向键不乱跳；头部按钮聚焦时放大，点赞、投币、收藏聚焦时显示文字；关闭播放器设置后焦点回到打开它的按钮。 |
| 偏好设置 | 播放与弹幕偏好、主题、封面质量、缓存管理，以及统一的电视选项弹窗；开关项按一下确认键就能切换。 |

可用内容、清晰度和音轨取决于账号权益、服务端返回及设备解码能力。

## 界面预览

### 首页

[![首页](docs/screenshots/home.png)](docs/screenshots/home.png)

### 浏览与播放

| 播放控制区 | 剧集详情 |
| --- | --- |
| [![播放控制区](docs/screenshots/player.png)](docs/screenshots/player.png) | [![剧集详情](docs/screenshots/series-detail.png)](docs/screenshots/series-detail.png) |

| 番剧 | 直播 |
| --- | --- |
| [![番剧](docs/screenshots/series.png)](docs/screenshots/series.png) | [![直播](docs/screenshots/live.png)](docs/screenshots/live.png) |

| 搜索 | 外观设置 |
| --- | --- |
| [![搜索](docs/screenshots/search.png)](docs/screenshots/search.png) | [![外观设置](docs/screenshots/settings-appearance.png)](docs/screenshots/settings-appearance.png) |

| 播放设置 | 弹幕设置 |
| --- | --- |
| [![播放设置](docs/screenshots/settings-play.png)](docs/screenshots/settings-play.png) | [![弹幕设置](docs/screenshots/settings-danmaku.png)](docs/screenshots/settings-danmaku.png) |

点击图片可查看大图。截图和演示来自安卓模拟器上未登录的火幕：播放控制区是 0.3.30，剧集详情和演示动图是 0.3.33，其余截图是 0.3.32。内容会随时间、账号和平台接口变化。

## 遥控器操作

| 按键 | 操作 |
| --- | --- |
| 方向键 | 移动焦点、选择栏目或浏览列表。 |
| 确认键 | 打开内容、执行当前按钮或选择设置项。 |
| 长按确认键 | 在视频上打开菜单，可以加入稍后观看；在推荐、热门和分区里还可以屏蔽 UP 主。在历史、收藏等自己的列表里是移除。 |
| 返回键 | 关闭当前菜单或返回上一层。 |
| 首页内容区按返回 | 焦点先回到当前顶部选项卡；焦点已在选项卡上时，按返回提示“再按一次返回退出应用”，2 秒内再按一次退出。 |
| 播放时按返回 | 依次关闭设置（先退子菜单）、相关推荐面板和控制区，最后退出播放页。按菜单键打开的设置，关闭后直接回到画面，不弹出控制区。 |

以遥控器操作为主，鼠标或触屏可辅助使用。

## 兼容性

| 设备 | 能否使用 |
| --- | --- |
| Fire TV（Fire OS 5 及以上） | 可以安装。日常使用的是一台 Android 11 的 Fire TV（AFTKRT），0.3.9 及以前的版本在它上面做过完整测试。0.3.10 起只在模拟器上测过。其他型号未测。 |
| Fire TV（Vega OS） | 不能。Vega OS 不是安卓，装不了 APK。较新的 Fire TV Stick 用的是这个系统，例如 Fire TV Stick 4K Select。 |
| Android TV、Google TV、安卓电视和盒子 | 系统为 Android 5.0 及以上时应该可以使用。只在模拟器上测过，见下表，没有真机结果。 |
| 安卓手机和平板 | 应该可以安装，但界面固定横屏，按遥控器操作设计，未测试。 |
| Apple TV、iPhone、三星 Tizen、LG webOS | 不能。 |

模拟器测试结果（未登录，arm64）：

| 系统 | 屏幕 | 内存 | 浏览和设置 | 播放和弹幕 |
| --- | --- | --- | --- | --- |
| Google TV 14 | 1080p、4K | 2 GB | 正常 | 正常 |
| Android 9 | 1080p、1366×768 | 1.5 GB | 正常 | 正常 |
| Android 7.1 | 1080p | 1 GB | 正常 | 正常 |
| Android 5.0 | 720p | 1 GB | 正常 | 未能验证：这个模拟器的 AAC 解码器没有输出，系统自带的播放器也放不出声音 |

模拟器测不出各家电视的硬件解码、HDR、杜比和遥控器差异。如果你在其他设备上用过，欢迎到 [Issues](https://github.com/cosekii/bbll-fire/issues) 告诉我型号和结果。

- 在 **设置 > 我的 Fire TV > 关于** 可以查看系统。版本写着 Fire OS 就可以安装，写着 Vega OS 则不行。
- 投屏前请先在电视上打开火幕。只有 Fire TV 的系统服务支持从手机唤醒火幕，其他设备不支持。
- 最低系统要求是 Android 5.0（API 21）。静态检查没有发现低版本缺少的系统接口。
- APK 包含 `armeabi-v7a`、`arm64-v8a`、`x86` 和 `x86_64` 原生库。
- 日常使用不需要 Root。

## 常见问题

**为什么会员内容或高画质无法播放？**

火幕使用当前账号可获得的播放权限，不额外解锁会员、付费或地区受限内容。高分辨率、HDR、杜比和特定音轨还需要设备支持对应的解码及输出能力。

**分区页提示“请求暂时受限（-352）”怎么办？**

这是平台对未登录请求的限制，扫码登录后通常可以恢复。

**出现“受到神秘力量干扰，请稍后再试”或请求受限怎么办？**

这类提示可能来自平台的请求限制或验证要求。可先在官方客户端确认同一账号、同一内容能否正常播放，再按应用提示完成登录或验证，稍后重试。官方端可播放，也不代表第三方客户端的接口请求一定会被放行；反馈时请附上具体错误码和复现步骤。

**电视处理器是 64 位，为什么系统仍需要 32 位支持？**

应用使用的架构由 Android 系统提供的 ABI 决定。64 位处理器也可能运行 32 位系统，本项目包含 `armeabi-v7a` 支持。

## 技术栈

- **语言**：Kotlin。
- **界面**：AndroidX、RecyclerView、ViewPager2。
- **视频与弹幕**：Media3（ExoPlayer）、AkDanmaku。
- **网络与数据**：Retrofit、OkHttp、Gson、Protobuf Lite、Kotlin 协程。
- **图片与登录**：Glide、ZXing。

## 自行构建

安装 JDK 21、Python 3、Android SDK Platform 36 和 Build Tools 36.0.0，设置 `JAVA_HOME` 和 `ANDROID_HOME`，然后在项目根目录运行：

```sh
python3 tools/run_gradle.py :app:assembleDebug
```

安装包是 `app/build/outputs/apk/debug/app-debug.apk`，使用本机的调试签名。首次构建需要联网下载依赖。

更多说明：

- [开发文档](docs/DEVELOPMENT.md)：Release 构建、签名、测试、日志和发布。
- [贡献指南](CONTRIBUTING.md)：代码规范和提交方法。
- [代码地图](docs/CODE-MAP.md)：每个功能对应的源码和测试。
- [路线图](docs/ROADMAP.md)：接下来的工作、已知问题和性能基线。

## 反馈问题

请不要把火幕的问题提交到 BBLLTV。反馈时尽量提供：

- 应用版本、设备型号和 Android 版本。
- 进入问题页面的步骤、预期行为和实际结果。
- 错误提示或错误码；播放问题可附公开视频链接。
- 必要的截图或日志，并隐去账号凭据、Cookie、Token 和登录二维码。

欢迎提交 Pull Request，做法见[贡献指南](CONTRIBUTING.md)。

## 致谢

- [leowang-evo/BBLLTV](https://github.com/leowang-evo/BBLLTV)：火幕的直接上游。
- [xiaye13579/BBLL](https://github.com/xiaye13579/BBLL)：本项目的功能重建来源，感谢原作者的大屏界面与操作设计。
- AndroidX、Media3、AkDanmaku、Glide、OkHttp、Retrofit、ZXing、PersistentCookieJar 等项目：提供播放器、界面、网络、弹幕与缓存组件。具体版本见[应用依赖](app/build.gradle)、[网络依赖](network/build.gradle)和[数据模型依赖](domain/build.gradle)。
- [Noto Sans SC](https://github.com/notofonts/noto-cjk)：界面字体，采用 [SIL Open Font License 1.1](app/src/main/assets/licenses/NotoSansSC-OFL.txt)。
- 提供设备测试、复现步骤和使用反馈的用户。

## 项目来源与许可

BBLLTV 有权按本条款授权的内容采用 [MIT + NO CLAUDE License（MITNC-1.0）](LICENSE)，许可证标识符为 `LicenseRef-MITNC-1.0`。

火幕由 BBLLTV 修改而来，BBLLTV 是对 [BBLL](https://github.com/xiaye13579/BBLL) 的功能重建。火幕的代码按 BBLLTV 的行为用 Kotlin 重写，布局、图标等资源大部分直接来自上游。涉及 BBLL 权利的部分仍受其适用授权约束。

第三方依赖及上游源码遵循各自许可证。火幕的图标和横幅由 [huomu_icon.py](docs/branding/huomu_icon.py) 生成。

火幕与哔哩哔哩、Amazon、BBLL 原作者及 BBLLTV 作者没有官方隶属关系。视频、账号及互动数据来自哔哩哔哩，使用时请遵守平台规则与内容授权。
