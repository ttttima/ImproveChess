package com.improvechess.data

import com.improvechess.chess.Color
import com.improvechess.chess.EndReason
import com.improvechess.chess.GameResult
import com.improvechess.chess.Pgn
import com.improvechess.chess.PgnGame
import com.improvechess.chess.Pos
import com.improvechess.engine.AdaptiveProfile
import com.improvechess.engine.AdaptiveTuner
import com.improvechess.engine.BotLevels
import kotlinx.coroutines.flow.Flow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class GameRepository(private val db: AppDatabase) {
    private val games = db.games()
    private val analysis = db.analysis()
    private val puzzles = db.puzzles()

    fun observeGame(id: Long) = games.observe(id)
    fun observeHistory(): Flow<List<GameEntity>> = games.observeFinished()
    fun observeUnfinished(): Flow<GameEntity?> = games.observeUnfinished()
    fun observeAnalysis(gameId: Long) = analysis.observeForGame(gameId)
    fun observePuzzleProgress() = puzzles.observeAll()
    suspend fun savePuzzleProgress(p: PuzzleProgressEntity) = puzzles.save(p)
    fun observeAllUserMoves() = analysis.observeAllUserMoves()

    suspend fun get(id: Long) = games.get(id)
    suspend fun finishedChronological() = games.finishedChronological()
    suspend fun needingAnalysis() = games.needingAnalysis()
    suspend fun setAnalysisState(id: Long, state: AnalysisState) = games.setAnalysisState(id, state)
    suspend fun delete(id: Long) = games.delete(id)
    suspend fun deleteAll() = games.deleteAll()

    suspend fun markAllForReanalysis() = games.markAllForReanalysis()

    suspend fun exportPgn(): String = GameArchive.export(games.finishedChronological())

    /** Adds the games in a PGN backup; returns them (inserted, with ids) and the counts skipped. */
    suspend fun importPgn(text: String): GameArchive.ImportResult {
        val parsed = GameArchive.import(text, games.finishedChronological())
        val inserted = parsed.games.map { it.copy(id = games.insert(it)) }
        return parsed.copy(games = inserted)
    }

    fun observeBotAccuracy() = analysis.observeBotAccuracy()

    suspend fun adaptiveProfile(): AdaptiveProfile {
        val scores = games.finishedChronological()
            .filter { BotLevels.isAdaptive(it.botLevel) }
            .mapNotNull { it.outcome?.score }
        return AdaptiveProfile(analysis.recentUserLosses(AdaptiveProfile.RECENT_MOVES), AdaptiveTuner.scaleFor(scores))
    }

    /** Starts a game; any other unfinished game is discarded (one game at a time). */
    suspend fun createGame(userColor: Color, level: Int, startedAt: Long = System.currentTimeMillis()): Long {
        val id = games.insert(
            GameEntity(startedAt = startedAt, userColor = userColor.name, botLevel = level, startFen = Pos.START_FEN)
        )
        games.deleteOtherUnfinished(id)
        return id
    }

    suspend fun saveProgress(id: Long, movesUci: List<String>, sans: List<String>, times: List<Long>, takebacks: Int) {
        val g = games.get(id) ?: return
        val updated = g.copy(
            movesUci = movesUci.joinToString(" "),
            moveTimesMs = times.joinToString(","),
            takebacks = takebacks,
        )
        games.update(updated.copy(pgn = buildPgn(updated, sans, GameResult.ONGOING, null)))
    }

    suspend fun finish(
        id: Long, movesUci: List<String>, sans: List<String>, times: List<Long>,
        result: GameResult, reason: EndReason, takebacks: Int, endedAt: Long = System.currentTimeMillis(),
    ): GameEntity? {
        val g = games.get(id) ?: return null
        val updated = g.copy(
            movesUci = movesUci.joinToString(" "),
            moveTimesMs = times.joinToString(","),
            result = result.pgn,
            endReason = reason.name,
            finished = true,
            endedAt = endedAt,
            takebacks = takebacks,
            analysisState = AnalysisState.PENDING,
        )
        val final = updated.copy(pgn = buildPgn(updated, sans, result, reason))
        games.update(final)
        return final
    }

    suspend fun saveAnalysis(game: GameEntity, rows: List<MoveAnalysisEntity>, accuracy: Double?, evals: List<Int>) {
        analysis.replace(game.id, rows)
        val current = games.get(game.id) ?: return
        games.update(
            current.copy(
                analysisState = AnalysisState.DONE,
                accuracy = accuracy,
                evalSeries = evals.joinToString(","),
            )
        )
    }

    companion object {
        fun buildPgn(g: GameEntity, sans: List<String>, result: GameResult, reason: EndReason?): String {
            val date = SimpleDateFormat("yyyy.MM.dd", Locale.ROOT).format(Date(g.startedAt))
            val bot = if (BotLevels.isAdaptive(g.botLevel)) "Stockfish adaptive"
                else "Stockfish level ${g.botLevel} (${BotLevels.forLevel(g.botLevel).label})"
            val headers = linkedMapOf(
                "Event" to "ImproveChess casual game",
                "Site" to "ImproveChess app",
                "Date" to date,
                "Round" to "-",
                "White" to if (g.color == Color.WHITE) "You" else bot,
                "Black" to if (g.color == Color.BLACK) "You" else bot,
                "Result" to result.pgn,
                "BotLevel" to g.botLevel.toString(),
                "UserColor" to g.userColor,
            )
            if (reason != null) headers["Termination"] = reason.label
            headers[GameArchive.STARTED] = g.startedAt.toString()
            g.endedAt?.let { headers[GameArchive.ENDED] = it.toString() }
            if (g.startFen != Pos.START_FEN) headers["FEN"] = g.startFen
            return Pgn.write(PgnGame(headers, sans, result, g.times.map { it }))
        }
    }
}
