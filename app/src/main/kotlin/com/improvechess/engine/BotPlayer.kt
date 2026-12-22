package com.improvechess.engine

import com.improvechess.chess.Pos
import kotlin.math.exp
import kotlin.random.Random

/**
 * Chooses the bot's move: Stockfish at the level's settings, and at low levels sometimes a
 * deliberately weaker move. Weak moves are taken only from the engine's own candidate list
 * and within a centipawn budget, and natural-looking moves (captures, checks, developing
 * moves) are preferred, so the bot feels like a weak human rather than a random mover.
 */
class BotPlayer(private val engine: StockfishEngine, private val random: Random = Random.Default) {

    suspend fun prepare(level: BotLevel) {
        engine.configure(mapOf("Skill Level" to level.skill.toString()))
    }

    suspend fun chooseMove(fen: String, level: BotLevel): String {
        prepare(level)
        val result = engine.search(fen, level.limits, level.multiPv)
        val engineMove = result.bestMove ?: result.lines.firstOrNull()?.move
            ?: throw EngineException("Engine returned no move")
        return HumanizedPicker.pick(fen, result.lines, engineMove, level, random)
    }

    /** Adaptive bot: full-strength ranking, then a move as good (or as bad) as the user tends to play. */
    suspend fun chooseAdaptiveMove(fen: String, profile: AdaptiveProfile): String {
        engine.configure(mapOf("Skill Level" to "20"))
        val target = profile.sampleTarget(random)
        val multiPv = if (target >= BotLevels.ADAPTIVE_WIDE_FROM_CP) BotLevels.ADAPTIVE_MULTIPV_WIDE
        else BotLevels.ADAPTIVE_MULTIPV_PRECISE
        val result = engine.search(fen, BotLevels.ADAPTIVE_LIMITS, multiPv)
        val engineMove = result.bestMove ?: result.lines.firstOrNull()?.move
            ?: throw EngineException("Engine returned no move")
        return AdaptivePicker.pick(fen, result.lines, engineMove, target, random)
    }

    /** Full-strength evaluation for the side to move, centipawns: judges the user's answer to a puzzle. */
    suspend fun evaluate(fen: String): Int {
        engine.configure(mapOf("Skill Level" to "20"))
        return engine.search(fen, SearchLimits(depth = 16, moveTimeMs = 700)).score?.toCp()
            ?: throw EngineException("Engine returned no score")
    }

    /** Bot accepts a draw when it is clearly worse, or when a long game is dead equal. */
    suspend fun acceptsDraw(fen: String): Boolean {
        engine.configure(mapOf("Skill Level" to "20"))
        val score = engine.search(fen, SearchLimits(depth = 12, moveTimeMs = 400)).score?.toCp() ?: 0
        val fullMove = Pos.fromFen(fen).fullMove
        return DrawPolicy.accepts(botScoreCp = score, fullMove = fullMove)
    }
}

object DrawPolicy {
    fun accepts(botScoreCp: Int, fullMove: Int): Boolean =
        botScoreCp <= -150 || (kotlin.math.abs(botScoreCp) <= 20 && fullMove >= 40)
}

object HumanizedPicker {
    /** Weaker moves must lose at least this much, otherwise the "mistake" is invisible. */
    const val MIN_LOSS_CP = 40

    fun pick(fen: String, lines: List<PvLine>, engineMove: String, level: BotLevel, random: Random): String {
        if (level.humanErrorChance <= 0.0 || lines.size < 2) return engineMove
        if (random.nextDouble() >= level.humanErrorChance) return engineMove
        val bestCp = lines.first().score.toCp()
        // Never throw away a forced mate the bot has found, and never walk into one.
        val candidates = lines.drop(1).mapNotNull { line ->
            val move = line.move ?: return@mapNotNull null
            val cp = line.score.toCp()
            val loss = bestCp - cp
            if (Score.isMateCp(cp) || loss < MIN_LOSS_CP || loss > level.humanErrorMaxCp) null
            else Triple(move, loss, naturalness(fen, move))
        }
        if (candidates.isEmpty()) return engineMove
        val weights = candidates.map { (_, loss, natural) -> exp(-loss / 150.0) * natural }
        var r = random.nextDouble() * weights.sum()
        candidates.forEachIndexed { i, c ->
            r -= weights[i]
            if (r <= 0) return c.first
        }
        return candidates.last().first
    }

    /** Captures, checks and developing moves look like moves a person would play. */
    fun naturalness(fen: String, uci: String): Double {
        val pos = Pos.fromFen(fen)
        val from = Pos.squareOf(uci.substring(0, 2))
        val to = Pos.squareOf(uci.substring(2, 4))
        val piece = pos[from]
        var w = 1.0
        if (!pos.isEmpty(to)) w *= 1.6
        val after = pos.play(uci)
        if (after.inCheck(after.sideToMove)) w *= 1.4
        val backRank = if (piece.isUpperCase()) 0 else 7
        if (piece.lowercaseChar() in "nb" && Pos.rank(from) == backRank) w *= 1.3
        return w
    }
}
