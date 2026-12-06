package com.yg.aitthub.tts.core

/**
 * 每个 TTS 厂商一个独立实现，互不影响（需求 5.2、5.6）。
 *
 * 新增厂商只需：
 * 1. 实现本接口
 * 2. 在 ProviderRegistry 注册
 * 3. 定义对应的 ApiKind 枚举值
 * 已有厂商代码无需改动。
 */
interface TtsProvider {

    /** 唯一标识，与 ApiConfig.providerId 对应 */
    val id: String

    /** 展示名 */
    val displayName: String

    /** 能力声明，决定 UI 显示哪些控件 */
    val capabilities: ProviderCapabilities

    /** 该厂商默认 Base URL，新建配置时预填 */
    val defaultBaseUrl: String

    /** 该厂商默认模型名 */
    val defaultModel: String

    /**
     * 拉取音色列表。
     * 不支持自动拉取的厂商（capabilities.voiceList == false）直接抛 UnsupportedOperationException，
     * UI 侧应改用手动填写 Voice ID。
     */
    suspend fun fetchVoices(ctx: ProviderContext): List<Voice>

    /**
     * 真实调用 API 合成音频。必须返回真实音频字节，不得返回占位音频。
     * @param onProgress 可选进度回调（0f..1f），用于流式场景
     */
    suspend fun synthesize(
        ctx: ProviderContext,
        text: String,
        params: TtsParams,
        onProgress: ((Float) -> Unit)? = null,
    ): TtsAudio

    /**
     * 连通性测试。默认实现：拉一次音色列表或用极短文本合成。
     * 厂商可覆盖为更轻量的探测（如 /models 接口）。
     */
    suspend fun testConnection(ctx: ProviderContext): ConnectionTestResult
}

/**
 * Provider 运行期上下文：已解密好的密钥 + 用户配置。
 * 密钥只在此处短暂存在，不落盘明文、不写日志。
 */
data class ProviderContext(
    val baseUrl: String,
    val apiKey: String,
    val model: String,
    /** 用户配置里的额外请求头 */
    val extraHeaders: Map<String, String> = emptyMap(),
    /** 用户配置里的额外查询参数 */
    val extraQuery: Map<String, String> = emptyMap(),
)

data class ConnectionTestResult(
    val ok: Boolean,
    val message: String,
    val latencyMs: Long? = null,
)
