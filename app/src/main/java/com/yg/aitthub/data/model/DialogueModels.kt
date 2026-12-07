package com.yg.aitthub.data.model

import kotlinx.serialization.Serializable


/**
 * AI 改写服务配置（OpenAI 兼容）。
 *
 * 刻意不绑定某一家：WorkBuddy、DeepSeek、通义、Kimi 都能填，
 * 只要提供 /chat/completions 形态的接口。
 */
@Serializable
data class LlmConfig(
    val baseUrl: String = "https://api.deepseek.com/v1",
    val model: String = "deepseek-chat",
    /** 生成温度，对话脚本建议 0.7-0.9 */
    val temperature: Float = 0.8f,
    /** 单次输出上限，长文本分片后每片不需要太大 */
    val maxTokens: Int = 2048,
)

/** 生成进度，用于 UI 展示。 */
data class DialogueProgress(
    val stage: String,
    val current: Int = 0,
    val total: Int = 0,
    val detail: String = "",
) {
    val fraction: Float
        get() = if (total <= 0) 0f else (current.toFloat() / total).coerceIn(0f, 1f)
}


/**
 * 多人对话里的一个说话人。
 *
 * 用户只需要提供「名称」和「音色」，
 * 该角色说什么、怎么说，全部由 AI 根据内容决定。
 */
@Serializable
data class DialogueSpeaker(
    /** 说话人名称，如「旁白」「诸葛亮」「小明」，中英文长名都支持 */
    val name: String,
    /** 绑定的 API 配置 id */
    val configId: String,
    /** 绑定的音色 id */
    val voiceId: String,
    /** 是否旁白。旁白唯一，由 UI 保证 */
    val isNarrator: Boolean = false,
)

/**
 * 对话播讲项目。
 *
 * 支持两种模式：
 * - 双人模式（旧项目兼容）：voiceA/voiceB 有值
 * - 多人模式（新）：旁白 + N 个角色，speakers 有值
 */
@Serializable
data class DialogueProject(
    val id: String,
    val title: String,
    /** 原始文本 */
    val sourceText: String,

    // ---- 多人模式（新）----
    /** 说话人列表：含唯一的旁白 + N 个角色。空表示旧双人模式 */
    val speakers: List<DialogueSpeaker> = emptyList(),

    // ---- 双人模式（旧项目兼容）----
    val voiceAConfigId: String = "",
    val voiceAVoiceId: String = "",
    val voiceBConfigId: String = "",
    val voiceBVoiceId: String = "",

    /** 分片大小（字符数），默认 1800 */
    val chunkSize: Int = 1800,
    /** 是否让 AI 根据内容自动选择情绪 */
    val autoEmotion: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
) {
    /** 是否为多人模式 */
    val isMulti: Boolean get() = speakers.isNotEmpty()

    /** 旁白（多人模式） */
    fun narrator(): DialogueSpeaker? = speakers.firstOrNull { it.isNarrator }

    /** 按名称查说话人 */
    fun speakerByName(name: String): DialogueSpeaker? =
        speakers.firstOrNull { it.name == name }
}

/** 对话脚本里的一句台词。 */
@Serializable
data class DialogueLine(
    /** 说话人名称。双人模式为 "A"/"B"；多人模式为角色名或「旁白」 */
    val speaker: String,
    val text: String,
    /** AI 根据内容判断的情绪（Emotion.key） */
    val emotionKey: String? = null,
    /** AI 分配的音效名称（来自音效库） */
    val soundEffect: String? = null,
    /** 音效时机：sync=与台词同时，before=提前 400ms */
    val soundTiming: String = "sync",
)
