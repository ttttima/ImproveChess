package com.improvechess.analysis

import org.junit.Assert.assertFalse
import com.improvechess.chess.Pos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MoveClassifierTest {
    @Test fun decidedPositions() {
        assertTrue(MoveClassifier.isDecided(-700, -900))   // already lost
        assertTrue(MoveClassifier.isDecided(800, 650))     // winning and still winning
        assertFalse(MoveClassifier.isDecided(800, 100))    // threw the win away: counts
        assertFalse(MoveClassifier.isDecided(200, -700))   // blundered into a lost position: counts
    }

    @Test fun bestMoveOrNoLoss() {
        assertEquals(MoveClass.BEST, MoveClassifier.classify(30, 30, playedBest = true))
        assertEquals(MoveClass.BEST, MoveClassifier.classify(30, 25, playedBest = false))
    }

    @Test fun smallLossIsGood() {
        assertEquals(MoveClass.GOOD, MoveClassifier.classify(50, 25, playedBest = false))
    }

    @Test fun thresholdsFromEqualPosition() {
        assertEquals(MoveClass.INACCURACY, MoveClassifier.classify(0, -100, false)) // ~9 % win chance lost
        assertEquals(MoveClass.MISTAKE, MoveClassifier.classify(0, -150, false))    // ~13.5 %
        assertEquals(MoveClass.BLUNDER, MoveClassifier.classify(0, -300, false))    // ~25 %
    }

    @Test fun losingCentipawnsWhenFarAheadIsLenient() {
        // +9 -> +7 changes little in practical winning chances.
        assertEquals(MoveClass.GOOD, MoveClassifier.classify(900, 700, false))
    }

    @Test fun missingAMateIsABlunder() {
        assertEquals(MoveClass.BLUNDER, MoveClassifier.classify(9_999, 0, false))
    }

    @Test fun cpLossIsClampedAndNeverNegative() {
        assertEquals(500, MoveClassifier.cpLoss(9_999, 500))
        assertEquals(0, MoveClassifier.cpLoss(-50, 20))
    }

    @Test fun accuracyFallsWithLoss() {
        val perfect = MoveClassifier.accuracy(0, 0)
        val inaccurate = MoveClassifier.accuracy(0, -100)
        val blunder = MoveClassifier.accuracy(0, -300)
        assertEquals(100.0, perfect, 0.01)
        assertTrue(inaccurate in 50.0..90.0)
        assertTrue(blunder < inaccurate)
        assertTrue(blunder >= 0.0)
    }

    @Test fun winProbabilityIsSymmetric() {
        assertEquals(50.0, WinProbability.winPct(0), 1e-9)
        assertEquals(100.0, WinProbability.winPct(300) + WinProbability.winPct(-300), 1e-9)
    }
}

class PhaseDetectorTest {
    @Test fun startIsOpening() = assertEquals(Phase.OPENING, PhaseDetector.phaseOf(Pos.START_FEN))

    @Test fun lateFullBoardIsMiddlegame() =
        assertEquals(Phase.MIDDLEGAME, PhaseDetector.phaseOf("r1bq1rk1/pppp1ppp/2n2n2/2b1p3/2B1P3/2NP1N2/PPP2PPP/R1BQ1RK1 w - - 0 15"))

    @Test fun rookEndgame() = assertEquals(Phase.ENDGAME, PhaseDetector.phaseOf("8/5pk1/6p1/8/8/6P1/r4PK1/R7 w - - 0 40"))

    @Test fun earlyQueenTradeIsNotYetEndgame() =
        assertEquals(Phase.OPENING, PhaseDetector.phaseOf("rnb1kbnr/ppp2ppp/8/4p3/4P3/8/PPP2PPP/RNB1KBNR w KQkq - 0 5"))
}
