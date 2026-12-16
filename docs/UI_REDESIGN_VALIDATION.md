# UI 重构验证记录

日期：2026-12-16。重构基线：`3d1f6e4`；本次 CI 修复基线：`ce75865`。本机仅完成源码、静态检查和测试补充，没有运行 Gradle、Kotlin 编译或 JUnit。用户已回传重构提交的 CI 失败；修复后的 CI、JUnit 通过、APK 和设备验收证据仍待补充。

## 已执行

| 检查 | 结果 | 证据与边界 |
|---|---|---|
| `git diff --check` | 通过 | 无补丁空白错误。 |
| Kotlin 语法解析 | 通过 | Tree-sitter 0.27.0 + tree-sitter-kotlin 1.1.0，42 个 UI Kotlin 文件及 4 个单元测试文件。为绕过解析器对 Kotlin 软标识符 `open` 的限制，仅在解析输入副本中替换为 `openRoute`；仓库没有因此改名。不是类型检查或 Compose 编译。 |
| 路由回归 | 通过 | 从基线和工作树提取 NavHost 路由集合，15 条原有路由全部保留。 |
| 业务层隔离 | 通过 | 对比基线，audio、data、tts、App、MainViewModel、StudioViewModel 源码均无改动。UI 调用现有业务接口的动态行为仍需设备回归。 |
| 共享弹窗契约 | 通过 | 解析 17 处迁移到 ExperienceAlertDialog 的调用，命名参数均在共享组件契约内。 |
| 两轮独立静态审查 | 已处理所报确定问题 | 修复未选中导航的读屏名称、素材选择组、小字对比度、歌词缩略图宽度和播放按钮阴影被外层裁切的问题。源码审查不能证明 GPU/驱动表现或帧率。 |
| Haze API 核对 | 固定版本源码已核对 | 依赖 `dev.chrisbanes.haze:haze:1.5.3`；HazeState/hazeSource/hazeEffect 及背景色、半径参数存在。本机未运行 Gradle 解析依赖；CI 下载状态见下方用户回传记录。 |

## CI 失败与定点修复（用户回传）

运行：[GitHub Actions 49707713265](https://github.com/lik-cn/ai-tts-hub/actions/runs/49707713265)，提交 `ce75865`。以下来自用户提供的结果，不是本机执行或独立下载日志的记录。

- 第一次尝试：`checkDebugAarMetadata` 下载 Haze 1.5.3 时遇到 Maven Central HTTP 429。
- 第二次尝试：依赖下载成功，在 `Run studio regression tests and build debug APK` 步骤暴露 Compose 编译错误：`ProductPlayerScreen.kt:169:49` 的 `maxHeight` 不能在当前上下文通过隐式接收者调用。
- 原因：歌词分支处于嵌套 `Column` 的布局接收者作用域，Compose DSL marker 屏蔽了外层 `BoxWithConstraints` 的隐式接收者。
- 修复：在 `BoxWithConstraints` 的直接作用域中计算 `val lyricsHeight = (maxHeight * .52f).coerceIn(240.dp, 460.dp)`，歌词分支仅传入该局部变量。比例、240–460 dp 上下界、播放器业务和依赖版本均不变。
- 同类源码核查：StudioDock 的 `step`、PlayerScrubber 的 `track`、Transport 的 `compact` 及播放器的封面尺寸均在各自 `BoxWithConstraints` 直接作用域读取约束；PlayerScrubber 的普通 `if` 不引入布局接收者。未发现相同的跨布局接收者用法。
- 本次本地验证：修改文件的 Tree-sitter Kotlin 语法解析、`git diff --check` 和完整补丁审查通过；未执行 Gradle、Kotlin 编译或 JUnit。
- 两次运行均未产出 debug / release APK。修复已写入源码，但**修复后尚未重跑 CI，不能视为编译通过**。

本次错误也证明：Tree-sitter 语法解析不能发现 Kotlin 类型或 Compose DSL 接收者问题；静态检查只作辅助，最终以新修复提交的 CI 为准。

## 测试资产与执行状态

- 保留 ExperienceSettingsTest 的 5 项回归：旧主题迁移、风格与明暗独立、System 解析、16 种布局/封面组合、旧 JSON 默认值。
- 新增 BackdropPolicyTest 的 4 项回归：受支持的硬件渲染、API 26–31 降级、低功耗停用采样、新拟态不启用玻璃捕获。
- **以上 JUnit 测试没有通过证据，本机未执行。** 用户回传的 CI 在编译阶段失败。按用户约束，不在本机执行 Gradle 或 Kotlin 编译，待新提交的 CI 回报测试结果。

CI 已有命令，无需改工作流：

```sh
gradle :app:testDebugUnitTest :app:assembleDebug --stacktrace --no-daemon
```

## 实现边界

- 真实背景模糊只用于主路由的浮动底栏和迷你播放器。Haze source 包住实际页面与环境背景，底栏在 source 外；开关低功耗或切换为新拟态不涉及播放实例的替换。
- 开启采样要求 Glass、API 32+、硬件加速且关闭低功耗；其余使用更不透明的静态表面。API 31 保守降级，遵循 Haze 1.5.3 对 RenderNode 更新问题的处理边界。
- 外观草稿预览使用独立 HazeState，采样自己的背景，不采样正式页面或预览自身。
- 背景环境色采用静态径向渐变，无全屏持续循环动画；新拟态的双向阴影为缓存绘制的软边近似。
- 缺少音频分析、时间戳及外部专辑图时，保留静态原文、明确的频谱降级说明和生成封面。

固定版本参考：

- https://github.com/chrisbanes/haze/blob/1.5.3/haze/src/commonMain/kotlin/dev/chrisbanes/haze/Haze.kt
- https://github.com/chrisbanes/haze/blob/1.5.3/haze/src/commonMain/kotlin/dev/chrisbanes/haze/HazeChild.kt
- https://github.com/chrisbanes/haze/blob/1.5.3/haze/src/androidMain/kotlin/dev/chrisbanes/haze/HazeNode.android.kt

## 待 CI / 真机验收

1. 推送新修复提交后，核对 CI 的 head SHA，确认依赖解析、Kotlin/Compose 编译、所有 JUnit 测试及实际 debug APK；release 步骤允许失败，不能仅用整体绿色证明 release 产物存在。
2. 四套主题下首页、制作、素材、成品、设置、详情、弹窗、迷你播放器的一致性。
3. 两种风格与 System/Light/Dark 独立；草稿应用、取消、恢复默认、重启持久化；播放中切换不重置音频或队列。
4. 四种播放器布局与四种封面模式的 16 种组合；播放、暂停、切歌、seek、倍速、定时、队列和媒体音量。
5. API 32+ 实际滚动内容在玻璃浮层下模糊；API 31、低功耗和非硬件加速场景的降级。
6. 小屏、横屏、大字号、分屏、系统手势/三键栏、键盘弹出后末项可达。
7. Haze 图层更新、GPU/驱动兼容性和实际性能。没有实测 FPS、耗电或温度数据。

本机提交不代表上述 CI 和设备验收已通过；本轮不推送。
