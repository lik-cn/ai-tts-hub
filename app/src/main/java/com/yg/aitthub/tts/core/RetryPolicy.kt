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
        if (attempt < 1 || initialBackoffMs == 0L) return 0L
        // 先检查翻倍是否超过上限，避免 Long 左移溢出或位数回绕。
        val shift = (attempt - 1).coerceAtMost(63)
        val exp = if (initialBackoffMs > (maxBackoffMs shr shift)) {
            maxBackoffMs
        } else {
            initialBackoffMs shl shift
        }
        if (!jitter) return exp
        // 在允许的偏移区间内抽样，抖动后仍不超过 maxBackoffMs。
        val delta = (exp / 5L).coerceAtLeast(1L)
        val increase = minOf(delta, maxBackoffMs - exp)
        return exp + Random.nextLong(-delta, increase + 1L)
    }

    companion object {
        val DEFAULT = RetryPolicy()
        /** 试听等交互场景：重试更少、延迟更短。 */
        val INTERACTIVE = RetryPolicy(maxAttempts = 2, initialBackoffMs = 250, maxBackoffMs = 1_500)
        /** 制作队列后台场景：更耐心。 */
        val BACKGROUND = RetryPolicy(maxAttempts = 4, initialBackoffMs = 800, maxBackoffMs = 10_000)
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
