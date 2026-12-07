package com.yg.aitthub.tts

import com.yg.aitthub.audio.AudioCache
import com.yg.aitthub.data.model.ApiConfig
import com.yg.aitthub.data.model.VoiceRecord
import com.yg.aitthub.data.model.VoiceSettings
import com.yg.aitthub.data.repo.ConfigRepository
import com.yg.aitthub.tts.core.ProviderContext
import com.yg.aitthub.tts.core.TtsAudio
import com.yg.aitthub.tts.core.TtsError
import com.yg.aitthub.tts.core.TtsParams
import com.yg.aitthub.tts.core.Voice

/**
 * 合成门面：把「配置 + 音色 + 参数」解析成 Provider 调用，
 * 统一处理缓存、并发限流、密钥注入。
 *
 * UI、试听页、本地 HTTP 服务全部走这里，保证三条路径行为一致
 * （这正是验收标准要求的「试听确认后，Legado 用同样参数朗读」）。
 */
class TtsEngine(
    private val repo: ConfigRepository,
    private val cache: AudioCache,
) {

    /** 并发上限。初始 4；由 TtsServerService 启动时按 ServerConfig 同步 */
    @Volatile
    private var concurrencyLimit = 4

    fun setConcurrency(n: Int) {
        if (n >= 1) concurrencyLimit = n
    }

    private val mutex = kotlinx.coroutines.sync.Mutex()
    private var active = 0

    /** 可动态调整上限的并发闸门。 */
    private suspend fun <T> withLimit(block: suspend () -> T): T {
        mutex.lock()
        try {
            while (active >= concurrencyLimit) {
                mutex.unlock()
                kotlinx.coroutines.delay(50)
                mutex.lock()
            }
            active++
        } finally {
            mutex.unlock()
        }
        try {
            return block()
        } finally {
            mutex.lock()
            active--
            mutex.unlock()
        }
    }

    fun providerOf(config: ApiConfig) = ProviderRegistry.require(config.providerId)

    fun contextOf(config: ApiConfig): ProviderContext = ProviderContext(
        baseUrl = config.baseUrl,
        apiKey = repo.apiKeyOf(config.id),
        model = config.model,
        extraHeaders = config.extraHeaders,
        extraQuery = config.extraQuery,
    )

    /** 拉取音色并落库。 */
    suspend fun refreshVoices(config: ApiConfig): List<VoiceRecord> {
        val provider = providerOf(config)
        val ctx = contextOf(config)
        val voices = provider.fetchVoices(ctx)

        // 音效与人声分离：音效进音效库，不污染音色列表
        val humanVoices = voices.filter { !it.isEffect }
        val effects = voices.filter { it.isEffect }

        if (effects.isNotEmpty()) {
            repo.replaceSoundEffects(effects.map { v ->
                com.yg.aitthub.data.model.SoundEffect(
                    id = java.util.UUID.randomUUID().toString(),
                    configId = config.id,
                    voiceId = v.id,
                    name = v.name,
                    category = v.tags.firstOrNull(),
                    desc = v.description,
                )
            })
        }

        val records = humanVoices.map { v ->
            VoiceRecord(
                id = "${config.id}_${config.model}_${v.id}",
                configId = config.id,
                model = config.model,
                voiceId = v.id,
                name = v.name,
                description = v.description,
                language = v.language,
                gender = v.gender,
                tags = v.tags,
            )
        }
        repo.replaceVoices(config.id, config.model, records)
        return records
    }

    /**
     * 合成。cacheKey 由全部影响音频的参数共同决定，
     * 参数一变即不同缓存，避免「改了情绪仍放旧音频」。
     */
    suspend fun synthesize(
        config: ApiConfig,
        voice: VoiceRecord,
        params: TtsParams,
        text: String,
        useCache: Boolean = true,
    ): TtsAudio = withLimit {
        if (text.isBlank()) throw TtsError.BadRequest("文本为空")

        val provider = providerOf(config)
        val ctx = contextOf(config)
        if (providerOf(config).capabilities.needsApiKey && ctx.apiKey.isBlank()) {
            throw TtsError.Auth("该配置未填写 API Key")
        }

        val cacheKey = cache.keyOf(
            config.providerId, config.baseUrl, config.model,
            params.voiceId, text,
            params.speed.toString(), params.pitch.toString(), params.volume.toString(),
            params.emotion?.key ?: "-",
            params.emotionIntensity?.toString() ?: "-",
            params.instructions ?: "-",
            params.extras.toSortedMap().entries.joinToString(";") { "${it.key}=${it.value}" },
        )

        if (useCache) {
            cache.get(cacheKey)?.let { return@withLimit it }
        }

        val audio = provider.synthesize(ctx, text, params)
        if (useCache) cache.put(cacheKey, audio)
        audio
    }

    /** 由 VoiceSettings 构造 TtsParams，只保留 Provider 真正支持的字段。 */
    fun paramsOf(config: ApiConfig, voice: VoiceRecord, settings: VoiceSettings?): TtsParams {
        val caps = providerOf(config).capabilities
        return TtsParams(
            voiceId = voice.voiceId,
            speed = if (caps.speed) (settings?.speed ?: 1.0f) else 1.0f,
            pitch = if (caps.pitch) (settings?.pitch ?: 1.0f) else 1.0f,
            volume = if (caps.volume) (settings?.volume ?: 0.5f) else 0.5f,
            emotion = if (caps.emotions != null) settings?.emotionOrNull() else null,
            emotionIntensity = if (caps.emotionIntensity) settings?.emotionIntensity else null,
            instructions = if (caps.instructions) settings?.instructions else null,
            extras = settings?.extras ?: emptyMap(),
        )
    }

    suspend fun testConnection(config: ApiConfig) = providerOf(config).testConnection(contextOf(config))
}
