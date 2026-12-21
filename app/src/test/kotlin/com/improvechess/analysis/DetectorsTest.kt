package com.improvechess.analysis

import com.improvechess.chess.Color
import com.improvechess.chess.Pos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every detector is tested on fixed FEN positions with hand-supplied engine facts, so the
 * tests are deterministic and independent of Stockfish.
 */
class DetectorsTest {
    private fun ctx(
        fen: String,
        uci: String,
        before: Int = 0,
        after: Int = -300,
        best: String? = null,
        reply: String? = null,
        cls: MoveClass? = null,
        think: Long = 0,
        median: Long = 0,
        gap: Int? = null,
        previous: List<String> = emptyList(),
        line: List<String> = emptyList(),
    ): MoveContext {
        val pos = Pos.fromFen(fen)
        return MoveContext(
            user = if (pos.whiteToMove) Color.WHITE else Color.BLACK,
            fenBefore = fen,
            uci = uci,
            evalBefore = before,
            evalAfter = after,
            bestMove = best,
            opponentBestReply = reply,
            classification = cls ?: MoveClassifier.classify(before, after, best == uci),
            phase = PhaseDetector.phaseOf(fen),
            thinkMs = think,
            medianThinkMs = median,
            secondBestGapCp = gap,
            previousUserMoves = previous,
            opponentLine = line,
        )
    }

    // --- Mates -------------------------------------------------------------------------

    private val backRank = "6k1/5ppp/8/8/8/8/5PPP/R5K1 w - - 0 1"

    @Test fun missedMateInOne() {
        assertTrue(Detectors.missedMate.detect(ctx(backRank, "h2h3", before = 9_999, after = 500, best = "a1a8")))
    }

    @Test fun playingTheMateIsNotMissingIt() {
        assertFalse(Detectors.missedMate.detect(ctx(backRank, "a1a8", before = 9_999, after = 10_000, best = "a1a8")))
    }

    @Test fun allowedMate() {
        val fen = "3r2k1/5ppp/8/8/8/8/5PPP/4R1K1 w - - 0 1"
        assertTrue(Detectors.allowedMate.detect(ctx(fen, "e1e2", before = 0, after = -9_998, reply = "d8d1")))
        // Already lost to a forced mate: not newly allowed.
        assertFalse(Detectors.allowedMate.detect(ctx(fen, "e1e2", before = -9_997, after = -9_998)))
    }

    // --- Material ----------------------------------------------------------------------

    @Test fun hungPieceUndefended() {
        val fen = "3q3k/8/8/8/8/2N5/8/7K w - - 0 1"
        assertTrue(Detectors.hungPiece.detect(ctx(fen, "c3d5", reply = "d8d5")))
    }

    @Test fun hungPieceDefendedButTakenByCheaperPiece() {
        val fen = "4k3/8/8/3p4/8/1P6/8/4KB2 w - - 0 1"
        assertTrue(Detectors.hungPiece.detect(ctx(fen, "f1c4", reply = "d5c4")))
    }

    @Test fun hungPieceLostAfterACheckInTheEngineLine() {
        // Rb4?? is not attacked yet, but Qd4+ wins it after the king moves.
        val fen = "3q2k1/8/8/8/8/8/8/1R4K1 w - - 0 1"
        val c = ctx(fen, "b1b4", reply = "d8d4", line = listOf("d8d4", "g1h1", "d4b4"))
        assertEquals(5, Detectors.lineMaterialLoss(c))
        assertTrue(Detectors.hungPiece.detect(c))
    }

    @Test fun hungPawnWhenUndefended() {
        val fen = "4k3/8/8/3p4/8/8/8/3QK3 b - - 0 1"
        // Black makes a king move; the d5 pawn is undefended and the queen takes it.
        assertTrue(Detectors.hungPiece.detect(ctx(fen, "e8e7", reply = "d1d5")))
    }

    @Test fun equalTradeInTheLineIsNotAHang() {
        val fen = "4k3/8/8/3r4/8/8/8/3RK3 w - - 0 1"
        val c = ctx(fen, "e1e2", reply = "d5d1", line = listOf("d5d1", "e2d1"))
        assertEquals(0, Detectors.lineMaterialLoss(c))
    }

    @Test fun hungPieceNotWhenReplyIsQuiet() {
        val fen = "3q3k/8/8/8/P7/2N5/8/7K w - - 0 1"
        assertFalse(Detectors.hungPiece.detect(ctx(fen, "c3b5", reply = "d8d7")))
    }

    @Test fun missedFreeCapture() {
        val fen = "4k3/8/8/4n3/3Q4/8/P7/4K3 w - - 0 1"
        assertTrue(Detectors.missedFreeCapture.detect(ctx(fen, "a2a3", before = 300, after = 0, best = "d4e5")))
    }

    @Test fun defendedPieceForQueenIsNotFree() {
        val fen = "4k3/8/3p4/4n3/3Q4/8/P7/4K3 w - - 0 1"
        assertFalse(Detectors.missedFreeCapture.detect(ctx(fen, "a2a3", before = 300, after = 0, best = "d4e5")))
    }

    // --- Tactics -----------------------------------------------------------------------

    @Test fun missedKnightForkOfKingAndRook() {
        val fen = "r3k3/8/8/1N6/8/8/8/4K3 w - - 0 1"
        assertTrue(Detectors.missedFork.detect(ctx(fen, "e1e2", before = 450, after = 0, best = "b5c7")))
        assertFalse(Detectors.missedFork.detect(ctx(fen, "b5c7", before = 450, after = 450, best = "b5c7")))
    }

    @Test fun missedPin() {
        val fen = "4k3/8/2n5/8/8/8/8/4KB2 w - - 0 1"
        val c = ctx(fen, "e1d2", before = 200, after = 0, best = "f1b5")
        assertTrue(Detectors.missedPin.detect(c))
        assertFalse(Detectors.missedSkewer.detect(c))
    }

    @Test fun missedSkewer() {
        val fen = "8/8/8/3k2q1/8/8/8/R3K3 w - - 0 1"
        val c = ctx(fen, "e1e2", before = 800, after = -500, best = "a1a5")
        assertTrue(Detectors.missedSkewer.detect(c))
        assertFalse(Detectors.missedPin.detect(c))
    }

    // --- Opening habits ----------------------------------------------------------------

    @Test fun samePieceTwiceInOpening() {
        val fen = "rnbqkbnr/ppp1pppp/8/3p4/8/5N2/PPPPPPPP/RNBQKB1R w KQkq d6 0 2"
        assertTrue(Detectors.samePieceTwice.detect(ctx(fen, "f3g5", before = 20, after = -60, previous = listOf("g1f3"))))
        assertFalse(Detectors.samePieceTwice.detect(ctx(fen, "b1c3", before = 20, after = -60, previous = listOf("g1f3"))))
    }

    @Test fun lateCastling() {
        val fen = "r1bq1rk1/pppp1ppp/2n2n2/2b1p3/2B1P3/2NP1N2/PPP2PPP/R1BQK2R w KQ - 0 15"
        assertTrue(Detectors.lateCastling.detect(ctx(fen, "h2h3", before = 0, after = -100)))
        val early = fen.replace(" 0 15", " 0 8")
        assertFalse(Detectors.lateCastling.detect(ctx(early, "h2h3", before = 0, after = -100)))
        assertFalse(Detectors.lateCastling.detect(ctx(fen, "e1g1", before = 0, after = -100)))
    }

    @Test fun undevelopedPieces() {
        val fen = "r1bq1rk1/pppp1ppp/2n2n2/2b1p3/2B1P3/3P1N2/PPP2PPP/RNBQ1RK1 w - - 0 14"
        assertEquals(2, Detectors.undevelopedMinors(Pos.fromFen(fen), Color.WHITE))
        assertTrue(Detectors.undevelopedPieces.detect(ctx(fen, "a2a3", before = 0, after = -100)))
        assertFalse(Detectors.undevelopedPieces.detect(ctx(fen.replace(" 0 14", " 0 10"), "a2a3", before = 0, after = -100)))
    }

    @Test fun earlyQueenSortie() {
        val fen = "rnbqkbnr/pppp1ppp/8/4p3/4P3/8/PPPP1PPP/RNBQKBNR w KQkq e6 0 2"
        assertTrue(Detectors.earlyQueen.detect(ctx(fen, "d1h5", before = 30, after = -10)))
        assertFalse(Detectors.earlyQueen.detect(ctx(fen, "d1h5", before = 30, after = 30, best = "d1h5")))
    }

    // --- Strategy ----------------------------------------------------------------------

    @Test fun badTradeWhenBehind() {
        val behind = "3rk2r/8/8/8/8/8/8/3RK3 w - - 0 1"
        assertTrue(Detectors.badTradeWhenBehind.detect(ctx(behind, "d1d8", before = -500, after = -700, reply = "e8d8")))
        val equal = "3rk3/8/8/8/8/8/8/3RK3 w - - 0 1"
        assertFalse(Detectors.badTradeWhenBehind.detect(ctx(equal, "d1d8", before = 0, after = -100, reply = "e8d8")))
    }

    @Test fun pawnStructureDamage() {
        val fen = "4k3/8/8/8/8/5n2/5PPP/K7 w - - 0 1"
        assertTrue(Detectors.pawnStructure.detect(ctx(fen, "g2f3", before = 300, after = 200)))
        assertFalse(Detectors.pawnStructure.detect(ctx(fen, "h2h3", before = 300, after = 200)))
    }

    @Test fun failedToConvert() {
        val fen = "4k3/8/8/8/8/8/4Q3/4K3 w - - 0 1"
        assertTrue(Detectors.failedToConvert.detect(ctx(fen, "e2e7", before = 450, after = 50)))
        assertFalse(Detectors.failedToConvert.detect(ctx(fen, "e2e7", before = 100, after = -200)))
    }

    @Test fun passiveKingInEndgame() {
        val fen = "k7/p7/8/8/8/8/P7/7K w - - 0 1"
        assertTrue(Detectors.passiveKing.detect(ctx(fen, "a2a3", before = 50, after = -60, best = "h1g2")))
        assertFalse(Detectors.passiveKing.detect(ctx(fen, "h1h2", before = 50, after = -60, best = "h1g2")))
    }

    @Test fun tooFastOnCriticalMove() {
        val fen = Pos.START_FEN
        assertTrue(Detectors.tooFast.detect(ctx(fen, "f2f3", before = 0, after = -300, think = 800, median = 10_000)))
        assertFalse(Detectors.tooFast.detect(ctx(fen, "f2f3", before = 0, after = -300, think = 30_000, median = 10_000)))
        assertFalse(Detectors.tooFast.detect(ctx(fen, "f2f3", before = 0, after = -300, think = 0)))
    }

    // --- Tagging -----------------------------------------------------------------------

    @Test fun unexplainedSeriousMistakeIsACalculationSlip() {
        val tags = Detectors.tag(ctx(Pos.START_FEN, "e2e4", before = 0, after = -300, best = "d2d4"))
        assertEquals(listOf(Weakness.CALCULATION), tags)
    }

    @Test fun goodMovesGetNoTags() {
        assertTrue(Detectors.tag(ctx(Pos.START_FEN, "e2e4", before = 20, after = 20, best = "e2e4")).isEmpty())
    }

    @Test fun tooFastAloneStillGetsAnExplanation() {
        val tags = Detectors.tag(ctx(Pos.START_FEN, "e2e4", before = 0, after = -300, best = "d2d4", think = 500, median = 9_000))
        assertTrue(Weakness.TOO_FAST in tags)
        assertTrue(Weakness.CALCULATION in tags)
    }
}
