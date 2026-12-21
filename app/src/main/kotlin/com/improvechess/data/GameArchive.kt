package com.improvechess.data

import com.improvechess.chess.Color
import com.improvechess.chess.EndReason
import com.improvechess.chess.GameResult
import com.improvechess.chess.GameSession
import com.improvechess.chess.Pgn
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Backup of the user's games as one PGN file. Every header the app needs to rebuild a game
 * (colour, bot level, end reason, start and end time) is written, and import re-runs the
 * analysis, so a backup survives an uninstall or a move to a new phone.
 */
object GameArchive {
    const val STARTED = "ImproveChessStartedAt"
    const val ENDED = "ImproveChessEndedAt"

    data class ImportResult(val games: List<GameEntity>, val duplicates: Int, val skipped: Int)

    fun export(games: List<GameEntity>): String = games
        .filter { it.finished }
        .sortedBy { it.startedAt }
        .joinToString("\n") { g ->
            val sans = GameSession.fromMoves(g.startFen, g.moves).sanMoves
            val reason = g.endReason?.let { runCatching { EndReason.valueOf(it) }.getOrNull() }
            GameRepository.buildPgn(g, sans, g.gameResult, reason)
        }

    /** Turns a PGN file into finished games; games already in [existing] are skipped. */
    fun import(text: String, existing: List<GameEntity>, now: Long = System.currentTimeMillis()): ImportResult {
        val known = existing.map { it.startedAt to it.movesUci }.toSet()
        val out = mutableListOf<GameEntity>()
        var duplicates = 0
        var skipped = 0
        for (pgn in Pgn.readAll(text)) {
            val g = runCatching { toEntity(pgn, now) }.getOrNull()
            when {
                g == null -> skipped++
                (g.startedAt to g.movesUci) in known || out.any { it.startedAt == g.startedAt && it.movesUci == g.movesUci } -> duplicates++
                else -> out += g
            }
        }
        return ImportResult(out, duplicates, skipped)
    }

    private fun toEntity(pgn: com.improvechess.chess.PgnGame, now: Long): GameEntity? {
        val h = pgn.headers
        val color = h["UserColor"]?.let { runCatching { Color.valueOf(it) }.getOrNull() }
            ?: when {
                h["White"] == "You" -> Color.WHITE
                h["Black"] == "You" -> Color.BLACK
                else -> return null // not one of our games: we would not know which side was the user
            }
        if (pgn.result == GameResult.ONGOING) return null
        val moves = pgn.toUci()
        val session = GameSession.fromMoves(pgn.startFen, moves)
        val reason = EndReason.entries.firstOrNull { it.label == h["Termination"] }
            ?: session.status().reason
            ?: if (pgn.result == GameResult.DRAW) EndReason.DRAW_AGREED else EndReason.RESIGNATION
        val startedAt = h[STARTED]?.toLongOrNull() ?: parseDate(h["Date"]) ?: now
        val g = GameEntity(
            startedAt = startedAt,
            endedAt = h[ENDED]?.toLongOrNull() ?: startedAt,
            userColor = color.name,
            botLevel = h["BotLevel"]?.toIntOrNull() ?: 3,
            startFen = pgn.startFen,
            movesUci = moves.joinToString(" "),
            moveTimesMs = moves.indices.joinToString(",") { (pgn.moveTimesMs.getOrNull(it) ?: 0L).toString() },
            result = pgn.result.pgn,
            endReason = reason.name,
            finished = true,
            analysisState = AnalysisState.PENDING,
        )
        return g.copy(pgn = GameRepository.buildPgn(g, session.sanMoves, pgn.result, reason))
    }

    private fun parseDate(d: String?): Long? = d?.let {
        runCatching {
            SimpleDateFormat("yyyy.MM.dd", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }.parse(it)?.time
        }.getOrNull()
    }
}
