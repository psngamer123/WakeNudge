package com.riyadm.wakenudge.missions.sensors

/** Where the steps of the STEPS mission come from, best source first. */
enum class StepSource { COUNTER, DETECTOR, ACCELEROMETER, NONE }

/** What the phone offers; separated from the Android classes so the choice can be unit tested. */
data class StepSensorAvailability(
    val hasCounter: Boolean,
    val hasDetector: Boolean,
    val hasAccelerometer: Boolean,
    /** True when ACTIVITY_RECOGNITION is granted (always true below Android 10, where the permission does not exist). */
    val permissionGranted: Boolean,
    /** The user chose to count with the motion sensor instead of granting the permission. */
    val preferAccelerometer: Boolean = false,
) {
    fun choose(): StepSource = when {
        preferAccelerometer && hasAccelerometer -> StepSource.ACCELEROMETER
        permissionGranted && hasCounter -> StepSource.COUNTER
        permissionGranted && hasDetector -> StepSource.DETECTOR
        hasAccelerometer -> StepSource.ACCELEROMETER
        else -> StepSource.NONE
    }

    /** Whether asking for the permission would unlock a better source than the one in use. */
    val permissionWouldHelp: Boolean get() = !permissionGranted && (hasCounter || hasDetector)
}

/**
 * Turns the hardware step counter's running total (steps since boot) into steps taken during the mission. The first
 * reading is the baseline, because the counter does not reset between missions. State is plain numbers so it can be
 * kept with `rememberSaveable` across configuration changes; a counter value below the baseline (a reboot mid-mission)
 * re-bases while keeping what was already earned.
 */
class StepCounterTracker(carried: Int = 0, baseline: Float? = null, last: Float? = null) {
    var carried: Int = carried
        private set
    var baseline: Float? = baseline
        private set
    var last: Float? = last
        private set

    /** True when the last hardware counter update jumped faster than human walking and was clamped. */
    var burstClamped: Boolean = false
        private set

    private var lastCounterMs: Long = -1L
    private var lastDetectorMs: Long = -1L

    val steps: Int get() = carried + ((last ?: 0f) - (baseline ?: 0f)).toInt().coerceAtLeast(0)

    fun onCounter(total: Float): Int {
        val base = baseline
        if (base == null) {
            baseline = total
        } else if (total < base) {
            carried += ((last ?: base) - base).toInt().coerceAtLeast(0)
            baseline = total
        }
        last = total
        return steps
    }

    /**
     * Hardware `TYPE_STEP_COUNTER` frequently flushes buffered pre-mission steps in a sudden jump
     * (e.g., +15 steps in 1 second). This rate-limited overload clamps each update to realistic
     * human cadence (max ~3.2 steps/s, max 4 steps per batch) and rebases any phantom excess.
     */
    fun onCounter(total: Float, elapsedMs: Long, allowCredit: Boolean = true): Int {
        burstClamped = false
        val base = baseline
        val prev = last
        if (base == null || prev == null) {
            baseline = total
            last = total
            lastCounterMs = elapsedMs
            return steps
        }
        if (total < prev) {
            // Sensor rebooted or reset mid-mission: bank credited steps and re-base.
            carried += (prev - base).toInt().coerceAtLeast(0)
            baseline = total
            last = total
            lastCounterMs = elapsedMs
            return steps
        }
        val rawDelta = (total - prev).toInt().coerceAtLeast(0)
        if (rawDelta == 0) {
            last = total
            return steps
        }
        if (!allowCredit) {
            // Posture invalid (e.g. lying flat in bed): absorb hardware delta into baseline so it never credits.
            baseline = base + rawDelta
            last = total
            lastCounterMs = elapsedMs
            return steps
        }
        val dtMs = if (lastCounterMs >= 0L) (elapsedMs - lastCounterMs).coerceAtLeast(100L) else 1_000L
        val maxRealistic = ((dtMs / 1_000.0) * MAX_HUMAN_STEPS_PER_SEC).toInt().coerceIn(1, MAX_BATCH_STEPS)
        if (rawDelta > maxRealistic) {
            val excess = rawDelta - maxRealistic
            baseline = base + excess
            burstClamped = true
        }
        last = total
        lastCounterMs = elapsedMs
        return steps
    }

    /** Each step-detector event is exactly one step. */
    fun onDetectorStep(): Int {
        carried += 1
        return steps
    }

    /** Debounced step-detector event preventing rapid vibration/bed-bounce double counts. */
    fun onDetectorStep(elapsedMs: Long, allowCredit: Boolean = true): Int {
        if (!allowCredit) return steps
        if (lastDetectorMs >= 0L && elapsedMs - lastDetectorMs < MIN_STEP_INTERVAL_MS) {
            burstClamped = true
            return steps
        }
        burstClamped = false
        lastDetectorMs = elapsedMs
        carried += 1
        return steps
    }

    /** Steps from the accelerometer fallback (may credit several at once). */
    fun add(count: Int): Int {
        carried += count
        return steps
    }

    fun toSaved(): List<Float> = listOf(carried.toFloat(), baseline ?: Float.NaN, last ?: Float.NaN)

    companion object {
        private const val MAX_HUMAN_STEPS_PER_SEC = 3.2
        private const val MAX_BATCH_STEPS = 4
        private const val MIN_STEP_INTERVAL_MS = 280L

        fun restore(saved: List<Float>): StepCounterTracker =
            StepCounterTracker(saved[0].toInt(), saved[1].takeUnless { it.isNaN() }, saved[2].takeUnless { it.isNaN() })
    }
}
