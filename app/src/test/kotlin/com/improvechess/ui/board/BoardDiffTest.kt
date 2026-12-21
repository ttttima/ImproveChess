package com.improvechess.ui.board

import com.improvechess.chess.Pos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardDiffTest {
    private fun sq(s: String) = Pos.squareOf(s)
    private fun diff(a: String, b: String) = BoardDiff.of(Pos.fromFen("$a w - - 0 1"), Pos.fromFen("$b w - - 0 1"))

    @Test
    fun moveAndItsReverse() {
        val a = "4k3/8/8/8/8/8/4P3/4K3"
        val b = "4k3/8/8/8/4P3/8/8/4K3"
        assertEquals(mapOf(sq("e4") to sq("e2")), diff(a, b).slides)
        assertEquals(mapOf(sq("e2") to sq("e4")), diff(b, a).slides)
        assertTrue(diff(a, a).isEmpty)
    }

    @Test
    fun captureFadesTheTakenPieceAndTakebackBringsItBack() {
        val a = "4k3/8/8/3p4/4P3/8/8/4K3"
        val b = "4k3/8/8/3P4/8/8/8/4K3"
        val d = diff(a, b)
        assertEquals(mapOf(sq("d5") to sq("e4")), d.slides)
        assertEquals(mapOf(sq("d5") to 'p'), d.gone)
        val back = diff(b, a)
        assertEquals(mapOf(sq("e4") to sq("d5")), back.slides)
        assertEquals(setOf(sq("d5")), back.appeared)
    }

    @Test
    fun castlingMovesKingAndRook() {
        assertEquals(
            mapOf(sq("g1") to sq("e1"), sq("f1") to sq("h1")),
            diff("4k3/8/8/8/8/8/8/4K2R", "4k3/8/8/8/8/8/8/5RK1").slides,
        )
    }

    @Test
    fun enPassantRemovesThePawnBeside() {
        val d = diff("4k3/8/8/3pP3/8/8/8/4K3", "4k3/8/3P4/8/8/8/8/4K3")
        assertEquals(mapOf(sq("d6") to sq("e5")), d.slides)
        assertEquals(mapOf(sq("d5") to 'p'), d.gone)
    }

    @Test
    fun promotionSlidesThePawnSquare() {
        val a = "7k/P7/8/8/8/8/8/4K3"
        val b = "Q6k/8/8/8/8/8/8/4K3"
        assertEquals(mapOf(sq("a8") to sq("a7")), diff(a, b).slides)
        assertEquals(mapOf(sq("a7") to sq("a8")), diff(b, a).slides)
    }
}
