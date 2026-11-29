package com.riyadm.wakenudge.missions.reaction

import com.riyadm.wakenudge.domain.model.Difficulty
import kotlin.random.Random

enum class ReactionPhase { WAIT, GO, TOO_EARLY, TOO_SLOW, DONE }

sealed interface ReactionTapOutcome {
    data object FalseStart : ReactionTapOutcome
    data class TooSlow(val reactionMs: Long, val maxMs: Long) : ReactionTapOutcome
    data class Hit(val reactionMs: Long, val finished: Boolean) : ReactionTapOutcome
    data object Ignored : ReactionTapOutcome
}

/**
 * Pure state machine for the Reflex Tap wake-up mission. Measures reaction latency from the moment the
 * visual signal flips to GO and rejects both premature taps (false starts) and sluggish half-asleep taps.
 */
class ReactionGame(
    val targetHits: Int,
    val difficulty: Difficulty,
    private val random: Random = Random.Default,
) {
    val maxReactionMs: Long = maxMsFor(difficulty)

    var phase: ReactionPhase = ReactionPhase.WAIT
        private set
    var hits: Int = 0
        private set
    var falseStarts: Int = 0
        private set
    var lastReactionMs: Long? = null
        private set
    private val recorded = mutableListOf<Long>()
    private var signalShownAtMs: Long = 0L

    val bestMs: Long? get() = recorded.minOrNull()
    val averageMs: Long? get() = if (recorded.isEmpty()) null else recorded.sum() / recorded.size
    val finished: Boolean get() = hits >= targetHits

    fun nextWaitDelayMs(): Long = random.nextLong(MIN_WAIT_MS, MAX_WAIT_MS + 1)

    fun beginWait() {
        if (finished) {
            phase = ReactionPhase.DONE
            return
        }
        phase = ReactionPhase.WAIT
    }

    fun triggerGo(nowMs: Long) {
        if (phase != ReactionPhase.WAIT || finished) return
        signalShownAtMs = nowMs
        phase = ReactionPhase.GO
    }

    fun tap(nowMs: Long): ReactionTapOutcome = when (phase) {
        ReactionPhase.WAIT -> {
            falseStarts++
            phase = ReactionPhase.TOO_EARLY
            ReactionTapOutcome.FalseStart
        }
        ReactionPhase.GO -> {
            val elapsed = (nowMs - signalShownAtMs).coerceAtLeast(1L)
            lastReactionMs = elapsed
            if (elapsed > maxReactionMs) {
                phase = ReactionPhase.TOO_SLOW
                ReactionTapOutcome.TooSlow(elapsed, maxReactionMs)
            } else {
                recorded += elapsed
                hits++
                val done = hits >= targetHits
                phase = if (done) ReactionPhase.DONE else ReactionPhase.WAIT
                ReactionTapOutcome.Hit(elapsed, done)
            }
        }
        ReactionPhase.TOO_EARLY, ReactionPhase.TOO_SLOW, ReactionPhase.DONE -> ReactionTapOutcome.Ignored
    }

    companion object {
        const val MIN_WAIT_MS = 1_350L
        const val MAX_WAIT_MS = 3_400L

        fun maxMsFor(difficulty: Difficulty): Long = when (difficulty) {
            Difficulty.EASY -> 1_300L
            Difficulty.MEDIUM -> 850L
            Difficulty.HARD -> 600L
        }
    }
}
