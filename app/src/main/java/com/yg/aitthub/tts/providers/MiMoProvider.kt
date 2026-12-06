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
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.Request
import java.util.Base64

/**
 * 小米 MiMo TTS。
 *
 * 依据官方文档（mimo.mi.com/docs/zh-CN/api/audio/tts-post）：
 * - 端点：POST {baseUrl}/chat/completions（OpenAI 兼容形态，但音频走 message.audio）
 * - 待朗读正文必须放在 role=assistant 的 messages 里
 * - role=user 的消息作为「风格/情绪指令」，可选
 * - 请求头可用 api-key 或 Authorization: Bearer
 * - 返回：choices[0].message.audio.data = base64 音频
 * - audio.format 支持 wav / mp3 / pcm / pcm16
 *
 * 情绪控制：MiMo 没有独立的 emotion 参数，靠 user 消息的自然语言指令
 * 或正文里的 [音频标签] 实现，因此这里把情绪翻译成指令文本，属真实生效路径。
 */
class MiMoProvider : TtsProvider {

    override val id = "mimo"
    override val displayName = "小米 MiMo TTS"
    override val defaultBaseUrl = "https://api.xiaomimimo.com/v1"
    override val defaultModel = "mimo-v2.5-tts"

    override val capabilities = ProviderCapabilities(
        voiceList = true,          // 预置音色为固定集合，无独立列表接口
        emotions = Emotion.entries.toList(), // 通过音频标签/指令实现
        emotionIntensity = false,  // 无强度参数，仅指令
        speed = false,             // 无独立语速参数，靠指令
        pitch = false,
        volume = false,
        instructions = true,
        extraParamHints = listOf("audio.format (wav/mp3/pcm/pcm16)", "stream (true/false)"),
        returnsUrl = false,
    )

    /** 官方文档列出的预置音色。无列表 API，故内置；用户仍可手动加 Voice ID。 */
    private val presetVoices = listOf(
        Voice("mimo_default", "默认音色", "MiMo 默认", "zh", tags = listOf("预置")),
        Voice("冰糖", "冰糖", "甜美女声", "zh", "女", listOf("预置")),
        Voice("茉莉", "茉莉", "清亮女声", "zh", "女", listOf("预置")),
        Voice("苏打", "苏打", "少年男声", "zh", "男", listOf("预置")),
        Voice("白桦", "白桦", "沉稳男声", "zh", "男", listOf("预置")),
        Voice("Mia", "Mia", "English female", "en", "女", listOf("预置")),
        Voice("Chloe", "Chloe", "English female", "en", "女", listOf("预置")),
        Voice("Milo", "Milo", "English male", "en", "男", listOf("预置")),
        Voice("Dean", "Dean", "English male", "en", "男", listOf("预置")),
    )

    override suspend fun fetchVoices(ctx: ProviderContext): List<Voice> = presetVoices

    override suspend fun synthesize(
        ctx: ProviderContext,
        text: String,
        params: TtsParams,
        onProgress: ((Float) -> Unit)?,
    ): TtsAudio = withContext(Dispatchers.IO) {
        if (text.isBlank()) throw TtsError.BadRequest("待合成文本为空")
        if (params.voiceId.isBlank()) throw TtsError.BadRequest("未选择音色")

        val format = params.extras["audio.format"]?.takeIf { it.isNotBlank() } ?: "mp3"
        val stream = params.extras["stream"]?.toBooleanStrictOrNull() ?: false

        // 情绪 → 自然语言指令；这是 MiMo 真实支持的风格控制方式
        val instruction = buildInstruction(params)

        val body = buildJsonObject {
            put("model", ctx.model.ifBlank { defaultModel })
            putJsonArray("messages") {
                if (instruction != null) {
                    add(buildJsonObject {
                        put("role", "user")
                        put("content", instruction)
                    })
                }
                // 正文必须在 assistant 角色
                add(buildJsonObject {
                    put("role", "assistant")
                    put("content", text)
                })
            }
            putJsonObject("audio") {
                put("voice", params.voiceId)
                put("format", format)
            }
            if (stream) put("stream", true)
        }

        val url = "${ctx.baseUrl.trimEnd('/')}/chat/completions"
        val reqBuilder = Request.Builder()
            .url(url)
            .post(Http.jsonBody(body.toString()))
            .header("Content-Type", "application/json")
            .header("api-key", ctx.apiKey)
            .header("Authorization", "Bearer ${ctx.apiKey}")
        ctx.extraHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }

        val resp = Http.execute(reqBuilder.build())
        val json = runCatching { Http.json.parseToJsonElement(resp.bytes.toString(Charsets.UTF_8)) }
            .getOrElse { throw TtsError.Parse("响应不是 JSON：${resp.bytes.toString(Charsets.UTF_8).take(300)}") }

        val b64 = runCatching {
            json.jsonObject["choices"]!!.jsonArray[0]
                .jsonObject["message"]!!.jsonObject["audio"]!!.jsonObject["data"]!!
                .jsonPrimitive.content
        }.getOrNull() ?: throw TtsError.Parse("响应缺少 choices[0].message.audio.data：${json.toString().take(300)}")

        val bytes = runCatching { Base64.getDecoder().decode(b64) }
            .getOrElse { throw TtsError.Parse("音频 base64 解码失败") }
        if (bytes.isEmpty()) throw TtsError.Parse("返回音频为空")

        onProgress?.invoke(1f)
        TtsAudio(bytes, mimeFor(format))
    }

    private fun buildInstruction(params: TtsParams): String? {
        val parts = mutableListOf<String>()
        params.instructions?.takeIf { it.isNotBlank() }?.let { parts += it }
        params.emotion?.let { e ->
            // 用官方音频标签写法，模型可直接识别
            parts += "[${e.label}]"
        }
        if (params.emotionIntensity != null && params.emotionIntensity > 0.66f && params.emotion != null) {
            parts += "情绪表达强烈"
        }
        return parts.takeIf { it.isNotEmpty() }?.joinToString("，")
    }

    private fun mimeFor(format: String) = when (format.lowercase()) {
        "wav" -> "audio/wav"
        "mp3" -> "audio/mpeg"
        "pcm", "pcm16" -> "audio/pcm"
        else -> "audio/mpeg"
    }

    override suspend fun testConnection(ctx: ProviderContext): ConnectionTestResult {
        val start = System.currentTimeMillis()
        return try {
            // 用最短文本真实合成一次，才能验证 key + model + 音色全链路
            synthesize(ctx, "测试", TtsParams(voiceId = "mimo_default"), null)
            ConnectionTestResult(true, "连接正常", System.currentTimeMillis() - start)
        } catch (e: TtsError) {
            ConnectionTestResult(false, e.message ?: "未知错误", System.currentTimeMillis() - start)
        } catch (e: Exception) {
            ConnectionTestResult(false, e.message ?: "未知错误", System.currentTimeMillis() - start)
        }
    }
}
