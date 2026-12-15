package com.yg.aitthub.tts.core

/**
 * 自定义 HTTP 接口驱动配置（V2 新增）。
 *
 * 用户可完全自填 URL / 请求体模板 / 响应提取路径，用于接入任意遵循
 * JSON-over-HTTP 的 TTS 服务（含 OpenAI 兼容自定义端点）。
 *
 * 模板占位符（大小写敏感，前后不留空格）：
 * - URL：`{baseUrl}` `{model}` `{voiceId}` `{format}` `{sampleRate}`
 * - Body：`{text}` `{voiceId}` `{model}` `{format}` `{sampleRate}`
 *         `{speed}` `{volume}` `{instructions}`
 * 占位符替换统一做 JSON 字符串转义，避免 text 中的引号/换行破坏 body。
 *
 * [responsePath] 取值：
 * - `""` / `raw` / `binary`：响应体即音频字节
 * - JSON 点路径，如 `audio`、`data.audio`、`data.base64`：取该节点字符串，
 *   再按 [audioEncoding] 解码
 */
data class CustomEndpointConfig(
    val urlTemplate: String,
    val bodyTemplate: String = "{\"text\":\"{text}\",\"voice\":\"{voiceId}\"}",
    val responsePath: String = "raw",
    val headers: Map<String, String> = emptyMap(),
    val method: String = "POST",
    /** raw | base64 | hex（仅当 responsePath 指向字符串节点时生效） */
    val audioEncoding: String = "raw",
    val mimeType: String = "audio/mpeg",
    /** 是否注入 Authorization: Bearer <apiKey>；关掉可走纯自定义鉴权头 */
    val useBearer: Boolean = true,
) {
    companion object {
        /** OpenAI /audio/speech 兼容端点的快捷模板。 */
        fun openAiSpeech(baseUrl: String, model: String) = CustomEndpointConfig(
            urlTemplate = "${baseUrl.trimEnd('/')}/audio/speech",
            bodyTemplate = "{\"model\":\"$model\",\"input\":\"{text}\",\"voice\":\"{voiceId}\"," +
                "\"response_format\":\"{format}\",\"speed\":{speed}}",
            responsePath = "raw",
            mimeType = "audio/mpeg",
        )
    }
}
