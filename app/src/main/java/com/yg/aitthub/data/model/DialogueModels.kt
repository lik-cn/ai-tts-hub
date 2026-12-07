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

/** 对话播讲项目。一次导入 → 一份脚本 → 一条音频。 */
@Serializable
data class DialogueProject(
    val id: String,
    val title: String,
    /** 原始文本 */
    val sourceText: String,
    /** 主持人 A 用的音色（configId + voiceId） */
    val voiceAConfigId: String,
    val voiceAVoiceId: String,
    /** 主持人 B 用的音色 */
    val voiceBConfigId: String,
    val voiceBVoiceId: String,
    /** 分片大小（字符数），默认 1800 */
    val chunkSize: Int = 1800,
    /** 是否让 AI 根据内容自动选择情绪 */
    val autoEmotion: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
)

/** 对话脚本里的一句台词。 */
@Serializable
data class DialogueLine(
    /** "A" 或 "B" */
    val speaker: String,
    val text: String,
    /**
     * AI 根据内容判断的情绪（Emotion.key）。
     * null 表示未指定，合成时用音色默认情绪。
     */
    val emotionKey: String? = null,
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

/** 音色选择对：给对话功能挑两个音色。 */
@Serializable
data class VoicePair(
    val configIdA: String,
    val voiceIdA: String,
    val configIdB: String,
    val voiceIdB: String,
)
