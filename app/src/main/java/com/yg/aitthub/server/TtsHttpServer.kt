package com.yg.aitthub.server

import com.yg.aitthub.data.model.ApiConfig
import com.yg.aitthub.data.model.VoiceRecord
import com.yg.aitthub.data.repo.ConfigRepository
import com.yg.aitthub.tts.TtsEngine
import com.yg.aitthub.tts.core.TtsAudio
import com.yg.aitthub.tts.core.TtsError
import com.yg.aitthub.tts.core.TtsParams
import fi.iki.elonen.NanoHTTPD
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayInputStream

/**
 * 本地 HTTP TTS 服务，供 Legado 调用。
 *
 * 协议依据 Legado 3.0 HttpReadAloudService.kt 实测行为：
 * - Legado 用 URL 规则模板把 {{speakText}} / {{speakSpeed}} 拼进请求
 * - 响应 Content-Type 必须是音频类型（audio 开头的 MIME），否则 Legado 视为错误并抛出响应正文
 * - speakSpeed 取值范围 5..50，值越大越快；换算倍率 = speakSpeed / 10f
 *
 * 因此本服务提供两种入参形态，覆盖 Legado 两种常见规则写法：
 *   1) GET  /tts?text=...&speed=...
 *   2) POST /tts   body 为纯文本（Legado POST 规则 "body":"{{speakText}}"）
 *   3) POST /tts   body 为 JSON {text, speed, voice, emotion, ...}（便于自定义）
 *
 * 参数优先级：请求参数 > 当前激活配置的默认值。
 * 这样 Legado 只需传文本和语速，其余用 App 里调好的音色与情绪。
 */
class TtsHttpServer(
    private val repo: ConfigRepository,
    private val engine: TtsEngine,
    private val port: Int,
) : NanoHTTPD(port) {

    override fun serve(session: IHTTPSession): Response {
        return try {
            when {
                session.uri == "/" || session.uri == "/health" -> health(session)
                session.uri == "/tts" || session.uri == "/api/tts" -> handleTts(session)
                session.uri == "/voices" -> voices()
                else -> json(404, "{\"error\":\"not found\"}")
            }
        } catch (e: TtsError) {
            // 注意：Legado 会把非音频响应当错误正文展示，这里返回文本便于用户排错
            text(500, e.message ?: "合成失败")
        } catch (e: Exception) {
            text(500, e.message ?: "服务内部错误")
        }
    }

    private fun health(session: IHTTPSession): Response {
        val st = repo.stateSnapshot()
        val cfg = st.configs.firstOrNull { it.id == st.active.configId }
        val voice = st.voices.firstOrNull {
            it.configId == st.active.configId && it.voiceId == st.active.voiceId
        }
        val obj = kotlinx.serialization.json.buildJsonObject {
            put("status", "ok")
            put("port", port)
            put("config", cfg?.name ?: "")
            put("voice", voice?.name ?: "")
        }
        return json(200, obj.toString())
    }

    private fun voices(): Response {
        val st = repo.stateSnapshot()
        val arr = kotlinx.serialization.json.buildJsonArray {
            st.voices.forEach { v ->
                add(kotlinx.serialization.json.buildJsonObject {
                    put("id", v.voiceId)
                    put("name", v.name)
                    put("config", v.configId)
                })
            }
        }
        val obj = kotlinx.serialization.json.buildJsonObject {
            put("voices", arr)
        }
        return json(200, obj.toString())
    }

    private fun handleTts(session: IHTTPSession): Response {
        val query = session.parameters.mapValues { it.value.firstOrNull() ?: "" }
        val bodyText: String = when (session.method) {
            Method.POST -> readBody(session)
            else -> ""
        }

        // 解析入参：JSON body > 表单/查询串
        var text = query["text"] ?: query["speakText"] ?: ""
        var speedParam = query["speed"] ?: query["speakSpeed"]
        var voiceOverride = query["voice"]
        var emotionOverride = query["emotion"]
        var instructionsOverride = query["instructions"]

        if (bodyText.isNotBlank()) {
            val trimmed = bodyText.trim()
            if (trimmed.startsWith("{")) {
                val obj = runCatching {
                    com.yg.aitthub.tts.core.Http.json.parseToJsonElement(trimmed)
                        .let { it as? kotlinx.serialization.json.JsonObject }
                }.getOrNull()
                if (obj != null) {
                    fun str(k: String): String? =
                        (obj[k] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull

                    text = str("text") ?: str("input") ?: text
                    speedParam = str("speed") ?: speedParam
                    voiceOverride = str("voice") ?: str("voiceId") ?: voiceOverride
                    emotionOverride = str("emotion") ?: emotionOverride
                    instructionsOverride = str("instructions") ?: instructionsOverride
                }
            } else if (text.isBlank()) {
                // Legado POST 纯文本形态："body":"{{speakText}}"
                text = trimmed
            }
        }

        if (text.isBlank()) {
            return text(400, "缺少 text 参数")
        }

        val st = repo.stateSnapshot()
        val config: ApiConfig = st.configs.firstOrNull { it.id == st.active.configId && it.enabled }
            ?: st.configs.firstOrNull { it.enabled }
            ?: return text(400, "未配置可用的 API，请先在 App 内添加")

        val voice: VoiceRecord = (voiceOverride?.let { vid ->
            st.voices.firstOrNull { it.configId == config.id && it.voiceId == vid }
        } ?: st.voices.firstOrNull {
            it.configId == config.id && it.voiceId == st.active.voiceId
        } ?: st.voices.firstOrNull { it.configId == config.id })
            ?: return text(400, "该 API 下没有可用音色，请先获取或手动添加音色")

        val saved = repo.settingsFor(config.id, voice.voiceId)
        val baseParams = engine.paramsOf(config, voice, saved)

        // 语速换算：Legado speakSpeed 5..50 → 倍率 0.5..5.0
        val speedFromLegado = speedParam?.toFloatOrNull()?.let { sp ->
            // Legado 传的是 5..50；若调用方直接传倍率（<5），原样采用
            if (sp > 5f) (sp / 10f).coerceIn(0.25f, 4.0f) else sp.coerceIn(0.25f, 4.0f)
        }

        val caps = engine.providerOf(config).capabilities
        val params = TtsParams(
            voiceId = voice.voiceId,
            speed = if (caps.speed && speedFromLegado != null) speedFromLegado else baseParams.speed,
            pitch = baseParams.pitch,
            volume = baseParams.volume,
            emotion = if (caps.emotions != null) {
                com.yg.aitthub.tts.core.Emotion.fromKey(emotionOverride) ?: baseParams.emotion
            } else null,
            emotionIntensity = baseParams.emotionIntensity,
            instructions = if (caps.instructions) {
                instructionsOverride?.takeIf { it.isNotBlank() } ?: baseParams.instructions
            } else null,
            extras = baseParams.extras,
        )

        // 带超时的真实合成；Legado 读超时 300s，这里留足余量
        val audio: TtsAudio = runBlocking {
            withTimeoutOrNull(280_000) {
                engine.synthesize(config, voice, params, text, useCache = st.server.cacheEnabled)
            } ?: throw TtsError.Network("合成超时")
        }

        // 关键：Content-Type 必须是 audio 开头的 MIME，Legado 据此判断成功
        return newFixedLengthResponse(
            Response.Status.OK,
            audio.mimeType,
            ByteArrayInputStream(audio.bytes),
            audio.bytes.size.toLong(),
        ).apply {
            addHeader("Cache-Control", "no-store")
            addHeader("X-Tts-Provider", config.providerId)
            addHeader("X-Tts-Voice", voice.voiceId)
        }
    }

    private fun readBody(session: IHTTPSession): String {
        val ct = session.headers["content-type"]?.lowercase() ?: ""
        // 表单/多部件走 parseBody；其余（text/plain、application/json、无声明）直接读流
        if (ct.contains("x-www-form-urlencoded") || ct.contains("multipart/form-data")) {
            val map = HashMap<String, String>()
            return try {
                session.parseBody(map)
                map["postData"] ?: ""
            } catch (e: Exception) {
                ""
            }
        }
        // 裸 body：NanoHTTPD 在 getInputStream 前不能调用过 parseBody
        return try {
            val len = session.headers["content-length"]?.toIntOrNull() ?: 0
            if (len <= 0) "" else {
                val buf = ByteArray(len)
                var read = 0
                val ins = session.inputStream
                while (read < len) {
                    val n = ins.read(buf, read, len - read)
                    if (n < 0) break
                    read += n
                }
                String(buf, 0, read, Charsets.UTF_8)
            }
        } catch (e: Exception) {
            ""
        }
    }

    private fun json(code: Int, body: String) = newFixedLengthResponse(
        Response.Status.lookup(code) ?: Response.Status.OK,
        "application/json; charset=utf-8",
        body,
    )

    private fun text(code: Int, body: String) = newFixedLengthResponse(
        Response.Status.lookup(code) ?: Response.Status.OK,
        "text/plain; charset=utf-8",
        body,
    )

    private fun esc(s: String) = s.replace("\\", "\\\\").replace("\"", "\\\"")
}
