package com.yg.aitthub.tts.core

/**
 * 厂商能力声明。
 *
 * 原则：能力必须显式声明，UI 依据它决定显示/隐藏控件，
 * 不支持的能力绝不向下游 API 传递参数（需求 3、4、5 条硬约束）。
 */
data class ProviderCapabilities(
    /** 是否支持自动拉取音色列表；false 时走手动填写 Voice ID */
    val voiceList: Boolean = false,
    /** 情绪控制：null = 完全不支持；非空 = 支持的具体情绪集合 */
    val emotions: List<Emotion>? = null,
    /** 是否支持情绪强度（0f..1f） */
    val emotionIntensity: Boolean = false,
    /** 是否支持语速 */
    val speed: Boolean = false,
    /** 语速取值范围（倍率），用于滑块映射 */
    val speedRange: ClosedFloatingPointRange<Float> = 0.5f..2.0f,
    /** 是否支持音调 */
    val pitch: Boolean = false,
    val pitchRange: ClosedFloatingPointRange<Float> = 0.5f..2.0f,
    /** 是否支持音量 */
    val volume: Boolean = false,
    val volumeRange: ClosedFloatingPointRange<Float> = 0f..1f,
    /** 是否支持自然语言风格指令（如 OpenAI instructions / MiMo user 消息） */
    val instructions: Boolean = false,
    /** 支持的自定义参数提示，用于「其他厂商特有参数」扩展面板 */
    val extraParamHints: List<String> = emptyList(),
    /** 合成结果是否可能以 URL 形式返回（需要二次下载） */
    val returnsUrl: Boolean = false,
    /** 是否需要 API Key。MultiTTS 转发器等本地引擎不需要 */
    val needsApiKey: Boolean = true,
)

/**
 * 情绪枚举。key 为写入 API 的值，label 为中文展示。
 * 注意：不同厂商的情绪取值不同，Provider 内部自行映射 key。
 */
enum class Emotion(val key: String, val label: String) {
    NEUTRAL("neutral", "自然"),
    HAPPY("happy", "开心"),
    SAD("sad", "悲伤"),
    ANGRY("angry", "愤怒"),
    FEAR("fear", "恐惧"),
    SURPRISE("surprise", "惊讶"),
    EXCITED("excited", "兴奋"),
    GENTLE("gentle", "温柔"),
    SERIOUS("serious", "严肃"),
    WHISPER("whisper", "耳语");

    companion object {
        fun fromKey(k: String?): Emotion? = entries.firstOrNull { it.key == k }

        /** 从中文标签反查，用于解析 AI 输出的 [开心] 这类标记 */
        fun fromKeyCn(label: String?): Emotion? {
            if (label.isNullOrBlank()) return null
            val t = label.trim()
            return entries.firstOrNull { it.label == t || it.key.equals(t, true) }
        }

        /** 供提示词使用的可选情绪清单 */
        fun promptList(): String = entries.joinToString("、") { it.label }
    }
}

/**
 * 合成参数。全部为「已解析后的实际值」，不是 UI 原始值。
 * Provider 只应读取自己 capabilities 声明支持过的字段。
 */
data class TtsParams(
    val voiceId: String,
    val speed: Float = 1.0f,
    val pitch: Float = 1.0f,
    val volume: Float = 0.5f,
    val emotion: Emotion? = null,
    val emotionIntensity: Float? = null,
    /** 自然语言风格指令，如「语速偏快、语气轻松」 */
    val instructions: String? = null,
    /** 厂商特有参数，原样透传（JSON 值） */
    val extras: Map<String, String> = emptyMap(),
)

/** 音色。id 为调用 API 时真正要传的值；name 为展示名。 */
data class Voice(
    val id: String,
    val name: String,
    val description: String? = null,
    val language: String? = null,
    val gender: String? = null,
    /** 该音色额外支持的标签，如 ["情绪", "方言"] */
    val tags: List<String> = emptyList(),
    /** 是否为音效（而非人声）。音效进音效库，不显示在音色列表 */
    val isEffect: Boolean = false,
)

/** 合成产物。统一为字节 + MIME，避免下游各自处理 URL / base64 / 裸流三种形态。 */
class TtsAudio(
    val bytes: ByteArray,
    val mimeType: String,
)

/** 统一的合成失败类型，便于 UI 给出可读提示。 */
sealed class TtsError(message: String) : Exception(message) {
    class Network(message: String, cause: Throwable? = null) : TtsError(message)
    class Auth(message: String) : TtsError(message)
    class Quota(message: String) : TtsError(message)
    class BadRequest(message: String) : TtsError(message)
    class Parse(message: String) : TtsError(message)
    class Cancelled : TtsError("已取消")

    /**
     * 统一可读文案。UI 与 server 共用，避免各处自行拼接 e.message。
     * 只做「加前缀」包装，底层 message 仍完整保留便于排错。
     */
    fun toUserMessage(): String = when (this) {
        is Network -> "网络异常：${message.orEmpty()}"
        is Auth -> "鉴权失败：${message.orEmpty()}"
        is Quota -> "额度或频率受限：${message.orEmpty()}"
        is BadRequest -> message.orEmpty()
        is Parse -> "响应异常：${message.orEmpty()}"
        is Cancelled -> "已取消"
    }
}
