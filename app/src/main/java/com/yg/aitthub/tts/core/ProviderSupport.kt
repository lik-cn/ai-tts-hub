package com.yg.aitthub.tts.core

import kotlinx.coroutines.CancellationException
import okhttp3.Request

/**
 * Provider 共享 helper。
 *
 * 收敛 5 家厂商重复的输入校验、MIME 推断、Bearer 头构造、
 * 额外请求头注入与 testConnection 的错误/计时模板。
 * 这里只放「各家一致」的部分；厂商差异仍留在各自 Provider 内。
 *
 * 注意：这些方法只改变代码组织，不改变任何一家厂商的请求体、
 * 请求 URL、响应头或协议字段。
 */
object ProviderSupport {

    /**
     * 统一 testConnection 的计时与错误映射。
     * [probe] 只负责探测并返回成功文案，失败要么抛 [TtsError]，
     * 要么由 [failurePrefix] 兜底成可操作提示。
     */
    suspend fun testConnection(
        /** 失败文案前缀；MultiTTS 等本地引擎用它给出可操作提示 */
        failurePrefix: String = "",
        probe: suspend () -> String,
    ): ConnectionTestResult {
        val start = System.currentTimeMillis()
        return try {
            ConnectionTestResult(true, probe(), System.currentTimeMillis() - start)
        } catch (e: CancellationException) {
            // 取消是正常路径，必须重抛，不能被 testConnection 吞成"连接失败"
            throw e
        } catch (e: TtsError) {
            ConnectionTestResult(false, failureText(failurePrefix, e.message), System.currentTimeMillis() - start)
        } catch (e: Exception) {
            ConnectionTestResult(false, failureText(failurePrefix, e.message), System.currentTimeMillis() - start)
        }
    }

    private fun failureText(prefix: String, message: String?): String =
        listOf(prefix, message ?: "未知错误")
            .filter { it.isNotBlank() }
            .joinToString("：")

    /**
     * 合成前统一校验。文案可由厂商覆盖（reference_id / voice 的叫法不同）。
     */
    fun validateSynthesizeInput(
        text: String,
        voiceId: String,
        textMessage: String = "待合成文本为空",
        voiceMessage: String = "未选择音色",
    ) {
        if (text.isBlank()) throw TtsError.BadRequest(textMessage)
        if (voiceId.isBlank()) throw TtsError.BadRequest(voiceMessage)
    }

    /** 统一 Bearer 头值，禁止各厂商手写字符串拼接。 */
    fun bearer(apiKey: String): String = "Bearer $apiKey"

    /** 注入用户配置的额外请求头。 */
    fun applyExtraHeaders(builder: Request.Builder, ctx: ProviderContext) {
        ctx.extraHeaders.forEach { (k, v) -> builder.header(k, v) }
    }

    /**
     * 格式 → MIME。wav / pcm / pcm16 通用；[audioOnlyFormats] 声明该厂商
     * 额外支持的压缩格式（如 opus / aac / flac），其余一律回落 audio/mpeg。
     * 返回值与原先各家私有 mimeFor 逐一核对一致，不改变对外协议。
     */
    fun mimeTypeFor(
        format: String,
        vararg audioOnlyFormats: String,
        pcm16AsPcm: Boolean = false,
    ): String {
        val f = format.lowercase()
        return when (f) {
            "wav" -> "audio/wav"
            "pcm" -> "audio/pcm"
            "pcm16" -> if (pcm16AsPcm) "audio/pcm" else "audio/mpeg"
            else -> if (f in audioOnlyFormats) "audio/$f" else "audio/mpeg"
        }
    }
}
