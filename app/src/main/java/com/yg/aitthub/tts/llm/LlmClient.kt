package com.yg.aitthub.tts.llm

import com.yg.aitthub.data.model.LlmConfig
import com.yg.aitthub.tts.core.Http
import com.yg.aitthub.tts.core.TtsError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.putJsonObject
import kotlinx.serialization.json.putJsonArray
import okhttp3.Request

/**
 * OpenAI 兼容的 chat 客户端。
 *
 * 不绑定厂商：baseUrl 填什么都行，只要遵循
 * POST {baseUrl}/chat/completions  { model, messages, temperature, max_tokens }
 * 返回 choices[0].message.content。
 *
 * WorkBuddy 也能用，把 baseUrl 填 https://www.workbuddy.cn/v2 即可，
 * 但它的 token 是账号会话凭证，会过期，稳定性不如标准 API Key。
 */
class LlmClient {

    suspend fun chat(
        cfg: LlmConfig,
        apiKey: String,
        systemPrompt: String,
        userPrompt: String,
        onDelta: ((String) -> Unit)? = null,
    ): String = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) throw TtsError.Auth("未填写 AI 编排服务的 API Key")

        val body = buildJsonObject {
            put("model", cfg.model)
            put("temperature", cfg.temperature.toDouble())
            put("max_tokens", cfg.maxTokens)
            putJsonObject("response_format") { put("type", "json_object") }
            putJsonArray("messages") {
                add(buildJsonObject {
                    put("role", "system")
                    put("content", systemPrompt)
                })
                add(buildJsonObject {
                    put("role", "user")
                    put("content", userPrompt)
                })
            }
        }

        val url = "${cfg.baseUrl.trimEnd('/')}/chat/completions"
        val req = Request.Builder()
            .url(url)
            .post(Http.jsonBody(body.toString()))
            .header("Authorization", "Bearer $apiKey")
            .header("Content-Type", "application/json")
            .build()

        val resp = Http.execute(req)
        val text = resp.bytes.toString(Charsets.UTF_8)
        val root = runCatching { Http.json.parseToJsonElement(text) }
            .getOrElse { throw TtsError.Parse("响应不是 JSON：${text.take(300)}") }

        val content = runCatching {
            root.jsonObject["choices"]!!.jsonArray[0]
                .jsonObject["message"]!!.jsonObject["content"]!!
                .jsonPrimitive.contentOrNull
        }.getOrNull()

        if (content.isNullOrBlank()) {
            // 有些服务把错误塞在 200 响应里
            val err = Http.extractErrorMessage(text)
            throw TtsError.Parse(err.ifBlank { "响应缺少 choices[0].message.content：${text.take(300)}" })
        }

        onDelta?.invoke(content)
        content
    }

    /** 连通性测试：发一句最短的话。 */
    suspend fun test(cfg: LlmConfig, apiKey: String): Result<Long> {
        val start = System.currentTimeMillis()
        return runCatching {
            chat(cfg, apiKey, "请只输出 JSON。", "回复 {\"ok\":true}。")
            System.currentTimeMillis() - start
        }
    }
}
