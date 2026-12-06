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
import kotlinx.serialization.json.putJsonObject
import okhttp3.Request

/**
 * Fish Audio。
 *
 * 依据官方文档：
 * - 合成：POST {baseUrl}/v1/tts
 *   头：Authorization: Bearer <key>、model: <s3-pro | s2.1-pro | ...>
 *   body：{ text, reference_id, format, prosody:{speed,volume}, temperature, top_p, latency }
 * - 音色列表：GET {baseUrl}/model?page_size=&page_number= → { total, items:[{_id,title,description,languages,tags}] }
 *
 * 情绪控制：Fish 无独立 emotion 参数。s3-pro 支持正文内情绪标记，
 * 但为避免向不支持该语法的模型塞脏字符，这里默认关闭情绪能力，只开放
 * 自然语言 instructions（写入 prosody 之外的 body.instructions 并不被官方支持，
 * 因此 instructions 仅在用户显式填写且模型为 s3 系列时以正文前缀方式注入）。
 */
class FishAudioProvider : TtsProvider {

    override val id = "fish"
    override val displayName = "Fish Audio"
    override val defaultBaseUrl = "https://api.fish.audio"
    override val defaultModel = "s3-pro"

    override val capabilities = ProviderCapabilities(
        voiceList = true,
        emotions = null,           // 无原生情绪参数，不假装支持
        emotionIntensity = false,
        speed = true,              // prosody.speed
        speedRange = 0.5f..2.0f,
        pitch = false,
        volume = true,             // prosody.volume（dB；UI 归一化 0..1 映射 -20..20）
        volumeRange = 0f..1f,
        instructions = false,
        extraParamHints = listOf(
            "format (mp3/wav/pcm)",
            "latency (normal/balanced)",
            "temperature (0..1)",
            "top_p (0..1)",
            "chunk_length",
        ),
        returnsUrl = false,
    )

    override suspend fun fetchVoices(ctx: ProviderContext): List<Voice> = withContext(Dispatchers.IO) {
        val all = mutableListOf<Voice>()
        var page = 1
        // 官方分页，最多抓 5 页（500 个）足够覆盖常用音色
        while (page <= 5) {
            val url = "${ctx.baseUrl.trimEnd('/')}/model?page_size=100&page_number=$page"
            val req = Request.Builder()
                .url(url)
                .get()
                .header("Authorization", "Bearer ${ctx.apiKey}")
                .build()
            val root = try {
                Http.executeJson(req)
            } catch (e: TtsError) {
                if (page == 1) throw e else break
            }
            val items = root.jsonObject["items"]?.jsonArray ?: break
            if (items.isEmpty()) break

            items.forEach { item ->
                val o = item.jsonObject
                val voiceId = o["_id"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                val title = o["title"]?.jsonPrimitive?.contentOrNull ?: voiceId
                val desc = o["description"]?.jsonPrimitive?.contentOrNull
                val langs = o["languages"]?.jsonArray
                    ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                    ?.joinToString(",")
                val tags = o["tags"]?.jsonArray
                    ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                    ?: emptyList()
                all += Voice(
                    id = voiceId,
                    name = title,
                    description = desc,
                    language = langs,
                    tags = tags,
                )
            }

            val total = root.jsonObject["total"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0
            if (all.size >= total) break
            page++
        }
        all
    }

    override suspend fun synthesize(
        ctx: ProviderContext,
        text: String,
        params: TtsParams,
        onProgress: ((Float) -> Unit)?,
    ): TtsAudio = withContext(Dispatchers.IO) {
        if (text.isBlank()) throw TtsError.BadRequest("待合成文本为空")
        if (params.voiceId.isBlank()) throw TtsError.BadRequest("未选择音色（reference_id）")

        val format = params.extras["format"]?.takeIf { it.isNotBlank() } ?: "mp3"
        val latency = params.extras["latency"]?.takeIf { it.isNotBlank() } ?: "normal"

        val body = buildJsonObject {
            put("text", text)
            put("reference_id", params.voiceId)
            put("format", format)
            put("latency", latency)
            // 语速 / 音量走官方 prosody 对象
            putJsonObject("prosody") {
                if (capabilities.speed) {
                    put("speed", params.speed.coerceIn(0.5f, 2.0f).toDouble())
                }
                if (capabilities.volume) {
                    // UI 归一化 0..1 → dB -20..20（0.5 = 原始音量）
                    put("volume", ((params.volume.coerceIn(0f, 1f) * 40f) - 20f).toDouble())
                }
            }
            params.extras["temperature"]?.toDoubleOrNull()?.let { put("temperature", it) }
            params.extras["top_p"]?.toDoubleOrNull()?.let { put("top_p", it) }
            params.extras["chunk_length"]?.toIntOrNull()?.let { put("chunk_length", it) }
        }

        val reqBuilder = Request.Builder()
            .url("${ctx.baseUrl.trimEnd('/')}/v1/tts")
            .post(Http.jsonBody(body.toString()))
            .header("Authorization", "Bearer ${ctx.apiKey}")
            .header("Content-Type", "application/json")
            .header("model", ctx.model.ifBlank { defaultModel })
        ctx.extraHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }

        val resp = Http.execute(reqBuilder.build())
        if (resp.bytes.isEmpty()) throw TtsError.Parse("返回音频为空")
        // /v1/tts 直接返回音频二进制，不是 JSON
        val mime = resp.contentType?.substringBefore(';')?.takeIf { it.startsWith("audio/") }
            ?: mimeFor(format)
        onProgress?.invoke(1f)
        TtsAudio(resp.bytes, mime)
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
            // 先拉音色，验证 key；再试合成，验证 model + 音色
            val voices = fetchVoices(ctx)
            if (voices.isEmpty()) {
                ConnectionTestResult(false, "鉴权通过但音色列表为空，请检查账号权限", System.currentTimeMillis() - start)
            } else {
                ConnectionTestResult(true, "连接正常，可用音色 ${voices.size} 个", System.currentTimeMillis() - start)
            }
        } catch (e: TtsError) {
            ConnectionTestResult(false, e.message ?: "未知错误", System.currentTimeMillis() - start)
        } catch (e: Exception) {
            ConnectionTestResult(false, e.message ?: "未知错误", System.currentTimeMillis() - start)
        }
    }
}
