package com.yg.aitthub.tts.core

/**
 * 成本统计（V2）。TTS 用用户自填 Key、费用与 WorkBuddy 额度完全隔离（A6）。
 * 这里的「价格」只是本地估算值，不代表厂商最新官方价格，可在 UI 覆盖。
 */

/** 单条计费事件，绝不含密钥/完整请求体。 */
data class CostEvent(
    val providerId: String,
    val configId: String,
    val chars: Int,
    val units: Double,
    val atMillis: Long = System.currentTimeMillis(),
)

/** 累计成本统计。币种统一按 USD 估算，避免混合币种相加失真。 */
data class CostStats(
    val totalUnits: Double = 0.0,
    val currency: String = "USD",
    val totalChars: Int = 0,
    val totalRequests: Int = 0,
    val byProvider: Map<String, ProviderCost> = emptyMap(),
    val recent: List<CostEvent> = emptyList(),
) {
    data class ProviderCost(
        val units: Double = 0.0,
        val chars: Int = 0,
        val requests: Int = 0,
    )

    fun record(event: CostEvent): CostStats {
        val prev = byProvider[event.providerId] ?: ProviderCost()
        val next = byProvider + (event.providerId to ProviderCost(
            units = prev.units + event.units,
            chars = prev.chars + event.chars,
            requests = prev.requests + 1,
        ))
        return copy(
            totalUnits = totalUnits + event.units,
            totalChars = totalChars + event.chars,
            totalRequests = totalRequests + 1,
            byProvider = next,
            recent = (listOf(event) + recent).take(50),
        )
    }

    companion object { val EMPTY = CostStats() }
}

/** 单次估算结果。 */
data class CostEstimate(
    val providerId: String,
    val chars: Int,
    val units: Double,
    val currency: String = "USD",
    val note: String = "本地估算，实际以厂商账单为准",
)

/** 每 1000 字符的 USD 估算单价。未列出的厂商按 0 计。 */
object CostTable {
    private val per1kCharsUsd: Map<String, Double> = mapOf(
        "mimo" to 0.0,          // 免费/订阅制
        "multitts" to 0.0,      // 自建转发器
        "custom" to 0.0,        // 自定义端点由用户自行承担
        "fish" to 0.004,
        "cosyvoice" to 0.003,
        "openai" to 0.015,
        "elevenlabs" to 0.015,
        "azure" to 0.015,
        "google" to 0.016,
        "volcengine" to 0.003,
        "iflytek" to 0.004,
        "minimax" to 0.004,
    )

    fun rateOf(providerId: String): Double = per1kCharsUsd[providerId] ?: 0.0

    fun estimate(providerId: String, chars: Int): CostEstimate = CostEstimate(
        providerId = providerId,
        chars = chars,
        units = if (chars <= 0) 0.0 else rateOf(providerId) * chars / 1000.0,
    )
}
