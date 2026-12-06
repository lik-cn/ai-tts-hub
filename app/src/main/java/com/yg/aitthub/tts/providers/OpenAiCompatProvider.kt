package com.yg.aitthub.tts.providers

import com.yg.aitthub.tts.core.ConnectionTestResult
import com.yg.aitthub.tts.core.Emotion
import com.yg.aitthub.tts.core.Http
import com.yg.aitthub.tts.core.ProviderCapabilities
import com.yg.aitthub.tts.core.ProviderContext
import com.yg.aitthub.tts.core.TtsAudio
import com.yg.aitthub.tts.core.TtsError
import com.yg.aitthub.tts.core.TtsParams
import com.yg.aitthub.tts.core.TtsProvider
import com.yg.aitthub.tts.core.Voice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.Request

/**
 * OpenAI 兼容 TTS（/v1/audio/speech）。
 *
 * 这是覆盖最广的格式：OpenAI 官方、以及大量第三方中转/自建服务
 * （如 One API、New API、LocalAI、各类 OpenAI 兼容网关）都实现它。
 *
 * 依据 OpenAI API Reference（POST /audio/speech）：
 * body: { model, input, voice, response_format, speed, instructions }
 * 返回：音频二进制（mp3 默认）
 *
 * 音色：官方无列表接口，为固定集合；第三方服务可能不同，
 * 因此 voiceList=false，由用户手动填写 Voice ID（需求 2 的兜底路径）。
 */
class OpenAiCompatProvider : TtsProvider {

    override val id = "openai"
    override val displayName = "OpenAI 兼容 TTS"
    override val defaultBaseUrl = "https://api.openai.com/v1"
    override val defaultModel = "gpt-4o-mini-tts"

    override val capabilities = ProviderCapabilities(
        voiceList = true,   // 内置官方音色；同时支持手动添加
        emotions = null,    // 官方无 emotion 参数
        emotionIntensity = false,
        speed = true,       // speed 0.25..4.0
        speedRange = 0.25f..4.0f,
        pitch = false,
        volume = false,
        instructions = true, // gpt-4o-mini-tts 支持 instructions
        extraParamHints = listOf(
            "response_format (mp3/opus/aac/flac/wav/pcm)",
            "stream_format",
        ),
        returnsUrl = false,
    )

    private val officialVoices = listOf(
        Voice("alloy", "Alloy", "中性平衡", "multi", tags = listOf("官方")),
        Voice("ash", "Ash", "沉稳男声", "en", "男", listOf("官方")),
        Voice("ballad", "Ballad", "叙事感男声", "en", "男", listOf("官方")),
        Voice("coral", "Coral", "温暖女声", "en", "女", listOf("官方")),
        Voice("echo", "Echo", "明亮男声", "en", "男", listOf("官方")),
        Voice("fable", "Fable", "英伦叙事", "en", tags = listOf("官方")),
        Voice("onyx", "Onyx", "低沉男声", "en", "男", listOf("官方")),
        Voice("nova", "Nova", "活力女声", "en", "女", listOf("官方")),
        Voice("sage", "Sage", "知性女声", "en", "女", listOf("官方")),
        Voice("shimmer", "Shimmer", "柔和女声", "en", "女", listOf("官方")),
        Voice("verse", "Verse", "诗意男声", "en", "男", listOf("官方")),
        Voice("marin", "Marin", "清亮女声", "en", "女", listOf("官方")),
        Voice("cedar", "Cedar", "自然男声", "en", "男", listOf("官方")),
    )

    override suspend fun fetchVoices(ctx: ProviderContext): List<Voice> = withContext(Dispatchers.IO) {
        // 尝试 /audio/voices（部分兼容实现提供），失败则回落内置官方列表
        val remote = runCatching {
            val req = Request.Builder()
                .url("${ctx.baseUrl.trimEnd('/')}/audio/voices")
                .get()
                .header("Authorization", "Bearer ${ctx.apiKey}")
                .build()
            val root = Http.executeJson(req)
            val arr = root.jsonObject["data"]?.jsonArray ?: root.jsonObject["voices"]?.jsonArray ?: return@runCatching emptyList<Voice>()
            arr.mapNotNull { it ->
                val o = it.jsonObject
                val vid = o["id"]?.jsonPrimitive?.contentOrNull
                    ?: o["voice_id"]?.jsonPrimitive?.contentOrNull
                    ?: return@mapNotNull null
                Voice(
                    id = vid,
                    name = o["name"]?.jsonPrimitive?.contentOrNull ?: vid,
                    description = o["description"]?.jsonPrimitive?.contentOrNull,
                    language = o["language"]?.jsonPrimitive?.contentOrNull,
                    tags = listOf("远程"),
                )
            }
        }.getOrDefault(emptyList())

        if (remote.isNotEmpty()) remote else officialVoices
    }

    override suspend fun synthesize(
        ctx: ProviderContext,
        text: String,
        params: TtsParams,
        onProgress: ((Float) -> Unit)?,
    ): TtsAudio = withContext(Dispatchers.IO) {
        if (text.isBlank()) throw TtsError.BadRequest("待合成文本为空")
        if (params.voiceId.isBlank()) throw TtsError.BadRequest("未选择音色")

        val format = params.extras["response_format"]?.takeIf { it.isNotBlank() } ?: "mp3"

        val body = buildJsonObject {
            put("model", ctx.model.ifBlank { defaultModel })
            put("input", text)
            put("voice", params.voiceId)
            put("response_format", format)
            if (capabilities.speed) {
                put("speed", params.speed.coerceIn(0.25f, 4.0f).toDouble())
            }
            // gpt-4o-mini-tts 支持 instructions；情绪转成自然语言
            val instr = buildInstruction(params)
            if (!instr.isNullOrBlank()) put("instructions", instr)
        }

        val reqBuilder = Request.Builder()
            .url("${ctx.baseUrl.trimEnd('/')}/audio/speech")
            .post(Http.jsonBody(body.toString()))
            .header("Authorization", "Bearer ${ctx.apiKey}")
            .header("Content-Type", "application/json")
        ctx.extraHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }

        val resp = Http.execute(reqBuilder.build())
        if (resp.bytes.isEmpty()) throw TtsError.Parse("返回音频为空")

        // 少数兼容实现会返回 JSON 内含 base64/url，这里做一次兼容探测
        val ct = resp.contentType?.substringBefore(';') ?: ""
        if (ct.contains("json")) {
            val t = resp.bytes.toString(Charsets.UTF_8)
            val root = runCatching { Http.json.parseToJsonElement(t) }.getOrNull()
            val b64 = root?.jsonObject?.get("audio")?.jsonPrimitive?.contentOrNull
                ?: root?.jsonObject?.get("data")?.jsonPrimitive?.contentOrNull
            if (!b64.isNullOrBlank()) {
                val bytes = runCatching { java.util.Base64.getDecoder().decode(b64) }.getOrNull()
                if (bytes != null && bytes.isNotEmpty()) {
                    onProgress?.invoke(1f)
                    return@withContext TtsAudio(bytes, mimeFor(format))
                }
            }
            throw TtsError.Parse("服务返回 JSON 而非音频：${t.take(300)}")
        }

        onProgress?.invoke(1f)
        TtsAudio(resp.bytes, ct.takeIf { it.startsWith("audio/") } ?: mimeFor(format))
    }

    private fun buildInstruction(params: TtsParams): String? {
        val parts = mutableListOf<String>()
        params.instructions?.takeIf { it.isNotBlank() }?.let { parts += it }
        params.emotion?.let { e ->
            val word = when (e) {
                Emotion.NEUTRAL -> "speak in a natural, neutral tone"
                Emotion.HAPPY -> "speak in a cheerful, happy tone"
                Emotion.SAD -> "speak in a sad, melancholic tone"
                Emotion.ANGRY -> "speak in an angry tone"
                Emotion.FEAR -> "speak in a fearful, trembling tone"
                Emotion.SURPRISE -> "speak with surprised emphasis"
                Emotion.EXCITED -> "speak in an excited, energetic tone"
                Emotion.GENTLE -> "speak in a gentle, soft tone"
                Emotion.SERIOUS -> "speak in a serious, formal tone"
                Emotion.WHISPER -> "speak in a whisper"
            }
            parts += word
        }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(". ")
    }

    private fun mimeFor(format: String) = when (format.lowercase()) {
        "wav" -> "audio/wav"
        "opus" -> "audio/opus"
        "aac" -> "audio/aac"
        "flac" -> "audio/flac"
        "pcm" -> "audio/pcm"
        else -> "audio/mpeg"
    }

    override suspend fun testConnection(ctx: ProviderContext): ConnectionTestResult {
        val start = System.currentTimeMillis()
        return try {
            synthesize(ctx, "测试", TtsParams(voiceId = "alloy"), null)
            ConnectionTestResult(true, "连接正常", System.currentTimeMillis() - start)
        } catch (e: TtsError) {
            ConnectionTestResult(false, e.message ?: "未知错误", System.currentTimeMillis() - start)
        } catch (e: Exception) {
            ConnectionTestResult(false, e.message ?: "未知错误", System.currentTimeMillis() - start)
        }
    }
}
