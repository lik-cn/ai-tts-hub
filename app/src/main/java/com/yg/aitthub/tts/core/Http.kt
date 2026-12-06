package com.yg.aitthub.tts.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * 共享 HTTP 层。
 * - 统一超时（连接 15s / 读 300s，长文本合成需要长读超时）
 * - 统一错误分类，便于 UI 给可读提示（需求 4：超时/错误提示/重试）
 * - 协程取消时同步取消底层 Call，满足「请求取消」要求
 */
object Http {

    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
        explicitNulls = false
    }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .readTimeout(300, TimeUnit.SECONDS)
            .callTimeout(330, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    /** 发送请求并返回完整响应体字节。非 2xx 会抛出分类后的 TtsError。 */
    suspend fun execute(request: Request): ResponseData = withContext(Dispatchers.IO) {
        val response = client.newCall(request).await()
        response.use { resp ->
            val bytes = resp.body?.bytes() ?: ByteArray(0)
            if (!resp.isSuccessful) throw classifyError(resp.code, bytes, resp.header("Content-Type"))
            ResponseData(
                code = resp.code,
                bytes = bytes,
                contentType = resp.header("Content-Type"),
            )
        }
    }

    /** 仅取文本响应（用于拉音色列表等 JSON 接口）。 */
    suspend fun executeJson(request: Request): JsonElement {
        val data = execute(request)
        val text = data.bytes.toString(Charsets.UTF_8)
        return try {
            json.parseToJsonElement(text)
        } catch (e: Exception) {
            throw TtsError.Parse("响应不是合法 JSON：${text.take(300)}")
        }
    }

    fun jsonBody(payload: String) = payload.toRequestBody(jsonMedia)

    fun buildJsonBody(block: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit): RequestBodyHolder {
        val obj = kotlinx.serialization.json.buildJsonObject(block)
        return RequestBodyHolder(obj.toString().toRequestBody(jsonMedia))
    }

    class RequestBodyHolder(val body: okhttp3.RequestBody)

    /** 把 HTTP 状态码 + 响应体翻译成可读错误。 */
    private fun classifyError(code: Int, bytes: ByteArray, contentType: String?): TtsError {
        val body = runCatching { bytes.toString(Charsets.UTF_8) }.getOrDefault("")
        val snippet = extractErrorMessage(body).ifBlank { body.take(300) }
        return when (code) {
            401, 403 -> TtsError.Auth("鉴权失败（$code）：$snippet")
            402, 429 -> TtsError.Quota("额度或频率受限（$code）：$snippet")
            in 400..499 -> TtsError.BadRequest("请求被拒绝（$code）：$snippet")
            in 500..599 -> TtsError.Network("服务端错误（$code）：$snippet")
            else -> TtsError.Network("HTTP $code：$snippet")
        }
    }

    /** 尽量从各家错误 JSON 里挖出人类可读的 message。 */
    fun extractErrorMessage(body: String): String {
        val el = runCatching { json.parseToJsonElement(body) }.getOrNull() ?: return ""
        val obj = runCatching { el.jsonObject }.getOrNull() ?: return ""
        val keys = listOf("message", "error", "msg", "detail", "code", "error_msg")
        for (k in keys) {
            val v = obj[k]
            if (v is kotlinx.serialization.json.JsonPrimitive && v.isString) return v.content
            if (v != null && v !is kotlinx.serialization.json.JsonPrimitive) return v.toString().take(300)
        }
        return ""
    }

    private suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
        enqueue(object : Callback {
            override fun onResponse(call: Call, response: Response) {
                cont.resume(response)
            }

            override fun onFailure(call: Call, e: IOException) {
                if (cont.isCancelled) return
                cont.resumeWithException(
                    if (e is java.net.SocketTimeoutException) TtsError.Network("请求超时：${e.message}", e)
                    else TtsError.Network("网络错误：${e.message}", e)
                )
            }
        })
        cont.invokeOnCancellation { runCatching { cancel() } }
    }

    data class ResponseData(val code: Int, val bytes: ByteArray, val contentType: String?)
}
