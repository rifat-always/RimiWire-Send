package com.example.sharedrop.domain

import kotlin.math.min
import kotlin.math.pow

/**
 * Bounded exponential backoff policy for safe automatic reconnection.
 */
class RetryPolicy(
    val maxAttempts: Int = 4,
    val initialDelayMs: Long = 1_500L,
    val maxDelayMs: Long = 15_000L,
    val multiplier: Double = 2.0
) {
    fun shouldRetry(attemptIndex: Int): Boolean = attemptIndex in 0 until maxAttempts

    fun delayForAttempt(attemptIndex: Int): Long {
        if (attemptIndex <= 0) return initialDelayMs.coerceAtMost(maxDelayMs)
        val raw = initialDelayMs * multiplier.pow(attemptIndex.toDouble())
        return min(raw.toLong(), maxDelayMs)
    }
}
