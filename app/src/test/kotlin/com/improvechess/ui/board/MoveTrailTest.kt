package com.improvechess.ui.board

import com.improvechess.chess.GameSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MoveTrailTest {
    private val start = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

    private fun trail(vararg moves: String, userFirst: Boolean = true): List<TrailMove> {
        val s = GameSession.fromMoves(start, moves.toList())
        return MoveTrail.of(s.movesUci, s.fens, userFirst)
    }

    @Test
    fun emptyGameHasNothingToShow() = assertTrue(trail().isEmpty())

    @Test
    fun newestComesFirst() {
        val t = trail("e2e4", "e7e5", "g1f3")
        assertEquals(listOf("g1f3", "e7e5", "e2e4"), t.map { it.uci })
        assertEquals(listOf(true, false, true), t.map { it.byUser })
        assertEquals(listOf(0, 1, 2), t.map { it.age })
    }

    @Test
    fun goesBackFiveMovesAtMost() {
        val t = trail("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "g8f6", "d2d3")
        assertEquals(listOf("d2d3", "g8f6", "f1c4", "b8c6", "g1f3"), t.map { it.uci })
    }

    @Test
    fun userPlayingBlackOwnsTheOddMoves() {
        assertEquals(listOf(true, false), trail("e2e4", "e7e5", userFirst = false).map { it.byUser })
    }

    @Test
    fun remembersWhatWasCaptured() {
        val t = trail("e2e4", "d7d5", "e4d5", "d8d5")
        assertEquals(listOf('P', 'p', null, null), t.map { it.captured })
    }

    @Test
    fun enPassantCapturesThePawnBeside() {
        assertEquals('p', trail("e2e4", "a7a6", "e4e5", "d7d5", "e5d6").first().captured)
    }

    @Test
    fun castlingCapturesNothing() {
        assertEquals(null, trail("e2e4", "e7e5", "g1f3", "g8f6", "f1c4", "f8c5", "e1g1").first().captured)
    }
}
