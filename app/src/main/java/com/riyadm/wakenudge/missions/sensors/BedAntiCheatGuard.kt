package com.riyadm.wakenudge.missions.sensors

import androidx.camera.core.ImageProxy
import kotlin.math.abs
import kotlin.math.sqrt

/** Live anti-cheat posture and environment verdict for physical missions (Steps & Squats). */
enum class BedGuardStatus {
    OK,
    FLAT_IN_BED,
    COVERED_BLANKET,
    CAMERA_STATIC_OR_DARK,
}

/**
 * Pure, JVM-testable anti-bed and environment guard for physical missions.
 *
 * Detects three common ways users try to fake Steps or Squats from bed:
 * 1. Lying flat on a mattress/pillow (gravity concentrated on Z axis, `|gz| / g > 0.82`).
 * 2. Face-down or tucked under a blanket/pillow (proximity sensor near zero).
 * 3. Optional CameraX scene verification: covered lens, pitch-dark blanket, or static ceiling with zero parallax.
 */
class BedPostureGuard(
    private val flatEnterThreshold: Float = 0.82f,
    private val flatExitThreshold: Float = 0.72f,
    private val flatSamplesRequired: Int = 8,
    private val cameraStaleMs: Long = 8_000L,
    private var minLuma: Double = 12.0,
    private var minStdDev: Double = 4.0,
    private var minFrameDiff: Double = 2.4,
) {
    private var gx = 0f
    private var gy = 0f
    private var gz = 0f
    private var hasGravity = false
    private var flatStreak = 0

    var flatInBed: Boolean = false
        private set

    var coveredByBlanket: Boolean = false
        private set

    var cameraDarkOrCovered: Boolean = false
        private set

    private var lastCameraMotionAtMs: Long = -1L

    /** Applies live user/auto-calibrated camera thresholds without resetting posture history. */
    fun updateCalibration(lightThreshold: Int, motionThreshold: Float) {
        minLuma = lightThreshold.coerceIn(4, 40).toDouble()
        minFrameDiff = motionThreshold.coerceIn(0.8f, 6.0f).toDouble()
    }

    /** Updates smoothed gravity vector from a raw accelerometer reading (m/s^2). */
    fun onAccelerometer(x: Float, y: Float, z: Float) {
        if (!hasGravity) {
            gx = x
            gy = y
            gz = z
            hasGravity = true
        } else {
            val alpha = 0.16f
            gx += alpha * (x - gx)
            gy += alpha * (y - gy)
            gz += alpha * (z - gz)
        }
        val mag = sqrt(gx * gx + gy * gy + gz * gz)
        if (mag < 2.0f) return
        val flatRatio = abs(gz) / mag
        if (flatRatio >= flatEnterThreshold) {
            flatStreak++
            if (flatStreak >= flatSamplesRequired) flatInBed = true
        } else if (flatRatio <= flatExitThreshold) {
            flatStreak = 0
            flatInBed = false
        }
    }

    /** Updates proximity sensor state (`distanceCm < maxRange` near zero indicates covered/under blanket). */
    fun onProximity(distanceCm: Float, maxRangeCm: Float) {
        val cutoff = if (maxRangeCm > 0f) minOf(2.5f, maxRangeCm * 0.5f) else 2.5f
        coveredByBlanket = distanceCm < cutoff
    }

    /** Updates optional CameraX scene analysis metrics (pure numbers so this stays JVM-testable). */
    fun onCameraSample(nowMs: Long, meanLuma: Double, lumaStdDev: Double, frameDiff: Double) {
        cameraDarkOrCovered = meanLuma < minLuma || lumaStdDev < minStdDev
        if (!cameraDarkOrCovered && (lastCameraMotionAtMs < 0L || frameDiff >= minFrameDiff)) {
            lastCameraMotionAtMs = nowMs
        }
    }

    /** Computes the current anti-cheat verdict. */
    fun status(strictPosture: Boolean, cameraAssistActive: Boolean, nowMs: Long): BedGuardStatus {
        if (strictPosture) {
            if (coveredByBlanket) return BedGuardStatus.COVERED_BLANKET
            if (flatInBed) return BedGuardStatus.FLAT_IN_BED
        }
        if (cameraAssistActive) {
            if (cameraDarkOrCovered) return BedGuardStatus.CAMERA_STATIC_OR_DARK
            if (lastCameraMotionAtMs > 0L && nowMs - lastCameraMotionAtMs > cameraStaleMs) {
                return BedGuardStatus.CAMERA_STATIC_OR_DARK
            }
        }
        return BedGuardStatus.OK
    }

    fun resetCamera(nowMs: Long) {
        cameraDarkOrCovered = false
        lastCameraMotionAtMs = nowMs
    }
}

/** Lightweight 16x16 luma grid sampler for detecting room movement/parallax without allocating bitmaps. */
internal class CameraMotionSampler(private val grid: Int = 16) {
    private var previous: IntArray? = null

    data class Sample(val meanLuma: Double, val stdDev: Double, val frameDiff: Double)

    fun analyze(image: ImageProxy): Sample {
        val plane = image.planes[0]
        val buffer = plane.buffer
        val samples = IntArray(grid * grid)
        var n = 0
        var sum = 0.0
        var sq = 0.0
        for (gy in 0 until grid) {
            val y = (gy * image.height) / grid
            for (gx in 0 until grid) {
                val x = (gx * image.width) / grid
                val index = y * plane.rowStride + x * plane.pixelStride
                if (index < buffer.limit()) {
                    val v = buffer.get(index).toInt() and 0xFF
                    samples[n++] = v
                    sum += v
                    sq += v * v
                }
            }
        }
        if (n <= 1) return Sample(0.0, 0.0, 0.0)
        val mean = sum / n
        val stdDev = sqrt((sq / n - mean * mean).coerceAtLeast(0.0))
        val prev = previous
        var diff = 0.0
        if (prev != null && prev.size == samples.size) {
            var diffSum = 0.0
            for (i in 0 until n) diffSum += abs(samples[i] - prev[i])
            diff = diffSum / n
        } else {
            diff = 5.0
        }
        previous = samples
        return Sample(mean, stdDev, diff)
    }
}
