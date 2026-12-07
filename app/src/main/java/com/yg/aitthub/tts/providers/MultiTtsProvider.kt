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
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import java.net.URLEncoder

/**
 * MultiTTS 转发器 Provider。
 *
 * 通过本机 MultiTTS App 的 HTTP 转发器间接使用它的全部音色
 * （火山、纳米、讯飞等 1978 个），无需 API Key、无需逆向凭证。
 *
 * 转发器接口（来自 MultiTTS 官方帮助文档）：
 * - GET {baseUrl}/voices → {"success":true,"data":{"count":N,"catalog":{引擎名:[音色]}}}
 * - GET {baseUrl}/forward?text=&voice=&speed=&volume=&pitch= → 音频字节
 *
 * 默认 baseUrl = http://127.0.0.1:8774
 * 前提：手机安装 MultiTTS 并在设置里开启转发服务。
 */
class MultiTtsProvider : TtsProvider {

    override val id = "multitts"
    override val displayName = "MultiTTS 转发器"
    override val defaultBaseUrl = "http://127.0.0.1:8774"
    override val defaultModel = ""

    override val capabilities = ProviderCapabilities(
        voiceList = true,
        // 转发器只接受数值 speed/volume/pitch，情绪由 MultiTTS 引擎内部处理，
        // 我们无法显式指定，因此不声明情绪能力。
        emotions = null,
        emotionIntensity = false,
        speed = true,
        speedRange = 0.5f..2.0f,
        pitch = true,
        pitchRange = 0.5f..2.0f,
        volume = true,
        volumeRange = 0f..1f,
        instructions = false,
        extraParamHints = listOf("需先在 MultiTTS 中开启转发服务"),
        returnsUrl = false,
        needsApiKey = false,
    )

    override suspend fun fetchVoices(ctx: ProviderContext): List<Voice> = withContext(Dispatchers.IO) {
        val url = "${ctx.baseUrl.trimEnd('/')}/voices"
        val req = Request.Builder().url(url).get().build()
        val resp = Http.execute(req)
        val text = resp.bytes.toString(Charsets.UTF_8)
        val root = runCatching { Http.json.parseToJsonElement(text) }
            .getOrElse { throw TtsError.Parse("MultiTTS /voices 返回非 JSON：${text.take(200)}") }

        // {"success":true,"data":{"count":N,"catalog":{引擎名:[{id,name,...}]}}}
        val catalog = root.jsonObject["data"]?.jsonObject?.get("catalog")?.jsonObject
            ?: throw TtsError.Parse("响应缺少 data.catalog：${text.take(200)}")

        val result = mutableListOf<Voice>()
        for ((engineName, arr) in catalog) {
            if (arr !is JsonArray) continue
            for (item in arr) {
                if (item !is JsonObject) continue
                val vid = item["id"]?.jsonPrimitive?.contentOrNull ?: continue
                val name = item["name"]?.jsonPrimitive?.contentOrNull ?: vid
                val desc = item["desc"]?.jsonPrimitive?.contentOrNull
                val genderRaw = item["gender"]?.jsonPrimitive?.contentOrNull
                val gender = when (genderRaw?.lowercase()) {
                    "male" -> "男"
                    "female" -> "女"
                    else -> null
                }
                val locale = item["locale"]?.jsonPrimitive?.contentOrNull
                val isEffect = isEffectVoice(engineName, name, desc)
                result += Voice(
                    id = vid,
                    name = name,
                    description = listOfNotNull(engineName, desc).joinToString(" · "),
                    language = locale,
                    gender = gender,
                    tags = listOf(engineName),
                    isEffect = isEffect,
                )
            }
        }
        result
    }

    override suspend fun synthesize(
        ctx: ProviderContext,
        text: String,
        params: TtsParams,
        onProgress: ((Float) -> Unit)?,
    ): TtsAudio = withContext(Dispatchers.IO) {
        if (text.isBlank()) throw TtsError.BadRequest("文本为空")
        if (params.voiceId.isBlank()) throw TtsError.BadRequest("未选择音色（voice）")

        // 参数已归一化为 speed/pitch 0.5..2.0、volume 0..1
        // MultiTTS 转发器要求 0..100，1.0 对应 50（正常）
        fun toMtt(value: Float, min: Float, max: Float) =
            ((value - min) / (max - min) * 100).toInt().coerceIn(0, 100)
        val speed = toMtt(params.speed, 0.5f, 2.0f)
        val volume = (params.volume * 100).toInt().coerceIn(0, 100)
        val pitch = toMtt(params.pitch, 0.5f, 2.0f)

        val query = buildString {
            append("text=").append(URLEncoder.encode(text, "UTF-8"))
            append("&voice=").append(URLEncoder.encode(params.voiceId, "UTF-8"))
            append("&speed=").append(speed)
            append("&volume=").append(volume)
            append("&pitch=").append(pitch)
        }
        val url = "${ctx.baseUrl.trimEnd('/')}/forward?$query"
        val req = Request.Builder().url(url).get().build()
        val resp = Http.execute(req)

        if (resp.bytes.isEmpty()) throw TtsError.Parse("MultiTTS 返回空音频")

        // MultiTTS 转发器返回的 Content-Type 可能是 audio/mpeg 或 audio/wav
        val mime = resp.contentType?.substringBefore(';')?.takeIf { it.startsWith("audio/") }
            ?: "audio/mpeg"

        onProgress?.invoke(1f)
        TtsAudio(resp.bytes, mime)
    }

    /** 判定是否为音效：目录名/名称/描述含音效特征 */
    private fun isEffectVoice(catalog: String, name: String, desc: String?): Boolean {
        val hay = "$catalog $name ${desc.orEmpty()}".lowercase()
        if (listOf("audio", "sound", "fx", "effect", "sfx").any { catalog.lowercase().contains(it) }) {
            return true
        }
        // 名称/描述里明确的音效词（谨慎，避免误伤「音乐」人声）
        return listOf("打雷", "闪电", "雨声", "风声", "环境音", "音效", "打斗", "爆炸", "脚步", "枪声")
            .any { hay.contains(it) }
    }

    /** 从目录名提取音效分类 */
    fun effectCategory(vid: String, catalog: String): String = catalog

    override suspend fun testConnection(ctx: ProviderContext): ConnectionTestResult {
        val start = System.currentTimeMillis()
        return try {
            val voices = fetchVoices(ctx)
            ConnectionTestResult(
                true,
                "连接正常，${voices.size} 个音色",
                System.currentTimeMillis() - start,
            )
        } catch (e: Exception) {
            ConnectionTestResult(
                false,
                "无法连接 MultiTTS 转发器：${e.message}",
                System.currentTimeMillis() - start,
            )
        }
    }
}
