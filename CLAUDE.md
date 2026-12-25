# 火幕（BBLL Fire）开发规则

Android TV 上的 B 站客户端，正在从 Java 迁移到 Kotlin。

## 先看哪里

- 找功能、改代码、定位问题：先查 [docs/CODE-MAP.md](docs/CODE-MAP.md)，它给出功能对应的类、测试和日志，不用通读代码。
- 迁移代码、写 Kotlin 或测试：遵守 [docs/KOTLIN-MIGRATION.md](docs/KOTLIN-MIGRATION.md)，做完更新其中的进度。
- 构建、测试和看日志：[docs/DEVELOPMENT.md](docs/DEVELOPMENT.md)。

## 命令

需要 `JAVA_HOME`（JDK 21）和 `ANDROID_HOME`，Git 钩子也一样。

```sh
python3 tools/check.py test LiveTest   # 只跑一个测试类，列出失败原因和没覆盖的行
python3 tools/check.py format          # 自动修正 Kotlin 格式
python3 tools/check.py quick           # 提交前，几秒
python3 tools/check.py compare         # 同一套测试先跑 Java 版，再跑 Kotlin 版
python3 tools/check.py                 # 推送前，全部检查
```

## 规则

- Java 冻结在 v0.3.8：只写 Kotlin。替换完的 Java 原样移到 `src/replaced/java`。
- Kotlin 写最小的实现：按行为重写，不逐行翻译；先用标准库和已有的函数；没有调用者的代码不写。
- 先写测试并在 Java 版上通过，再写 Kotlin。
- 冻结的 Java 仍在用的名字不能改。`f12278V` 这类旧字段的含义写在 `PlaybackCoordinator` 的注释里，`PlaybackFragment` 的旧方法名见代码地图。
- Cookie、Token、账号信息、局域网地址和本机路径不写进代码、日志或提交。仓库是公开的。
- 不绕过付费、会员和地区限制。

## 容易踩的坑

- 单元测试只有 Release 版：用 `testReleaseUnitTest`，没有 Debug 版。
- Robolectric 只有 Android 14 的运行库。要测旧系统的分支，就在测试里改 `Build.VERSION.SDK_INT`。
- `network` 返回的模型由 Gson 填充，任何字段都可能是 `null`，列表里也可能有 `null`。
- 布局尺寸用 `@dimen/pxN`，代码里用 `Look.px(N)`，都按 1920 宽的屏幕换算。
- 列表更新后移动焦点用 `RecyclerFocus.request`，直接调用 `requestFocus` 会丢失焦点。
- 焦点动画用 `TvMotion.focus`。低配电视上不要加实时模糊或额外的图层。
