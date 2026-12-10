# AI TTS Hub 重构规范（全局架构审计与约束）

> 制定者：architect（架构师/审计）｜任务：t1｜状态：基线审计完成
> 依据：全项目静态检查（14,118 行 Kotlin，64 个源文件）。本项目无本地 JDK/SDK，未做真实编译；所有结论来自源码、Gradle 配置与资源文件的静态核对，不臆断运行时行为。
> 本文件是后续 **t2–t7** 的唯一强约束来源，**t8** 集成校验按本文的验收基线逐条核对。

---

## 0. 审计基线与边界

- 技术栈：Kotlin 2.1 + Jetpack Compose（BOM 2025.05.01）+ Material3 + Navigation Compose 2.9.0 + OkHttp 4.12 + kotlinx.serialization 1.7.3 + Coroutines 1.9 + NanoHTTPD 2.3.1 + security-crypto。
- 编译/运行目标：`compileSdk = targetSdk = 36`、`minSdk = 26`。仓库注释已明确记录「刻意停在 36」的三条理由（本地网络权限、后台音频、跨资料环回），**任何任务不得修改这两个数值**。
- 签名：release/debug 共用仓库内 `app/release.p12`（固定签名，保证覆盖安装）。**不得改动签名配置、密码、别名**。
- 数据落盘：`filesDir/state.json`，JSON 单文件 + 原子 rename + mutex 串行；密钥在 EncryptedSharedPreferences（按 id 关联）。`data/db/` 为空且无 Room 依赖——这是刻意的轻量选择，**t6 只允许清理空目录/补说明，不得引入 Room**。
- 当前工作树存在其他成员正在进行的未提交改动（`git status` 显示 11 个 UI 文件被修改）。**本文所有行号/计数基于审计时刻的工作树快照，作为"重构前"基线；后续任务以功能行为不变为准，不以行号为准。**

### 不可变的对外行为契约（所有任务共用）

1. 三条合成入口（UI 试听、本地 HTTP 服务、系统 TTS 引擎）必须继续共用 `TtsEngine`，参数解析规则一致。
2. 本地 HTTP 服务协议不变：`/`、`/health`、`/tts`、`/api/tts`、`/voices`；Legado `speakSpeed 5..50 → 倍率` 换算不变；成功响应 `Content-Type` 必须是 `audio/*`。
3. 试听与对话生成的成品会自动存入成品库；对话音频在合成阶段已混入 BGM，**播放页禁止再起实时 BGM 播放器**。
4. `AppState` 的 JSON schema（字段名、默认值、`version = 1`）保持兼容；`importJson` 仍用 `ignoreUnknownKeys`。
5. 系统栏图标跟随主题、edge-to-edge、预测性返回接管、`LocalReduceMotion` 行为保持。

---

## 1. 模块职责边界与依赖方向

### 1.1 目标分层（箭头 = 允许依赖方向，反向禁止）

```
            ui ( screens / components / theme )
                       │  只读 state + 调用 ViewModel/App 门面
                       ▼
        ui.MainViewModel ──────► App（组合根，仅取依赖）
                       │
         ┌─────────────┼──────────────┬──────────────┐
         ▼             ▼              ▼              ▼
   tts.TtsEngine   audio.*       tts.dialogue.*   data.repo.*
   (合成门面)      (播放/缓存)     (编排器)          (状态/文件)
         │             │              │              │
         └──────► tts.core / tts.providers / tts.llm ◄──┘
                       │
                       ▼
              data.model / data.secure / data.io / util

    server.*  ──依赖──► data.repo + tts.TtsEngine + tts.core
    (独立入口)         禁止依赖 ui.*
```

**铁律**
- 依赖只能「向下」。底层（data/core/audio/tts/server）**不 import `com.yg.aitthub.ui.*` 的业务/Composable 符号**。
  - 已知例外（**保留**）：`audio/ProductPlaybackService.kt:20`、`server/TtsServerService.kt:14` import `ui.MainActivity`，仅用于通知栏 `PendingIntent` 的启动 Activity（`Intent(this, MainActivity::class.java)`）。这是 Android 通知的合理向上引用，不计为架构违例；t5/t7 不得把它改成依赖注入或其他间接层，以免破坏通知点击行为。
- `ui.screens` 只通过 `MainViewModel`、`App` 上的门面和 `repo.state` 交互；不得在 Composable 里直接做网络 IO、文件写入、`runBlocking`。
- `data.model` 可以依赖 `tts.core`（`Emotion` 等纯值类型），但 `tts.core` **不得反向依赖 `data.model`**。
- 单例组合根只有 `App.kt` 一处；新增全局单例必须在此注册，禁止散落 `object` 持有 Android Context。

### 1.2 各模块职责（现状 + 目标）

| 模块 | 现状职责 | 边界约束（重构后） |
|---|---|---|
| `App.kt` | 组合根：`repo/cache/engine/dialogue/products/productPlayer` 六个 lateinit 单例 | 保持组合根唯一；建议补 KDoc 说明生命周期 = 进程级；不得塞业务逻辑 |
| `data/model/*` | 纯 `@Serializable` 数据类 + 少量值类型方法（`emotionOrNull`） | 只放数据契约与无副作用的小方法；禁止放 IO/Context |
| `data/repo/ConfigRepository` | 唯一数据源：state.json 读写、三类 O(1) 索引、防抖、密钥转发 | 唯一持久化入口；索引必须与 persist 同步；密封所有 `persist` 写操作；不得被 UI 直接 new |
| `data/repo/ProductRepository` | 成品 wav 落盘/删除/孤儿清理 + 元数据委托 configRepo | 文件生命周期归它；元数据不过问；`save/delete/clear` 仍 suspend + IO 调度 |
| `data/secure/SecretStore` | EncryptedSharedPreferences 封装 | 密钥唯一出口；禁止任何日志打印密钥 |
| `data/io/*` | 文本/EPUB/音乐/音效包导入 | 纯解析，返回领域对象，不触发导航/播放 |
| `tts/core/*` | Provider 接口、能力、错误类型、HTTP 层 | 稳定契约层；新增厂商只改 providers + Registry，不改 core |
| `tts/providers/*` | 5 家厂商实现（MiMo/Fish/Cosy/OpenAI兼容/MultiTTS） | 每家独立；共享逻辑收敛到 core.Http；能力差异用 capabilities 表达 |
| `tts/TtsEngine` | 合成门面：密钥注入、缓存键、并发闸门、参数裁剪 | 三条入口唯一汇聚点；并发闸门与 cacheKey 规则不得弱化 |
| `tts/dialogue/*` | 文本切分、LLM 改写脚本、情绪降级、WAV 拼接 | 编排在 Generator；纯算法在 Chunker/Joiner/PromptBuilder；UI 只观察 StateFlow |
| `tts/llm/LlmClient` | LLM HTTP 客户端 | 只做请求/解析；错误转成 TtsError |
| `audio/*` | AudioCache、PreviewPlayer、MusicPlayer、AudioMixer、ProductPlayer、PlaybackService | 音频 IO 与播放；播放器自带 scope 必须在 release/onDestroy 显式 cancel |
| `server/*` | NanoHTTPD 本地服务 + 前台服务 | 协议兼容层；不复用 UI 状态收集 API |
| `ui/theme/*` | Color/Theme/Motion 设计令牌 | 动效单一来源：`Motion` 定义所有曲线/时长；页面禁止裸写魔法时长 |
| `ui/components/*` | GlassPanel/Glass/LiquidBackdrop/Effects/Stagger 复用组件 | 视觉原子；不感知业务状态、不依赖具体 Screen |
| `ui/screens/*` | 16 个页面 | 只做组合与事件转发；状态解析交给 `rememberActiveContext`/ViewModel |
| `util/*` | Formatters、KeepAlive | 无状态工具，禁止持有组件生命周期 |

### 1.3 已知环与规避

- `data.model ↔ tts.core`：`VoiceSettings.emotionOrNull()` 依赖 `Emotion`，方向 model→core，合法；core 内不得出现 `data.model` import。
- `DialogueGenerator(appContextForDecode)` 把 Context 用于音频解码——保留，但 t5 应收敛成 `decodeWav(context, bytes)` 的单一工具，避免 Context 扩散到更多类。
- `ui.MainActivity` 中 `NavController.navigateTab` 是顶层扩展函数——保留，t3/t4 页面导航统一调用它，禁止各页自造 popUpTo 配置。

---

## 2. 当前 smell 清单（按严重度排序，全部为静态证据）

### S1 巨型 Composable / 职责过载 —— P0
- **`ui/screens/DialogueScreen.kt`：714 行**（全项目最大）。单函数内混有：文本导入、角色池加载、LLM Key 编辑、模式切换、音色选择、生成编排、播放控制、脚本预览；内联 `RoleDraft` data class；3 处 `rememberCoroutineScope` 语义重叠。
  - 具体症状：L127 `loadFromPool()` 局部函数嵌套在 Composable 内，L143 `LaunchedEffect(st.selectedRolePoolId)` 依赖它；L171 用 `progress.stage.contains("生成")||...` 四个字符串匹配推断 `running`（脆弱，应改为 `DialogueProgress` 显式状态）；L445 `canGenerate` 三元嵌套；L578–654 `VoicePickerRow` 中 `matches` 过滤逻辑写了两遍（L620 与 L636），仅一处 `.take(60)`。
  - 约束：t4 必须拆成 `DialogueScreen`（骨架）+ `DialogueContentSection`/`SpeakerSection`/`LlmSection`/`GenerateSection`/`PlaybackSection`/`ScriptPreview` 子组件 + `DialogueUiState`（data class）；`running` 改由 Generator 暴露；过滤逻辑只算一次。行为不变。
- 次级大文件：`DialogueGenerator.kt` 565、`GlassPanel.kt` 507、`RolePoolScreen.kt` 448、`VoiceScreen.kt` 436、`ServerScreen.kt` 420、`AudioMixer.kt` 415、`BgmScreen.kt` 411。t2/t3/t4/t5 各自的拆分目标见第 4 节。

### S2 重复逻辑 —— P0
- **Provider `testConnection` 模板 8 处重复**：`ConnectionTestResult(false, e.message ?: "未知错误", System.currentTimeMillis() - start)` 出现在 MiMo×2、Fish×2、Cosy×2、OpenAI兼容×2；`if (text.isBlank()) throw TtsError.BadRequest(...)` 4 处；`mimeFor(format)` 私有函数 4 处；`.header("Authorization", "Bearer ${ctx.apiKey}")` 7 处。→ t7 收敛到 `tts.core` 的共享 helper（如 `ProviderSupport` 对象），Provider 只保留差异。
- **UI 页面骨架 9–13 处重复**：`val st by vm.state.collectAsStateWithLifecycle()` ×9；`val app = ctx.applicationContext as App` ×7；`Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")` ×13；相同 TopAppBar `containerColor = background` ×5；`contentPadding = PaddingValues(start=16,end=16,top=20,bottom=108)` ×7；`Row(Modifier.fillMaxWidth(), verticalAlignment=Center)` ×9。→ t2 提供 `AppScreenScaffold`（统一返回栏 + 内容 padding + 空态），t3/t4 全量替换。
- **音色搜索过滤**在 `DialogueScreen` 与 `RolePoolScreen` 各写两遍（同样 `search.isBlank() || name||voiceId||tags` 判定）。→ 抽 `filterVoices(voices, query)` 到 `util` 或 `ui/components`。
- **`ActiveContext` 三级 fallback** 已在 `Common.kt` 中抽取（注释明确说明抽取理由），但仍出现各页自行 `st.voices.firstOrNull{...}` 的情况（如 `TtsHttpServer.health()/handleTts()` 用 `stateSnapshot()` 全表扫描）。→ t7 的 server 侧改用 `repo.voiceOf/voicesFor` 索引。

### S3 未使用导入 —— P1（静态确认，共 9 个文件 10 处）
逐行核对（非 `by` 委托的 getValue/setValue 误报）：
| 文件 | 行 | 未用符号 |
|---|---|---|
| `audio/AudioMixer.kt` | 9 | `java.nio.ByteBuffer` |
| `tts/AiTtsEngineService.kt` | 3 | `android.os.Bundle` |
| `tts/TtsEngine.kt` | 12 | `tts.core.Voice` |
| `tts/llm/LlmClient.kt` | 9 | `buildJsonArray` |
| `tts/providers/FishAudioProvider.kt` | 4 | `core.Emotion` |
| `tts/providers/MiMoProvider.kt` | 15,18 | `JsonPrimitive`、`contentOrNull` |
| `tts/providers/MultiTtsProvider.kt` | 17 | `jsonArray` |
| `data/io/TextImporter.kt` | 7,8 | `BufferedReader`、`InputStreamReader` |
> 注意 `Common.kt`/各 Screen 的 `getValue`/`setValue` 是 `by` 委托**必需**导入，编译器不会报警，禁止"顺手删除"（删了反而编译失败）。跨模块任务各自清理自己名下的未用导入。

### S4 空目录与资源 —— P2
- `data/db/` 存在但**完全空**（`ls -la` 确认），项目无 Room 依赖，注释说明「配置量小，用 JSON 无需迁移框架」。→ t6 删除该空目录或在其中放 `README.md` 说明「刻意不用 Room」；二选一，需与 t8 说明。
- `res/values/strings.xml` 仅 2 条（`app_name`、`tts_engine_name`），UI 文案全部硬编码中文。→ **本次重构不改变此策略**（i18n 不在范围内），但 t2/t3/t4 新增组件不得引入新的硬编码错误文案到逻辑层；错误文案统一由 ViewModel `UiMsg` 产出。

### S5 错误处理不规范 —— P1
- `catch (e: Exception)` 共 25 处、`runCatching` 77 处；`MainViewModel` 中 4 处 `catch (Exception)` 与 `TtsError` 并列，提示文案格式不统一（`"保存失败：${e.message}"` vs `"获取失败：..."` vs `toast(e.message)`）。
- 部分 catch 静默吞异常：`readBody()` 两处 catch 返回 `""`；`TtsEngine.cache` 写失败仅打日志（有意为之，需补注释）；`runCatching { player.play(...) }` 无失败反馈。
- `TtsError` sealed 家族仅 6 类（Network/Auth/Quota/BadRequest/Parse/Cancelled），UI 无法区分「超时」与「普通网络错误」以外的语义。→ 保持 sealed 层次，t7 补统一 `TtsError.toUserMessage()` 扩展供 UI 与 server 复用。

### S6 协程规范缺失 —— P1
- 3 处 `runBlocking`：`AiTtsEngineService` L99/L167、`TtsHttpServer` L166。前者是系统 TTS 同步接口所迫（保留并注释），后者是 NanoHTTPD 同步 `serve()` 所迫（保留）。**不得新增其他 runBlocking**。
- 自建 `CoroutineScope(Main + SupervisorJob)` 4 处（`MusicPlayer`、`ProductPlayer`、`ProductPlaybackService`、`ConfigRepository.ioScope`）；`scope.cancel()` 只在部分 release 路径调用，需核对成对性。
- `TtsEngine.withLimit()` 用 `delay(50)` 轮询实现并发闸门——可工作但非最优；t5 可改用 `Semaphore` 但必须保持「动态上限、公平性、取消响应」语义。
- `DialogueScreen` 3 处 `scope.launch` + `rememberCoroutineScope` 2 次，UI 生命周期内需要统一 Job 管理，避免 dispose 后回调写状态。

### S7 性能隐患（已部分优化，保持并推广）—— P2
- `ConfigRepository` 已有三类索引（`voiceIndex/voiceByKey/settingsIndex`）与 `indexVersion`，注释明确「不要拿 List 当 remember key，会深比较近 2000 条」。→ t6 保持该设计并把索引访问推广到所有页面和服务；禁止退回全表扫描。
- `Motion.kt` 有 `LocalReduceMotion` + `rememberReduceMotion`（读系统动画缩放）；`MainActivity` 的主题/系统栏逻辑正确。→ t2 所有新动效必须遵守「reduce 时保留淡入淡出、去掉位移/缩放」。
- `MainActivity.TabButton` 注释明确「选中胶囊用 scale+fade 而非宽度动画，避免逐帧重新布局」。→ t2 复用组件继续用 `graphicsLayer`/`scale`，禁止引入每帧改 `Modifier.width` 的实现。

### S8 可读性/风格 —— P2
- 494 处全限定 `com.yg.aitthub.*` 引用（DialogueGenerator 35、ConfigRepository 19、MainActivity 20、各 Screen 10–18）。→ 各任务在自己修改的文件内改为顶部 import；**不做跨文件机械替换**，避免与并行改动冲突。
- 命名：`RoleDraft` 定义在 Composable 内部（应提为文件级 private data class）；`UiMsg`/`ActiveContext` 命名可接受；Provider 私有 helper 名 `mimeFor`、`style` 过泛，改为 `mimeTypeFor`/`textStyle`。
- 注释语言混用但以中文为主，保持中文注释风格；新增注释解释「为什么」而非「做了什么」。

---

## 3. 命名 / 错误处理 / 协程规范（强制）

### 3.1 命名
1. Composable：大驼峰、名词或 `XxxScreen`/`XxxSection`/`XxxRow`/`XxxPill`；仅 `@Composable` 函数首字母大写。
2. 状态类：`XxxUiState`（不可变 data class）；事件：`XxxEvent` 或明确的 lambda 参数名 `onXxx`；副作用句柄：`rememberXxx()`。
3. Provider / Repository / Engine / Generator：角色后缀不变；新增实现放对应包，文件名 = 类名。
4. 私有 helper 禁止 `style`/`helper`/`util` 这类无信息量名字；用 `mimeTypeFor`、`resolveActiveVoice`、`formatDuration`。
5. 布尔：`isXxx`/`hasXxx`/`canXxx`/`enabled`；禁止 `flag`、`multi`（现 `multiMode` 属历史命名，t4 拆状态时改为 `isMultiSpeakerMode`）。
6. ID 拼接键统一用 `\u0000` 分隔（沿用 `ConfigRepository` 现有约定），禁止改用空格/下划线拼接导致碰撞。

### 3.2 错误处理
1. 领域错误一律 `TtsError` 及其子类；Provider 层把 HTTP/JSON 异常转成 `TtsError`，不得把裸 `IOException` 冒泡到 UI。`Http.kt` 的 `classifyError()` 是唯一 HTTP→错误映射点。
2. UI 层错误只经由 `MainViewModel` 的 `_msg: StateFlow<UiMsg>`（error=true）或页面局部明确 UI 状态展示；禁止在 Composable 里 `Toast.makeText`（现有 `SoundLibraryScreen` 2 处，t4 迁移到 UiMsg）。
3. `catch (Exception)` 只允许在：组合根兜底、JVM 边界（HTTP serve、系统 TTS 回调）、文件 IO 尽力而为删除。其他位置必须捕获具体类型或 `TtsError`。
4. `runCatching` 必须附 `.onFailure { ... }` 处理或明确的 `getOrDefault` 语义；禁止空 `runCatching { }` 丢弃错误。
5. 错误文案统一中文、简短、可操作（"未填写 API Key"优于"错误 401"）；底层 `e.message` 可附在后面但不得单独作为全部文案。
6. 日志只用 `android.util.Log`，tag = 类名；禁止打印 apiKey/llmKey/完整请求体。

### 3.3 协程
1. 调度：`Dispatchers.Main` 默认（UI/状态更新）；`Dispatchers.IO` 仅文件/网络/加密；CPU 密集（WAV 拼接/混音）用 `Dispatchers.Default` + `withContext`。
2. 作用域：UI 用 `viewModelScope` / `rememberCoroutineScope()`；长生命周期组件用 `CoroutineScope(SupervisorJob() + Dispatchers.Main)` 并**成对提供 `release()/close()` 调用 scope.cancel()**，在宿主 `onDestroy`/`DisposableEffect.onDispose` 调用。
3. 每个可取消操作持有 `Job?`，新操作前先 `cancel()`；取消是正常路径，不弹"失败"提示（`CancellationException` 必须重抛，不被 `catch (Exception)` 吞掉）。
4. 阻塞的第三方同步接口（NanoHTTPD `serve()`、Android `TextToSpeech` callback）允许 `runBlocking`，**必须就近写注释说明为何不可改成 suspend**，且内部用 `withTimeout` 限制。
5. `StateFlow` 是跨层状态唯一载体；`MutableStateFlow` 只暴露 `asStateFlow()`。Compose 收集用 `collectAsStateWithLifecycle()`。
6. 禁止在 Composable 的 `LaunchedEffect` 里做长耗时阻塞操作；耗时的用 `viewModelScope.launch` 或领域层 suspend。

---

## 4. 给每个后续任务的具体约束

> 通用前置：开工前读本文；只用 `read/grep/glob` 审计，不碰 `.agent-teams/`；修改限于本任务分配的文件；任何行为变化都要在 output 里说明并获 captain 确认（默认 = 行为不变）。

### t2 — UI 组件与设计系统（`ui-system`）
- 范围：`ui/theme/*`、`ui/components/*`（Glass/GlassPanel/LiquidBackdrop/Effects/Stagger）。
- 允许：统一 `Motion` 令牌并让组件只从 `Motion` 取值；抽 `AppScreenScaffold` 统一 TopAppBar（返回箭头）+ `contentPadding(16/16/20/108)`；组件内清理未用导入（GlassPanel/LiquidBackdrop/Effects/Stagger 的 `getValue/setValue` 除外，那些是委托必需）。
- 禁止：改 `Theme.kt` 的色值语义（`PillBlack/DarkPill/AccentBlue/AccentTeal` 等的角色）、改 `Motion.EaseOut` 曲线数值、改 `LocalReduceMotion` 语义、引入每帧改 width 的动画、引入新依赖。
- 交接：组件 API 的签名变更（尤其 `GlassPanel(padding/corner/dark/strong)`、`GhostPill`、`BlackPill`、`StaggerIn`）必须在 output 中列清，t3/t4 按新签名适配。

### t3 — UI 页面重构·基础组（`ui-basic`）
- 范围（按其任务分配）：`HomeScreen`、`ApiListScreen`、`ApiEditScreen`、`ParamsScreen`、`LlmSettingsScreen`、`SettingsScreen` 等基础页。
- 必须：用 t2 的 `AppScreenScaffold` 消除 13 处返回箭头/9 处 state 收集样板；`st` 收集统一 `collectAsStateWithLifecycle`；音色解析统一 `rememberActiveContext()`；清理本文件内未用导入与全限定名（顶部 import）。
- 禁止：改导航路由字符串（`home/api/api/edit?configId=.../params/preview/llm/settings/...`）、改按钮触发的领域操作、改 `ApiConfig` 字段语义；不要动音频组/对话页。

### t4 — UI 页面重构·音频页组（`ui-audio`）
- 范围：`DialogueScreen`（重点）、`VoiceScreen`、`PreviewScreen`、`BgmScreen`、`RolePoolScreen`、`SoundLibraryScreen`、`ProductsScreen`、`ProductPlayerScreen`、`ServerScreen`。
- **DialogueScreen 硬约束**：从 714 行降到 ≤ 350 行（主 Composable ≤ 120 行）；抽 `DialogueUiState`；`RoleDraft` 提为文件级；`running` 不再用 4 段 `stage.contains()` 推断（与 audio-engine 协作，由 `DialogueProgress` 暴露显式 `isRunning` 或等价状态，若无则保留现状并在 output 标注为已知技术债）；音色过滤只算一次；播放逻辑注释（BGM 已混入）必须保留。
- 其他页：统一 Scaffold 骨架；`SoundLibraryScreen` 2 处 `Toast.makeText` 改走 `UiMsg`；播放器页面 `DisposableEffect` 里确保 stop/cancel 成对；清理本文件未用导入。
- 禁止：改 5 段流程顺序、改生成触发条件（`sourceText.length > 50 && llmKey.isNotBlank() && 音色齐全`）、改对话音频已混 BGM 的事实。

### t5 — 音频与对话引擎（`audio-engine`）
- 范围：`audio/*`、`tts/dialogue/*`。
- 允许：拆分 `DialogueGenerator`（565 行）为「脚本生成 / 合成调度 / 情绪降级」私有组件，但公开 `progress/script/result/generate/reset` API 不变；`withLimit` 可换 `Semaphore`（语义等价）；清理 `AudioMixer`、`TextImporter` 未用导入；统一 `release()` 命名。
- 禁止：改 WAV 拼接格式与采样约定、改 forceWavFormat 逻辑、改断点缓存语义、改 `TtsAudio(bytes, mimeType)` 结构、改 BGM 混音时机；不得让 `audio` 依赖 `ui`。
- 交接：若 `DialogueProgress` 新增 `isRunning` 字段，立即 mail 告知 t4 与 captain。

### t6 — 数据层与工具类（`data-layer`）
- 范围：`data/*`、`util/*`、`App.kt`（仅注释/组合说明）。
- 必须：保留 `ConfigRepository` 的索引层与 `indexVersion` 语义、persist 的 mutex + 原子 rename + 400ms 防抖；清理 `TextImporter` 未用导入；处理空 `data/db/`（删除或放说明 README，二选一并报告）；`App.kt` 补组合根 KDoc。
- 禁止：引入 Room/新依赖；改 `AppState` schema 与默认值；改密钥存储方式；改导出/导入的 JSON 兼容性。

### t7 — 服务层与 TTS 适配器（`service-layer`）
- 范围：`tts/core/*`、`tts/providers/*`、`tts/TtsEngine.kt`、`tts/ProviderRegistry.kt`、`tts/llm/*`、`tts/AiTtsEngineService.kt`、`server/*`。
- 必须：收敛 Provider 重复的 `testConnection` 错误模板、`mimeFor`、`text.isBlank` 校验与 Bearer 头构造到 core 共享 helper；`Http.classifyError` 保持唯一映射点；`TtsHttpServer` 改用 `repo.voiceOf/voicesFor` 索引替代 `stateSnapshot()` 全表扫描；保留 3 处必要的 `runBlocking` 并补注释；清理 6+ 个确认未用导入（TtsEngine/Fish/MiMo/MultiTts/LlmClient/AiTtsEngineService）。
- 禁止：改 Provider `id` 字符串与 Registry 映射、改 HTTP 路由与响应头、改 Legado 语速换算、改 `TtsError` 子类的既有语义（可加扩展函数，不可删/改类型名）、改超时数值。
- 交接：新增/改名共享 helper 后 mail 告知 captain 以便 t8 核对。

### t8 — 全量集成校验（`architect`，最后执行）
- 依据本文 §0 行为契约 + §1 依赖方向 + §4 各任务的禁止项做静态回归：
  1. `grep` 确认底层无新增 `ui.*` import（仅允许 `ProductPlaybackService`/`TtsServerService` 对 `MainActivity` 的两处 PendingIntent 例外）；
  2. 3 条合成入口仍共用 `TtsEngine`；
  3. 路由表、HTTP 路由、AppState schema、签名/SDK 配置未被改动；
  4. 未用导入清单（S3）逐项确认已清或合理保留；
  5. 未提交改动与新改动叠加后无语义冲突；
  6. 输出最终报告（含静态检查命令与结论），明确"未真实编译"的限制。

---

## 5. 验收基线速查（供 t8 使用）

| 检查项 | 基线值（审计时刻） | 期望 |
|---|---|---|
| Kotlin 源文件数 | 64 | 可增（拆分），不得无故删 |
| 总行数 | 14,118 | 下降或持平（去重、拆分） |
| DialogueScreen 行数 | 714 | ≤ 350（t4） |
| 底层依赖 ui.* | 2 处合法例外（PendingIntent 启动 MainActivity） | 仍为 2，无新增 |
| `runBlocking` | 3（AiTtsEngineService×2、HttpServer×1） | ≤ 3 且均有注释 |
| 确认未用导入 | 10 处 / 9 文件 | 0（`by` 委托的 getValue/setValue 不算） |
| HTTP 路由 | 5 条 | 不变 |
| `AppState.version` | 1 | 不变 |
| compileSdk/targetSdk | 36/36 | 不变 |
| 签名文件 | app/release.p12 | 不变 |

> 本文件为规范文档；架构师全程不修改任何源码。所有实现任务以「功能行为不变」为最高优先级，规范与既有行为冲突时，先保留行为并在 output 中标注。
