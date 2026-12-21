package com.improvechess.engine

import com.improvechess.chess.Pos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class AdaptiveProfileTest {
    @Test fun fewMovesFallBackToDefault() {
        val p = AdaptiveProfile(List(5) { 0 })
        assertTrue(p.usesDefault)
        assertTrue(AdaptiveProfile.DEFAULT_LOSSES.contains(p.sampleTarget(Random(1))))
    }

    @Test fun enoughMovesUseTheUsersLosses() {
        val losses = List(30) { if (it % 10 == 0) 300 else 10 }
        val p = AdaptiveProfile(losses)
        assertFalse(p.usesDefault)
        assertEquals(39, p.averageLoss)
        assertEquals(0.1, p.seriousShare, 1e-9)
        repeat(50) { assertTrue(p.sampleTarget(Random(it)) in setOf(10, 300)) }
    }

    @Test fun lossesAreClamped() {
        val p = AdaptiveProfile(List(25) { 5000 } + listOf(-40))
        assertEquals(AdaptiveProfile.MAX_LOSS, p.losses.max())
        assertEquals(0, p.losses.min())
    }
}

class AdaptivePickerTest {
    private val fen = Pos.START_FEN
    private val lines = listOf(
        PvLine(1, 10, Score(cp = 30), listOf("e2e4")),
        PvLine(2, 10, Score(cp = 0), listOf("b1c3")),    // loss 30
        PvLine(3, 10, Score(cp = -120), listOf("a2a4")),  // loss 150
        PvLine(4, 10, Score(cp = -370), listOf("g2g4")),  // loss 400
    )

    @Test fun preciseTargetPlaysTheBestMove() =
        assertEquals("e2e4", AdaptivePicker.pick(fen, lines, "e2e4", targetLoss = 0, random = Random(1)))

    @Test fun picksTheCandidateClosestToTheTargetLoss() {
        assertEquals("a2a4", AdaptivePicker.pick(fen, lines, "e2e4", targetLoss = 160, random = Random(1)))
        assertEquals("g2g4", AdaptivePicker.pick(fen, lines, "e2e4", targetLoss = 700, random = Random(1)))
    }

    @Test fun nearTiesChooseAmongCloseCandidates() {
        val picks = (0 until 40).map { AdaptivePicker.pick(fen, lines, "e2e4", targetLoss = 15, random = Random(it)) }.toSet()
        assertEquals(setOf("e2e4", "b1c3"), picks)
    }

    @Test fun doesNotWalkIntoMateForAnOrdinaryTarget() {
        val withMate = listOf(
            PvLine(1, 10, Score(cp = 0), listOf("e2e4")),
            PvLine(2, 10, Score(mate = -2), listOf("f2f3")),
        )
        val small = AdaptivePicker.pick(fen, withMate, "e2e4", targetLoss = 300, random = Random(1))
        assertEquals("e2e4", small)
    }

    @Test fun noLinesFallsBackToEngineMove() =
        assertEquals("d2d4", AdaptivePicker.pick(fen, emptyList(), "d2d4", targetLoss = 100, random = Random(1)))
}

class BotLevelNamesTest {
    @Test fun adaptiveHasItsOwnName() {
        assertEquals("Adaptive", BotLevels.name(BotLevels.ADAPTIVE))
        assertEquals("level 4", BotLevels.name(4))
        assertTrue(BotLevels.isAdaptive(0))
        assertFalse(BotLevels.isAdaptive(1))
    }
}

class AdaptiveTunerTest {
    @Test fun fewGamesNoCorrection() = assertEquals(1.0, AdaptiveTuner.scaleFor(listOf(0.0, 0.0)), 1e-9)

    @Test fun evenResultsNoCorrection() =
        assertEquals(1.0, AdaptiveTuner.scaleFor(listOf(1.0, 0.0, 0.5, 1.0, 0.0)), 1e-9)

    @Test fun losingMakesTheBotWeaker() {
        assertEquals(1.5, AdaptiveTuner.scaleFor(List(10) { 0.0 }), 1e-9)
        assertTrue(AdaptiveTuner.scaleFor(listOf(0.0, 0.0, 1.0, 0.0, 0.5)) > 1.0)
    }

    @Test fun winningMakesTheBotStronger() =
        assertEquals(0.76, AdaptiveTuner.scaleFor(List(10) { 1.0 }), 1e-9)

    @Test fun onlyTheLastTenGamesCount() =
        assertEquals(1.0, AdaptiveTuner.scaleFor(List(20) { 0.0 } + List(5) { 1.0 } + List(5) { 0.0 }), 1e-9)

    @Test fun scaleAppliesToSampledLosses() =
        assertEquals(150, AdaptiveProfile(List(30) { 100 }, scale = 1.5).sampleTarget(Random(1)))
}
