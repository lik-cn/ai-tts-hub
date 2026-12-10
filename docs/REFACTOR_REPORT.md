# AI TTS Hub 全量重构集成校验报告

> 校验者：architect（t8）｜日期：2026-12-10｜依据：`docs/REFACTOR_PLAN.md`（t1 规范）+ t2–t7 交接说明 + 当前工作树全量静态检查
> **限制声明：本机无本地 JDK / Gradle / ANDROID_HOME，未做真实编译。所有结论均为静态检查得出，CI 构建由 captain 决定。**

---

## 0. 结论摘要

**集成校验通过。7 个实现任务（t2–t7）的改动在同一工作区累积后，未发现阻断性断裂、重复定义或未解析引用。** 可交付 captain 决定是否触发 CI 构建。

| 指标 | 结果 |
|---|---|
| Kotlin 源文件 | 64 → **68**（新增 4 个：`ProviderSupport.kt`、`AppScreenScaffold.kt`、`VoiceFilter.kt`、`DialogueSections.kt`；均按职责归属分包） |
| Kotlin 总行数 | 13,801（HEAD 追踪）→ **14,663**（当前含新文件） |
| 修改文件 | 40 个 tracked 修改 + 5 个新文件/目录（4 个 .kt + `data/db/README.md`） |
| 括号/字符串/注释结构平衡（68 文件） | **PASS** |
| 项目内 import 解析 | **PASS**（2 处初判误报已核实：`R` 由 AGP 生成、`navigateTab` 为全限定接收者扩展函数） |
| 同文件/跨文件重复定义 | **PASS**（唯一同名 `ImportResult` 属两个不同类的嵌套类，非冲突） |
| 未用导入（排除 `by` 委托/R/扩展） | **0** |
| 底层 `ui.*` import | **恰好 2 处合法例外**（`ProductPlaybackService`/`TtsServerService` → `MainActivity`，通知 PendingIntent） |
| `DialogueScreen` 拆分 | 714 → **204 行**（验收 ≤350）；`DialogueSections.kt` 616 行，7 个 Section 调用与定义全部匹配 |
| 行为契约（路由/HTTP/schema/SDK/签名/WAV 常量/BGM/关键词） | **全部保持** |

---

## 1. 跨模块引用一致性

### 1.1 交接符号逐项核验（定义存在 + 调用方签名一致）

| 符号 | 定义位置 | 调用方 | 结果 |
|---|---|---|---|
| `DialogueGenerator.isRunning: StateFlow<Boolean>` | `DialogueGenerator.kt:68`（`_isRunning` 由 finally 复位） | `DialogueScreen.kt:52` `gen.isRunning.collectAsStateWithLifecycle()` → L169 传入 `GenerateCard(running=)` | ✅ 一致 |
| `AudioMixer.ShortAccumulator` | `AudioMixer.kt:141`（private class） | `AudioMixer.kt:64` `ShortAccumulator()` | ✅ 一致 |
| `ProductPlayer.release()` | `ProductPlayer.kt:358`（`stop()` + `scope.cancel()`） | 无直接调用；进程级单例由 `App.kt:33/43` 持有，进程退出释放 | ✅ 合理（进程级生命周期） |
| `ProductPlayer.prepareGeneration` 代次逻辑 | `ProductPlayer.kt:85` | 同文件内部 prepare/submit 配对 | ✅ 一致 |
| `ConfigRepository.applyState` | `ConfigRepository.kt:113`（`@Synchronized`，唯一 `_state.value` 写入点，L114 全文件唯一赋值） | `persist()` L152、`setGlobalSpeed` L182 | ✅ 一致，index/version 失配缺陷已修复 |
| `ProductRepository.deleteQuietly` | `ProductRepository.kt:102` | L78/L91/L99 三处 `forEach(::deleteQuietly)` | ✅ 一致 |
| `ProviderSupport`（object） | `ProviderSupport.kt:16`（`testConnection`/`validateSynthesizeInput`/`bearer`/`applyExtraHeaders`/`mimeTypeFor`） | 5 家 Provider 全部 import 并调用：MiMo/Fish/CosyVoice/OpenAiCompat/MultiTts | ✅ 一致 |
| `TtsError.toUserMessage()` | `ProviderCapabilities.kt:116` | `TtsHttpServer.kt:55` | ✅ 一致，sealed 子类名与语义未改 |
| `AppScreenScaffold` / `AppTopBar` / `AppScreenContentPadding` | `AppScreenScaffold.kt:53/88/132` | t3/t4 各页面 | ✅ 签名一致（title/onBack/modifier/subtitle/actions/content） |
| `filterVoices(voices, query)` | `VoiceFilter.kt:14` | `RolePoolScreen.kt:389`、`DialogueSections.kt:526` | ✅ 一致；VoiceScreen 刻意未用（见 §4） |
| `DialogueUiState` / `RoleDraft`（internal） | `DialogueSections.kt:79/72`，与 `DialogueScreen.kt` 同包 | `DialogueScreen.kt:65/78` | ✅ 同包无需 import，正确 |

### 1.2 全局 import 解析

对 68 个文件全部 `import com.yg.aitthub.*` 做符号存在性解析：
- 仅 2 处初判"未解析"，均为**误报**：
  - `ProductPlaybackService.kt:19 import com.yg.aitthub.R` —— `R` 由 AGP 构建期生成，源码树中当然不存在。
  - `HomeScreen.kt:50 import com.yg.aitthub.ui.navigateTab` —— 定义在 `MainActivity.kt:126` 的 `fun androidx.navigation.NavController.navigateTab(...)`，接收者全限定写法使正则漏检，符号真实存在。
- 结论：**无真实未解析 import**。

### 1.3 DialogueScreen ↔ DialogueSections 专项（captain 指定）

- 两文件同包 `com.yg.aitthub.ui.screens`，`internal` 符号可见。
- `DialogueScreen.kt` 调用的 7 个 Section（`ContentCard`/`SpeakerCard`/`LlmCard`/`AutoEmotionCard`/`GenerateCard`/`PlaybackCard`/`DialogueLineRow`）+ `VoicePickerRow` 在 `DialogueSections.kt` 中均有定义；`VoicePickerRow` 由 `SpeakerCard` 内部调用，闭环。
- 状态 `ui: DialogueUiState` 通过 `onChange: (transform) -> Unit` 单向回写，主 Composable 保留编排权；无状态双写。

---

## 2. 重复定义检查

- **同文件重复 `fun/class/object/interface` 定义**：0。
- **跨文件同名类型**：仅 `ImportResult` 两处（`SoundPackImporter.kt:28`、`TextImporter.kt:17`），均为各自文件内的**嵌套 data class**，不同作用域，不构成冲突。
- **同包内重复顶层声明**：0（68 文件扫描）。
- **`VoiceRow` 重复**：`VoiceScreen.kt` 仅 1 处 `private fun VoiceRow`（L399），无残留旧定义。

---

## 3. 未提交改动完整性（captain 指定的交叉改动核验）

### 3.1 四个"被并行改动"的文件逐文件结论

| 文件 | 最终结构 | 判定 |
|---|---|---|
| `VoiceScreen.kt`（448 行） | 2 处 `AppScreenScaffold`：L90 在 `config == null` 早返回分支（空态），L172 为主列表分支，**互斥执行，非残留嵌套**；`TopAppBar` 0、`ArrowBack` 0；`contentPadding = pad` 无双重叠加；`VoiceRow` 仅 1 处定义 | ✅ 自洽。两处 Scaffold 是 t3 有意设计（空态也走统一骨架），非部分覆盖 |
| `ServerScreen.kt`（419 行） | 保留 t1 规范明确允许的"顶层 tab 页无返回箭头" TopAppBar（1 处，`ArrowBack` 0）；`contentPadding = PaddingValues(16.dp)` 为原有值；裸 `tween(420/240/160/260/200)` 全部替换为 `Motion.standard()/enter()/exit()`，无混用 | ✅ 自洽。与 t3 报告"ServerScreen 保留无返回 TopAppBar"一致，符合 t1 例外 |
| `ProductsScreen.kt`（316 行） | git diff **仅 1 行**新增：`shape = MaterialTheme.shapes.large`；其余结构为 HEAD 原样 | ✅ 未被覆盖，无残留 |
| `ProductPlayerScreen.kt`（327 行） | git diff **仅 1 行**新增：`shape = MaterialTheme.shapes.large` | ✅ 未被覆盖，无残留 |

> 结论：t3 与 t4 虽在时间上并行触及这些文件，但最终状态是**单一、自洽**的；未发现"同时存在 AppScreenScaffold 和手写 TopAppBar""双重 contentPadding""重复 VoiceRow"等部分覆盖症状。

### 3.2 t2 遗留改动的保留

审计开始时工作树已有的 11 个 UI 文件未提交改动（GlassPanel 高光 + 按压节奏、LiquidBackdrop 减弱动效等）在最终树中仍存在，`git diff` 可见；t2 报告亦确认完整保留。✅

### 3.3 新文件归属与空目录

- 4 个新 .kt 均按职责分包（core / ui.components / ui.screens），无游离文件。
- `data/db/` 空目录已补 `README.md`（817 B，说明刻意不用 Room），符合 t1 §S4 的二选一处理。✅

---

## 4. 有意例外（不报缺陷，按 captain 归档核验）

| 例外 | 核验结论 |
|---|---|
| HomeScreen 顶层无返回栏 → 用 `AppScreenContentPadding`；ServerScreen 保留无返回 TopAppBar | ✅ 两页均为 tab 顶层，与 t3 报告一致，符合 t1 §4 约束。不报"应统一 Scaffold" |
| VoiceScreen 刻意未换 `filterVoices`（本页还匹配 `description`） | ✅ `VoiceScreen.kt:116-117` 有明确注释说明；实际过滤逻辑 L123-128 含 `v.description?.contains(q, true)`，比 helper 更宽。替换会缩小搜索范围=行为变化，保持正确。不报"未复用 helper" |
| t7 两处行为微调：① `CancellationException` 重抛 ② MultiTts 空 message → "未知错误" | ✅ ① 位于 `ProviderSupport.testConnection` L31-33，符合 t1 §3.3"取消是正常路径，重抛不被吞"；② HEAD 原 `"无法连接 MultiTTS 转发器：${e.message}"` 在 e.message 为 null 时显示 "：null"，现经 `failureText()` 过滤 Blank 并回落"未知错误"。仅影响异常文案的可读性，成功路径/协议/错误分类均不变。**不破坏任何对外契约** |

---

## 5. 行为契约回归（t1 §0 + §5 基线核对）

| 契约 | 核验证据 | 结果 |
|---|---|---|
| 三条合成入口共用 `TtsEngine` | MainViewModel / TtsHttpServer / AiTtsEngineService 均持有 `engine: TtsEngine`，无各自直接调 Provider | ✅ |
| HTTP 5 条路由 | `TtsHttpServer.kt:48-50`：`/`、`/health`、`/tts`、`/api/tts`、`/voices` | ✅ 不变 |
| Legado 语速换算 + 响应头 | `handleTts()` 仍用 `sp > 5f → sp/10f`；`Cache-Control`/`X-Tts-Provider`/`X-Tts-Voice` 仍在 | ✅ |
| `AppState.version = 1` + schema | `Models.kt:118`；字段与默认值未改 | ✅ |
| `compileSdk/targetSdk/minSdk` = 36/36/26 | `app/build.gradle.kts:21/48/25` | ✅ |
| 签名配置 | `storeFile = file("release.p12")`，debug/release 同签名 | ✅ |
| 导航路由表 15 条 | `MainActivity.kt composable(...)` 与 HEAD 逐条一致（t3 已核 6/7 SAME，第 7 处差异为 LazyColumn key "params" 非路由；t8 复核 15 条齐全） | ✅ |
| WAV 常量 | `AudioMixer.TARGET_RATE=24000`、`AudioJoiner.TARGET_RATE=24000`、`SILENCE_MS=350` | ✅ |
| `forceWavFormat` 四家映射 | mimo→audio.format / fish→format / cosyvoice→format / openai→response_format，值均 "wav" | ✅ |
| BGM 在合成阶段混入，播放页不再起 BGM | `DialogueGenerator.kt:212 mixBackgroundMusic`；`DialogueSections.kt:468-470` 注释逐字保留，播放仅用 `PreviewPlayer.play(TtsAudio)` | ✅ |
| 3 处必要 `runBlocking` 均有就近注释 | `AiTtsEngineService.kt:100/170`、`TtsHttpServer.kt:168`，各上方有同步边界说明 | ✅ ≤3 且注释齐全 |
| 底层 `ui.*` import 恰好 2 处 | `ProductPlaybackService.kt:20`、`TtsServerService.kt:14` | ✅ |
| 前台服务配置 | Manifest：specialUse + PROPERTY_SPECIAL_USE_FGS_SUBTYPE + 四项 FGS 权限 + mediaPlayback；t7 已核 5 秒 startForeground/ACTION_STOP/onTimeout | ✅ |

---

## 6. 重构总结（t2–t7）

- **t2 设计系统**：动效令牌统一到 `Motion`（新增 FEEDBACK/FADE/PRESS_*/SCREEN_* 等常量），减弱动效覆盖扩展到按压/位移/转场；新增 `AppScreenScaffold`/`AppTopBar`/`AppScreenContentPadding`/`filterVoices`；既有组件 API 签名与默认值不变。
- **t3 基础页组**：5 页统一 Scaffold，Home/Server 按例外处理；抽 `VoiceRow` 与稳定 key；2172→2116 行；路由字符串与 HEAD 一致。
- **t4 音频页组**：`DialogueScreen` 714→204 行，拆 `DialogueSections.kt`；用 `gen.isRunning` 替换四段 `stage.contains`；音色过滤收敛 `filterVoices` 且只算一次；SoundLibrary 的 `Toast.makeText`（suspend 陷阱）改页面 SnackbarHost。
- **t5 音频/对话引擎**：`AudioMixer` 用 `ShortAccumulator` 消除装箱 OOM、try/finally 无条件释放解码器；`ProductPlayer` 代次 token 修复异步 prepare 竞态 + 临时文件泄漏；`AudioJoiner` 防 Int 溢出/除零；`DialogueGenerator` 新增 `isRunning`，抽私有 `DialoguePromptBuilder`/`EmotionAdapter`，公开 API 不变。
- **t6 数据层**：`ConfigRepository.applyState` 成为 `_state.value` 唯一写入口（修复 `setGlobalSpeed` 索引失配）；批量删除单次快照；`deleteQuietly`；`data/db/README.md`；schema/密钥/JSON 兼容性不变。
- **t7 服务/适配器**：新增 `ProviderSupport` 收敛 5 家重复逻辑，4 处私有 `mimeFor` 删除；`TtsHttpServer` 改用 repo 索引；`TtsError.toUserMessage()`；7 处未用导入清理；3 处 `runBlocking` 补注释。

**净效果**：消除 t1 点名的核心 smell（巨型 Screen、重复模板、未用导入、空目录、`stage.contains` 脆弱推断、状态索引失配），同时保持功能行为不变。代码总量因新增拆分文件与共享组件上升，但单文件复杂度显著下降（DialogueScreen 714→204）。

---

## 7. 未决事项 / 建议

1. **CI 构建**：本次未真实编译。建议 captain 触发 CI（`/.github/workflows/build.yml`）验证 Kotlin 编译与资源合并；若编译报错，优先检查 §1.1 的跨模块签名与 §3.1 的交叉文件。
2. **静态检查无法覆盖**：Compose 重组语义、协程时序（`prepareGeneration` 竞态修复的实机效果）、音频解码边界的运行期行为——需要 CI 产物 + 真机回归确认。
3. `ProductPlayer.release()` 目前无 UI 直接调用（进程级单例），如需在 Activity 销毁时显式释放，属后续增强，不在本次"行为不变"范围内。

---

> 本报告基于静态检查；"未真实编译"的限制贯穿全文，不作为通过编译的保证。
