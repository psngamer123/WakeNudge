package com.riyadm.wakenudge.missions

import com.riyadm.wakenudge.domain.model.Difficulty
import com.riyadm.wakenudge.missions.sort.SequenceSortGame
import com.riyadm.wakenudge.missions.sort.SortTapResult
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SequenceSortGameTest {

    @Test fun `tapping numbers strictly in ascending order completes rounds and game`() {
        val game = SequenceSortGame(targetRounds = 2, difficulty = Difficulty.EASY, random = Random(3))
        assertEquals(6, game.numbers.size)
        assertTrue(game.numbers.all { it in 1..49 })
        assertEquals(6, game.numbers.toSet().size)

        val round1Sorted = game.numbers.sorted()
        round1Sorted.dropLast(1).forEach { n ->
            assertEquals(SortTapResult.CORRECT, game.tap(n))
        }
        assertEquals(SortTapResult.ROUND_COMPLETE, game.tap(round1Sorted.last()))
        assertEquals(2, game.round)
        assertEquals(0, game.tappedCount)

        val round2Sorted = game.numbers.sorted()
        round2Sorted.dropLast(1).forEach { n ->
            assertEquals(SortTapResult.CORRECT, game.tap(n))
        }
        assertEquals(SortTapResult.GAME_COMPLETE, game.tap(round2Sorted.last()))
        assertTrue(game.finished)
    }

    @Test fun `wrong tap resets round progress and already tapped tiles are ignored`() {
        val game = SequenceSortGame(targetRounds = 1, difficulty = Difficulty.MEDIUM, random = Random(9))
        assertEquals(8, game.numbers.size)
        val sorted = game.numbers.sorted()

        assertEquals(SortTapResult.CORRECT, game.tap(sorted[0]))
        assertEquals(SortTapResult.IGNORED, game.tap(sorted[0]))
        assertEquals(SortTapResult.CORRECT, game.tap(sorted[1]))
        assertEquals(2, game.tappedCount)

        assertEquals(SortTapResult.WRONG, game.tap(sorted.last()))
        assertEquals(1, game.mistakes)
        assertEquals(0, game.tappedCount)
        assertFalse(game.finished)
        assertEquals(sorted[0], game.nextExpected)
    }

    @Test fun `hard difficulty has 9 tiles with negative and positive range`() {
        val game = SequenceSortGame(targetRounds = 1, difficulty = Difficulty.HARD, random = Random(15))
        assertEquals(9, game.numbers.size)
        assertTrue(game.numbers.all { it in -25..75 })
        assertTrue(game.numbers.sorted().zipWithNext().all { (a, b) -> a < b })
    }
}
