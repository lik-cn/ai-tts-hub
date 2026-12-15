# AI TTS Hub V2 总体架构与契约

> 制定者：architect（t1）｜依据：`docs/NEW_PRODUCT_SPEC.md` + 现有 `app/src/main/java/com/yg/aitthub/**` 静态审计 + `docs/REFACTOR_PLAN.md`/`REFACTOR_REPORT.md` 的既有约束
> 本文是 **t2–t7 唯一强约束来源**，t8 按本文 §6 逐条验收。本文只定义边界与契约，**不含任何源码改动**。
> 冲突优先级：本文 > 各成员任务描述 > 既有代码习惯；行为冲突时保留既有行为并在交接中标注，交 captain 裁决。

---

## 0. 架构决策摘要（ADR 速查）

| # | 决策 | 理由 / 约束 |
|---|---|---|
| A1 | 删除系统 TTS 引擎 + 本地 HTTP 服务，不再保留兼容模式 | 产品定位变更；`server/**`、`tts/AiTtsEngineService.kt`、nanohttpd 依赖、Manifest 旧入口一并移除（t3） |
| A2 | **成品粒度 = 每章一条成品**，书是逻辑分组（虚拟专辑） | 规格 §1 分章制作、§4 每章记忆位置、§11 断点续做共同决定。将来要「整本一条」只需加 `BookAudio` 聚合引用章成品，无需迁数据 |
| A3 | AI **只输出编排指令**，不输出/不改任何正文 | 规格 §0 硬约束；指令只含 `segmentIndex` 等引用，正文永远取自切分器的 `SourceSegment.text` |
| A4 | BGM 由用户手动指定，AI 编排输出中**禁止出现 BGM 字段** | 规格 §1/§3；strict schema 解析，出现即拒绝整份 plan |
| A5 | 音效由 AI 从**全池**挑选，不受分类限制；分类只是 UI 整理手段 | 规格 §2 |
| A6 | WorkBuddy 额度**仅**用于 AI 编排；TTS 合成用用户自填厂商 Key | 规格 §5；两条成本账完全隔离 |
| A7 | 余额耗尽 = 硬停止 + 弹窗，不降级、不跳过、不静默换账号 | 规格 §5；`AccountSelectionPolicy.AUTO_FAILOVER` 只在「账号失效」时切，不在「余额耗尽」时切 |
| A8 | 制作失败一律停下来问用户，不静默重试、不跳过 | 规格 §1/§11；仅允许 `RetryPolicy` 明确覆盖的可恢复错误自动重试 |
| A9 | `compileSdk/targetSdk=36`、`minSdk=26`、签名 `app/release.p12` 不变 | 沿用 REFACTOR_PLAN §0；V2 不碰构建链 |
| A10 | 单例不通过改 `App.kt` 挂载；各成员用**私有 Locator object** 暴露依赖 | 避免 t2–t7 并行改同一文件产生覆盖；t8 可选统一，但不得改变行为 |

---

## 1. 包边界与依赖方向

### 1.1 分层图（箭头 = 允许依赖方向，反向一律禁止）

```
  ui/screens ──► ui/MainViewModel ──► Facade 层（library/production/playback/workbuddy 的门面）
       │                                     │
       └──► ui/components, ui/theme          │
                 (叶子，零业务)               ▼
  ┌──────────────────────────────────────────────────────────┐
  │ L3 业务层：production/  library/  playback/  workbuddy/    │
  └──────────────────────────────────────────────────────────┘
                    │              │              │
                    ▼              ▼              ▼
  ┌──────────────────────────────────────────────────────────┐
  │ L2 能力层：tts/TtsEngine + tts/providers + tts/core        │
  │            data/secure（密钥唯一出口）                     │
  └──────────────────────────────────────────────────────────┘
                    │
                    ▼
  ┌──────────────────────────────────────────────────────────┐
  │ L1 基础设施：data/repo + data/io + util                   │
  └──────────────────────────────────────────────────────────┘
                    │
                    ▼
  ┌──────────────────────────────────────────────────────────┐
  │ L0 契约层：data/model/*（纯 @Serializable） + tts/core/*    │
  │            （无 Android Context、无 IO、无 UI）            │
  └──────────────────────────────────────────────────────────┘

  App.kt = 唯一组合根（t2–t7 冻结，只允许读）
```

### 1.2 包清单

| 包 | 状态 | 职责 | 归属成员 |
|---|---|---|---|
| `data/model/**` | 保留+扩展 | 纯数据契约；V2 新增 `BookModels.kt`/`ArrangementModels.kt`/`ProductModels.kt` 扩展 | data-eng (t4) |
| `data/repo/**` | 保留+扩展 | 唯一持久化入口（`state.json` v1→v2 迁移）+ 成品文件生命周期 | data-eng (t4) |
| `data/io/**` | 保留+扩展 | TXT/MD/HTML/EPUB/PDF/DOCX/MOBI/AZW3 解析、编码探测、章节识别 | data-eng (t4) |
| `data/secure/**` | 保留+扩展 | TTS Key + WorkBuddy 凭据，唯一密钥出口 | data-eng (t4) |
| `util/**` | 保留 | 无状态工具 | data-eng (t4) |
| `tts/core/**` | 保留+扩展 | Provider 契约、能力声明、TtsError、HTTP 基础层 | tts-adapter (t3) |
| `tts/providers/**` | 保留+扩展 | 5 家旧厂商 + 6 家新厂商 + `CustomHttpProvider` | tts-adapter (t3) |
| `tts/TtsEngine.kt`、`ProviderRegistry.kt` | 保留+扩展 | 合成唯一汇聚点：故障转移/重试/缓存/并发/成本 | tts-adapter (t3) |
| `tts/llm/**` | **删除** | 旧直连 LLM 客户端；由 `workbuddy/**` 取代 | tts-adapter (t3) |
| `tts/dialogue/**` | **废弃** | 旧对话编排器；能力并入 `production/**`（t6 负责迁移后删除） | audio-pipeline (t6) |
| `workbuddy/**` | **新增** | 双区登录、账号池、余额、AI 编排调用（唯一的 WorkBuddy 出口） | workbuddy-eng (t2) |
| `production/**` | **新增** | 编排计划生成/校验、切片、合成调度、混音、任务队列、成品落盘 | audio-pipeline (t6) |
| `library/**` | **新增** | 音效池、音乐池、成品库的查询与整理（不含文件写入细节，写入委托 repo） | audio-pipeline (t6) |
| `playback/**` 或沿用 `audio/**` | 保留+扩展 | 播放器控制器、前台服务、通知栏/锁屏；播放器 UI 在 `ui/screens` | audio-pipeline (t6) 提供能力，ui-screens (t7) 提供界面 |
| `ui/theme/**`、`ui/components/**` | 保留+扩展 | 三套视觉风格、动效令牌、通用组件（零业务状态） | ui-system (t5) |
| `ui/screens/**`、`MainActivity`、`MainViewModel` | 保留+重写 | 5 tab、导航、全部页面与事件转发 | ui-screens (t7) |
| `server/**`、`tts/AiTtsEngineService.kt` | **删除** | 旧 TTS 服务对外入口 | tts-adapter (t3) |

### 1.3 依赖矩阵（`行` 可依赖 `列`）

| 行 \ 列 | model/core | repo/io/secure | tts | workbuddy | production/library | ui/theme+comp | ui/screens |
|---|:--:|:--:|:--:|:--:|:--:|:--:|:--:|
| L0 `data/model`, `tts/core` | — | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| L1 `data/repo/io/secure/util` | ✅ | ✅(同层) | ❌ | ❌ | ❌ | ❌ | ❌ |
| L2 `tts/**` | ✅ | ✅ | ✅(同层) | ❌ | ❌ | ❌ | ❌ |
| L2 `workbuddy/**` | ✅ | ⚠️仅 `secure` 接口 | ❌ | ✅(同层) | ❌ | ❌ | ❌ |
| L3 `production/library/playback` | ✅ | ✅ | ✅ | ✅ | ✅(同层) | ❌ | ❌ |
| L4 `ui/theme/components` | ⚠️仅值类型 | ❌ | ❌ | ❌ | ❌ | ✅(同层) | ❌ |
| L4 `ui/screens`, `MainViewModel` | ✅ | ❌ | ❌ | ⚠️仅经门面 | ✅仅经门面 | ✅ | ✅(同层) |

### 1.4 铁律

1. **依赖只向下。** 底层（`data/**`、`tts/**`、`workbuddy/**`、`production/**`、`library/**`、`playback/**`、`util/**`）禁止 import `com.yg.aitthub.ui.*`。
   - 唯一允许例外：`playback/ProductPlaybackService.kt` 为通知栏 `PendingIntent` 启动 `MainActivity`。t7 若把服务迁到 `playback/`，该例外随之迁移；t8 只允许这 **1 处**。
2. `ui/screens` 不得直接做网络 IO、文件写、`runBlocking`；只经 Facade / `StateFlow`。
3. `tts/core` 不得 import `data/model`；`data/model` 可以依赖 `tts/core` 的纯值类型（`Emotion`）。
4. **唯一合成入口**：UI 试听、制作引擎、任何未来入口都必须经 `TtsEngine`；禁止绕过它直连 Provider。
5. **唯一密钥出口**：`data/secure`；禁止任何日志/异常文案携带 Key、Token、完整请求体。
6. **唯一持久化出口**：`data/repo/ConfigRepository`（state.json，mutex + 原子 rename + 防抖）与 `ProductRepository`（音频文件）。其他包不得直接写 `filesDir/state.json`。
7. `App.kt` 在 t2–t7 期间**冻结**；各成员按 A10 用自己的 `XxxLocator` 暴露实例。
8. 状态跨层只用 `StateFlow`；`MutableStateFlow` 只暴露 `asStateFlow()`；Compose 用 `collectAsStateWithLifecycle()`。
9. 并行改动沿用 REFACTOR_PLAN §3 的命名/错误/协程规范；`CancellationException` 必须重抛。

### 1.5 单例挂载约定（A10 的落地写法）

每个需要进程级实例的成员在**自己的包内**建一个 locator，不改 `App.kt`：

```kotlin
// workbuddy/WorkBuddyLocator.kt（示意，由 t2 实现，其他成员照此模式）
internal object WorkBuddyLocator {
    @Volatile private var instance: WorkBuddyGateway? = null
    fun of(app: App): WorkBuddyGateway = instance ?: synchronized(this) {
        instance ?: WorkBuddyGatewayImpl(app).also { instance = it }
    }
}
val App.workBuddy: WorkBuddyGateway get() = WorkBuddyLocator.of(this)
```

依赖通过构造函数显式注入（`ProductionEngine(repo, tts, workBuddy, ...)`），禁止在业务类内部 `App` 全局取值。

---

## 2. 数据模型

### 2.1 全景关系

```
Book 1 ──── N Chapter 1 ──── 0..1 FinishedProduct（每章一条，A2）
  │                                │
  │                                ├── N Bookmark（章内打点）
  │                                └── N 播放历史事件（仅计数/时间，不存全文）
  │
  └── N RoleBinding（角色名 → 音色引用；角色池按书分组）

Chapter 1 ──── N SourceSegment（切分器产物，text = 原文切片，只读）
SourceSegment ──── 1 SegmentInstruction（AI 编排指令，只引用 index）

SoundEffect（池，AI 可全池挑）      MusicTrack（池，用户手动指定 BGM）
WorkBuddyAccount（双区/多账号）     ApiConfig/VoiceRecord（TTS 音色）
```

### 2.2 Book（书）

```kotlin
@Serializable
data class Book(
    val id: String,
    val title: String,
    val author: String = "",
    val coverUri: String? = null,
    val sourceUri: String? = null,
    val sourceFormat: String = "txt",   // txt|md|html|epub|pdf|docx|mobi|azw3|clipboard|url|ocr
    val chapterCount: Int = 0,
    val sortOrder: Int = 0,             // 成品库拖拽排序
    val tags: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)
```

### 2.3 Chapter（章）

```kotlin
@Serializable
data class Chapter(
    val id: String,
    val bookId: String,
    val title: String,
    val volumeTitle: String? = null,   // 卷→章两级
    val order: Int,
    val text: String,                  // 制作输入：用户确认后的文本；AI 永不写入
    val sourceHash: String,            // sha256(text)，编排计划绑定用
    val charCount: Int = text.length,
    val skipped: Boolean = false,      // 跳过指定章节
    val status: ChapterStatus = ChapterStatus.PENDING,
    val updatedAt: Long = System.currentTimeMillis(),
)

enum class ChapterStatus { PENDING, ARRANGED, SYNTHESIZING, DONE, FAILED }
```

**原文边界**：导入清洗只作用于**导入副本**；只有用户预览确认后的文本才成为 `Chapter.text`。特殊符号念/不念、生僻字读音一律以指令形式表达，不改 `text`。

### 2.4 FinishedProduct（成品）

```kotlin
@Serializable
data class FinishedProduct(
    val id: String,
    val bookId: String,
    val chapterId: String,
    val title: String,
    val fileName: String,              // filesDir/products/<id>.<ext>，只存文件名
    val mimeType: String = "audio/wav",
    val durationMs: Long = 0,
    val sizeBytes: Long = 0,
    val mode: NarrationMode = NarrationMode.SINGLE,
    val providerIds: List<String> = emptyList(),
    val voiceNames: List<String> = emptyList(),
    val bgmTrackId: String? = null,    // 用户指定的 BGM（AI 不选）
    val createdAt: Long = System.currentTimeMillis(),
    val lastPositionMs: Long = 0,      // 每章记忆播放位置
    val finished: Boolean = false,
    val favorite: Boolean = false,
    val playCount: Int = 0,
    val bookmarks: List<Bookmark> = emptyList(),
    val trashedAt: Long? = null,       // 回收站；null = 未删除
)

@Serializable
data class Bookmark(val id: String, val positionMs: Long, val label: String = "")

enum class NarrationMode { SINGLE, DUO, MULTI }  // 单人 / 双人 / 旁白+N角色
```

元数据进 `state.json`，音频文件进 `filesDir/products/`，用 `id` 关联；删记录必须同步删文件（`ProductRepository`）。

### 2.5 ArrangementPlan / SegmentInstruction（核心契约）

```kotlin
@Serializable
data class ArrangementPlan(
    val id: String,
    val chapterId: String,
    val sourceHash: String,            // 必须 == Chapter.sourceHash，否则整份作废
    val mode: NarrationMode,
    val createdAt: Long = System.currentTimeMillis(),
    val segments: List<SegmentInstruction>,
    val symbolPolicy: SymbolPolicy = SymbolPolicy(),
)

@Serializable
data class SegmentInstruction(
    val segmentIndex: Int,             // 对应 SourceSegment.index；AI 只能给引用，不能给正文
    val speakerId: String? = null,     // 角色名/旁白，引用 RoleBinding，不携带文本
    val speed: Float? = null,          // 倍率
    val volume: Float? = null,         // 0..1
    val emotion: String? = null,       // Emotion.key
    val emotionIntensity: Float? = null,
    val soundEffectIds: List<String> = emptyList(),  // 全池可选，忽略分类
    val soundTiming: SoundTiming = SoundTiming.SYNC, // SYNC | BEFORE | AFTER
    val soundOffsetMs: Long = 0,
)

@Serializable
data class SymbolPolicy(
    val skipSymbols: List<String> = emptyList(),
    val pronunciationDictIds: List<String> = emptyList(),  // 引用词典 id，不改正文
)

@Serializable
data class SourceSegment(              // 切分器产物，非 AI 产物
    val index: Int,
    val startOffset: Int,
    val endOffset: Int,
    val text: String,                  // 原文切片，唯一合成输入
)
```

**校验不变量（t6 必须实现 `ArrangementValidator`）**

1. `plan.sourceHash == chapter.sourceHash`；不等 → 拒绝（防章节串位/旧计划复用）。
2. `plan.segments.map { it.segmentIndex }.toSet() == segments.indices.toSet()`；缺、重、越界 → 拒绝。
3. AI 响应解析用 `Json { ignoreUnknownKeys = false }`；出现 `text`/`bgm`/`music` 等字段 → 整份拒绝（A3/A4）。
4. 每个 `soundEffectIds` 必须能在音效池解析；悬空 id → 拒绝并交用户处理。
5. 合成时正文**只**取 `SourceSegment.text`，按 `segmentIndex` 升序拼接；指令里任何字符串都不参与音频文本输入。
6. `speakerId` 必须能在当前 `ProductionConfig.roleBindings` 或「旁白」中解析。
7. 计划可缓存复用，但 chapter 文本一变（`sourceHash` 变）立即失效。

### 2.6 音效池 / 音乐池

```kotlin
@Serializable
data class SoundEffect(
    val id: String, val name: String, val category: String = "未分类",
    val uri: String, val durationMs: Long = 0, val sizeBytes: Long = 0,
    val tags: List<String> = emptyList(),
    val aiHint: String = "",           // 「告诉 AI 适合什么场景」；不限制分类
    val importedFrom: String = "local",// local | multitts_zip
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
data class MusicTrack(
    val id: String, val title: String, val uri: String,
    val category: String = "未分类",
    val durationMs: Long = 0, val sizeBytes: Long = 0,
    val mimeType: String = "audio/mpeg",
    val loopCount: Int = 1,            // 0 = 无限
    val volume: Float = 0.35f,
    val fadeInMs: Int = 1200, val fadeOutMs: Int = 1200,
    val addedAt: Long = System.currentTimeMillis(),
)
```

音乐池只有播放模式（顺序/随机/单曲）与上述参数；**不设 aiHint**（规格 §3）。

### 2.7 WorkBuddy 账号 / 额度

```kotlin
@Serializable
enum class WorkBuddyRegion { CN, GLOBAL }   // 双区，A6

@Serializable
data class WorkBuddyAccount(
    val id: String,
    val region: WorkBuddyRegion,
    val label: String,
    val phone: String? = null,
    val available: Boolean = true,
    val addedAt: Long = System.currentTimeMillis(),
)

@Serializable
data class Balance(
    val accountId: String,
    val points: Double,
    val currency: String = "积分",
    val fetchedAt: Long = System.currentTimeMillis(),
) { val exhausted: Boolean get() = points <= 0.0 }

enum class AccountSelectionPolicy { MANUAL, AUTO_FAILOVER } // 仅账号失效时 failover
```

凭据（OAuth token / 验证码会话）只进 `data/secure`，不进 `AppState`、不导出 JSON。t2 只依赖自己定义的 `CredentialStore` 接口；t4 让 `SecretStore` 实现它。

### 2.8 AppState v2 与迁移

`AppState.version` 从 **1 → 2**。保留 `ignoreUnknownKeys = true`（向前兼容），但 AI 编排响应用 strict（见 §2.5）。

| v1 字段 | v2 去向 | 迁移规则 |
|---|---|---|
| `server: ServerConfig` | `production.defaults`（并发/缓存/切片） | 删除服务字段；`maxConcurrent/cacheEnabled/cacheMaxMb` 映射到 production defaults |
| `llm: LlmConfig` | `workbuddy.preferredModel`（仅保留模型名） | baseUrl/temperature/maxTokens 不再使用；保留旧字段但标 `@Deprecated`，UI 不再展示 |
| `products: List<FinishedAudio>` | `products: List<FinishedProduct>` | `bookId/chapterId="legacy-<id>"`；`source=preview/dialogue` → `mode=SINGLE` |
| `bgm: BgmLibrary` | `musicPool: List<MusicTrack>` + `bgmDefaults` | tracks 原样迁移，补 category/volume/fade 默认值 |
| `soundEffects` | `soundPool` | 原样，补 `aiHint=""` / `importedFrom="local"` |
| `rolePools` | `roleBindings`（按书分组） | 保留原结构，bookId 缺失时挂到 legacy book |
| 其余（configs/voices/settings/active/themeStyle/voiceUsage） | 不变 | 原样保留 |

迁移由 `data-eng` 在 `ConfigRepository` 内实现：读 version==1 → 转换 → 原子 rename 写回 version==2；失败保留原文件并报错，不许静默丢数据。备份/恢复只含元数据，不含音频。

### 2.9 全局不变量

- 正文只存在 `Chapter.text` / `SourceSegment.text`，AI 与指令层无权写入。
- Book 只是分组；成品一定归属某个 chapter。
- 余额耗尽、生成失败都不产生半成品成品记录。
- 任何状态写都经 repo；索引与持久化同步（沿用 REFACTOR_PLAN 的 `indexVersion` 设计）。

---

## 3. API 契约

### 3.1 契约分层

```
UI(screens) ──①──> Facade/ViewModel ──②──> WorkBuddyGateway / TtsGateway / ProductionController / LibraryFacade
                                              │
                                              └──③──> 外部 HTTP（WorkBuddy 上游 / 各家 TTS）
```

① 与 ② 是进程内 Kotlin 接口（本文定义为权威签名）；③ 是外部 HTTP 形态（本文只约定消费方式，由对应成员实现）。

### 3.2 ① UI ↔ Facade / ViewModel

```kotlin
data class UiState(
    val books: List<Book> = emptyList(),
    val currentBookId: String? = null,
    val products: List<FinishedProduct> = emptyList(),
    val production: ProductionProgress = ProductionProgress.IDLE,
    val playback: PlaybackSnapshot = PlaybackSnapshot.IDLE,
    val balance: Balance? = null,
    val messages: List<UiMsg> = emptyList(),   // error=true 的错误统一走这里
)

interface MainFacade {
    val state: StateFlow<UiState>
    fun onEvent(event: UiEvent)
}

sealed interface UiEvent {
    data class ImportText(val uri: Uri) : UiEvent
    data class ConfirmChapters(val bookId: String, val chapters: List<Chapter>) : UiEvent
    data class StartProduction(val request: ProductionRequest) : UiEvent
    data class DecideOnFailure(val taskId: String, val choice: FailureChoice) : UiEvent
    data class PlayProduct(val productId: String) : UiEvent
    data object WorkBuddyLoginQr : UiEvent
    data class WorkBuddyLoginSms(val phone: String) : UiEvent
    // ...
}
```

规则：Composable 只发 `UiEvent`、只收集 `StateFlow`；错误文案由 ViewModel 产出中文UiMsg，不在 Composable 里 `Toast.makeText`。

### 3.3 ② WorkBuddy 网关（由 t2 实现，t6 消费）

```kotlin
interface WorkBuddyGateway {
    val accounts: StateFlow<List<WorkBuddyAccount>>
    val activeAccount: StateFlow<WorkBuddyAccount?>
    val balance: StateFlow<Balance?>
    val selectionPolicy: StateFlow<AccountSelectionPolicy>

    suspend fun loginByQr(onQrReady: (qrUrl: String) -> Unit): LoginResult
    suspend fun loginBySms(phone: String, requestCode: suspend () -> String): LoginResult
    suspend fun switchAccount(accountId: String)
    suspend fun refreshBalance(accountId: String? = null): Balance
    suspend fun setModel(region: WorkBuddyRegion, model: String)
    suspend fun signOut(accountId: String)

    /** AI 编排唯一入口；额度只走这里 */
    suspend fun arrange(messages: List<AiMessage>, schema: JsonSchema): ArrangementResponse

    sealed interface ArrangementResponse {
        data class Ok(val json: String, val tokensUsed: Int) : ArrangementResponse
        data class BalanceExhausted(val accountId: String) : ArrangementResponse
        data class AuthExpired(val accountId: String) : ArrangementResponse
        data class Failed(val error: WorkBuddyError) : ArrangementResponse
    }
}
```

- `BalanceExhausted` → t6 必须停止制作、发 `UiEvent` 弹窗；不得换账号、不得用本地 LLM 兜底。
- `AuthExpired` → 可切到同区另一可用账号（AUTO_FAILOVER），最多切完账号池；切完仍失败则停下问用户。
- 登录方式：扫码 + 手机号验证码**都要**；验证码输入交 UI，网关只接受 `requestCode()` 回调。
- 外部上游（消费约定）：`/chat/completions` OpenAI 兼容形态；baseUrl/model 按区配置，凭据不落明文。

### 3.4 ② TTS 网关（由 t3 实现，t6 消费）

```kotlin
interface TtsGateway {
    val cost: StateFlow<CostStats>
    suspend fun synthesize(request: SynthRequest): TtsAudio
    suspend fun listVoices(configId: String): List<Voice>
    suspend fun testConnection(configId: String): ConnectionTestResult
    suspend fun estimateCost(request: SynthRequest): CostEstimate
}

data class SynthRequest(
    val configId: String,
    val voiceId: String,
    val text: String,                       // 必须是 SourceSegment.text，禁止改写
    val params: TtsParams,                  // speed/volume/emotion/format/sampleRate
    val cacheKey: String? = null,           // 空则由网关按内容生成
    val failoverConfigIds: List<String> = emptyList(),
    val retry: RetryPolicy = RetryPolicy.DEFAULT,
)

data class RetryPolicy(
    val maxAttempts: Int = 3,
    val initialBackoffMs: Long = 500,
    val maxBackoffMs: Long = 8_000,
    val jitter: Boolean = true,
)
```

**必须保持的语义**
- `TtsEngine` 是唯一实现点；故障转移按 `failoverConfigIds` 顺序；指数退避有上限；失败最终抛 `TtsError`。
- cacheKey = `hash(providerId + configId + voiceId + model + text + format + sampleRate + 关键 params)`；缓存开关/上限来自 production defaults。
- 并发闸门保持「动态上限 + 取消响应」（可用 `Semaphore`）；`runBlocking` 只允许在同步第三方边界并就近注释。
- 新增厂商只改 `tts/providers` + `ProviderRegistry`，不改 core 契约；`CustomHttpProvider` 由 `CustomEndpointConfig(urlTemplate, bodyTemplate, responsePath, headers)` 驱动。
- 旧系统 TTS / 本地 HTTP 服务删除后，不存在第三条合成入口。

### 3.5 ② AI 编排引擎（由 t6 实现）

```kotlin
interface ArrangementEngine {
    suspend fun arrange(
        chapter: Chapter,
        segments: List<SourceSegment>,
        config: ArrangementConfig,
        workBuddy: WorkBuddyGateway,
    ): ArrangementOutcome
    fun validate(plan: ArrangementPlan, chapter: Chapter, segments: List<SourceSegment>): ValidationResult
}

data class ArrangementConfig(
    val mode: NarrationMode,
    val narratorVoice: VoiceRef?,
    val roleBindings: Map<String, VoiceRef>,  // 角色名 -> 音色
    val soundEffectIds: List<String>,         // 允许挑选的音效池 id（默认全池）
    val promptOverride: String? = null,
    val chunkSize: Int = 1800,
)

sealed interface ArrangementOutcome {
    data class Ok(val plan: ArrangementPlan) : ArrangementOutcome
    data class NeedsUser(val reason: String) : ArrangementOutcome   // 余额/解析失败/校验失败
}
```

- AI 输入只给 `segmentIndex + 原文切片 + 相邻段索引` 与音效池 `id/name/aiHint`；**不给 BGM、不给改写指令字段**。
- 输出严格 JSON schema（§2.5）；解析失败 → `NeedsUser`，不重试到成功为止。
- 制作途中不预览；计划生成完直接进入合成。

### 3.6 ② 制作队列 / 成品库 / 播放器

```kotlin
interface ProductionController {
    val progress: StateFlow<ProductionProgress>
    val pendingFailures: StateFlow<ProductionFailure?>
    fun enqueue(requests: List<ProductionRequest>)
    fun pause(); fun resume(); fun cancel(taskId: String); fun reorder(taskIds: List<String>)
    suspend fun decide(taskId: String, choice: FailureChoice)
}

data class ProductionProgress(
    val taskId: String = "",
    val isRunning: Boolean = false,
    val stage: Stage = Stage.IDLE,
    val chapterIndex: Int = 0, val chapterTotal: Int = 0,
    val segmentIndex: Int = 0, val segmentTotal: Int = 0,
    val quotaTokensUsed: Int = 0, val etaMs: Long? = null,
    val detail: String = "",
) { companion object { val IDLE = ProductionProgress() } }

enum class Stage { IDLE, ARRANGING, SYNTHESIZING, MIXING, SAVING, DONE, FAILED }

data class ProductionFailure(
    val taskId: String, val chapterId: String, val segmentIndex: Int,
    val error: TtsError, val choices: List<FailureChoice>,
)

enum class FailureChoice { RETRY_SEGMENT, REPLACE_VOICE, SKIP_CHAPTER, CANCEL_TASK }

interface PlaybackFacade {
    val snapshot: StateFlow<PlaybackSnapshot>
    fun play(productId: String); fun playPause(); fun next(); fun prev()
    fun seek(ms: Long); fun setSpeed(speed: Float); fun skip(deltaMs: Long)
    fun setSleepTimer(seconds: Int); fun setAbLoop(aMs: Long?, bMs: Long?)
    fun addBookmark(positionMs: Long); fun toggleFavorite(productId: String)
}
```

规则：单任务顺序执行；暂停/取消/调序可用；进度必须给「第几章第几段 / 已用额度 / 预计剩余」；失败状态显式 `Stage.FAILED` + `pendingFailures`，**禁止用字符串 `stage.contains(...)` 推断运行状态**（沿用 REFACTOR_PLAN 教训）。

### 3.7 错误契约

- 领域错误统一 `TtsError` sealed 家族；新增厂商错误必须映射到既有子类，新增子类需同步 `toUserMessage()`。
- `WorkBuddyError` / `ProductionError` 是独立 sealed 家族，不混进 `TtsError`。
- 所有对外 UI 错误经 `UiMsg(error=true)`，中文、简短、可操作；底层 `e.message` 只可附加。
- 取消是正常路径：`CancellationException` 重抛，不弹失败、不计入错误统计。

---

## 4. 写权限划分

### 4.1 总表（路径均相对 `ai-tts-hub/`）

| 成员 | 允许写（且仅这些） | 明确禁止写 | 前置只读依赖 |
|---|---|---|---|
| **architect (t1)** | `docs/V2_ARCHITECTURE.md` | 全部源码、其他文档 | 全项目 |
| **workbuddy-eng (t2)** | `app/src/main/java/com/yg/aitthub/workbuddy/**`；`app/src/main/java/com/yg/aitthub/ui/screens/WorkBuddyScreen.kt`（仅本页）；`workbuddy/**/build` 无 | `App.kt`、`data/model/Models.kt`、`data/repo/**`、`tts/**`、`production/**`、`ui/screens` 其他页、`build.gradle.kts`、`AndroidManifest.xml` | `data/model` 值类型；自己定义的 `CredentialStore` 接口（t4 适配） |
| **tts-adapter (t3)** | `tts/core/**`、`tts/providers/**`、`tts/TtsEngine.kt`、`tts/ProviderRegistry.kt`、`tts/llm/**`（可删）；**删除** `server/**`、`tts/AiTtsEngineService.kt`；`app/build.gradle.kts`（仅移除 nanohttpd 行）；`AndroidManifest.xml`（仅移除旧 service/receiver/intent-filter） | `data/**`、`workbuddy/**`、`production/**`、`ui/**`、`App.kt` 其他部分 | `data/model` 值类型、`data/secure` 接口 |
| **data-eng (t4)** | `data/model/**`、`data/repo/**`、`data/io/**`、`data/db/**`、`data/secure/**`、`util/**` | `tts/**`、`workbuddy/**`、`production/**`、`library/**`、`playback/**`、`ui/**`、`App.kt`、构建文件 | `tts/core` 值类型 |
| **ui-system (t5)** | `ui/theme/**`、`ui/components/**` | `ui/screens/**`、`ui/MainActivity.kt`、`ui/MainViewModel.kt`、任何非 UI 包 | `data/model` 纯值类型（只读） |
| **audio-pipeline (t6)** | 新建 `production/**`（含 `production/model/**` 编排指令类型）、`library/**`、`playback/**`；**删除** `tts/dialogue/**`（迁移完成后）；`audio/**` 中与播放/混音相关文件（见 §4.2 规则 2：不直接写 `data/model/**`） | `data/model/**`、`workbuddy/**`、`tts/providers/**`、`tts/core/**`、`tts/TtsEngine.kt`、`data/repo/**`、`data/io/**`、`ui/**`、`App.kt`、构建文件 | t2/t3/t4 的全部契约接口 |
| **ui-screens (t7)** | `ui/screens/**`、`ui/MainActivity.kt`、`ui/MainViewModel.kt`；`AndroidManifest.xml`（仅 Activity/主题相关，不与 t3 的删除项冲突） | `ui/theme/**`、`ui/components/**`（只读消费）、所有非 UI 包、`App.kt`、构建文件 | t5 组件签名、t6 门面 |
| **integrator (t8)** | **不改源码**；可写 `docs/V2_INTEGRATION_REPORT.md` | 全部 `app/src/**`、构建文件 | 全部 |

### 4.2 共享文件规则

1. `App.kt`：**全局冻结**（A10）。若确需注册，由 captain 在 t8 后统一处理。
2. `data/model/**`：t4 拥有。为避免串行阻塞，t6 需要的编排指令类型先定义在 `production/model/**`（t6 自有包），**不直接写 `data/model`**；若后续需统一迁回 `data/model`，由 t4 执行并 mail 通知 t6 与 captain，t4 不得删除 t6 仍在引用的符号。t4 在 `data/model/**` 内新增的领域类型（Book/Chapter/FinishedProduct 等）为权威定义，t6 只读引用、不重复定义。
3. `AndroidManifest.xml`：t3 只删旧服务相关节点；t7 只改 Activity/主题相关节点；两者改动区域不重叠，谁先改谁在交接中列出行号。
4. `app/build.gradle.kts`：只有 t3 可改（删 nanohttpd），且**仅此一行**；其他成员只读。
5. 每个成员完成时必须 mail captain 一份「新增/改名符号清单 + 修改路径清单」，供 t8 静态核对。

### 4.3 交接清单（每成员的交付物）

| 成员 | 必须交付的符号 / 证据 |
|---|---|
| t2 | `WorkBuddyGateway`、`WorkBuddyAccount`、`Balance`、`CredentialStore` 接口、双区登录与余额刷新实现路径 |
| t3 | `TtsGateway` 实现入口、新增 provider id 列表、`CustomEndpointConfig`、旧服务删除清单、Manifest/build.gradle 的 diff |
| t4 | `AppState.version=2`、v1→v2 迁移函数、`Book`/`Chapter`/`MusicTrack`/`SoundEffect`/`FinishedProduct` 最终定义、音频格式/采样率枚举 |
| t5 | 三套风格令牌、`PlayerScrubber` 等新组件签名、`Motion` 令牌表 |
| t6 | `ArrangementEngine`/`ArrangementValidator`、`ProductionController`、`LibraryFacade`、`PlaybackFacade`、WAV/混音常量、失败处理状态机 |
| t7 | 5 tab 路由表、`UiState`/`UiEvent` 最终定义、所有 Screen 到门面的调用点 |
| t8 | `docs/V2_INTEGRATION_REPORT.md`：逐条核对 §6 |

---

## 5. 迁移顺序

### 5.1 阶段划分（严格按依赖）

```
阶段 0  t1 架构契约（本文）                         【完成】
   │
阶段 1  ┌── t2 WorkBuddy 内置化  ──┐
        ├── t3 TTS 扩展 + 删旧服务 ─┤  四个任务互不依赖，可并行
        ├── t4 数据层 v2 + 导入     ─┤
        └── t5 UI 设计系统          ─┘
   │
阶段 2  t6 有声书制作引擎（依赖 t2+t3+t4）
   │
阶段 3  t7 UI 页面与导航（依赖 t5+t6）
   │
阶段 4  t8 全量集成校验（依赖 t3+t4+t6+t7）
```

**为什么 t5 与 t2/t3/t4 并行**：设计系统只依赖值类型，不依赖业务接口；t7 会同时消费 t5 与 t6，故放在阶段 3。

### 5.2 每阶段完成判据

| 阶段 | 完成判据 |
|---|---|
| 1 / t2 | 双区登录（扫码+短信）均可走通；账号池/余额 StateFlow 可用；`arrange()` 能返回严格 JSON；余额耗尽返回 `BalanceExhausted` |
| 1 / t3 | 新增 6 家 provider + `CustomHttpProvider` 注册；故障转移/退避/缓存/成本统计保留；`server/**`、`AiTtsEngineService.kt`、nanohttpd、Manifest 旧入口全部消失；编译无残留 import |
| 1 / t4 | `AppState v2` 可读写；v1 样例能迁移且音频/成品不丢；章节识别支持卷→章；8 种导入格式与编码探测可用；密钥仍只在 secure |
| 1 / t5 | 三套风格可切换；组件只从 `Motion` 取动效；`LocalReduceMotion` 语义不变；新增组件签名已 mail t7 |
| 2 / t6 | §2.5 七条不变量全部实现；`ProductionController` 可暂停/取消/调序/断点续做；BGM 由用户配置、音频在合成阶段混入；失败走 `pendingFailures`；成品经 `ProductRepository` 落盘 |
| 3 / t7 | 5 tab 齐备；全局迷你播放条；播放器含 §4 全部增强功能；所有页面只经门面，无直接 IO；无字符串推断运行状态 |
| 4 / t8 | §6 逐条通过并出报告 |

### 5.3 旧功能删除清单（t3 主责，t4/t7 配合）

- 文件：`server/TtsHttpServer.kt`、`server/TtsServerService.kt`、`tts/AiTtsEngineService.kt`、`tts/llm/**`、`tts/dialogue/**`（后者由 t6 迁移后删）。
- 依赖：`org.nanohttpd:nanohttpd:2.3.1` 从 `app/build.gradle.kts` 移除。
- Manifest：系统 TTS `intent-filter`、本地服务声明、相关权限（`ACCESS_LOCAL_NETWORK` 若仅为旧服务）。
- 配置：`ServerConfig` 字段从 `AppState` 移除（t4 迁移）；`ServerScreen.kt` 删除（t7）。
- 保留：`INTERNET` 权限（新 TTS/WorkBuddy 仍需）。

### 5.4 回滚策略

- 每阶段开始前 `git stash` 或分支快照；t8 报告未通过时按阶段回退，不跨阶段回滚。
- `state.json` v1→v2 迁移保留 `.v1.bak`；迁移失败回滚原文件并报 UI 错误，不允许丢数据。
- 成品音频文件永不因元数据迁移而删除；孤儿文件清理只在 integrity check 显式触发。

---

## 6. 验收基线（t8 静态检查清单）

| # | 检查项 | 期望 |
|---|---|---|
| 1 | 底层 import `com.yg.aitthub.ui.*` | 恰好 1 处（Player 前台服务 PendingIntent），无新增 |
| 2 | 合成入口 | 仅 `TtsEngine` 一条；无 Provider 直连、无 HTTP 服务、无系统 TTS |
| 3 | AI 正文隔离 | `ArrangementPlan`/`SegmentInstruction` 无 `text` 字段；strict 解析；合成只取 `SourceSegment.text` |
| 4 | BGM 隔离 | 编排 schema 无 bgm/music 字段；BGM 只来自 `ArrangementConfig`/用户配置 |
| 5 | WorkBuddy 额度单一用途 | `workbuddy.arrange()` 是唯一 AI 出口；TTS 调用不触碰 WorkBuddy 额度 |
| 6 | 失败语义 | 无静默跳过；`Stage.FAILED` + `pendingFailures`；无 `stage.contains(...)` 推断 |
| 7 | AppState | `version=2`；v1→v2 迁移函数存在；导入仍 `ignoreUnknownKeys=true`；AI 解析 strict |
| 8 | 权限/边界 | §4.1 各成员无越界路径；`App.kt` 未被 t2–t7 修改；`build.gradle.kts` 只删 nanohttpd |
| 9 | 构建常量 | `compileSdk/targetSdk=36`、`minSdk=26`、签名 `release.p12` 不变 |
| 10 | 协程 | `runBlocking` 仅在同步边界且就近注释；`CancellationException` 重抛；播放器 scope 成对 cancel |
| 11 | 密钥 | 无日志/异常/导出 JSON 含 Key/Token；密钥只在 `data/secure` |
| 12 | 导航/播放器 | 5 tab 齐备；全局迷你播放条；每章位置记忆；静态检查无未解析引用/重复定义 |

> 本机无本地 JDK/Gradle/ANDROID_HOME，t8 同样以静态检查为主；「未真实编译」必须写入最终报告。

---

> 本文为契约文档。t2–t7 对契约有异议时先 mail captain + architect，不得自行改本文；实现中发现的契约缺口由 architect 以修订版追加，不改已有条目语义。
