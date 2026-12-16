# AI TTS Hub 全量 UI 重构 · 交接文件

> 交接时间：2026-12-16。本文件供接手的其他模型直接继续执行。
> 状态：**重构代码已收尾，供本地提交交付；没有本机编译或设备验收。差异检查、UI Kotlin 语法解析及两轮独立静态审查通过；仍需 CI 编译确认。**

---

## 1. 背景与目标

用户对已上线的上一版（`3d1f6e4`）体验不满意，原话要点：

- 毛玻璃效果感知不到（"感觉不到毛玻璃的效果"）；
- 底栏切换动效与动画不理想；
- 两种 UI 风格切换"只是改了一个颜色"，没有材质差异；
- 明确要求**不要在原基础上修修改改**，而是**全面重构 UI**（"现在的对我来说真是丑爆了"）。

因此本轮目标不是调 token，而是重建视觉系统：

1. 让 Liquid Glass 与 Soft Neumorphism 在**材质、几何、阴影/高光、交互**上明显不同，而非仅换色。
2. 玻璃要有可见的软焦背景层，半透明面板透出该层；低功耗时降级。
3. 底栏重做为浮层胶囊 + 可打断的弹簧选中动效。
4. 保留全部业务（合成、数据、播放），切换外观不改变播放状态。
5. 用户此前明确：**不在本机编译**，由推送后的 CI 编译 APK；**不推送**。

## 2. 环境与定位

- 仓库：`/root/workspace/ai-tts-hub`，分支 `main`。
- 基线提交：`3d1f6e4 feat: add dual experience themes and player UI`（上一版，用户已成功编译安装，体验不满意）。
- 本轮改动相对基线 `3d1f6e4`；实际提交号用 `git log -1 --oneline` 查询。
- 无 gradlew / 本机 Gradle / Android SDK。CI 在 `.github/workflows/build.yml`，推送后执行
  `gradle :app:testDebugUnitTest :app:assembleDebug`。
- 用户语言：简体中文；沟通偏好：直接、简洁、如实区分"已做/未验证"。

## 3. 规范来源

- `/tmp/Dual_Experience_Design_System_Project_Handoff.txt`
- `/tmp/Music_Player_UI_UX_Handoff.txt`
- 原始 DOCX 在 `/storage/emulated/0/Download/`（手机挂载可用 `/sdcard/Download/`）。
- 我已写的设计审查/方向文档：`docs/UI_REDESIGN_BRIEF.md`，**接手前先读它**。

关键规范条款：双风格 ≠ 换色；System/Light/Dark 独立；真实组件预览 + Draft/Applied；
玻璃用背景模糊/高光/细边且限制大面积模糊并提供降级；新拟态用同色面、双向柔和阴影、
凸起/内凹/按压状态；动效 150–600ms 分档、尊重 reduced-motion、动画不阻塞音频与数据；
播放器四布局（Classic/Immersive/Vinyl/Lyrics）与四封面模式（Artwork/Vinyl/Visualizer/Lyrics）
独立组合；无真实频谱数据不得伪造（当前项目无频谱/无时间戳/无外部封面，保持明确降级）。

## 4. 本轮代码改动

| 文件 | 已做内容 |
|---|---|
| `docs/UI_REDESIGN_BRIEF.md` | 新增：设计审查结论与"声音工作台"重构方向（Liquid Glass / Soft Neumorphism 两套语言、页面与动效、验收约束）。 |
| `ui/theme/DualTheme.kt` | 重写四套色彩：玻璃为蓝绿环境色板（浅 `#DCE8F0` / 深 `#071722`），新拟态为暖石灰+低饱和强调色（浅 `#E9E4DA` / 深 `#202A2D`）；`onPrimary` 按风格/明暗分别给定。 |
| `ui/theme/ThemeStyle.kt` | 拉开几何 token：玻璃大圆角（卡片 28 / 面板 34 / 按钮 22），新拟态紧凑（卡片 20 / 面板 26 / 按钮 16）且 `hasBorder=false`。 |
| `ui/theme/Theme.kt` | `AppShapes` / `AppleShapes` 圆角按两套语言分别放大。 |
| `ui/components/ExperienceSurface.kt` | 重写共享材质：玻璃=半透明面 + 顶亮底暗渐变 + 亮边 + 抬升阴影；新拟态=实色同系面 + 双向阴影 + 内凹渐变边；`inset`/按压切换内嵌；`ExperienceSurface` 增加 `corner` 参数与按压缩放。 |
| `ui/components/LiquidBackdrop.kt` | 静态软焦蓝绿环境光；真实玻璃采样由 Haze 浮层完成，低功耗关闭采样并改用不透明表面；新拟态保持哑光纸面；保留旧入口兼容调用点。 |
| `ui/components/StudioDock.kt` | 主壳与外观预览共用的浮动底栏：弹簧选中指示、选中标签展开、Tab 语义、长按快捷菜单、窄屏/大字纵向布局。 |
| `ui/components/BackdropPolicy.kt` | 仅 Glass、非低功耗、API 32+、硬件加速时启用 backdrop 采样；其他平台使用静态不透明降级。 |
| `ui/components/NeumorphicDepth.kt` | 缓存绘制的新拟态双向柔影、内凹边缘，不做位图捕获或持续动画。 |
| `ui/components/ExperienceAlertDialog.kt` | 统一核心页面弹窗的材质、圆角和阴影，保留原生 AlertDialog 语义与按钮布局。 |
| `ui/components/StudioInsets.kt` | 浮动底栏安全留白，滚动末项可以完全移出底栏遮挡区。 |
| `app/build.gradle.kts` | 加入 `dev.chrisbanes.haze:haze:1.5.3`，提供 Android Compose sibling backdrop blur。 |
| `ui/components/GlassPanel.kt` | 面板接入新材质；按钮按风格 token 定圆角；输入容器区分透明度；分组标题加层级标记；列表行触控高度 ≥48dp；提示面板用内嵌材质。 |
| `ui/components/AppScreenScaffold.kt` | 详情页 scaffold 透明透出全局背景；顶栏透明、返回按钮套材质。 |
| `ui/MainActivity.kt` | `AppRoot` 加全局 `StudioBackdrop`，Scaffold 透明；重做 `StudioNavigation` 为浮层胶囊 + 弹簧滑块 + 选中标签展开/收起 + 图标缩放；保留迷你播放器。 |
| `ui/screens/HomeScreen.kt` | 已恢复并重写为“声音工作台”：制作任务、进度、继续收听、最近完成；保留工作室草稿、制作状态、成品入队及启动播放服务行为。 |
| `ui/screens/ProductPlayerScreen.kt` | 重排 Classic/Immersive/Vinyl/Lyrics 四种布局的信息顺序与模块编排，封面选择仍独立；共享播放元信息与时间线控制；播放按钮外阴影、歌词缩略图和窄屏 Transport 已处理。 |
| `ui/screens/DialogueScreen.kt` | 制作进度、章节选择、本章配乐卡接入 `ExperienceSurface`，保留原制作行为。 |
| `ui/screens/MaterialsScreen.kt` | 素材分段切换改为等宽 Tab，并置于统一体验材质中。 |
| `ui/screens/ProductsScreen.kt` | 成品行接入统一体验材质，保留筛选、多选、删除和播放。 |
| `ui/screens/AppearanceSettings.kt` | Draft 预览使用真实顶栏、卡片、按钮、输入框、底栏和弹窗；使用独立 HazeState，不影响正式页面；应用/取消/恢复默认逻辑保留。 |
| `ui/screens/SettingsScreen.kt` | 去掉覆盖全局环境的纯色背景。 |

`git diff --check` 已通过。它不是 Kotlin/Compose 编译证据。

## 5. 当前检查状态与风险

1. `StudioDock` 复用真实组件，加入选择组/读屏标签，并在窄屏或大字时改成图标与标签上下排列。
2. Haze 1.5.3 的固定版本源码已核对 API；Android 源码将默认模糊能力保守限定为 API 32+（API 31 有 RenderNode invalidation 问题）。此项目仍需 CI 验证 Gradle 依赖解析与 Compose 编译。
3. Haze source 只包 `StudioBackdrop + NavHost`，底栏是其 sibling effect；设置草稿预览另用独立 HazeState，静态审查无自采样路径。
4. Tree-sitter 语法解析已检查 42 个 UI Kotlin 文件，无语法错误节点；解析副本仅将既有标识符 `open` 替换成 `openRoute` 以绕开解析器对 Kotlin 软标识符的限制。这不等同于 Kotlin 编译。
5. 设备 GPU/驱动模糊效果、主题转场时 layer 更新、API 32+ 性能、安全区/键盘和极大字体仍待真机验证。

## 6. 待完成工作（按优先级）

1. CI 执行 `:app:testDebugUnitTest :app:assembleDebug`，验证 Haze 依赖解析、Kotlin/Compose 编译和现有回归测试。
2. 真机验收四套主题、低功耗降级、API 31/32、系统栏/键盘/大字、横竖屏和分屏宽度；重点观察 Haze GPU 开销。
3. 核对四种播放器布局与四种封面模式独立组合、实际播放控制和模式切换不打断播放。
4. 保留 `ExperienceSettingsTest.kt` 五项逻辑测试及新增 `BackdropPolicyTest.kt` 四项降级测试；本轮不本机运行 Gradle。
5. 本地提交 UI/docs/test 和 Haze 构建依赖改动，不推送；编译结果由用户的 CI 验收。

## 7. 重要约束与数据边界

- 不碰业务层：`data/model`、`data/repo`、`tts/*`、`audio/*`、`App.kt`、`MainViewModel`、`StudioViewModel`、`ProductPlayer` 实例。
- 项目没有歌词时间戳、真实频谱、外部专辑图：继续明确静态/降级提示，不要造同步/波形。
- 玻璃环境光是静态软焦；真实 Haze 模糊仅用于底栏与迷你播放器，半径 22dp，API 32+ 硬件加速并受 `lowPowerEffects` 关闭。此设备范围和实际帧耗仍须验证。
- 动效走 `Motion` token，尊重 `LocalReduceMotion`；交互用弹簧且可打断，不阻塞播放与数据。
- 触控目标 ≥48dp（已有 `Motion.TOUCH_TARGET`），深色/大字/小屏都要可读。

## 8. 交付给用户的口径

- 说明改了哪些页面/组件、两种风格如何不同、玻璃如何可见、动效如何重做；
- 明确"未本机编译、未运行 Gradle 测试、无 APK/真机证据，等待 CI"，不宣称已验证；
- 给出本地提交号；**不推送**。
