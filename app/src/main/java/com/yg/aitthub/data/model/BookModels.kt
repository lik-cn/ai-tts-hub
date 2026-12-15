package com.yg.aitthub.data.model

import kotlinx.serialization.Serializable

/**
 * V2 数据与文本处理领域模型。
 *
 * 契约来源：docs/V2_ARCHITECTURE.md §2（唯一强约束）。
 * 所有类型都是纯 @Serializable 值类型，无 Android Context / IO / UI 依赖。
 *
 * 原文边界（§2.3）：正文只存在 Chapter.text / SourceSegment.text；
 * 导入清洗只作用于导入副本，用户确认后的文本才成为 Chapter.text；
 * AI 与编排指令层无权写入正文。
 */

// ---------------------------------------------------------------------------
// 书 / 章 / 卷
// ---------------------------------------------------------------------------

/** 书（虚拟专辑）：成品按章粒度归属，书只做逻辑分组。A2 */
@Serializable
data class Book(
    val id: String,
    val title: String,
    val author: String = "",
    val coverUri: String? = null,
    val sourceUri: String? = null,
    /** txt|md|html|epub|pdf|docx|mobi|azw3|clipboard|url|webdav|ocr|share|manual */
    val sourceFormat: String = "txt",
    val chapterCount: Int = 0,
    /** 成品库拖拽排序 */
    val sortOrder: Int = 0,
    val tags: List<String> = emptyList(),
    /** 最近一次制作/播放到的章节，供「继续制作/继续播放」卡片使用 */
    val lastChapterId: String? = null,
    val description: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Serializable
enum class ChapterStatus { PENDING, ARRANGED, SYNTHESIZING, DONE, FAILED }

/** 章：制作输入 = 用户确认后的 text；AI 永不写入。 */
@Serializable
data class Chapter(
    val id: String,
    val bookId: String,
    val title: String,
    /** 卷→章两级：null = 无卷 */
    val volumeTitle: String? = null,
    /**
     * 全局顺序号。卷内顺序由 [orderInVolume] 表达；
     * [order] 永远是全书连续的序号，便于队列与进度显示。
     */
    val order: Int,
    val text: String,
    /** sha256(text)，编排计划绑定用 */
    val sourceHash: String,
    val charCount: Int = text.length,
    /** 跳过指定章节：制作队列直接略过 */
    val skipped: Boolean = false,
    val status: ChapterStatus = ChapterStatus.PENDING,
    /** 卷内序号；-1 = 未显式设置，此时卷内顺序按 [order] 推导 */
    val volumeOrder: Int = -1,
    val updatedAt: Long = System.currentTimeMillis(),
) {
    /** 卷内序号；无卷时等于 [order]。用于 UI 分组展示。 */
    val orderInVolume: Int get() = volumeOrder.takeIf { it >= 0 } ?: order
}

/** 卷：章的两级分组。 */
@Serializable
data class Volume(
    val id: String,
    val bookId: String,
    val title: String,
    val order: Int,
    val createdAt: Long = System.currentTimeMillis(),
)

/** 切分器产物：text 是唯一的合成输入，AI 只能引用 index。 */
@Serializable
data class SourceSegment(
    val index: Int,
    val startOffset: Int,
    val endOffset: Int,
    /** 原文切片，唯一合成输入 */
    val text: String,
)

// ---------------------------------------------------------------------------
// 成品 / 书签 / 播放历史
// ---------------------------------------------------------------------------

@Serializable
enum class NarrationMode(val key: String, val label: String) {
    SINGLE("single", "单人"),
    DUO("duo", "双人"),
    MULTI("multi", "多人");

    companion object {
        fun fromKey(k: String?): NarrationMode = entries.firstOrNull { it.key == k } ?: SINGLE
    }
}

/** 成品：粒度 = 每章一条（A2）。 */
@Serializable
data class FinishedProduct(
    val id: String,
    val bookId: String,
    val chapterId: String,
    val title: String,
    /** filesDir/products/<id>.<ext>，只存文件名 */
    val fileName: String,
    val mimeType: String = "audio/wav",
    val durationMs: Long = 0,
    val sizeBytes: Long = 0,
    val mode: NarrationMode = NarrationMode.SINGLE,
    val providerIds: List<String> = emptyList(),
    val voiceNames: List<String> = emptyList(),
    /** 用户手动指定的 BGM；AI 不选 */
    val bgmTrackId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    /** 每章记忆播放位置 */
    val lastPositionMs: Long = 0,
    val finished: Boolean = false,
    val favorite: Boolean = false,
    val playCount: Int = 0,
    val bookmarks: List<Bookmark> = emptyList(),
    /** 回收站：null = 未删除 */
    val trashedAt: Long? = null,
    /** 智能归类/来源标记，供搜索与筛选 */
    val sourceTag: String = "",
    val textPreview: String = "",
)

@Serializable
data class Bookmark(
    val id: String,
    val positionMs: Long,
    val label: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

/** 播放历史：只记计数/时间，不存全文。 */
@Serializable
data class PlayHistory(
    val productId: String,
    val playedAt: Long = System.currentTimeMillis(),
    val positionMs: Long = 0,
)

// ---------------------------------------------------------------------------
// 回收站 / 模板 / 词典 / 特殊符号 / 统计
// ---------------------------------------------------------------------------

/** 回收站条目：指向已软删的成品（音频文件延迟删除）。 */
@Serializable
data class TrashEntry(
    val id: String,
    val productId: String,
    val productTitle: String,
    val fileName: String,
    val trashedAt: Long = System.currentTimeMillis(),
    /** 到期后由 integrity check 清理；单位天，0 = 永不自动清理 */
    val retainDays: Int = 30,
)

/** 制作流程模板：一键套用演播模式/音色/BGM/音效策略。 */
@Serializable
data class ProductionTemplate(
    val id: String,
    val name: String,
    val mode: NarrationMode = NarrationMode.SINGLE,
    val narratorVoiceKey: String = "",
    val roleVoiceKeys: Map<String, String> = emptyMap(),
    val bgmTrackId: String? = null,
    val soundEffectIds: List<String> = emptyList(),
    val speed: Float = 1.0f,
    val volume: Float = 0.5f,
    val emotionKey: String? = null,
    val chunkSize: Int = 1800,
    val promptOverride: String = "",
    val builtIn: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

/** 人名/名词词典条目：生僻字、人名读音；以指令表达，不改正文。 */
@Serializable
data class PronunciationEntry(
    val id: String,
    /** 词面，如「单于」 */
    val term: String,
    /** 读音/拼音，如「chán yú」 */
    val pronunciation: String,
    /** 备注，如「匈奴首领」 */
    val note: String = "",
    val enabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
data class PronunciationDictionary(
    val id: String,
    val name: String,
    val entries: List<PronunciationEntry> = emptyList(),
    val builtIn: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

/** 特殊符号策略：念/不念/替换为读法，均以指令表达。 */
@Serializable
enum class SymbolAction(val key: String, val label: String) {
    SKIP("skip", "不念"),
    READ_AS("read_as", "读作"),
    KEEP("keep", "保留原样");

    companion object {
        fun fromKey(k: String?): SymbolAction = entries.firstOrNull { it.key == k } ?: SKIP
    }
}

@Serializable
data class SymbolRule(
    val symbol: String,
    val action: SymbolAction = SymbolAction.SKIP,
    /** action=READ_AS 时的读法，如「句号」 */
    val readAs: String = "",
    val enabled: Boolean = true,
)

@Serializable
data class SymbolPolicy(
    val skipSymbols: List<String> = emptyList(),
    /** 引用词典 id，不改正文 */
    val pronunciationDictIds: List<String> = emptyList(),
    val rules: List<SymbolRule> = emptyList(),
)

// ---------------------------------------------------------------------------
// 统计 / 试算
// ---------------------------------------------------------------------------

/** 统计快照：由 state 派生，不单独落盘。 */
@Serializable
data class LibraryStats(
    val totalBooks: Int = 0,
    val totalChapters: Int = 0,
    val totalProducts: Int = 0,
    val totalDurationMs: Long = 0,
    val totalSizeBytes: Long = 0,
    val finishedCount: Int = 0,
    val thisMonthCount: Int = 0,
    val totalPlayCount: Int = 0,
)

/** 试算结果：正式制作前跑一小段看效果+实际消耗。 */
@Serializable
data class TrialEstimate(
    val charCount: Int,
    val segmentCount: Int,
    /** 预计合成时长毫秒 */
    val estimatedDurationMs: Long,
    /** 预计 TTS 费用（与 WorkBuddy 额度隔离） */
    val estimatedTtsCost: Double = 0.0,
    /** 预计 AI 编排 token（走 WorkBuddy 额度） */
    val estimatedArrangeTokens: Int = 0,
    val currency: String = "元",
    val note: String = "",
)

/** 音频格式 / 采样率枚举（§4.3 交付物）。 */
@Serializable
enum class AudioFormat(val key: String, val ext: String, val mime: String) {
    WAV("wav", "wav", "audio/wav"),
    MP3("mp3", "mp3", "audio/mpeg"),
    OPUS("opus", "opus", "audio/opus");

    companion object {
        fun fromKey(k: String?): AudioFormat = entries.firstOrNull { it.key == k } ?: WAV
    }
}

@Serializable
enum class SampleRate(val hz: Int, val label: String) {
    HZ_16000(16000, "16k"),
    HZ_24000(24000, "24k"),
    HZ_48000(48000, "48k");

    companion object {
        fun fromHz(hz: Int): SampleRate = entries.firstOrNull { it.hz == hz } ?: HZ_24000
    }
}
