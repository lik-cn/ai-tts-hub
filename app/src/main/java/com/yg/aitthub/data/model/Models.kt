package com.yg.aitthub.data.model

import com.yg.aitthub.tts.core.Emotion
import kotlinx.serialization.Serializable

/**
 * 应用视觉风格。
 *
 * 存进 AppState 而不是单独 SP，是为了让导出/导入能带上主题选择。
 * 旧 state.json 没有 themeStyle 字段时，kotlinx.serialization 会走
 * AppState 里该字段的默认值 GLASS，不会让旧文件反序列化失败。
 */
@Serializable
enum class AppThemeStyle {
    GLASS,
    APPLE,
    DARK,
    ;
}

/**
 * 一条 API 配置。
 * 注意：这里不存 API Key，Key 在 EncryptedSharedPreferences 里，按 id 关联。
 */
@Serializable
data class ApiConfig(
    val id: String,
    /** 用户自定义名称，如「我的 Fish 号」 */
    val name: String,
    /** 厂商 id，对应 TtsProvider.id */
    val providerId: String,
    val baseUrl: String,
    val model: String,
    /** 额外请求头，如某些中转站需要的 X-xxx */
    val extraHeaders: Map<String, String> = emptyMap(),
    /** 额外查询参数 */
    val extraQuery: Map<String, String> = emptyMap(),
    val enabled: Boolean = true,
    /** 该 API 下所有音色的全局语速（倍率），支持调语速的音色默认跟随 */
    val globalSpeed: Float = 1.0f,
    val createdAt: Long = System.currentTimeMillis(),
)

/**
 * 音色记录。按 (configId, voiceId) 唯一，不同 API/模型分别管理（需求 2 最后一条）。
 */
@Serializable
data class VoiceRecord(
    val id: String,
    val configId: String,
    val model: String,
    val voiceId: String,
    val name: String,
    val description: String? = null,
    val language: String? = null,
    val gender: String? = null,
    val tags: List<String> = emptyList(),
    /** 是否手动添加（API 无列表能力时的兜底） */
    val manual: Boolean = false,
    val fetchedAt: Long = System.currentTimeMillis(),
)

/**
 * 朗读参数配置。按 (configId, voiceId) 保存默认值，
 * 这样切换音色时能恢复该音色上次调好的情绪/语速（需求 3、4 的「保存默认」）。
 */
@Serializable
data class VoiceSettings(
    val configId: String,
    val voiceId: String,
    val speed: Float = 1.0f,
    /** true = 该音色独立语速，不受全局语速控制 */
    val independentSpeed: Boolean = false,
    val pitch: Float = 1.0f,
    val volume: Float = 0.5f,
    val emotionKey: String? = null,
    val emotionIntensity: Float? = null,
    val instructions: String? = null,
    val extras: Map<String, String> = emptyMap(),
    /** 该音色是否支持情绪（由 Provider 能力决定，落库便于快速判断） */
    val updatedAt: Long = System.currentTimeMillis(),
) {
    fun emotionOrNull(): Emotion? = Emotion.fromKey(emotionKey)
}

/** 当前生效的选择（首页展示用）。 */
@Serializable
data class ActiveSelection(
    val configId: String? = null,
    val voiceId: String? = null,
)

/** 本地服务配置。 */
@Serializable
data class ServerConfig(
    val port: Int = 18080,
    val bindLoopbackOnly: Boolean = true,
    val autoStartOnBoot: Boolean = false,
    /** 并发合成上限，Legado 建议 1 避免触发限流 */
    val maxConcurrent: Int = 1,
    /** 缓存开关（需求 4：避免重复生成造成额外费用） */
    val cacheEnabled: Boolean = true,
    val cacheMaxMb: Int = 256,
)

/** 全部持久化状态，一次性读写，结构简单便于导入导出（需求 3.7）。 */
@Serializable
data class AppState(
    val configs: List<ApiConfig> = emptyList(),
    val voices: List<VoiceRecord> = emptyList(),
    val settings: List<VoiceSettings> = emptyList(),
    val active: ActiveSelection = ActiveSelection(),
    val server: ServerConfig = ServerConfig(),
    /** AI 改写服务（对话播讲用），可选 */
    val llm: LlmConfig = LlmConfig(),
    /** 背景音乐（曲库是其中一个方面） */
    val bgm: com.yg.aitthub.data.model.BgmLibrary =
        com.yg.aitthub.data.model.BgmLibrary(),
    /** 角色池：按书籍分组保存角色设定 */
    val rolePools: List<com.yg.aitthub.data.model.RolePool> = emptyList(),
    /** 音效库 */
    val soundEffects: List<com.yg.aitthub.data.model.SoundEffect> = emptyList(),
    /** 成品音频库（长期保留的合成结果） */
    val products: List<com.yg.aitthub.data.model.FinishedAudio> = emptyList(),
    /** 成品播放器配置 */
    val productPlayer: com.yg.aitthub.data.model.ProductPlayerConfig =
        com.yg.aitthub.data.model.ProductPlayerConfig(),
    /** 当前选中的角色池 id（对话播讲用） */
    val selectedRolePoolId: String? = null,
    /** 音色使用状态（最近使用/收藏） */
    val voiceUsage: com.yg.aitthub.data.model.VoiceUsage =
        com.yg.aitthub.data.model.VoiceUsage(),
    /** 当前视觉风格；旧 state.json 缺字段时自动使用 GLASS */
    val themeStyle: AppThemeStyle = AppThemeStyle.GLASS,
    /** null preserves legacy theme choices until the first explicit Apply. */
    val experience: ExperienceSettings? = null,
    val playerExperience: PlayerExperience = PlayerExperience(),
    val version: Int = 2,

    // ==================== V2 新增字段（§2.8）====================
    // 全部带默认值，旧 state.json 缺字段时自动走默认值；
    // v1→v2 迁移在 ConfigRepository 内完成，保留旧字段不删除。

    /** 书列表（V2 核心） */
    val books: List<Book> = emptyList(),
    /** 章列表（V2 核心） */
    val chapters: List<Chapter> = emptyList(),
    /** 卷列表（卷→章两级） */
    val volumes: List<Volume> = emptyList(),
    /** V2 成品（每章一条），与 v1 products 并存直到迁移完成 */
    val finishedProducts: List<FinishedProduct> = emptyList(),
    /** 音效池 V2（与 v1 soundEffects 并存） */
    val soundPool: List<SoundEffectV2> = emptyList(),
    /** 音乐池 V2（与 v1 bgm 并存） */
    val musicPool: List<MusicTrackV2> = emptyList(),
    /** 音乐池全局配置 */
    val musicPoolConfig: MusicPoolConfig = MusicPoolConfig(),
    /** 制作默认参数（v1 server 的并发/缓存字段迁入） */
    val productionDefaults: ProductionDefaults = ProductionDefaults(),
    /** 制作流程模板 */
    val templates: List<ProductionTemplate> = emptyList(),
    /** 按书分组的角色绑定（v1 rolePools 迁入） */
    val roleBindings: List<RoleBindingPool> = emptyList(),
    /** 回收站 */
    val trash: List<TrashEntry> = emptyList(),
    /** 播放历史 */
    val playHistory: List<PlayHistory> = emptyList(),
    /** 人名/名词词典 */
    val pronunciationDictionaries: List<PronunciationDictionary> = emptyList(),
    /** 特殊符号策略 */
    val symbolPolicy: SymbolPolicy = SymbolPolicy(),
    /** WorkBuddy 账号池（凭据不在这里） */
    val workBuddyAccounts: List<WorkBuddyAccount> = emptyList(),
    /** WorkBuddy 偏好模型（v1 llm.model 迁入） */
    val preferredWorkBuddyModel: String = "",
    /** WorkBuddy 账号选择策略 */
    val accountSelectionPolicy: AccountSelectionPolicy = AccountSelectionPolicy.AUTO_FAILOVER,
    /** 成品输出格式/采样率 */
    val audioOutput: AudioOutputConfig = AudioOutputConfig(),
    /** 回收站保留天数：7 / 30 / 0=永不自动清理 */
    val trashRetainDays: Int = 30,
) {
    /** v1 兼容：version==1 或未迁移的旧文件 */
    val isLegacy: Boolean get() = version < 2
}
