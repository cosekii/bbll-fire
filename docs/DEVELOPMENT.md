# 开发文档

构建、测试、看日志和发布的方法。相关文档：

- [代码地图](CODE-MAP.md)：每个功能对应的类、测试和日志，以及按现象定位问题。
- [Kotlin 迁移计划](KOTLIN-MIGRATION.md)：代码规范、测试要求和迁移进度。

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

## 测试

| 命令 | 作用 |
|---|---|
| `python3 tools/check.py test` | 全部单元测试，列出失败原因和 Kotlin 中没有覆盖的行 |
| `python3 tools/check.py test LiveTest` | 只运行名字包含 `LiveTest` 的测试类 |
| `python3 tools/check.py compare` | 同一套测试先在冻结的 Java 版上运行，再在 Kotlin 版上运行 |
| `python3 tools/check.py format` | 自动修正 Kotlin 格式 |
| `python3 tools/check.py quick` | 提交前的检查：冻结规则、禁用写法、代码地图和格式 |
| `python3 tools/check.py` | 推送前的全部检查，另外包括覆盖率、Android lint 和 Release 构建 |

检查投屏时，先在设备上打开应用。脚本会模拟手机，依次检查发现、播放和控制：

```sh
python3 tools/check_cast.py
```

在模拟器上检查时，先转发端口：

```sh
adb forward tcp:38589 tcp:38589
BBLL_LOCATION=http://127.0.0.1:38589/description.xml python3 tools/check_cast.py
```

## 看日志

```sh
adb logcat -s System.out BBLLPlayback BBLL AndroidRuntime
```

日志的内容和对应的类见[代码地图](CODE-MAP.md#日志)。日志只记录 Cookie 的名字，不记录值。

## 发布

1. 修改 `app/build.gradle` 里的版本号。
2. 运行 `python3 tools/check.py`，再用 Release 包完成[迁移计划](KOTLIN-MIGRATION.md#每次更新前的检查)里“发布前”一行的检查。
3. 推送代码和标签，把安装包上传到 GitHub Releases。
