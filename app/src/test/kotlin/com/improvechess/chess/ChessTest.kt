package com.improvechess.chess

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameSessionTest {
    private fun play(vararg uci: String) = GameSession().apply { uci.forEach { require(play(it)) { it } } }

    @Test fun sanCoversCastlingCapturesChecksAndMate() {
        val s = play("e2e4", "e7e5", "d1h5", "b8c6", "f1c4", "g8f6", "h5f7")
        assertEquals(listOf("e4", "e5", "Qh5", "Nc6", "Bc4", "Nf6", "Qxf7#"), s.sanMoves)
        assertEquals(GameStatus(GameResult.WHITE_WINS, EndReason.CHECKMATE), s.status())

        val c = play("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "f8c5", "e1g1")
        assertEquals("O-O", c.sanMoves.last())
    }

    @Test fun sanDisambiguates() {
        val s = GameSession("4k3/8/8/8/8/8/8/1N2KN2 w - - 0 1")
        assertEquals("Nbd2", s.sanFor("b1d2"))
        assertEquals("Nfd2", s.sanFor("f1d2"))
        val r = GameSession("4k3/8/8/R7/8/8/8/R3K3 w - - 0 1")
        assertEquals("R5a3", r.sanFor("a5a3"))
    }

    @Test fun promotionAndEnPassant() {
        val p = GameSession("8/4P3/8/8/8/8/k7/4K3 w - - 0 1")
        assertTrue(p.needsPromotion(Pos.squareOf("e7"), Pos.squareOf("e8")))
        assertTrue(p.play("e7e8n"))
        assertEquals("e8=N", p.sanMoves.last())

        val e = play("e2e4", "a7a6", "e4e5", "d7d5")
        assertTrue(e.isLegal("e5d6"))
        e.play("e5d6")
        assertEquals("exd6", e.sanMoves.last())
        assertTrue(Pos.fromFen(e.fen).isEmpty(Pos.squareOf("d5")))
    }

    @Test fun threefoldRepetition() {
        val s = play("g1f3", "g8f6", "f3g1", "f6g8", "g1f3", "g8f6", "f3g1", "f6g8")
        assertEquals(EndReason.THREEFOLD_REPETITION, s.status().reason)
        assertEquals(GameResult.DRAW, s.status().result)
    }

    @Test fun fiftyMoveRule() {
        val s = GameSession("4k3/8/8/8/8/8/8/R3K3 w - - 99 80")
        assertFalse(s.status().isOver)
        s.play("a1a2")
        assertEquals(EndReason.FIFTY_MOVE_RULE, s.status().reason)
    }

    @Test fun insufficientMaterialAndStalemate() {
        assertEquals(EndReason.INSUFFICIENT_MATERIAL, GameSession("8/8/8/4k3/8/8/8/3BK3 w - - 0 1").status().reason)
        assertEquals(EndReason.STALEMATE, GameSession("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1").status().reason)
    }

    @Test fun undoRestoresPosition() {
        val s = play("e2e4", "e7e5")
        s.undo()
        assertEquals(1, s.ply)
        assertEquals(listOf("e4"), s.sanMoves)
        assertTrue(s.isLegal("c7c5"))
    }

    @Test fun materialCountsCaptures() {
        val m = Material.of("rnbqkbnr/ppp1pppp/8/8/8/8/PPPP1PPP/RNBQKBNR w KQkq - 0 3")
        assertEquals(listOf('p'), m.capturedByWhite)
        assertEquals(listOf('P'), m.capturedByBlack)
        assertEquals(0, m.balance)
        assertEquals(9, Material.of("4k3/8/8/8/8/8/8/3QK3 w - - 0 1").balance)
    }
}

class PgnTest {
    @Test fun saveAndLoadRoundTrip() {
        val moves = listOf("e2e4", "c7c5", "g1f3", "d7d6", "d2d4", "c5d4", "f3d4", "g8f6", "b1c3", "a7a6", "f1e2", "e7e5", "d4b3", "f8e7", "e1g1")
        val s = GameSession.fromMoves(Pos.START_FEN, moves)
        val times = moves.indices.map { (it + 1) * 1500L }
        val game = PgnGame(
            headers = linkedMapOf("Event" to "Test \"quoted\"", "White" to "You", "Black" to "Bot", "BotLevel" to "4"),
            sanMoves = s.sanMoves,
            result = GameResult.DRAW,
            moveTimesMs = times,
        )
        val text = Pgn.write(game)
        assertTrue(text.contains("[Result \"1/2-1/2\"]"))
        assertTrue(text.contains("8. O-O"))
        val back = Pgn.read(text)
        assertEquals(s.sanMoves, back.sanMoves)
        assertEquals(GameResult.DRAW, back.result)
        assertEquals("Test \"quoted\"", back.headers["Event"])
        assertEquals("4", back.headers["BotLevel"])
        assertEquals(times, back.moveTimesMs)
        assertEquals(moves, back.toUci())
    }

    @Test fun readsCommentsVariationsAndNags() {
        val text = """
            [Event "?"]
            [Result "0-1"]

            1. f3 {weak} e5 2. g4?? (2. e4 Nf6) 2... Qh4# ${'$'}4 0-1
        """.trimIndent()
        val g = Pgn.read(text)
        assertEquals(listOf("f3", "e5", "g4??", "Qh4#"), g.sanMoves)
        assertEquals(GameResult.BLACK_WINS, g.result)
        assertEquals(listOf("f2f3", "e7e5", "g2g4", "d8h4"), g.toUci())
    }

    @Test fun customStartPositionWithBlackToMove() {
        val fen = "4k3/8/8/8/8/8/4P3/4K3 b - - 0 30"
        val s = GameSession(fen)
        s.play("e8d7"); s.play("e2e4")
        val text = Pgn.write(PgnGame(mapOf("FEN" to fen), s.sanMoves, GameResult.ONGOING))
        assertTrue(text.contains("[SetUp \"1\"]"))
        assertTrue(text.contains("30... Kd7 31. e4"))
        val back = Pgn.read(text)
        assertEquals(fen, back.startFen)
        assertEquals(listOf("e8d7", "e2e4"), back.toUci())
    }

    @Test fun emtFormat() {
        assertEquals("0:01:05.3", Pgn.formatEmt(65_300))
        assertEquals(65_300L, Pgn.parseEmt("0:01:05.3"))
        assertEquals(4_000L, Pgn.parseEmt("4"))
    }
}

class PosTest {
    @Test fun attacksAndDefence() {
        val p = Pos.fromFen("4k3/8/8/3p4/4N3/8/8/4K3 w - - 0 1")
        assertTrue(Pos.squareOf("d6") in p.attacksFrom(Pos.squareOf("e4")))
        assertTrue(p.isAttacked(Pos.squareOf("e4"), Color.BLACK)) // pawn d5 hits e4
        assertFalse(p.isAttacked(Pos.squareOf("e4"), Color.WHITE))
    }

    @Test fun playHandlesCastlingAndFenRoundTrip() {
        val p = Pos.fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1").play("e1g1")
        assertEquals('R', p[Pos.squareOf("f1")])
        assertEquals("r3k2r/8/8/8/8/8/8/R4RK1 b kq - 1 1", p.toFen())
    }

    @Test fun pawnWeaknesses() {
        assertEquals(0, Pos.fromFen("4k3/8/8/8/8/8/5PPP/4K3 w - - 0 1").pawnWeaknesses(Color.WHITE))
        // doubled f-pawns (1) + isolated f,f,h (3)
        assertEquals(4, Pos.fromFen("4k3/8/8/8/8/5P2/5P1P/4K3 w - - 0 1").pawnWeaknesses(Color.WHITE))
    }
}
