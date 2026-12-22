package com.improvechess.ui.board

import com.improvechess.chess.GameSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MoveTrailTest {
    private val start = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

    private fun trail(vararg moves: String, userFirst: Boolean = true): List<PastPosition> {
        val s = GameSession.fromMoves(start, moves.toList())
        return MoveTrail.of(s.movesUci, s.fens, userFirst)
    }

    @Test
    fun emptyGameHasNothingToShow() = assertTrue(trail().isEmpty())

    @Test
    fun stepsBackThroughThePositions() {
        val moves = listOf("e2e4", "e7e5", "g1f3")
        val fens = GameSession.fromMoves(start, moves).fens
        val t = trail(*moves.toTypedArray())
        assertEquals(listOf(fens[2], fens[1], fens[0]), t.map { it.fen })
        assertEquals(listOf("e7e5", "e2e4", null), t.map { it.lastMove })
        assertEquals(listOf(false, true, false), t.map { it.byUser })
        assertEquals(listOf(1, 2, 3), t.map { it.back })
    }

    @Test
    fun goesBackFivePositionsAtMost() {
        val t = trail("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "g8f6", "d2d3")
        assertEquals(listOf("g8f6", "f1c4", "b8c6", "g1f3", "e7e5"), t.map { it.lastMove })
    }

    @Test
    fun userPlayingBlackOwnsTheOddMoves() {
        assertEquals(listOf(true, false), trail("e2e4", "e7e5", "g1f3", userFirst = false).take(2).map { it.byUser })
    }

    @Test
    fun remembersWhatWasCaptured() {
        val t = trail("e2e4", "d7d5", "e4d5", "d8d5", "b1c3")
        assertEquals(listOf('P', 'p', null, null, null), t.map { it.captured })
    }

    @Test
    fun enPassantCapturesThePawnBeside() {
        assertEquals('p', trail("e2e4", "a7a6", "e4e5", "d7d5", "e5d6", "a6a5").first().captured)
    }

    @Test
    fun castlingCapturesNothing() {
        assertEquals(null, trail("e2e4", "e7e5", "g1f3", "g8f6", "f1c4", "f8c5", "e1g1", "d7d6").first().captured)
    }
}
