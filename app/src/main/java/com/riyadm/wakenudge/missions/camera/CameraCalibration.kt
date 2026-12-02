package com.riyadm.wakenudge.missions.camera

import com.riyadm.wakenudge.domain.model.Difficulty
import com.riyadm.wakenudge.missions.photo.PhotoMatcher
import kotlin.math.roundToInt

/** Saved or computed calibration parameters for camera-based wake-up detection (Photo, QR, Steps/Squats assist). */
data class CameraCalibrationProfile(
    val lightThreshold: Int = DEFAULT_LIGHT_THRESHOLD,
    val motionThreshold: Float = DEFAULT_MOTION_THRESHOLD,
    val photoMatchOffset: Float = DEFAULT_PHOTO_MATCH_OFFSET,
    val autoTorch: Boolean = true,
    val ambientLuma: Int = -1,
) {
    companion object {
        const val DEFAULT_LIGHT_THRESHOLD = 12
        const val DEFAULT_MOTION_THRESHOLD = 2.4f
        const val DEFAULT_PHOTO_MATCH_OFFSET = 0f
        const val MIN_LIGHT_THRESHOLD = 4
        const val MAX_LIGHT_THRESHOLD = 40
        const val MIN_MOTION_THRESHOLD = 0.8f
        const val MAX_MOTION_THRESHOLD = 6.0f
        const val MIN_PHOTO_OFFSET = -0.12f
        const val MAX_PHOTO_OFFSET = 0.10f
    }
}

enum class LightQuality {
    TOO_DARK,
    DIM,
    OPTIMAL,
    BRIGHT,
}

/** Pure JVM-testable camera calibration math for room lighting, sensor noise floor, and photo match tolerance. */
object CameraCalibration {

    /**
     * Computes optimal detection thresholds from a live ambient room measurement.
     *
     * - Dim bedrooms lower the light cutoff so normal morning shadows don't falsely lock out the user,
     *   while slightly relaxing photo matching tolerance and enabling auto-torch.
     * - Bright rooms raise the light cutoff so a covered lens is detected immediately and keep strict matching.
     * - Motion threshold sits safely above the camera's measured static sensor noise floor.
     */
    fun autoCalibrateFromRoom(
        ambientLuma: Double,
        ambientStdDev: Double,
        baselineNoiseDiff: Double,
    ): CameraCalibrationProfile {
        val luma = ambientLuma.coerceIn(0.0, 255.0)
        val noise = baselineNoiseDiff.coerceIn(0.0, 10.0)
        val std = ambientStdDev.coerceIn(0.0, 128.0)

        val lightThreshold = when {
            luma < 24.0 -> (luma * 0.35).roundToInt().coerceIn(CameraCalibrationProfile.MIN_LIGHT_THRESHOLD, 9)
            luma < 75.0 -> (luma * 0.22).roundToInt().coerceIn(8, 16)
            luma < 150.0 -> (luma * 0.18).roundToInt().coerceIn(14, 26)
            else -> (luma * 0.16).roundToInt().coerceIn(20, 34)
        }

        // Motion threshold must stay clearly above stationary sensor grain while remaining responsive.
        val motionRaw = (noise * 1.45 + 1.05).coerceIn(
            CameraCalibrationProfile.MIN_MOTION_THRESHOLD.toDouble(),
            CameraCalibrationProfile.MAX_MOTION_THRESHOLD.toDouble(),
        )
        val motionThreshold = ((motionRaw * 10.0).roundToInt() / 10.0).toFloat()

        // Dim or low-contrast scenes benefit from slightly more forgiving photo similarity matching.
        val photoOffset = when {
            luma < 32.0 || std < 14.0 -> -0.06f
            luma < 65.0 -> -0.03f
            luma > 155.0 && std >= 28.0 -> 0.02f
            else -> 0.0f
        }

        val autoTorch = luma < 110.0

        return CameraCalibrationProfile(
            lightThreshold = lightThreshold,
            motionThreshold = motionThreshold,
            photoMatchOffset = photoOffset,
            autoTorch = autoTorch,
            ambientLuma = luma.roundToInt(),
        )
    }

    /** Applies the user's calibrated offset to [PhotoMatcher.thresholdFor], clamped to a safe range. */
    fun adjustedPhotoThreshold(difficulty: Difficulty, offset: Float): Float {
        val base = PhotoMatcher.thresholdFor(difficulty)
        val clampedOffset = offset.coerceIn(
            CameraCalibrationProfile.MIN_PHOTO_OFFSET,
            CameraCalibrationProfile.MAX_PHOTO_OFFSET,
        )
        return (base + clampedOffset).coerceIn(0.48f, 0.88f)
    }

    fun classifyLight(meanLuma: Double, lightThreshold: Int): LightQuality = when {
        meanLuma < lightThreshold -> LightQuality.TOO_DARK
        meanLuma < (lightThreshold * 2.2).coerceAtLeast(35.0) -> LightQuality.DIM
        meanLuma <= 185.0 -> LightQuality.OPTIMAL
        else -> LightQuality.BRIGHT
    }
}
