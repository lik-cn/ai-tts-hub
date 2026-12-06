package com.yg.aitthub.tts.providers

import com.yg.aitthub.tts.core.ConnectionTestResult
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
import kotlinx.serialization.json.putJsonObject
import okhttp3.Request

/**
 * 阿里云百炼 CosyVoice。
 *
 * 依据官方文档（help.aliyun.com/zh/model-studio/cosyvoice-tts-http-api）：
 * - 端点：POST {baseUrl}/api/v1/services/audio/tts/SpeechSynthesizer
 *   baseUrl 形如 https://{WorkspaceId}.cn-beijing.maas.aliyuncs.com
 * - 头：Authorization: Bearer <DASHSCOPE_API_KEY>
 * - body：{ model, input:{ text, voice, format, sample_rate, volume, rate, pitch, instruction } }
 * - 非流式响应：output.audio.url（24h 有效）→ 需二次下载
 * - 流式：X-DashScope-SSE: enable，output.audio.data 为 base64 分片
 *
 * 情绪控制：通过 input.instruction 自然语言指令实现（官方「指令控制」），
 * 支持方言/情感/角色，因此 emotions 声明为可用，但无强度参数。
 */
class CosyVoiceProvider : TtsProvider {

    override val id = "cosyvoice"
    override val displayName = "阿里云 CosyVoice"
    override val defaultBaseUrl = "https://dashscope.aliyuncs.com"
    override val defaultModel = "cosyvoice-v2"

    override val capabilities = ProviderCapabilities(
        voiceList = true,
        emotions = listOf(
            com.yg.aitthub.tts.core.Emotion.NEUTRAL,
            com.yg.aitthub.tts.core.Emotion.HAPPY,
            com.yg.aitthub.tts.core.Emotion.SAD,
            com.yg.aitthub.tts.core.Emotion.ANGRY,
            com.yg.aitthub.tts.core.Emotion.GENTLE,
            com.yg.aitthub.tts.core.Emotion.SERIOUS,
        ),
        emotionIntensity = false,
        speed = true,     // input.rate 0.5..2.0
        speedRange = 0.5f..2.0f,
        pitch = true,     // input.pitch 0.5..2.0
        pitchRange = 0.5f..2.0f,
        volume = true,    // input.volume 0..100（UI 归一化 0..1 映射过去）
        volumeRange = 0f..1f,
        instructions = true,  // input.instruction
        extraParamHints = listOf(
            "format (mp3/pcm/wav/opus)",
            "sample_rate (8000..48000)",
            "enable_ssml (true/false)",
            "seed (0..65535)",
            "language_hints",
        ),
        returnsUrl = true,
    )

    /** CosyVoice 常用系统音色（官方音色列表节选，用户可手动补充自定义音色 ID）。 */
    private val presetVoices = listOf(
        Voice("longanyang", "龙安洋", "阳光男声", "zh", "男"),
        Voice("longxiaochun", "龙小淳", "知性女声", "zh", "女"),
        Voice("longxiaoxia", "龙小夏", "沉稳女声", "zh", "女"),
        Voice("longxiaocheng", "龙小诚", "低沉男声", "zh", "男"),
        Voice("longxiaobai", "龙小白", "睿智男声", "zh", "男"),
        Voice("longlaotie", "龙老铁", "东北男声", "zh", "男"),
        Voice("longshu", "龙书", "沉稳男声", "zh", "男"),
        Voice("longshuo", "龙硕", "博学男声", "zh", "男"),
        Voice("longjing", "龙婧", "温柔女声", "zh", "女"),
        Voice("longmiao", "龙妙", "甜美女声", "zh", "女"),
        Voice("longyue", "龙悦", "温柔女声", "zh", "女"),
        Voice("longyuan", "龙媛", "知性女声", "zh", "女"),
        Voice("longfei", "龙飞", "磁性男声", "zh", "男"),
        Voice("longjielidou", "龙杰力豆", "顽皮男童", "zh", "男"),
        Voice("loongstella", "Stella", "English female", "en", "女"),
        Voice("loongbella", "Bella", "English female", "en", "女"),
    )

    override suspend fun fetchVoices(ctx: ProviderContext): List<Voice> = withContext(Dispatchers.IO) {
        // CosyVoice 系统音色无公开列表接口；自定义音色可通过 customization list_voice 查询。
        // 这里先返回内置系统音色，再尝试合并用户自定义音色（失败不影响主流程）。
        val merged = presetVoices.toMutableList()
        runCatching {
            val body = buildJsonObject {
                put("model", "voice-enrollment")
                putJsonObject("input") {
                    put("action", "list_voice")
                    put("prefix", "")
                    put("page_index", 0)
                    put("page_size", 100)
                }
            }
            val req = Request.Builder()
                .url("${ctx.baseUrl.trimEnd('/')}/api/v1/services/audio/tts/customization")
                .post(Http.jsonBody(body.toString()))
                .header("Authorization", "Bearer ${ctx.apiKey}")
                .header("Content-Type", "application/json")
                .build()
            val root = Http.executeJson(req)
            val list = root.jsonObject["output"]?.jsonObject?.get("voice_list")?.jsonArray
            list?.forEach { item ->
                val o = item.jsonObject
                val vid = o["voice_id"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                if (merged.none { it.id == vid }) {
                    merged += Voice(
                        id = vid,
                        name = o["prefix"]?.jsonPrimitive?.contentOrNull ?: vid,
                        description = "自定义音色",
                        language = "zh",
                        tags = listOf("自定义"),
                    )
                }
            }
        }
        merged
    }

    override suspend fun synthesize(
        ctx: ProviderContext,
        text: String,
        params: TtsParams,
        onProgress: ((Float) -> Unit)?,
    ): TtsAudio = withContext(Dispatchers.IO) {
        if (text.isBlank()) throw TtsError.BadRequest("待合成文本为空")
        if (params.voiceId.isBlank()) throw TtsError.BadRequest("未选择音色")

        val format = params.extras["format"]?.takeIf { it.isNotBlank() } ?: "mp3"
        val sampleRate = params.extras["sample_rate"]?.toIntOrNull() ?: 24000

        val body = buildJsonObject {
            put("model", ctx.model.ifBlank { defaultModel })
            putJsonObject("input") {
                put("text", text)
                put("voice", params.voiceId)
                put("format", format)
                put("sample_rate", sampleRate)
                if (capabilities.speed) {
                    put("rate", params.speed.coerceIn(0.5f, 2.0f).toDouble())
                }
                if (capabilities.pitch) {
                    put("pitch", params.pitch.coerceIn(0.5f, 2.0f).toDouble())
                }
                if (capabilities.volume) {
                    // UI 归一化 0..1 → 厂商 0..100
                    put("volume", (params.volume.coerceIn(0f, 1f) * 100).toInt())
                }
                // 情绪 → instruction 指令
                val instr = buildInstruction(params)
                if (!instr.isNullOrBlank()) put("instruction", instr)
                params.extras["seed"]?.toIntOrNull()?.let { put("seed", it) }
                params.extras["enable_ssml"]?.toBooleanStrictOrNull()?.let { put("enable_ssml", it) }
            }
        }

        val reqBuilder = Request.Builder()
            .url("${ctx.baseUrl.trimEnd('/')}/api/v1/services/audio/tts/SpeechSynthesizer")
            .post(Http.jsonBody(body.toString()))
            .header("Authorization", "Bearer ${ctx.apiKey}")
            .header("Content-Type", "application/json")
        ctx.extraHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }

        val resp = Http.execute(reqBuilder.build())
        val textResp = resp.bytes.toString(Charsets.UTF_8)

        // 若直接返回音频（某些代理会这样），直接透传
        if (resp.contentType?.startsWith("audio/") == true) {
            onProgress?.invoke(1f)
            return@withContext TtsAudio(resp.bytes, resp.contentType!!.substringBefore(';'))
        }

        val root = runCatching { Http.json.parseToJsonElement(textResp) }
            .getOrElse { throw TtsError.Parse("响应不是 JSON：${textResp.take(300)}") }
        val audioObj = root.jsonObject["output"]?.jsonObject?.get("audio")?.jsonObject
            ?: throw TtsError.Parse("响应缺少 output.audio：${textResp.take(300)}")

        // 优先 base64 内联（流式/部分模型）
        val inline = audioObj["data"]?.jsonPrimitive?.contentOrNull
        if (!inline.isNullOrBlank()) {
            val bytes = runCatching { java.util.Base64.getDecoder().decode(inline) }
                .getOrElse { throw TtsError.Parse("音频 base64 解码失败") }
            onProgress?.invoke(1f)
            return@withContext TtsAudio(bytes, mimeFor(format))
        }

        // 非流式：拿 url 二次下载
        val url = audioObj["url"]?.jsonPrimitive?.contentOrNull
            ?: throw TtsError.Parse("响应既无 data 也无 url：${textResp.take(300)}")
        val dl = Request.Builder().url(url).get().build()
        val dlResp = Http.execute(dl)
        if (dlResp.bytes.isEmpty()) throw TtsError.Parse("音频下载为空")
        onProgress?.invoke(1f)
        TtsAudio(
            dlResp.bytes,
            dlResp.contentType?.substringBefore(';')?.takeIf { it.startsWith("audio/") } ?: mimeFor(format),
        )
    }

    private fun buildInstruction(params: TtsParams): String? {
        val parts = mutableListOf<String>()
        params.instructions?.takeIf { it.isNotBlank() }?.let { parts += it }
        params.emotion?.let { e ->
            val word = when (e) {
                com.yg.aitthub.tts.core.Emotion.NEUTRAL -> "用自然平和的语气"
                com.yg.aitthub.tts.core.Emotion.HAPPY -> "用开心愉悦的语气"
                com.yg.aitthub.tts.core.Emotion.SAD -> "用悲伤低落的语气"
                com.yg.aitthub.tts.core.Emotion.ANGRY -> "用愤怒的语气"
                com.yg.aitthub.tts.core.Emotion.GENTLE -> "用温柔轻柔的语气"
                com.yg.aitthub.tts.core.Emotion.SERIOUS -> "用严肃庄重的语气"
                else -> null
            }
            if (word != null) parts += word
        }
        return parts.takeIf { it.isNotEmpty() }?.joinToString("，")
    }

    private fun mimeFor(format: String) = when (format.lowercase()) {
        "wav" -> "audio/wav"
        "pcm" -> "audio/pcm"
        "opus" -> "audio/opus"
        else -> "audio/mpeg"
    }

    override suspend fun testConnection(ctx: ProviderContext): ConnectionTestResult {
        val start = System.currentTimeMillis()
        return try {
            synthesize(ctx, "测试", TtsParams(voiceId = "longanyang"), null)
            ConnectionTestResult(true, "连接正常", System.currentTimeMillis() - start)
        } catch (e: TtsError) {
            ConnectionTestResult(false, e.message ?: "未知错误", System.currentTimeMillis() - start)
        } catch (e: Exception) {
            ConnectionTestResult(false, e.message ?: "未知错误", System.currentTimeMillis() - start)
        }
    }
}
