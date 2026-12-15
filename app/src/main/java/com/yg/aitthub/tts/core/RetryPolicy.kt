package com.yg.aitthub.tts.core

import kotlinx.coroutines.delay
import kotlin.random.Random

/**
 * 重试策略（契约 §3.4）。指数退避 + 可选抖动，上限封顶。
 */
data class RetryPolicy(
    val maxAttempts: Int = 3,
    val initialBackoffMs: Long = 500,
    val maxBackoffMs: Long = 8_000,
    val jitter: Boolean = true,
) {
    init {
        require(maxAttempts >= 1) { "maxAttempts 至少为 1" }
        require(initialBackoffMs >= 0) { "initialBackoffMs 不能为负" }
        require(maxBackoffMs >= initialBackoffMs) { "maxBackoffMs 不能小于 initialBackoffMs" }
    }

    /** 第 [attempt] 次失败后的退避毫秒（attempt 从 1 开始）。 */
    fun backoffMs(attempt: Int): Long {
        if (attempt < 1) return 0L
        val shifted = (attempt - 1).coerceAtMost(30)
        // 用浮点乘并 clamp 到 maxBackoffMs，避免 `Long shl` 在大位移时溢出成负数
        // （例如 initialBackoffMs=800、shifted=30 会溢出），导致退避时间反为负值。
        val doubled = initialBackoffMs * pow2(shifted)
        val exp = minOf(doubled, maxBackoffMs.toDouble()).toLong().coerceAtLeast(initialBackoffMs)
        if (!jitter || exp <= 0L) return exp
        // ±20% 抖动，避免多请求同频重试形成尖峰
        val delta = (exp * 0.2).coerceAtLeast(1L)
        return (exp - delta + Random.nextLong(0, delta * 2 + 1)).coerceAtLeast(0L)
    }

    companion object {
        val DEFAULT = RetryPolicy()
        /** 试听等交互场景：重试更少、延迟更短。 */
        val INTERACTIVE = RetryPolicy(maxAttempts = 2, initialBackoffMs = 250, maxBackoffMs = 1_500)
        /** 制作队列后台场景：更耐心。 */
        val BACKGROUND = RetryPolicy(maxAttempts = 4, initialBackoffMs = 800, maxBackoffMs = 10_000)

        /** 2^n 的 Double 形式；n 已 clamp 到 30，浮点表示精确且不会溢出 Long。 */
        private fun pow2(n: Int): Double {
            var r = 1.0
            repeat(n.coerceIn(0, 30)) { r *= 2.0 }
            return r
        }
    }
}

/** 错误是否值得在同一厂商内退避重试。鉴权/参数错误重试无意义。 */
fun isRetryableTtsError(e: TtsError): Boolean = when (e) {
    is TtsError.Network, is TtsError.Parse, is TtsError.Quota -> true
    else -> false
}

/** 错误是否值得切换到下一个故障转移厂商。 */
fun isFailoverTtsError(e: TtsError): Boolean = when (e) {
    is TtsError.Network, is TtsError.Parse, is TtsError.Quota -> true
    else -> false
}

/** 在协程里执行退避等待（可被取消）。 */
suspend fun RetryPolicy.waitBackoff(attempt: Int) {
    val ms = backoffMs(attempt)
    if (ms > 0L) delay(ms)
}
