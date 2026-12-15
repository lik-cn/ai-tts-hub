package com.yg.aitthub.data.model

import com.yg.aitthub.tts.core.Emotion
import kotlinx.serialization.Serializable

/**
 * V2 编排/音效/音乐/WorkBuddy 的共享值类型。
 *
 * 契约来源：docs/V2_ARCHITECTURE.md §2.5–2.7。
 * 注意：编排指令的核心类型（ArrangementPlan / SegmentInstruction / SymbolPolicy 的
 * AI schema）由 t6 在 production/model 自有包定义；本文件只提供 t4 数据层需要落库、
 * 且 §4.2 规则 2 明确 t4 拥有权威定义的池/账号/配置类型。t6 只读引用，不重复定义。
 */

// ---------------------------------------------------------------------------
// 音效池 / 音乐池（§2.6）
// ---------------------------------------------------------------------------

/** 音效池条目：AI 可从全池挑选，分类只是 UI 整理手段（A5）。 */
@Serializable
data class SoundEffectV2(
    val id: String,
    val name: String,
    val category: String = "未分类",
    val uri: String,
    val durationMs: Long = 0,
    val sizeBytes: Long = 0,
    val tags: List<String> = emptyList(),
    /** 告诉 AI 适合什么场景；不限制分类 */
    val aiHint: String = "",
    /** local | multitts_zip */
    val importedFrom: String = "local",
    val createdAt: Long = System.currentTimeMillis(),
)

/** 音乐池条目：只有播放参数，不设 aiHint（§3 规格）。 */
@Serializable
data class MusicTrackV2(
    val id: String,
    val title: String,
    val uri: String,
    val category: String = "未分类",
    val durationMs: Long = 0,
    val sizeBytes: Long = 0,
    val mimeType: String = "audio/mpeg",
    /** 0 = 无限 */
    val loopCount: Int = 1,
    val volume: Float = 0.35f,
    val fadeInMs: Int = 1200,
    val fadeOutMs: Int = 1200,
    val addedAt: Long = System.currentTimeMillis(),
)

/** 音乐播放模式。 */
@Serializable
enum class MusicPlayMode(val key: String, val label: String) {
    SEQUENCE("sequence", "顺序"),
    RANDOM("random", "随机"),
    SINGLE("single", "单曲");

    companion object {
        fun fromKey(k: String?): MusicPlayMode = entries.firstOrNull { it.key == k } ?: SEQUENCE
    }
}

/** 音乐池全局配置（从 v1 BgmConfig 迁移）。 */
@Serializable
data class MusicPoolConfig(
    val modeKey: String = MusicPlayMode.SEQUENCE.key,
    val volume: Float = 0.35f,
    val fadeMs: Int = 1200,
    /** 单曲循环次数，0 = 无限 */
    val repeatCount: Int = 0,
) {
    val mode: MusicPlayMode get() = MusicPlayMode.fromKey(modeKey)
}

// ---------------------------------------------------------------------------
// WorkBuddy 账号 / 额度（§2.7）
// ---------------------------------------------------------------------------

@Serializable
enum class WorkBuddyRegion { CN, GLOBAL }

@Serializable
data class WorkBuddyAccount(
    val id: String,
    val region: WorkBuddyRegion,
    val label: String,
    val phone: String? = null,
    val available: Boolean = true,
    val addedAt: Long = System.currentTimeMillis(),
)

/** 余额：仅用于 AI 编排（A6）。凭据不进 AppState，不导出 JSON。 */
@Serializable
data class Balance(
    val accountId: String,
    val points: Double,
    val currency: String = "积分",
    val fetchedAt: Long = System.currentTimeMillis(),
) {
    val exhausted: Boolean get() = points <= 0.0
}

/** 账号选择策略：AUTO_FAILOVER 仅在账号失效时切，余额耗尽不切（A7）。 */
@Serializable
enum class AccountSelectionPolicy { MANUAL, AUTO_FAILOVER }

// ---------------------------------------------------------------------------
// 制作默认配置 / 角色绑定（v1 ServerConfig 迁移目标）
// ---------------------------------------------------------------------------

/**
 * 制作默认参数：由 v1 ServerConfig 的并发/缓存/切片字段迁移而来（§2.8）。
 * 服务相关字段（端口/监听/开机自启）已随旧 HTTP 服务一并删除（A1）。
 */
@Serializable
data class ProductionDefaults(
    val maxConcurrent: Int = 1,
    val cacheEnabled: Boolean = true,
    val cacheMaxMb: Int = 256,
    val chunkSize: Int = 1800,
    val maxRetries: Int = 3,
    val backgroundProduction: Boolean = false,
)

/** 角色绑定：角色名 → 音色引用，按书分组。 */
@Serializable
data class RoleBinding(
    val name: String,
    val configId: String,
    val voiceId: String,
    val isNarrator: Boolean = false,
)

/** 按书分组的角色绑定池（由 v1 RolePool 迁移）。 */
@Serializable
data class RoleBindingPool(
    val id: String,
    val bookId: String,
    val name: String,
    val narrator: RoleBinding? = null,
    val roles: List<RoleBinding> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

// ---------------------------------------------------------------------------
// 编排引用的音色引用（t6 ArrangementConfig 消费）
// ---------------------------------------------------------------------------

/** 音色引用：只存引用键，不携带正文。 */
@Serializable
data class VoiceRef(
    val configId: String,
    val voiceId: String,
    val label: String = "",
)

/** 生成的成品文件格式/采样率配置。 */
@Serializable
data class AudioOutputConfig(
    val formatKey: String = AudioFormat.WAV.key,
    val sampleRateHz: Int = SampleRate.HZ_24000.hz,
) {
    val format: AudioFormat get() = AudioFormat.fromKey(formatKey)
    val sampleRate: SampleRate get() = SampleRate.fromHz(sampleRateHz)
}

/** 情绪工具：供数据层试算/词典提示复用，不重复定义 Emotion。 */
fun allEmotionKeys(): List<String> = Emotion.entries.map { it.key }
