# UI 重构验证记录

日期：2026-12-16。基线：`3d1f6e4`。本次仅完成源码、静态检查和测试补充；没有本机编译、JUnit 执行、APK 或设备验收证据。

## 已执行

| 检查 | 结果 | 证据与边界 |
|---|---|---|
| `git diff --check` | 通过 | 无补丁空白错误。 |
| Kotlin 语法解析 | 通过 | Tree-sitter 0.27.0 + tree-sitter-kotlin 1.1.0，42 个 UI Kotlin 文件及 4 个单元测试文件。为绕过解析器对 Kotlin 软标识符 `open` 的限制，仅在解析输入副本中替换为 `openRoute`；仓库没有因此改名。不是类型检查或 Compose 编译。 |
| 路由回归 | 通过 | 从基线和工作树提取 NavHost 路由集合，15 条原有路由全部保留。 |
| 业务层隔离 | 通过 | 对比基线，audio、data、tts、App、MainViewModel、StudioViewModel 源码均无改动。UI 调用现有业务接口的动态行为仍需设备回归。 |
| 共享弹窗契约 | 通过 | 解析 17 处迁移到 ExperienceAlertDialog 的调用，命名参数均在共享组件契约内。 |
| 两轮独立静态审查 | 已处理所报确定问题 | 修复未选中导航的读屏名称、素材选择组、小字对比度、歌词缩略图宽度和播放按钮阴影被外层裁切的问题。源码审查不能证明 GPU/驱动表现或帧率。 |
| Haze API 核对 | 固定版本源码已核对 | 依赖 `dev.chrisbanes.haze:haze:1.5.3`；HazeState/hazeSource/hazeEffect 及背景色、半径参数存在。未运行 Gradle 解析依赖。 |

## 测试资产与执行状态

- 保留 ExperienceSettingsTest 的 5 项回归：旧主题迁移、风格与明暗独立、System 解析、16 种布局/封面组合、旧 JSON 默认值。
- 新增 BackdropPolicyTest 的 4 项回归：受支持的硬件渲染、API 26–31 降级、低功耗停用采样、新拟态不启用玻璃捕获。
- **以上 JUnit 测试尚未运行。** 按用户约束，不在本机执行 Gradle 或 Kotlin 编译，由 CI 执行。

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

1. CI 依赖解析、Kotlin/Compose 编译、所有 JUnit 测试及 debug APK。
2. 四套主题下首页、制作、素材、成品、设置、详情、弹窗、迷你播放器的一致性。
3. 两种风格与 System/Light/Dark 独立；草稿应用、取消、恢复默认、重启持久化；播放中切换不重置音频或队列。
4. 四种播放器布局与四种封面模式的 16 种组合；播放、暂停、切歌、seek、倍速、定时、队列和媒体音量。
5. API 32+ 实际滚动内容在玻璃浮层下模糊；API 31、低功耗和非硬件加速场景的降级。
6. 小屏、横屏、大字号、分屏、系统手势/三键栏、键盘弹出后末项可达。
7. Haze 图层更新、GPU/驱动兼容性和实际性能。没有实测 FPS、耗电或温度数据。

本机提交不代表上述 CI 和设备验收已通过；本轮不推送。
