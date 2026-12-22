package com.improvechess.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.improvechess.chess.Color
import com.improvechess.chess.GameResult

enum class AnalysisState { NONE, PENDING, RUNNING, DONE, FAILED }

enum class Outcome(val score: Double) { WIN(1.0), DRAW(0.5), LOSS(0.0) }

@Entity(tableName = "games", indices = [Index("finished"), Index("startedAt")])
data class GameEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val endedAt: Long? = null,
    /** "WHITE" or "BLACK": the user's side. */
    val userColor: String,
    val botLevel: Int,
    val startFen: String,
    /** Space-separated UCI moves; the source of truth for replay. */
    val movesUci: String = "",
    /** Comma-separated think time in ms for every ply (user and bot). */
    val moveTimesMs: String = "",
    val pgn: String = "",
    /** PGN result token: 1-0, 0-1, 1/2-1/2 or *. */
    val result: String = "*",
    /** [com.improvechess.chess.EndReason] name, null while playing. */
    val endReason: String? = null,
    val finished: Boolean = false,
    val takebacks: Int = 0,
    val analysisState: AnalysisState = AnalysisState.NONE,
    /** User accuracy 0..100 once analysed. */
    val accuracy: Double? = null,
    /** Comma-separated evaluation after each ply, White's POV, centipawns (clamped). */
    val evalSeries: String = "",
) {
    val color: Color get() = Color.valueOf(userColor)
    val gameResult: GameResult get() = GameResult.fromPgn(result)
    val moves: List<String> get() = if (movesUci.isBlank()) emptyList() else movesUci.split(' ')
    val times: List<Long> get() = if (moveTimesMs.isBlank()) emptyList() else moveTimesMs.split(',').map { it.toLongOrNull() ?: 0L }
    val evals: List<Int> get() = if (evalSeries.isBlank()) emptyList() else evalSeries.split(',').map { it.toIntOrNull() ?: 0 }

    val outcome: Outcome? get() = when (gameResult) {
        GameResult.DRAW -> Outcome.DRAW
        GameResult.WHITE_WINS -> if (color == Color.WHITE) Outcome.WIN else Outcome.LOSS
        GameResult.BLACK_WINS -> if (color == Color.BLACK) Outcome.WIN else Outcome.LOSS
        GameResult.ONGOING -> null
    }
}

/** How far the user has got with one Autolearn puzzle, which is the position before a move of a game. */
@Entity(
    tableName = "puzzle_progress",
    primaryKeys = ["gameId", "ply"],
    foreignKeys = [ForeignKey(GameEntity::class, ["id"], ["gameId"], onDelete = ForeignKey.CASCADE)],
)
data class PuzzleProgressEntity(
    val gameId: Long,
    val ply: Int,
    /** Times solved in a row at the first try and without a hint. */
    val streak: Int,
    /** When it is worth seeing again. */
    val dueAt: Long,
)

/** One analysed ply. Classification and tags are only filled for the user's moves. */
@Entity(
    tableName = "move_analysis",
    primaryKeys = ["gameId", "ply"],
    foreignKeys = [ForeignKey(GameEntity::class, ["id"], ["gameId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("gameId")],
)
data class MoveAnalysisEntity(
    val gameId: Long,
    /** 0-based ply index of the move. */
    val ply: Int,
    val isUser: Boolean,
    val san: String,
    val uci: String,
    val fenBefore: String,
    /** Evaluation before / after the move from the mover's point of view (centipawns, mates ±10000). */
    val evalBefore: Int,
    val evalAfter: Int,
    val bestMoveUci: String?,
    val bestMoveSan: String?,
    val cpLoss: Int,
    /** Drop in win probability, percentage points. */
    val winPctLoss: Double,
    val accuracy: Double,
    val classification: String,
    val phase: String,
    /** Comma-separated [com.improvechess.analysis.Weakness] names. */
    val tags: String,
    val thinkMs: Long,
) {
    val tagList: List<String> get() = if (tags.isBlank()) emptyList() else tags.split(',')

    /** See [com.improvechess.analysis.MoveClassifier.isDecided]. */
    val decided: Boolean get() = com.improvechess.analysis.MoveClassifier.isDecided(evalBefore, evalAfter)
}
