package com.improvechess.analysis

import com.improvechess.chess.Pos
import kotlin.math.exp

enum class MoveClass(val label: String) {
    BEST("Best"), GOOD("Good"), INACCURACY("Inaccuracy"), MISTAKE("Mistake"), BLUNDER("Blunder");

    val isFlawed get() = this >= INACCURACY
    val isSerious get() = this >= MISTAKE
}

enum class Phase(val label: String) { OPENING("Opening"), MIDDLEGAME("Middlegame"), ENDGAME("Endgame") }

object WinProbability {
    const val CP_CLAMP = 1000

    fun clampCp(cp: Int) = cp.coerceIn(-CP_CLAMP, CP_CLAMP)

    /** Win chance in percent (0..100) for the side the evaluation belongs to (lichess model). */
    fun winPct(cp: Int): Double {
        val c = clampCp(cp)
        return 50 + 50 * (2 / (1 + exp(-0.00368208 * c)) - 1)
    }
}

object MoveClassifier {
    // Thresholds on win-probability loss, in percentage points.
    const val INACCURACY = 5.0
    const val MISTAKE = 10.0
    const val BLUNDER = 15.0
    /** Centipawn loss small enough to still count as the best move. */
    const val BEST_CP = 10

    /** Beyond this advantage (mover's POV) the game is decided. */
    const val DECIDED_CP = 600

    /**
     * A move made when the game was already decided: the mover was lost, or was winning and
     * stayed winning. Evaluations are clamped, so such moves would score near-perfect and
     * inflate accuracy; they are left out of accuracy, coaching and the adaptive profile.
     * A move that throws a win away is NOT decided: that is exactly what to learn from.
     */
    fun isDecided(evalBefore: Int, evalAfter: Int): Boolean =
        evalBefore <= -DECIDED_CP || (evalBefore >= DECIDED_CP && evalAfter >= DECIDED_CP)

    /** Centipawn loss of a move given evaluations before (best play) and after, both from the mover's POV. */
    fun cpLoss(evalBefore: Int, evalAfter: Int): Int =
        (WinProbability.clampCp(evalBefore) - WinProbability.clampCp(evalAfter)).coerceAtLeast(0)

    fun winPctLoss(evalBefore: Int, evalAfter: Int): Double =
        (WinProbability.winPct(evalBefore) - WinProbability.winPct(evalAfter)).coerceAtLeast(0.0)

    fun classify(evalBefore: Int, evalAfter: Int, playedBest: Boolean): MoveClass {
        val loss = winPctLoss(evalBefore, evalAfter)
        return when {
            loss >= BLUNDER -> MoveClass.BLUNDER
            loss >= MISTAKE -> MoveClass.MISTAKE
            loss >= INACCURACY -> MoveClass.INACCURACY
            playedBest || cpLoss(evalBefore, evalAfter) <= BEST_CP -> MoveClass.BEST
            else -> MoveClass.GOOD
        }
    }

    /** Per-move accuracy 0..100 from win-probability loss (lichess formula). */
    fun accuracy(evalBefore: Int, evalAfter: Int): Double {
        val loss = winPctLoss(evalBefore, evalAfter)
        return (103.1668 * exp(-0.04354 * loss) - 3.1669).coerceIn(0.0, 100.0)
    }
}

object PhaseDetector {
    const val OPENING_LAST_MOVE = 12

    /**
     * Endgame once little non-pawn material is left (≤ 13 pawns' worth in total, or ≤ 20
     * with queens off); otherwise the first 12 moves are the opening; the rest is middlegame.
     */
    fun phaseOf(fen: String): Phase {
        val pos = Pos.fromFen(fen)
        val npm = pos.nonPawnMaterial()
        val queensOff = !pos.hasQueen(com.improvechess.chess.Color.WHITE) && !pos.hasQueen(com.improvechess.chess.Color.BLACK)
        return when {
            npm <= 13 || (queensOff && npm <= 20) -> Phase.ENDGAME
            pos.fullMove <= OPENING_LAST_MOVE -> Phase.OPENING
            else -> Phase.MIDDLEGAME
        }
    }
}
