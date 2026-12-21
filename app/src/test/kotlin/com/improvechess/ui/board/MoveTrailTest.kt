package com.improvechess.ui.board

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MoveTrailTest {
    @Test
    fun emptyGameHasNoArrows() {
        assertTrue(MoveTrail.of(emptyList(), userMovedFirst = true).isEmpty())
    }

    @Test
    fun fewerThanFiveMovesShowsAll() {
        val t = MoveTrail.of(listOf("e2e4", "e7e5", "g1f3"), userMovedFirst = true)
        assertEquals(listOf("e2e4", "e7e5", "g1f3"), t.map { it.uci })
        assertEquals(listOf(true, false, true), t.map { it.byUser })
        assertEquals(listOf(2, 1, 0), t.map { it.age })
    }

    @Test
    fun keepsOnlyTheLastFive() {
        val moves = listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "g8f6", "d2d3")
        val t = MoveTrail.of(moves, userMovedFirst = true)
        assertEquals(MoveTrail.MAX, t.size)
        assertEquals(moves.takeLast(5), t.map { it.uci })
        assertEquals(listOf(true, false, true, false, true), t.map { it.byUser })
        assertEquals(0, t.last().age)
    }

    @Test
    fun userPlayingBlackOwnsTheOddMoves() {
        val t = MoveTrail.of(listOf("e2e4", "e7e5"), userMovedFirst = false)
        assertEquals(listOf(false, true), t.map { it.byUser })
    }

    @Test
    fun olderArrowsFade() {
        assertTrue(MoveTrail.alpha(0) > MoveTrail.alpha(1))
        assertTrue(MoveTrail.alpha(4) > 0f)
    }
}
