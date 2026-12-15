package com.yg.aitthub.tts.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RetryPolicyTest {
    @Test fun delayDoublesUntilCap() {
        val policy = RetryPolicy(initialBackoffMs = 500L, maxBackoffMs = 1_500L, jitter = false)
        assertEquals(listOf(0L, 500L, 1_000L, 1_500L, 1_500L), (0..4).map(policy::backoffMs))
        assertEquals(0L, RetryPolicy(initialBackoffMs = 0L).backoffMs(Int.MAX_VALUE))
    }

    @Test fun largeAttemptsAndDelaysSaturateWithoutOverflow() {
        val policy = RetryPolicy(initialBackoffMs = 1L, maxBackoffMs = Long.MAX_VALUE, jitter = false)
        assertEquals(1L shl 62, policy.backoffMs(63))
        assertEquals(Long.MAX_VALUE, policy.backoffMs(64))
        assertEquals(Long.MAX_VALUE, policy.backoffMs(Int.MAX_VALUE))
        assertEquals(Long.MAX_VALUE, policy.copy(initialBackoffMs = Long.MAX_VALUE - 1L).backoffMs(2))
    }

    @Test fun jitterRespectsBothBoundsEvenAtMaximumDelay() {
        val policy = RetryPolicy(initialBackoffMs = 500L, maxBackoffMs = 1_000L)
        val large = policy.copy(initialBackoffMs = Long.MAX_VALUE, maxBackoffMs = Long.MAX_VALUE)
        repeat(128) {
            assertTrue(policy.backoffMs(1) in 400L..600L)
            assertTrue(policy.backoffMs(2) in 800L..1_000L)
            assertTrue(large.backoffMs(1) >= Long.MAX_VALUE - Long.MAX_VALUE / 5L)
        }
    }
}
