package com.riyadm.wakenudge.missions.sort

import com.riyadm.wakenudge.domain.model.Difficulty
import kotlin.random.Random

enum class SortTapResult { CORRECT, ROUND_COMPLETE, GAME_COMPLETE, WRONG, IGNORED }

/**
 * Pure state machine for the Ascending Order wake-up challenge.
 * Players must scan and tap numbers strictly from lowest to highest across [targetRounds] rounds.
 */
class SequenceSortGame(
    val targetRounds: Int,
    val difficulty: Difficulty,
    private val random: Random = Random.Default,
) {
    var round: Int = 1
        private set
    var numbers: List<Int> = emptyList()
        private set
    private var sortedOrder: List<Int> = emptyList()
    var tappedCount: Int = 0
        private set
    var mistakes: Int = 0
        private set

    val finished: Boolean get() = round > targetRounds
    val nextExpected: Int? get() = sortedOrder.getOrNull(tappedCount)
    val tappedValues: Set<Int> get() = sortedOrder.take(tappedCount).toSet()

    init {
        generateRound()
    }

    fun tap(value: Int): SortTapResult {
        if (finished || value !in numbers) return SortTapResult.IGNORED
        if (value in tappedValues) return SortTapResult.IGNORED
        val expected = nextExpected ?: return SortTapResult.IGNORED
        return if (value == expected) {
            tappedCount++
            if (tappedCount >= sortedOrder.size) {
                round++
                if (round > targetRounds) {
                    SortTapResult.GAME_COMPLETE
                } else {
                    generateRound()
                    SortTapResult.ROUND_COMPLETE
                }
            } else {
                SortTapResult.CORRECT
            }
        } else {
            mistakes++
            // Reset current round progress so mindless guessing cannot finish the round
            tappedCount = 0
            SortTapResult.WRONG
        }
    }

    private fun generateRound() {
        val count = tileCountFor(difficulty)
        val range = rangeFor(difficulty)
        val picked = mutableSetOf<Int>()
        while (picked.size < count) {
            picked += random.nextInt(range.first, range.last + 1)
        }
        val sorted = picked.sorted()
        var shuffled = sorted.shuffled(random)
        if (shuffled == sorted && sorted.size >= 2) {
            shuffled = sorted.reversed()
        }
        sortedOrder = sorted
        numbers = shuffled
        tappedCount = 0
    }

    companion object {
        fun tileCountFor(difficulty: Difficulty): Int = when (difficulty) {
            Difficulty.EASY -> 6
            Difficulty.MEDIUM -> 8
            Difficulty.HARD -> 9
        }

        fun rangeFor(difficulty: Difficulty): IntRange = when (difficulty) {
            Difficulty.EASY -> 1..49
            Difficulty.MEDIUM -> 1..99
            Difficulty.HARD -> -25..75
        }
    }
}
