package com.yg.aitthub.tts

import android.speech.tts.SynthesisCallback
import android.speech.tts.SynthesisRequest
import android.speech.tts.TextToSpeech
import android.speech.tts.TextToSpeechService
import com.yg.aitthub.App
import com.yg.aitthub.data.model.ApiConfig
import com.yg.aitthub.data.model.VoiceRecord
import com.yg.aitthub.tts.core.TtsError
import kotlinx.coroutines.runBlocking

/**
 * 系统 TTS 引擎实现 —— 这是让「阅读」等 App 能识别到本软件的关键。
 *
 * Android 的 TTS 引擎必须继承 TextToSpeechService，并在 Manifest 里
 * 声明 android.intent.action.TTS_SERVICE。阅读（Legado）在
 * 「朗读 → 系统语音引擎」里就能看到本 App。
 *
 * 工作方式：
 * 1. 系统或阅读调用 onSynthesizeText
 * 2. 取当前激活的 API 配置 + 音色 + 参数
 * 3. 调真实 TTS API 拿音频字节
 * 4. 通过 SynthesisCallback 把 PCM/WAV 交回系统播放
 *
 * 注意：系统 TTS 引擎要求 16bit PCM 单声道，多数厂商返回 mp3，
 * 这里需要判断格式。当前实现对 wav/pcm 直接透传，mp3 会尝试解码。
 */
class AiTtsEngineService : TextToSpeechService() {

    private val app: App get() = application as App

    override fun onCreate() {
        super.onCreate()
    }

    override fun onIsLanguageAvailable(lang: String?, country: String?, variant: String?): Int {
        // 中文优先，其他语言也接受（多数 AI TTS 支持多语种）
        return when (lang?.lowercase()) {
            "zh", "cmn" -> TextToSpeech.LANG_COUNTRY_AVAILABLE
            "en", "ja", "ko", "fr", "de", "es", "ru" -> TextToSpeech.LANG_AVAILABLE
            else -> TextToSpeech.LANG_NOT_SUPPORTED
        }
    }

    override fun onLoadLanguage(lang: String?, country: String?, variant: String?): Int {
        return onIsLanguageAvailable(lang, country, variant)
    }

    override fun onGetLanguage(): Array<String> {
        return arrayOf("zho", "CHN", "")
    }

    override fun onGetVoices(): List<android.speech.tts.Voice> {
        // 把用户配置的音色暴露给系统，这样阅读的「音色选择」里能看到
        val st = app.repo.stateSnapshot()
        val config = st.configs.firstOrNull { it.id == st.active.configId }
            ?: st.configs.firstOrNull()
            ?: return emptyList()

        val voices = st.voices.filter { it.configId == config.id }
        if (voices.isEmpty()) return emptyList()

        return voices.mapNotNull { v ->
            runCatching {
                android.speech.tts.Voice(
                    v.voiceId,
                    java.util.Locale.forLanguageTag("zh-CN"),
                    400, // quality
                    300, // latency
                    false, // requiresNetwork
                    emptySet(),
                )
            }.getOrNull()
        }
    }

    override fun onGetDefaultVoiceNameFor(lang: String?, country: String?, variant: String?): String? {
        val st = app.repo.stateSnapshot()
        val config = st.configs.firstOrNull { it.id == st.active.configId } ?: return null
        return st.voices.firstOrNull {
            it.configId == config.id && it.voiceId == st.active.voiceId
        }?.voiceId ?: st.voices.firstOrNull { it.configId == config.id }?.voiceId
    }

    override fun onLoadVoice(voiceName: String?): Int {
        // 用户在系统里选了某个音色，切换过去
        if (voiceName.isNullOrBlank()) return TextToSpeech.ERROR
        val st = app.repo.stateSnapshot()
        val config = st.configs.firstOrNull { it.id == st.active.configId }
            ?: st.configs.firstOrNull()
            ?: return TextToSpeech.ERROR
        val voice = st.voices.firstOrNull {
            it.configId == config.id && it.voiceId == voiceName
        } ?: return TextToSpeech.ERROR

        selectedVoiceName = voiceName
        // onLoadVoice 是系统 TextToSpeechService 的同步回调，签名不可挂 suspend；
        // 这里只做一次本地配置落盘，用 runBlocking 桥接以保证选择状态立即生效。
        runBlocking {
            runCatching { app.repo.setActive(config.id, voice.voiceId) }
        }
        return TextToSpeech.SUCCESS
    }

    override fun onStop() {
        // 合成是同步阻塞的，这里只能标记；实际中断由调用方取消
        stopped = true
    }

    @Volatile
    private var stopped = false

    /** 系统通过 onLoadVoice 选中的音色名 */
    @Volatile
    private var selectedVoiceName: String? = null

    /**
     * 核心：系统请求合成一段文本。
     *
     * SynthesisCallback 协议：
     * - start(sampleRate, audioFormat, channelCount)
     * - audioAvailable(buffer, offset, length) 可多次
     * - done()
     * 失败则 error()
     */
    override fun onSynthesizeText(request: SynthesisRequest?, callback: SynthesisCallback?) {
        if (request == null || callback == null) return
        stopped = false

        val text = request.text?.trim().orEmpty()
        if (text.isEmpty()) {
            callback.error()
            return
        }

        val st = app.repo.stateSnapshot()
        val config: ApiConfig = st.configs.firstOrNull { it.id == st.active.configId && it.enabled }
            ?: st.configs.firstOrNull { it.enabled }
            ?: run {
                callback.error()
                return
            }

        // 优先用系统指定的音色（onLoadVoice 设置的），否则用 App 内选中的
        val voiceName = selectedVoiceName
        val voice: VoiceRecord = (voiceName?.let { vn ->
            st.voices.firstOrNull { it.configId == config.id && it.voiceId == vn }
        } ?: st.voices.firstOrNull {
            it.configId == config.id && it.voiceId == st.active.voiceId
        } ?: st.voices.firstOrNull { it.configId == config.id }) ?: run {
            callback.error()
            return
        }

        val saved = app.repo.settingsFor(config.id, voice.voiceId)
        val params = app.engine.paramsOf(config, voice, saved)

        // 系统传入的语速（0-200，100 为正常），映射到倍率
        val systemRate = request.speechRate ?: 100
        val rateScale = (systemRate / 100f).coerceIn(0.25f, 4f)
        val caps = app.engine.providerOf(config).capabilities
        val finalParams = if (caps.speed) {
            params.copy(speed = (params.speed * rateScale).coerceIn(caps.speedRange.start, caps.speedRange.endInclusive))
        } else params

        val audio = try {
            // onSynthesizeText 是系统同步回调，不能在签名上加 suspend；
            // runBlocking 是把协程合成桥接到该回调边界所必需，引擎内部已有并发闸门。
            runBlocking {
                app.engine.synthesize(config, voice, finalParams, text, useCache = true)
            }
        } catch (e: TtsError) {
            callback.error()
            return
        } catch (e: Exception) {
            callback.error()
            return
        }

        if (stopped) {
            callback.error()
            return
        }

        try {
            // 尝试解析为 PCM 交给系统；WAV 跳过 44 字节头
            val pcm = toPcm16(audio.bytes, audio.mimeType)
            if (pcm == null) {
                callback.error()
                return
            }
            val sampleRate = detectSampleRate(audio.bytes, audio.mimeType)
            callback.start(sampleRate, android.media.AudioFormat.ENCODING_PCM_16BIT, 1)
            var offset = 0
            val chunk = 8192
            while (offset < pcm.size) {
                if (stopped) {
                    callback.error()
                    return
                }
                val len = minOf(chunk, pcm.size - offset)
                val ok = callback.audioAvailable(pcm, offset, len)
                if (ok != TextToSpeech.SUCCESS) {
                    callback.error()
                    return
                }
                offset += len
            }
            callback.done()
        } catch (e: Exception) {
            callback.error()
        }
    }

    /**
     * 把厂商返回的音频转成 16bit PCM。
     *
     * 目前支持：
     * - audio/wav / audio/pcm：直接取（WAV 去掉 44 字节头）
     * - audio/mpeg (mp3)：系统 TTS 不接受 mp3，需要解码
     *
     * 简化策略：优先请求厂商返回 wav/pcm（各 Provider 的 extras 里可配 format），
     * 拿到 mp3 时返回 null 让系统走失败分支（阅读会显示错误，用户可改配置）。
     */
    private fun toPcm16(bytes: ByteArray, mime: String): ByteArray? {
        return when {
            mime.contains("wav", true) -> {
                // 找 "data" chunk 起点
                val idx = findDataChunk(bytes)
                if (idx > 0 && idx < bytes.size) bytes.copyOfRange(idx, bytes.size) else null
            }
            mime.contains("pcm", true) -> bytes
            else -> null // mp3 等需要解码，暂不支持
        }
    }

    /** 在 WAV 里定位 data chunk 的起始偏移 */
    private fun findDataChunk(b: ByteArray): Int {
        if (b.size < 44) return -1
        var i = 12
        while (i + 8 <= b.size) {
            val id = String(b, i, 4, Charsets.US_ASCII)
            val size = ((b[i + 4].toInt() and 0xFF)) or
                    ((b[i + 5].toInt() and 0xFF) shl 8) or
                    ((b[i + 6].toInt() and 0xFF) shl 16) or
                    ((b[i + 7].toInt() and 0xFF) shl 24)
            if (id == "data") return i + 8
            i += 8 + size
            if (size <= 0) break
        }
        return 44
    }

    /** 从 WAV 头读采样率，读不到用 24000 */
    private fun detectSampleRate(b: ByteArray, mime: String): Int {
        if (!mime.contains("wav", true) || b.size < 28) return 24000
        return runCatching {
            ((b[24].toInt() and 0xFF)) or
                    ((b[25].toInt() and 0xFF) shl 8) or
                    ((b[26].toInt() and 0xFF) shl 16) or
                    ((b[27].toInt() and 0xFF) shl 24)
        }.getOrDefault(24000).let { if (it in 8000..48000) it else 24000 }
    }
}
