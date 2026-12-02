package com.riyadm.wakenudge.missions.math

import kotlin.math.abs

/**
 * Calculator-style progressive hint for a math problem without revealing the exact answer.
 * Level 1 gives a narrow numeric bracket (e.g., "Between 40 and 60").
 * Level 2 adds the last digit and even/odd parity.
 */
data class MathHint(
    val rangeMin: Int,
    val rangeMax: Int,
    val lastDigit: Int,
    val isEven: Boolean,
) {
    companion object {
        fun forAnswer(answer: Int): MathHint {
            val magnitude = abs(answer)
            val span = when {
                magnitude < 20 -> 5
                magnitude < 100 -> 10
                magnitude < 500 -> 25
                else -> 50
            }
            val bucketStart = if (answer >= 0) (answer / span) * span else ((answer - span + 1) / span) * span
            val min = if (bucketStart == answer) (bucketStart - span / 2).coerceAtLeast(if (answer >= 0) 0 else Int.MIN_VALUE) else bucketStart
            val max = if (bucketStart + span == answer) bucketStart + span + (span / 2).coerceAtLeast(2) else bucketStart + span
            val finalMin = minOf(min, answer - 1)
            val finalMax = maxOf(max, answer + 1)
            return MathHint(
                rangeMin = finalMin,
                rangeMax = finalMax,
                lastDigit = abs(answer % 10),
                isEven = answer % 2 == 0,
            )
        }
    }
}
