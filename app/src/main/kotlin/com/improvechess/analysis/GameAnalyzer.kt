package com.improvechess.analysis

import com.improvechess.chess.Color
import com.improvechess.chess.EndReason
import com.improvechess.chess.GameSession
import com.improvechess.data.GameEntity
import com.improvechess.data.MoveAnalysisEntity
import com.improvechess.engine.Evaluator
import com.improvechess.engine.Score
import com.improvechess.engine.SearchLimits

data class AnalysisOutput(
    val rows: List<MoveAnalysisEntity>,
    /** Mean accuracy of the user's moves, null if the user made no moves. */
    val accuracy: Double?,
    /** Evaluation of every position (start .. final), White's POV, clamped to ±1000 cp. */
    val evalSeries: List<Int>,
)

/** Engine facts for one position, side-to-move POV. */
private data class PositionEval(val cp: Int, val bestMove: String?, val secondBestGap: Int?, val pv: List<String> = emptyList())

class GameAnalyzer(
    private val evaluator: Evaluator,
    private val limits: SearchLimits,
) {
    suspend fun analyze(game: GameEntity, onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }): AnalysisOutput {
        val session = GameSession.fromMoves(game.startFen, game.moves)
        val fens = session.fens
        val n = session.ply
        val user = game.color
        val startsWhite = fens[0].split(' ').getOrNull(1) != "b"
        fun moverAt(ply: Int): Color = if ((ply % 2 == 0) == startsWhite) Color.WHITE else Color.BLACK

        val evals = ArrayList<PositionEval>(n + 1)
        for (k in 0..n) {
            evals += if (k == n && isTerminal(session, game)) {
                terminalEval(session)
            } else {
                val multiPv = if (k < n && moverAt(k) == user) 2 else 1
                val r = evaluator.search(fens[k], limits, multiPv)
                val best = r.lines.getOrNull(0)?.score?.toCp() ?: 0
                val second = r.lines.getOrNull(1)?.score?.toCp()
                PositionEval(best, r.bestMove ?: r.lines.firstOrNull()?.move, second?.let { best - it }, r.lines.firstOrNull()?.pv.orEmpty())
            }
            onProgress(k + 1, n + 1)
        }

        val times = game.times
        val userTimes = (0 until n).filter { moverAt(it) == user }.mapNotNull { times.getOrNull(it) }.filter { it > 0 }.sorted()
        val medianThink = if (userTimes.isEmpty()) 0L else userTimes[userTimes.size / 2]

        val replay = GameSession(game.startFen)
        val rows = ArrayList<MoveAnalysisEntity>(n)
        val userMovesSoFar = mutableListOf<String>()
        for (i in 0 until n) {
            val uci = game.moves[i]
            val mover = moverAt(i)
            val isUser = mover == user
            val before = evals[i].cp
            val after = -evals[i + 1].cp
            val best = evals[i].bestMove
            val bestSan = best?.let { replay.sanFor(it) }
            val san = session.sanMoves[i]
            val playedBest = best == uci
            val cls = MoveClassifier.classify(before, after, playedBest)
            val phase = PhaseDetector.phaseOf(fens[i])
            val tags = if (isUser) {
                Detectors.tag(
                    MoveContext(
                        user = user,
                        fenBefore = fens[i],
                        uci = uci,
                        evalBefore = before,
                        evalAfter = after,
                        bestMove = best,
                        opponentBestReply = evals[i + 1].bestMove,
                        opponentLine = evals[i + 1].pv,
                        classification = cls,
                        phase = phase,
                        thinkMs = times.getOrNull(i) ?: 0L,
                        medianThinkMs = medianThink,
                        secondBestGapCp = evals[i].secondBestGap,
                        previousUserMoves = userMovesSoFar.toList(),
                    )
                )
            } else emptyList()
            rows += MoveAnalysisEntity(
                gameId = game.id,
                ply = i,
                isUser = isUser,
                san = san,
                uci = uci,
                fenBefore = fens[i],
                evalBefore = before,
                evalAfter = after,
                bestMoveUci = best,
                bestMoveSan = bestSan,
                cpLoss = MoveClassifier.cpLoss(before, after),
                winPctLoss = MoveClassifier.winPctLoss(before, after),
                accuracy = MoveClassifier.accuracy(before, after),
                classification = cls.name,
                phase = phase.name,
                tags = tags.joinToString(",") { it.name },
                thinkMs = times.getOrNull(i) ?: 0L,
            )
            if (isUser) userMovesSoFar += uci
            replay.play(uci)
        }

        val userRows = rows.filter { it.isUser }
        // Moves made once the game was decided would score ~100 % (see MoveClassifier.isDecided).
        val counted = userRows.filterNot { it.decided }.ifEmpty { userRows }
        val accuracy = if (counted.isEmpty()) null else counted.map { it.accuracy }.average()
        val series = evals.mapIndexed { k, e ->
            val whitePov = if ((k % 2 == 0) == startsWhite) e.cp else -e.cp
            whitePov.coerceIn(-WinProbability.CP_CLAMP, WinProbability.CP_CLAMP)
        }
        return AnalysisOutput(rows, accuracy, series)
    }

    private fun isTerminal(session: GameSession, game: GameEntity): Boolean {
        val reason = game.endReason?.let { runCatching { EndReason.valueOf(it) }.getOrNull() }
        return session.status().isOver || reason == EndReason.CHECKMATE || reason == EndReason.STALEMATE
    }

    private fun terminalEval(session: GameSession): PositionEval {
        val st = session.status()
        val cp = if (st.reason == EndReason.CHECKMATE) -Score.MATE_CP else 0
        return PositionEval(cp, null, null)
    }
}
