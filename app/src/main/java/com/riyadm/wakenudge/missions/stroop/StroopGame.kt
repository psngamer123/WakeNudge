package com.riyadm.wakenudge.missions.stroop

import com.riyadm.wakenudge.domain.model.Difficulty
import kotlin.random.Random

enum class StroopColor { RED, BLUE, GREEN, YELLOW, PURPLE, ORANGE }

enum class StroopPromptMode { INK_COLOR, WORD_MEANING }

data class StroopRound(
    val word: StroopColor,
    val ink: StroopColor,
    val mode: StroopPromptMode,
    val choices: List<StroopColor>,
) {
    val expected: StroopColor
        get() = if (mode == StroopPromptMode.INK_COLOR) ink else word
}

enum class StroopSubmitResult { CORRECT, COMPLETE, WRONG }

/**
 * Pure state machine for the Stroop Color Trap wake-up challenge.
 * Forces prefrontal cognitive control by pairing mismatched color words and ink colors.
 */
class StroopGame(
    val targetRounds: Int,
    val difficulty: Difficulty,
    private val random: Random = Random.Default,
) {
    var solved: Int = 0
        private set
    var mistakes: Int = 0
        private set
    var current: StroopRound = generateRound()
        private set

    val finished: Boolean get() = solved >= targetRounds

    fun submit(choice: StroopColor): StroopSubmitResult {
        if (finished) return StroopSubmitResult.COMPLETE
        return if (choice == current.expected) {
            solved++
            if (solved >= targetRounds) {
                StroopSubmitResult.COMPLETE
            } else {
                current = generateRound()
                StroopSubmitResult.CORRECT
            }
        } else {
            mistakes++
            if (difficulty == Difficulty.HARD && solved > 0) solved--
            current = generateRound()
            StroopSubmitResult.WRONG
        }
    }

    private fun generateRound(): StroopRound {
        val pool = StroopColor.entries
        val word = pool[random.nextInt(pool.size)]
        val inkCandidates = pool.filter { it != word }
        val ink = inkCandidates[random.nextInt(inkCandidates.size)]
        val mode = when (difficulty) {
            Difficulty.EASY -> StroopPromptMode.INK_COLOR
            Difficulty.MEDIUM, Difficulty.HARD ->
                if (random.nextBoolean()) StroopPromptMode.INK_COLOR else StroopPromptMode.WORD_MEANING
        }
        val optionCount = if (difficulty == Difficulty.HARD) 6 else 4
        val distractors = pool.filter { it != word && it != ink }.shuffled(random).take(optionCount - 2)
        val choices = (listOf(word, ink) + distractors).distinct().shuffled(random)
        return StroopRound(word = word, ink = ink, mode = mode, choices = choices)
    }
}
