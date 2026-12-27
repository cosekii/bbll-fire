# 贡献指南

欢迎修复问题、补充设备测试结果和改进文档。较大的功能请先开 [Issue](https://github.com/cosekii/bbll-fire/issues) 说明用途和做法，以免和[路线图](docs/ROADMAP.md)上的工作重复。

提交代码前请阅读[项目来源与许可](README.md#项目来源与许可)。

## 开始

1. 按[开发文档](docs/DEVELOPMENT.md#准备)安装工具并启用 Git 钩子。
2. 在[代码地图](docs/CODE-MAP.md)里找到要改的功能。它列出了每个功能的类、测试和日志，不需要通读代码。
3. 从默认分支新建一个分支。

没有电视也能开发，用 Android TV 模拟器就可以。不登录也能浏览和播放大部分普通视频。

## 提交 Pull Request

1. 一个 Pull Request 只做一件事。
2. 修错误时，先写一个会失败的测试，再修复。
3. 改动了类名或功能的位置时，同时更新代码地图。
4. 运行 `python3 tools/check.py`，全部通过后再推送。
5. 改动界面时附上截图。写明在哪些设备或模拟器上测过，没有测的也要写出来。

以下内容不接受：

- 绕过付费、会员或地区限制的代码。
- 含有 Cookie、Token、账号信息、局域网地址或本机路径的代码、日志和截图。
- 升级后会丢失登录状态、设置或最近搜索的改动。

带 ✔ 的规则由工具检查，违反时无法通过检查。

## Kotlin 规范

以 Google 的 [Kotlin 风格指南](https://developer.android.com/kotlin/style-guide)、[协程最佳实践](https://developer.android.com/kotlin/coroutines/coroutines-best-practices)和 [Java 互操作指南](https://developer.android.com/kotlin/interop)为准。

格式与编译：

- ✔ 缩进 4 个空格，每行最多 100 列，不用通配符导入。ktlint 按 `android_studio` 规则检查。
- ✔ 编译器警告一律当作错误。
- ✔ 只写 Kotlin，不新增 Java。
- ✔ 新代码不能产生 Android lint 问题。迁移前已有的问题记录在 `app/lint-baseline.xml`。

空值：

- ✔ 不用 `!!`，要写明值缺失时怎么办。
- 来自 Java 的值要写出类型，`String` 或 `String?`。
- Gson 填充的字段要么可空，要么有默认值。Gson 会绕过 Kotlin 的空值检查，服务器没有返回的字段可能是 `null`。

异步：

- ✔ 不用 `GlobalScope`。任务属于当前视频或页面，离开时随之取消。
- 调度器从外面传入，测试才能替换。
- 不吞掉 `CancellationException`。
- 对外提供 `StateFlow`，不暴露 `MutableStateFlow`。

结构：

- ✔ 一个文件最多 500 行。
- ✔ 布局里的字号只用 `px23`、`px26`、`px30`、`px35`、`px40`。
- 不依赖 Android 的逻辑放在不导入 Android 类的文件里。
- 注释只写代码表达不了的原因。

确实需要违反 `tools/check_sources.py` 检查的规则时，在该行末尾写 `// allow: 原因`。

## 测试与回归

| 层次 | 检查什么 | 工具 |
|---|---|---|
| 单元测试 | 选流、选集、字幕、续播、错误处理等逻辑，包括请求失败和回复过期的情况 | JUnit 4、Mockito |
| 带 Android 的单元测试 | 设置读写、解码器选择、视图状态，使用真实的 Android 14 类 | Robolectric |
| 模拟器批量测试 | 播放、投屏、断网恢复、内存、崩溃和界面元素清单 | Android 5、7、9、14 模拟器 |
| 电视 | 4K、HDR、杜比、登录后的页面和遥控器手感 | 真机 |

覆盖率门槛 ✔：

| 代码 | 行 | 分支 |
|---|---|---|
| 界面以外 | 90% | 80% |
| 界面（`ui` 包） | 60% | 不设 |

门槛只升不降。覆盖率只说明代码被执行过，所以测试必须断言用户或调用者能观察到的结果。每修一个错误，先写一个会失败的测试，再修复。

调用页面或播放器的方法时，测试还要检查那一刻的状态。只检查最终结果，发现不了语句顺序的错误。

## 每次更新前的检查

| 时机 | 检查 | 运行方式 |
|---|---|---|
| 提交前 | 没有 Java、禁用写法、文件长度、代码地图、格式 | `python3 tools/check.py quick`，由 `pre-commit` 运行 |
| 推送前 | 以上各项，加上全部单元测试、覆盖率、Android lint 和 Release 构建 | `python3 tools/check.py`，由 `pre-push` 运行，GitHub 对每个 Pull Request 再运行一次 |
| 发布前 | 模拟器批量测试，并与上一个版本对比性能和内存 | 维护者本机的脚本 |
| 发布前 | 在电视上检查播放、投屏、登录后的页面。维护者同意后才使用电视，在那之前只用模拟器 | 人工和脚本 |

任何一项失败都不发布。

模拟器批量测试的脚本依赖维护者本机的环境，没有放进仓库，搬进来的计划见[路线图](docs/ROADMAP.md)。其中两项可以单独运行：观看流程 [`tools/check_journey.py`](docs/DEVELOPMENT.md#测试)和投屏 [`tools/check_cast.py`](docs/DEVELOPMENT.md#测试)。

## 工具

| 工具 | 用途 | 进入安装包 |
|---|---|---|
| Kotlin 2.2.10 | 编译，随 Android Gradle Plugin 9.3.1 提供 | 标准库原本已是依赖 |
| ktlint 2.0.0 | 按 Google 规范检查格式。`domain` 的字段沿用 B 站 JSON 的名字，不检查命名 | 否 |
| Android lint | 检查 Android 用法 | 否 |
| JUnit 4.13.2、Mockito 5.25.0、Robolectric 4.18.1、MockWebServer 4.12.0 | 单元测试 | 否 |
| JaCoCo 0.8.14 | 覆盖率 | 否 |

没有采用 detekt：稳定版停在 2025 年 2 月，新版还是 alpha，需要的规则已由编译器和 `check_sources.py` 覆盖。

只保留用得到的工具。添加或升级工具时，查找没有被构建、文档或其他脚本引用的工具，确认用途后删除。
