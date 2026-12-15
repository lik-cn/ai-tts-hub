package com.yg.aitthub.tts.core

/**
 * 输出音频格式。厂商不支持某格式时由 Provider 依据 capabilities 回落到
 * 自身默认（通常 mp3），绝不返回占位音频。
 */
enum class AudioFormat(val mime: String, val ext: String) {
    MP3("audio/mpeg", "mp3"),
    WAV("audio/wav", "wav"),
    PCM("audio/pcm", "pcm"),
    OPUS("audio/opus", "opus"),
    AAC("audio/aac", "aac"),
    FLAC("audio/flac", "flac");

    companion object {
        /** 宽松解析：大小写/别名不敏感，无法识别时回落 [fallback]。 */
        fun from(value: String?, fallback: AudioFormat = MP3): AudioFormat {
            if (value.isNullOrBlank()) return fallback
            val v = value.trim().lowercase()
            return entries.firstOrNull { it.name.equals(v, true) || it.ext == v } ?: fallback
        }
    }
}

/** 常见采样率档位。0 = 由厂商决定。 */
object SampleRates {
    const val PROVIDER_DEFAULT = 0
    const val HZ_8000 = 8000
    const val HZ_16000 = 16000
    const val HZ_22050 = 22050
    const val HZ_24000 = 24000
    const val HZ_32000 = 32000
    const val HZ_44100 = 44100
    const val HZ_48000 = 48000

    /** UI 下拉可展示的档位（含「厂商默认」）。 */
    val presets: List<Int> = listOf(
        PROVIDER_DEFAULT, HZ_8000, HZ_16000, HZ_24000,
        HZ_32000, HZ_44100, HZ_48000,
    )
}

/** 一次合成请求的完整输出规格（纯值类型，无 IO）。 */
data class AudioSpec(
    val format: AudioFormat = AudioFormat.MP3,
    val sampleRate: Int = SampleRates.PROVIDER_DEFAULT,
) {
    val formatName: String get() = format.name.lowercase()
}
