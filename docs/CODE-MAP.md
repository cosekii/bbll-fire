# 代码地图

按功能查找类、测试和日志。用类名搜索即可找到文件：

```sh
git ls-files '*/PlaybackCoordinator.kt'
```

`tools/check_sources.py` 检查本文提到的类是否存在，类改名或删除后要同步修改本文。

## 模块

| 模块 | 内容 |
|---|---|
| `app` | 界面、播放、投屏和 Android 适配 |
| `network` | B 站接口、签名、Cookie、弹幕协议、直播弹幕连接。不依赖 Android |
| `domain` | 接口返回的数据模型 |

## 播放一个视频的过程

1. 页面调用 `ScreenNavigator` 打开 `PlaybackFragment`，后者创建 `PlaybackCoordinator`。
2. `MediaLoader` 判断是普通视频、番剧还是直播，依次请求分 P 或剧集列表、播放地址。
3. `OfferedStreams` 选择视频轨、音轨和备用地址，`DeviceDecoders` 判断电视能解什么。
4. `PlayerLoader` 创建 Media3 播放器并开始播放，`ParallelRangeDataSource` 分段并行下载。
5. `VideoDetails` 请求标题、相关推荐、字幕、在线人数和互动选项。
6. 播放中断时，`PlaybackRecovery` 按错误类型处理：断网就等网络恢复，地址过期就重新请求，解不了画面就换编码，直播就重新进入。

## 播放

| 功能 | 类 | 测试 |
|---|---|---|
| 播放状态、下一集、字幕选择 | `PlaybackCoordinator` | `EpisodeChoiceTest`、`DetailsTest` |
| 请求分 P、番剧和播放地址，从上次的位置继续 | `MediaLoader` | `LoadingTest`、`SeriesTest` |
| 片尾先问好下一集的播放地址 | `MediaLoader` | `NextStreamsTest`、`PageTickTest` |
| 选择画质、编码、音轨和备用地址 | `OfferedStreams` | `StreamChoiceTest` |
| 默认画质和编码、8K 与 HDR 判断 | `DeviceDecoders` | `DefaultsTest` |
| 选集列表、上一集和下一集 | `EpisodeList` | `EpisodeChoiceTest` |
| 详情、字幕、在线人数、互动视频 | `VideoDetails` | `DetailsTest` |
| 播放页发出的请求，换视频时取消 | `PlaybackRequests` | `LoadingTest` |
| 直播地址、直播弹幕 | `LiveChatLink`、`LiveChatCallback`、`WebSocketEcho`，地址在 `LiveStreams.kt` | `LiveTest`、`LiveChatTest`、`PageAwayTest` |
| 直播醒目留言卡片、历史留言和排队 | `SuperChatQueue`、`SuperChatOverlay`、`LiveChatLink` | `SuperChatTest`、`SuperChatPageTest`、`SuperChatViewTest` |
| 弹幕分段加载、解析和转换 | `DanmakuSegmentCallback`、`DanmakuSegment`、`DanmakuBridge`、`PendingDanmaku` | `DanmakuSegmentTest`、`DanmakuBridgeTest` |
| 播放页的生命周期、返回键、播放器事件 | `PlaybackFragment`、`PlaybackListener`、`PageViews` | `PageOpenTest`、`PageAwayTest` |
| 创建播放器，开始播放，切换画质、音轨和编码 | `PlayerLoader`、`MediaSources` | `PageStreamTest` |
| 音量均衡（开关默认关，按 playurl 的 `volume` 只调低音量，直播和直通音轨除外） | `PlayerLoader`、`VolumeInfo`（`loudnessGain`）、`ExtraSettings` | `LoudnessGainTest`、`LoudnessBalanceTest`、`SettingsTest` |
| 播放地址过期（403）不重试，直接换新地址 | `MediaRetries`、`PlaybackRecovery` | `MediaRetriesTest`、`PageRecoveryTest` |
| 后退时不用重新下载：留着刚看过的 30 秒，内存满时先保后面一分钟 | `RewindableSource`、`MediaSources` | `RewindableSourceTest` |
| 出错恢复、卡住检测、直播重连和落后追赶 | `PlaybackRecovery`、`StallWatch` | `PageRecoveryTest`、`StallTest`、`PlaybackSelfRecoveryTest` |
| 随播放进度更新的内容：进度条、字幕、跳过片头、下一个预告 | `PlaybackTicker`、`SubtitleStyle`（字幕配色与底框、描边加粗选项，跟随系统字幕样式） | `PageTickTest`、`SubtitleDrawingTest`、`SubtitleEdgeTest`、`SubtitleSeekTest` |
| 定时关闭（15/30/60/90 分钟或播完这一集，直播在设置主页） | `SleepTimer`、`SleepTimerDialog`、`MyPlayerSettingView` | `SleepTimerPageTest`、`SleepTimerPanelTest`、`SleepSettingsPanelTest` |
| 保存和上报进度 | `WatchProgress` | `PageTickTest`、`PageOpenTest` |
| 标题和副标题 | `PlayerHeader` | `PageOpenTest` |
| 播放页的按钮、选集、相关推荐、人机验证 | `PlayerButtons`、`EpisodePicker`、`RelatedPanel`、`VerificationPrompt` | `PageDialogTest`、`EpisodePickerTest`、`PageAwayTest`、`QuickReactionKeysTest` |
| 分段并行下载 | `ParallelRangeDataSource` | `ParallelRangeDataSourceTest`、`ParallelRangeDataSourceLifecycleTest` |
| 封面一起下载，打开应用时先连好图片服务器 | `ImageCachePolicy` | `ImageCachePolicyTest` |
| 打开详情页或等视频地址时先连好片源服务器 | `MediaHosts` | `LoadingTest`、`PageStreamTest`、`SeriesDetailTest`、`VideoDetailTest` |
| 修正 DASH 时间轴 | `DashVideoExtractor` | `DashVideoExtractorTest` |
| Alexa 和蓝牙遥控器 | `RemoteSession` | `RemoteSessionTest` |

## 播放控件

| 功能 | 类 | 测试 |
|---|---|---|
| 播放视图，连接控件、设置和弹幕 | `MyPlayerView`、`HoldOk`、`PlayerDanmaku` | `PlayerKeysTest`、`PlayerViewTest`、`QuickReactionKeysTest`、`QuickReactionGuardTest` |
| 控制栏和按键 | `MyPlayerControlView`、`PlayerFocusNavigator` | `PlayerControlsTest`、`PlayerHideFocusTest`、`PlayerKeysTest`、`SubtitleButtonOrderTest`、`DanmakuButtonDefaultTest`、`PlayerSettingsIconTest`、`PlayerControlIconSizeTest`、`DmSwitchIconTest`、`LiveQualitySummaryTest` |
| 播放中的设置面板 | `MyPlayerSettingView`、`PlayerUiLogic` | `SettingsPanelTest`、`LiveSettingsKeyTest`、`PlayerUiLogicTest`，开关对比度在 `PlayerSwitchContrastTest` |
| 左右键快进、进度条、预览图 | `SeekOverlay`、`RoundTimeBar`、`SeekPreviewView` | `SeekPreviewViewTest`、`SeekPreviewTest`、`SubtitleSeekTest` |
| 弹幕热度曲线 | `HeatBarView` | `HeatBarTest` |
| 互动视频的选项 | `InteractionVideoHandleView`、`InteractionLogic` | `InteractionViewTest`、`InteractionLogicTest` |

## 投屏

| 功能 | 类 | 测试 |
|---|---|---|
| 接收手机的请求，提供手机网页 | `CastReceiver` | `CastReceiverTest` |
| 让手机发现电视 | `CastDiscovery`、`Scpd` | `CastReceiverTest` |
| 执行手机投屏按钮的命令 | `CastControl` | `CastReceiverTest` |
| 解析手机发来的视频 | `CastRequest` | `CastRequestTest` |
| 用命令控制播放页，播放队列 | `CastPlayback` | `CastPlaybackTest` |

`tools/check_cast.py` 模拟手机，对正在运行的应用检查整个投屏流程。`tools/test_check_cast.py` 用假电视测试这个脚本。

`tools/check_journey.py` 在模拟器上用遥控器按键走一遍观看流程，`tools/test_check_journey.py` 用假模拟器测试它。

## 页面

| 页面 | 类 |
|---|---|
| 主界面、返回键、顶部标签 | `MainActivity`、`TabBarView`（顶栏铺 `tvSettingsScrim`，标签胶囊底 `tv_bar_pill`，经典主题用 `tvBarPillBase` 粉调底色、其余主题为 `tv_base` 保证文字对比度），测试在 `MainActivityTest`、`HomeUiStandardTest`（含顶栏与首页焦点、对比度、经典胶囊色调） |
| 启动时检查登录、打开账号 | `AccountRefresh`，测试在 `MainServicesTest` |
| 切换和添加账号 | `AccountChoice`，测试在 `AccountChoiceTest` |
| 投屏接收的开关、唤醒电视 | `CastHost`，测试在 `MainServicesTest` |
| 页面跳转 | `ScreenNavigator`，测试在 `NavigationTest` |
| 首页：推荐、热门、番剧影视 | `HomeFragment`（根视图铺 `tvSettingsScrim` 压暗底保证亮氛围/经典壁纸下卡片和继续观看文字对比度）、`RecommendedVideosFragment`、`PopularVideosFragment`、`SeriesLanesFragment`，界面标准走查在 `HomeUiStandardTest` |
| 动态 | `DynamicFragment`，图文动态（含转发）的卡片和全文是 `PostCard`、`PostDialog`，测试在 `DynamicTest`、`PostsTest` |
| 直播 | `LiveFragment`、`LiveRecommendationsFragment`、`LiveCategoriesFragment`（根视图铺 `tvSettingsScrim` 压暗底保证分区名对比度）、`LiveAreaFragment`，测试在 `LivePagesTest`、`LiveUiStandardTest`、`LiveCategoriesUiStandardTest` |
| 分区、排行榜 | `CategoryFragment`、`Categories`（有哪些分区、什么顺序）、`RankingFragment`（视频，以及每周必看、入站必刷）、`SeriesRankingFragment`（电影、电视剧、纪录片） |
| 番剧索引、番剧详情、视频详情 | `SeriesBrowserFragment`、`SeriesDetailFragment`、`VideoDetailFragment`（根视图铺 `tvSettingsScrim`，经典主题透明列表下有压暗底），视频详情的测试在 `VideoDetailTest`，番剧详情与 UP 主页头部界面检查在 `DetailUiStandardTest`，视频详情界面走查在 `VideoDetailUiStandardTest` |
| 搜索、手机输入 | `SearchFragment`、`ClassicSearchFragment`、`PhonePageDialog`（主页三块焦点 `SearchHomeLayout`、结果页 UP 回标签 `SearchResultsLayout`、分页焦点 `ResultPages`，自选日期 `SearchDateDialog`；结果容器 `view_search_result` 铺 `?tvSettingsScrim` 保证亮氛围/经典壁纸下文字对比度；经典搜索根视图铺 `tvSettingsScrim` 压暗底，联想列表底图 `search_suggest_background` 加不透明底防透出下层文字），测试在 `SearchTest`、`ClassicSearchTest`、`SearchResultFocusTest`、`SearchHomeFocusTest`、`SearchCardLayoutTest`、`SearchDateFilterTest`、`SearchDateFocusClipTest`、`SearchResultsUiStandardTest`、`ClassicSearchUiStandardTest`、`ClassicSearchResultsUiStandardTest` |
| 我的、历史、收藏、稍后再看、UP 主空间 | `MyLibraryFragment`、`HistoryFragment`、`FavoriteFoldersFragment`、`SubscriptionsFragment`（含取消订阅合集，测试在 `SeasonSubscribeTest`、`SeasonSubscribeSyncTest`）、`WatchLaterFragment`、`UserSpaceFragment`、`CollectionsFragment`（同文件内有合集页类，顶栏带订阅按钮，深色和经典主题下铺 `tvSettingsScrim` 保证文字对比度）、`PostsFragment`、`UserSearchFragment`、`RelationshipListFragment`（关注、粉丝和关注分组），测试在 `LibraryTest`、`PeopleTest`、`FollowGroupsTest`、`CollectionLongPressTest`、`CollectionUiStandardTest` |
| 首页的“继续观看” | `ContinueWatching` |
| 登录 | `QrLoginFragment`、`BrowserLoginFragment`，测试在 `LoginTest` |
| 设置 | `SettingsFragment`（经典和深色主题在列表玻璃下铺 `tvSettingsScrim` 压暗底保证正文对比度），左右跨列焦点在 `SettingsLayout`，各组设置在 `SettingGroups`，检查更新在 `UpdateCheck`，播放器自己读取的开关在 `ExtraSettings`，测试在 `SettingsTest`、`SettingsUiStandardTest` |
| 评论、回复列表、配图查看、发弹幕、点赞、投币、收藏 | `CommentsPanel`、`CommentRow`、`PictureViewer`、`VideoActionsDialog`、`QuickReactionDialog`、`VideoReactions`，测试在 `CommentsTest`、`CommentsPanelUiStandardTest`、`ReplyListUiStandardTest`、`PictureViewerUiStandardTest`、`VideoActionsTest`、`QuickReactionKeysTest` |

页面的共同部分：

- `BaseScreenFragment` 处理生命周期、加载和错误提示，`PagedListFragment` 处理分页，测试在 `ScreensTest`。
- `OfferedVideosFragment` 是推荐、热门、分区排行的共同部分，按 `Blocked` 过滤视频，长按菜单里多一项屏蔽 UP 主。相关视频也经过 `Blocked`；搜索、动态和用户自己的列表不过滤。弹幕有单独的屏蔽词，在 `DanmakuSegmentCallback` 和 `LiveChatCallback` 里过滤。测试在 `BlockedTest`、`DanmakuSegmentTest`、`LiveTest`。
- `VideosAdapter` 显示视频列表，在后台计算差异，只更新变化的卡片，并保持焦点和滚动位置。测试在 `VideoListsTest`。
- `CardAdapter` 显示其他列表，`ui/card` 里的类各显示一种卡片。长按视频卡片的菜单在 `VideoMenu.kt`，可以把视频加入稍后观看，测试在 `VideoMenuTest`。封面角标（`text_badge`，底图 `badge_background` 和 `showBadge` 底色都压暗到白字对比度 ≥4.5:1）的测试在 `BadgeContrastTest`。
- `CellStash` 和 `CellPrefill` 提前创建卡片，避免滚动时掉帧。
- `CoverView` 显示封面和焦点效果，`AmbientBackground` 显示页面背景，`KeyboardView` 是搜索页的键盘。
- `ui/view` 里控件的测试在 `WidgetsTest` 和 `KeyboardViewTest`，页面跳转的在 `NavigationTest`。
- `Look` 保存外观设置，`TvMotion` 提供焦点动画，`RecyclerFocus` 移动列表焦点，`focusSettingRow` 让列表行居中（选集与设置共用，行高由参数给）。
- `CellStash`、`TvMotion`、`RecyclerFocus` 和 `ImageLoader` 的测试在 `ViewsTest`，`focusSettingRow` 的在 `FocusSettingRowTest`，`Look` 的在 `AppStateTest`。
- `DisplayFormat` 显示播放量、日期和时长，测试在 `DisplayFormatTest`。

## 网络与账号

| 功能 | 类 | 测试 |
|---|---|---|
| 接口定义、调用入口 | `ApiService`、`NetworkManager`，改动账号内容的在 `AccountRequests` | `RequestsTest`、`NetworkRulesTest` |
| 请求头、解压、WBI 签名 | `Connection.kt` | `ConnectionTest`、`NetworkRulesTest` |
| 判断错误类型、转成提示文字 | `ApiFailure`、`VideoPlayResponse`、`RequestMessages` | `NetworkRulesTest`、`LoadingTest` |
| Cookie 保存 | `AndroidNetworkEnvironment` | `AppStateTest` |
| 没在用的账号和它们的 Cookie | `OtherAccounts` | `AccountChoiceTest` |
| 账号和播放设置 | `AppState` | `AppStateTest` |
| 设置的读取和显示 | `SettingGroups`、`TvSettingsDialog` | `SettingsTest` |

设置存放在名为 `BLBL` 的 SharedPreferences 里。

### B 站接口的限制

接口没有公开文档，以下结论来自实际请求：

- **`-352` 是风控。** 未登录请求排行榜等接口时，同一请求可能先成功再返回 `-352`，签名正确也会发生。登录后通常恢复。
- **停用的分区号仍返回成功。** 排行榜对旧分区号照样给出列表，内容停在停用那天。新增或修改分区号时要看视频的发布日期。
- **番剧播放地址用 `pgc/player/web/v2/playurl`。** 旧接口返回 `-351`。新接口的结果在 `result.video_info` 里，`VideoPlayResponse.kt` 里的 `readEpisode()` 负责取出；不能播放时，外层仍可能返回成功。
- **直播分区列表用 `room/v3/area/getRoomList`，并且要带 `sort_type`。** 不带时可能返回空列表。旧的 `second/getList` 返回 `-352`。
- **直播地址用 `xlive/web-room/v2/index/getRoomPlayInfo`。** 旧的 `room/v1/Room/playUrl` 登录后也只给“超清”。`VideoPlayResponse.kt` 里的 `readLive()` 负责取出地址和可选画质。
- **查询是否已收藏只认 aid。** 只有 BV 号时要先换成 aid。
- **搜索结果和动态里的视频可能没有 cid。** 播放前要从分 P 列表补上，否则播放地址请求会失败。
- **WBI 签名使用未编码的参数值。** 重复签名前要去掉旧的 `w_rid`。

## 日志

诊断信息写入 logcat，不含账号信息：

| 标签 | 内容 | 来源 |
|---|---|---|
| `System.out`，以 `BBLLDiag` 开头 | 播放接口的结果、可选轨道、解码器、首帧、缓冲、丢帧、下载速度、播放错误 | `PlaybackLog`、`PlaybackDiagnostics` |
| `BBLLPlayback` | 播放接口的回复类型、解码器查询失败 | `MediaLoader`、`DeviceDecoders` |
| `BBLL` | 上报进度失败、后台任务错误 | `WatchProgress`、`AccountRefresh`、`CacheMaintenance` |
| `BBLLCast` | 投屏的端口、手机的搜索和命令、要播放的视频编号 | `CastReceiver`、`CastDiscovery`、`CastControl` |
| `AndroidRuntime` | 崩溃 | 系统 |

`Telemetry` 把播放日志、启动时间、帧耗时、内存和退出原因写进电视上的文件，默认关闭，用法见[性能记录](DEVELOPMENT.md#性能记录)。测试在 `TelemetryTest`。

## 按现象定位

| 现象 | 先看日志里的 | 再看 |
|---|---|---|
| 打不开视频 | `api … http=`、`primary`、`legacy` | `MediaLoader`、`VideoPlayResponse` |
| 有声音没画面、绿屏 | `video decoder=`、`video format` | `OfferedStreams`、`DeviceDecoders`、`PlaybackRecovery` |
| 画质不对 | `returned quality=` | `MediaLoader`、`DeviceDecoders` |
| 卡顿、一直缓冲 | `state=buffering`、`range done`、`dropped frames=` | `ParallelRangeDataSource`、`PlaybackRecovery` |
| 直播弹幕不出现 | `live chat code=` | `LiveChatCallback`、`WebSocketEcho` |
| 焦点丢失 | | `RecyclerFocus`、`PlayerFocusNavigator` |
| 列表滚动掉帧 | `dumpsys gfxinfo` | `CellStash`、`CoverView`、`ImageLoader` |
| 手机搜不到电视 | `BBLLCast` 标签 | `CastDiscovery` |
