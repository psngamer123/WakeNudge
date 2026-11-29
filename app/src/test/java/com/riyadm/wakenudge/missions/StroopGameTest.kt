package com.riyadm.wakenudge.missions

import com.riyadm.wakenudge.domain.model.Difficulty
import com.riyadm.wakenudge.missions.stroop.StroopColor
import com.riyadm.wakenudge.missions.stroop.StroopGame
import com.riyadm.wakenudge.missions.stroop.StroopPromptMode
import com.riyadm.wakenudge.missions.stroop.StroopSubmitResult
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StroopGameTest {

    @Test fun `word and ink always differ and expected color is among choices`() {
        val game = StroopGame(targetRounds = 20, difficulty = Difficulty.MEDIUM, random = Random(42))
        var sawInk = false
        var sawWord = false
        repeat(20) {
            val r = game.current
            assertNotEquals("word and ink must clash", r.word, r.ink)
            assertEquals(4, r.choices.size)
            assertTrue(r.word in r.choices)
            assertTrue(r.ink in r.choices)
            if (r.mode == StroopPromptMode.INK_COLOR) sawInk = true else sawWord = true
            val res = game.submit(r.expected)
            if (it < 19) assertEquals(StroopSubmitResult.CORRECT, res)
            else assertEquals(StroopSubmitResult.COMPLETE, res)
        }
        assertTrue(sawInk)
        assertTrue(sawWord)
        assertTrue(game.finished)
    }

    @Test fun `easy always asks for ink color and uses 4 options`() {
        val game = StroopGame(targetRounds = 12, difficulty = Difficulty.EASY, random = Random(7))
        repeat(12) {
            assertEquals(StroopPromptMode.INK_COLOR, game.current.mode)
            assertEquals(4, game.current.choices.size)
            assertEquals(game.current.ink, game.current.expected)
            game.submit(game.current.expected)
        }
        assertTrue(game.finished)
    }

    @Test fun `hard uses 6 options and penalizes solved count on mistake`() {
        val game = StroopGame(targetRounds = 5, difficulty = Difficulty.HARD, random = Random(11))
        assertEquals(6, game.current.choices.size)
        assertEquals(StroopColor.entries.size, game.current.choices.size)

        assertEquals(StroopSubmitResult.CORRECT, game.submit(game.current.expected))
        assertEquals(StroopSubmitResult.CORRECT, game.submit(game.current.expected))
        assertEquals(2, game.solved)

        val wrong = game.current.choices.first { it != game.current.expected }
        assertEquals(StroopSubmitResult.WRONG, game.submit(wrong))
        assertEquals(1, game.mistakes)
        assertEquals(1, game.solved)
        assertFalse(game.finished)
    }
}
