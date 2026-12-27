# 开发文档

构建、测试、看日志和发布的方法。相关文档：

- [代码地图](CODE-MAP.md)：每个功能对应的类、测试和日志，以及按现象定位问题。
- [贡献指南](../CONTRIBUTING.md)：代码规范、测试要求和提交方法。
- [路线图](ROADMAP.md)：接下来的工作、已知问题和性能基线。
- [Kotlin 迁移记录](KOTLIN-MIGRATION.md)：迁移的方法和结果。

以下命令都在项目根目录运行。

## 准备

1. 安装 JDK 21、Python 3、Android SDK Platform 36 和 Build Tools 36.0.0。
2. 设置 `JAVA_HOME` 和 `ANDROID_HOME`。
3. 启用提交和推送前的检查：

   ```sh
   git config core.hooksPath tools/hooks
   ```

第一次构建需要联网下载依赖。`tools/run_gradle.py` 使用本机的 Gradle 9.5.0，没有就用项目自带的 Gradle Wrapper。

## 构建

```sh
python3 tools/run_gradle.py :app:assembleRelease
```

安装包在 `app/build/outputs/apk/release/`。Release 包会删除没用到的代码，功能和性能都以它为准。

签名按以下顺序选择：

1. `~/.config/bblltv/signing.properties` 指定的发布签名。
2. 没有发布签名时，Debug 包使用本机的调试签名，Release 包不签名，无法直接安装。

签名不同的安装包不能互相覆盖。升级时用 `adb install -r`，登录状态和设置会保留。

### 自带字体

`app/src/main/res/font/noto_sans_sc_medium.otf` 是 Noto Sans SC Medium，去掉了扩展 A 区的生僻字和竖排数据，从 8.3 MB 减到 6.3 MB。缺的字由系统字体显示。换新版字体时用 fontTools 重新生成：

```sh
python3 -m fontTools.subset NotoSansSC-Medium.otf --unicodes=U+0000-33FF,U+4E00-10FFFF \
    --layout-features=kern,mark,ccmp,locl,liga --drop-tables+=vhea,vmtx,VORG \
    '--name-IDs=*' --hinting --output-file=app/src/main/res/font/noto_sans_sc_medium.otf
```

## 测试

| 命令 | 作用 |
|---|---|
| `python3 tools/check.py test` | 全部单元测试，列出失败原因和没有覆盖的行 |
| `python3 tools/check.py test LiveTest` | 只运行名字包含 `LiveTest` 的测试类 |
| `python3 tools/check.py format` | 自动修正 Kotlin 格式 |
| `python3 tools/check.py quick` | 提交前的检查：没有 Java、禁用写法、文件长度、代码地图和格式 |
| `python3 tools/check.py` | 推送前的全部检查，另外包括覆盖率、Android lint、Release 构建和投屏检查脚本的测试 |

检查投屏时，先在设备上打开应用。脚本会模拟手机，依次检查发现、播放和控制。它用播放进度判断视频在播放，画面要另外看：

```sh
python3 tools/check_cast.py
```

在模拟器上检查时，先转发端口：

```sh
adb forward tcp:38589 tcp:38589
BBLL_LOCATION=http://127.0.0.1:38589/description.xml python3 tools/check_cast.py
```

在模拟器上检查一次完整的观看：打开应用，在推荐页选一个视频，播放，再返回原来的卡片。然后断网再点开它，恢复网络后应当自己播放。先用 `adb install -r` 装好要检查的安装包：

```sh
python3 tools/check_journey.py
```

脚本只操作模拟器，不会碰电视。开着多个模拟器时，用 `ANDROID_SERIAL` 指定一个。有的解码器放不了某种编码，应用会自动换一种；换过之后能播放也算通过，结果里会写明。关不掉网络的模拟器（如 Google TV 14）会跳过断网这一步，结果里写 `skip`。退出码 1 表示某一步失败，2 表示没有可用的模拟器或应用，3 表示推荐页没有视频。失败时，截图和播放日志保存在 `app/build/journey/`。

## 看日志

```sh
adb logcat -s System.out BBLLPlayback BBLL AndroidRuntime
```

日志的内容和对应的类见[代码地图](CODE-MAP.md#日志)。日志只记录 Cookie 的名字，不记录值。

## 性能记录

在自己的电视上记录日常使用的性能。默认关闭，应用里没有开关，只能用 adb 打开：

```sh
python3 tools/telemetry.py on       # 开始记录，重启电视后仍然有效
python3 tools/telemetry.py report   # 取回记录并汇总
python3 tools/telemetry.py off      # 停止记录
```

`on` 和 `off` 会关闭正在运行的火幕。连接了多台设备时，先设置 `ANDROID_SERIAL`。

每个版本和设备分开汇总。版本名相同的不同安装包分不开，比较前先把记录按时间截成两个文件，再用 `report FILE` 分别汇总。

汇总的内容：

| 项目 | 说明 |
|---|---|
| 启动 | 从进程启动到画出第一帧 |
| 画面流畅度 | 每个页面的帧数、超过 16.7 ms 的比例和最慢的一帧，需要 Android 7 |
| 播放 | 从开始缓冲到出现画面的时间、卡顿次数和时长、丢帧、错误。拖动进度后的缓冲也算卡顿 |
| 内存 | 每分钟一次 |
| 退出原因 | 崩溃、内存不足和无响应，需要 Android 11 |

记录保存在电视的 `Android/media/io.github.cosekii.bbllfire/telemetry.log`，超过 5 MB 时另存为 `telemetry.log.old`，最多占用约 10 MB，卸载应用时一起删除。应用不会上传记录。

**记录里有看过的视频和直播间编号。** 电视上有存储权限的其他应用也能读到，发给别人之前先检查。Cookie 只有名字，没有值；带签名的视频地址只保留域名。

要看某一帧为什么慢，用 [Perfetto](https://perfetto.dev/docs/quickstart/android-tracing) 录制，Release 包也可以，需要 Android 10：

```sh
adb shell perfetto -o /data/misc/perfetto-traces/bbll.pftrace -t 10s -a io.github.cosekii.bbllfire sched gfx view
adb pull /data/misc/perfetto-traces/bbll.pftrace
```

在 [ui.perfetto.dev](https://ui.perfetto.dev) 打开取回的文件。

## 发布

1. 修改 `app/build.gradle` 里的版本号。
2. 运行 `python3 tools/check.py`，再用 Release 包完成[贡献指南](../CONTRIBUTING.md#每次更新前的检查)里“发布前”一行的检查。
3. 推送代码和标签，把安装包上传到 GitHub Releases。
