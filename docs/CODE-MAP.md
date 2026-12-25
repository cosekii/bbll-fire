# 代码地图

按功能查找类、测试和日志。类名在 Java 和 Kotlin 里相同，用类名搜索即可找到文件：

```sh
git ls-files '*/PlaybackCoordinator.*'
```

`tools/check_sources.py` 检查本文提到的类是否存在，类改名或删除后要同步修改本文。

## 模块

| 模块 | 内容 |
|---|---|
| `app` | 界面、播放、投屏和 Android 适配 |
| `network` | B 站接口、签名、Cookie、直播弹幕连接。不依赖 Android |
| `domain` | 接口返回的数据模型和弹幕协议。`model/proto` 是生成的代码 |
| `vendor/asimplecache` | 第三方缓存库 |

## 播放一个视频的过程

1. 页面调用 `ScreenNavigator` 打开 `PlaybackFragment`，后者创建 `PlaybackCoordinator`。
2. `MediaLoader` 判断是普通视频、番剧还是直播，依次请求分 P 或剧集列表、播放地址。
3. `OfferedStreams` 选择视频轨、音轨和备用地址，`DeviceDecoders` 判断电视能解什么。
4. `PlaybackFragment` 用 Media3 开始播放，`ParallelRangeDataSource` 分段并行下载。
5. `VideoDetails` 请求标题、相关推荐、字幕、在线人数和互动选项。
6. 播放中断时，`PlaybackFragment.recover` 按错误类型处理：断网就等网络恢复，地址过期就重新请求，解不了画面就换编码，直播就重新进入。

## 播放

| 功能 | 类 | 测试 |
|---|---|---|
| 播放状态、下一集、字幕选择 | `PlaybackCoordinator` | `EpisodeChoiceTest`、`DetailsTest` |
| 请求分 P、番剧和播放地址，从上次的位置继续 | `MediaLoader` | `LoadingTest`、`SeriesTest` |
| 选择画质、编码、音轨和备用地址 | `OfferedStreams` | `StreamChoiceTest` |
| 默认画质和编码、8K 与 HDR 判断 | `DeviceDecoders` | `DefaultsTest` |
| 选集列表、上一集和下一集 | `EpisodeList` | `EpisodeChoiceTest` |
| 详情、字幕、在线人数、互动视频 | `VideoDetails`、`InteractionCallback` | `DetailsTest` |
| 丢弃过期的回复 | `RequestedVideo` | 各播放测试 |
| 直播地址、直播弹幕 | `PlayerMetadataCallback`、`PlaybackMetadataCallback`、`WebSocketEcho` | `LiveTest` |
| 弹幕分段加载和转换 | `DanmakuSegmentCallback`、`DanmakuBridge` | `DanmakuSegmentTest`、`DanmakuBridgeTest` |
| 播放页：播放器的创建、出错恢复、进度上报 | `PlaybackFragment`、`StallWatch` | `StallTest` |
| 分段并行下载 | `ParallelRangeDataSource` | `ParallelRangeDataSourceTest` |
| 修正 DASH 时间轴 | `DashVideoExtractor` | `DashVideoExtractorTest` |
| Alexa 和蓝牙遥控器 | `RemoteSession` | `RemoteSessionTest` |

`PlaybackFragment` 还是 Java，方法名没有含义。常用的几个：

| 方法 | 作用 |
|---|---|
| `q()`、`h()`、`n(id)` | 页面是否打开、所在的 Activity、取字符串 |
| `Y(info)`、`Z()` | 开始播放视频、开始播放直播 |
| `a0()`、`b0()`、`c0(action)` | 保存进度、处理返回键、上报进度 |
| `d0`、`i0` | 显示当前音轨、显示字幕列表 |
| `e0(list, reset)` | 加入弹幕 |
| `f0`、`g0`、`h0`、`q0` | 显示标题和封面、UP 主、标题、在线人数 |
| `j0(text)` | 显示播放错误 |
| `l0`、`m0`、`n0` | 显示或隐藏相关推荐、推荐按钮、字幕按钮 |
| `S`、`T`、`U`、`V`、`W` | 选择音轨、画质、编码、剧集、UP 主的视频 |

## 播放控件

| 功能 | 类 | 测试 |
|---|---|---|
| 播放视图，连接控件、设置和弹幕 | `MyPlayerView` | |
| 控制栏和按键 | `MyPlayerControlView`、`PlayerFocusNavigator` | |
| 播放中的设置面板 | `MyPlayerSettingView`、`PlayerUiLogic` | `PlayerUiLogicTest` |
| 左右键快进、进度条、预览图 | `SeekOverlay`、`RoundTimeBar`、`SeekPreviewView` | `SeekPreviewTest` |
| 弹幕热度曲线 | `HeatBarView` | `HeatBarTest` |
| 互动视频的选项 | `InteractionVideoHandleView`、`InteractionLogic` | `RecoveredWidgetLogicTest` |

## 投屏

| 功能 | 类 |
|---|---|
| 让手机发现电视，接收播放命令 | `CastReceiver`、`Scpd` |
| 解析手机发来的视频 | `CastRequest` |
| 用命令控制播放页，播放队列 | `CastPlayback` |

`tools/check_cast.py` 模拟手机，对正在运行的应用检查整个投屏流程。

## 页面

| 页面 | 类 |
|---|---|
| 主界面、返回键、顶部标签 | `MainActivity`、`TabBarView` |
| 页面跳转 | `ScreenNavigator`、`ContentClickRouter`、`CatalogClickRouter` |
| 首页：推荐、热门、番剧影视 | `HomeFragment`、`RecommendedVideosFragment`、`PopularVideosFragment`、`SeriesLanesFragment` |
| 动态 | `DynamicFragment` |
| 直播 | `LiveFragment`、`LiveRecommendationsFragment`、`LiveAreaFragment` |
| 分区、排行榜 | `CategoryFragment`、`RankingFragment` |
| 番剧索引、番剧详情、视频详情 | `SeriesBrowserFragment`、`SeriesDetailFragment`、`VideoDetailFragment` |
| 搜索、手机输入 | `SearchFragment`、`ClassicSearchFragment`、`PhonePageDialog` |
| 我的、历史、收藏、稍后再看、UP 主空间 | `MyLibraryFragment`、`HistoryFragment`、`FavoriteFoldersFragment`、`WatchLaterFragment`、`UserSpaceFragment` |
| 首页的“继续观看” | `ContinueWatching` |
| 登录 | `QrLoginFragment`、`BrowserLoginFragment` |
| 设置 | `SettingsFragment`、`AppearanceSettings`、`ExtraSettings`、`PreferenceChoiceHandler` |
| 评论、点赞、投币、收藏 | `CommentsPanel`、`VideoActionsDialog`、`FavoriteActionCallback` |

页面的共同部分：

- `BaseScreenFragment` 处理生命周期、加载和错误提示，`PagedListFragment` 处理分页。
- `VideoGridAdapter` 和 `ScreenContentAdapter` 显示列表，`ui/holder` 里的类各显示一种卡片。
- `VideoListUpdates` 在后台计算列表差异，只更新变化的卡片，并保持焦点和滚动位置。
- `CellStash` 和 `CellPrefill` 提前创建卡片，避免滚动时掉帧。
- `CoverView` 显示封面和焦点效果，`AmbientBackground` 显示页面背景。
- `Look` 保存外观设置，`TvMotion` 提供焦点动画，`RecyclerFocus` 移动列表焦点。

## 网络与账号

| 功能 | 类 | 测试 |
|---|---|---|
| 接口定义、调用入口 | `ApiService`、`NetworkManager` | `RecoveredNetworkContractTest`、`NetworkManagerIntegrationTest` |
| WBI 签名 | `WbiGenerator` | `RecoveredNetworkContractTest` |
| 判断错误类型、转成提示文字 | `ApiFailure`、`VideoPlayResponse`、`RequestMessages` | `LoadingTest` |
| Cookie 保存 | `AndroidNetworkEnvironment` | |
| 账号和播放设置 | `AppState` | `PlaybackTest` |
| 设置的读取和显示 | `SettingsSnapshot`、`PlaybackPreferenceHandler` | |

设置存放在名为 `BLBL` 的 SharedPreferences 里。

### B 站接口的限制

接口没有公开文档，以下结论来自实际请求：

- **`-352` 是风控。** 未登录请求排行榜等接口时，同一请求可能先成功再返回 `-352`，签名正确也会发生。登录后通常恢复。
- **番剧播放地址用 `pgc/player/web/v2/playurl`。** 旧接口返回 `-351`。新接口的结果在 `result.video_info` 里，`PgcPlayResponse` 负责取出；不能播放时，外层仍可能返回成功。
- **直播分区列表用 `room/v3/area/getRoomList`，并且要带 `sort_type`。** 不带时可能返回空列表。旧的 `second/getList` 返回 `-352`。
- **查询是否已收藏只认 aid。** 只有 BV 号时要先换成 aid。
- **搜索结果和动态里的视频可能没有 cid。** 播放前要从分 P 列表补上，否则播放地址请求会失败。
- **WBI 签名使用未编码的参数值。** 重复签名前要去掉旧的 `w_rid`。

## 日志

所有诊断信息只在 logcat 里，不含账号信息：

| 标签 | 内容 | 来源 |
|---|---|---|
| `System.out`，以 `BBLLDiag` 开头 | 播放接口的结果、可选轨道、解码器、首帧、缓冲、丢帧、下载速度、播放错误 | `PlaybackLog`、`PlaybackDiagnostics` |
| `BBLLPlayback` | 播放接口的回复类型、解码器查询失败 | `MediaLoader`、`DeviceDecoders` |
| `BBLL` | 上报进度失败、后台任务错误 | `PlaybackFragment`、`MainActivity` |
| `AndroidRuntime` | 崩溃 | 系统 |

## 按现象定位

| 现象 | 先看日志里的 | 再看 |
|---|---|---|
| 打不开视频 | `api … http=`、`primary`、`legacy` | `MediaLoader`、`VideoPlayResponse` |
| 有声音没画面、绿屏 | `video decoder=`、`video format` | `OfferedStreams`、`DeviceDecoders`、`PlaybackFragment.changeCodec` |
| 画质不对 | `returned quality=` | `MediaLoader`、`DeviceDecoders` |
| 卡顿、一直缓冲 | `state=buffering`、`range done`、`dropped frames=` | `ParallelRangeDataSource`、`StallWatch` |
| 直播弹幕不出现 | `live chat code=` | `PlaybackMetadataCallback`、`WebSocketEcho` |
| 焦点丢失 | | `RecyclerFocus`、`PlayerFocusNavigator` |
| 列表滚动掉帧 | `dumpsys gfxinfo` | `CellStash`、`CoverView`、`ImageLoader` |
| 手机搜不到电视 | | `CastReceiver` |
