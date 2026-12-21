package com.improvechess.data

import com.improvechess.chess.Color
import com.improvechess.chess.EndReason
import com.improvechess.chess.Pgn
import com.improvechess.chess.Pos
import com.improvechess.engine.BotLevels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GameArchiveTest {
    private val foolsMate = GameEntity(
        id = 7, startedAt = 1_700_000_000_000, endedAt = 1_700_000_090_000,
        userColor = Color.WHITE.name, botLevel = BotLevels.ADAPTIVE, startFen = Pos.START_FEN,
        movesUci = "f2f3 e7e5 g2g4 d8h4", moveTimesMs = "1200,800,3400,500",
        result = "0-1", endReason = EndReason.CHECKMATE.name, finished = true,
        analysisState = AnalysisState.DONE, accuracy = 40.0,
    )
    private val draw = foolsMate.copy(
        id = 8, startedAt = 1_700_000_500_000, endedAt = 1_700_000_600_000, userColor = Color.BLACK.name,
        botLevel = 6, movesUci = "e2e4 e7e5", moveTimesMs = "300,4000", result = "1/2-1/2",
        endReason = EndReason.DRAW_AGREED.name,
    )

    @Test fun exportThenImportRestoresGames() {
        val text = GameArchive.export(listOf(draw, foolsMate))
        assertEquals(2, Pgn.readAll(text).size)
        val r = GameArchive.import(text, existing = emptyList())
        assertEquals(0, r.duplicates)
        assertEquals(0, r.skipped)
        val (a, b) = r.games
        for ((orig, back) in listOf(foolsMate to a, draw to b)) {
            assertEquals(orig.startedAt, back.startedAt)
            assertEquals(orig.endedAt, back.endedAt)
            assertEquals(orig.userColor, back.userColor)
            assertEquals(orig.botLevel, back.botLevel)
            assertEquals(orig.movesUci, back.movesUci)
            assertEquals(orig.moveTimesMs, back.moveTimesMs)
            assertEquals(orig.result, back.result)
            assertEquals(orig.endReason, back.endReason)
            assertTrue(back.finished)
            assertEquals(AnalysisState.PENDING, back.analysisState) // analysed again after import
        }
    }

    @Test fun importSkipsGamesAlreadyThere() {
        val text = GameArchive.export(listOf(foolsMate, draw))
        val r = GameArchive.import(text, existing = listOf(foolsMate))
        assertEquals(1, r.games.size)
        assertEquals(1, r.duplicates)
    }

    @Test fun foreignGamesWithoutTheUserAreSkipped() {
        val pgn = "[White \"Carlsen\"]\n[Black \"Nepo\"]\n[Result \"1-0\"]\n\n1. e4 e5 1-0\n"
        val r = GameArchive.import(pgn, existing = emptyList())
        assertEquals(0, r.games.size)
        assertEquals(1, r.skipped)
    }
}
