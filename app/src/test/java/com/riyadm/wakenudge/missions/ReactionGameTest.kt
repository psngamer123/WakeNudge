package com.riyadm.wakenudge.missions

import com.riyadm.wakenudge.domain.model.Difficulty
import com.riyadm.wakenudge.missions.reaction.ReactionGame
import com.riyadm.wakenudge.missions.reaction.ReactionPhase
import com.riyadm.wakenudge.missions.reaction.ReactionTapOutcome
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReactionGameTest {

    @Test fun `tapping during WAIT counts as a false start and does not add progress`() {
        val game = ReactionGame(targetHits = 3, difficulty = Difficulty.MEDIUM, random = Random(1))
        assertEquals(ReactionPhase.WAIT, game.phase)

        val outcome = game.tap(nowMs = 1_000L)
        assertEquals(ReactionTapOutcome.FalseStart, outcome)
        assertEquals(ReactionPhase.TOO_EARLY, game.phase)
        assertEquals(1, game.falseStarts)
        assertEquals(0, game.hits)
        assertFalse(game.finished)

        // Extra taps while recovering from a false start are ignored
        assertEquals(ReactionTapOutcome.Ignored, game.tap(nowMs = 1_100L))
        game.beginWait()
        assertEquals(ReactionPhase.WAIT, game.phase)
    }

    @Test fun `slow tap above difficulty ceiling is rejected without incrementing hits`() {
        val game = ReactionGame(targetHits = 2, difficulty = Difficulty.HARD, random = Random(2))
        game.triggerGo(nowMs = 2_000L)
        assertEquals(ReactionPhase.GO, game.phase)

        val slow = game.tap(nowMs = 2_000L + game.maxReactionMs + 150L)
        assertTrue(slow is ReactionTapOutcome.TooSlow)
        assertEquals(ReactionPhase.TOO_SLOW, game.phase)
        assertEquals(0, game.hits)
        assertEquals(null, game.bestMs)
    }

    @Test fun `valid reflex hits track best and average latency until mission completes`() {
        val game = ReactionGame(targetHits = 3, difficulty = Difficulty.MEDIUM, random = Random(3))

        game.triggerGo(nowMs = 1_000L)
        assertEquals(ReactionTapOutcome.Hit(reactionMs = 420L, finished = false), game.tap(nowMs = 1_420L))
        assertEquals(ReactionPhase.WAIT, game.phase)

        game.triggerGo(nowMs = 3_000L)
        assertEquals(ReactionTapOutcome.Hit(reactionMs = 280L, finished = false), game.tap(nowMs = 3_280L))

        game.triggerGo(nowMs = 5_000L)
        assertEquals(ReactionTapOutcome.Hit(reactionMs = 350L, finished = true), game.tap(nowMs = 5_350L))

        assertTrue(game.finished)
        assertEquals(ReactionPhase.DONE, game.phase)
        assertEquals(3, game.hits)
        assertEquals(280L, game.bestMs)
        assertEquals(350L, game.averageMs)
        assertEquals(ReactionTapOutcome.Ignored, game.tap(nowMs = 6_000L))
    }

    @Test fun `difficulty ceilings tighten monotonically and wait delays stay inside bounds`() {
        val ceilings = Difficulty.entries.map(ReactionGame::maxMsFor)
        assertEquals(ceilings.sortedDescending(), ceilings)
        assertTrue(ceilings.distinct().size == Difficulty.entries.size)

        val game = ReactionGame(targetHits = 5, difficulty = Difficulty.EASY, random = Random(4))
        repeat(100) {
            val delay = game.nextWaitDelayMs()
            assertTrue(delay in ReactionGame.MIN_WAIT_MS..ReactionGame.MAX_WAIT_MS)
        }
    }
}
