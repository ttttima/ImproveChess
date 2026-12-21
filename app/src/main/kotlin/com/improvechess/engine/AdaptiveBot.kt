package com.improvechess.engine

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * How well the user plays, taken from the centipawn losses of their most recent analysed
 * moves. The adaptive bot replays this distribution: for each of its moves it draws one of
 * these losses and plays the engine candidate whose loss is closest. So it makes about as
 * many small slips and big blunders as the user does, and it gets stronger as they improve.
 */
class AdaptiveProfile(
    losses: List<Int>,
    /** Correction from results in adaptive games (see [AdaptiveTuner]); 1.0 = copy the user exactly. */
    val scale: Double = 1.0,
) {
    /** Losses of the user's moves, newest first, clamped to a sane range. */
    val losses: List<Int> = losses.map { it.coerceIn(0, MAX_LOSS) }

    /** Too few analysed moves: the bot plays from a casual-player default instead. */
    val usesDefault: Boolean get() = losses.size < MIN_MOVES

    private val effective: List<Int> get() = if (usesDefault) DEFAULT_LOSSES else losses

    val averageLoss: Int get() = effective.average().roundToInt()

    /** Share of moves losing at least [SERIOUS_LOSS] centipawns (roughly mistakes and blunders). */
    val seriousShare: Double get() = effective.count { it >= SERIOUS_LOSS }.toDouble() / effective.size

    fun sampleTarget(random: Random): Int =
        (effective[random.nextInt(effective.size)] * scale).roundToInt().coerceIn(0, MAX_LOSS)

    companion object {
        const val MIN_MOVES = 20
        const val RECENT_MOVES = 300
        const val MAX_LOSS = 1000
        const val SERIOUS_LOSS = 150

        /** A casual club beginner: mostly sound moves with an occasional slip or blunder. */
        val DEFAULT_LOSSES = listOf(
            0, 0, 0, 0, 0, 0, 5, 10, 15, 20,
            25, 30, 40, 50, 60, 80, 120, 180, 300, 500,
        )
    }
}

/**
 * Keeps adaptive games even. The bot cannot always copy a big blunder (no candidate loses
 * that much), so on its own it tends to play a little stronger than the user. If the user
 * scores under 40 % in recent adaptive games the bot's sampled losses are scaled up (it
 * plays weaker); over 60 % they are scaled down.
 */
object AdaptiveTuner {
    const val WINDOW = 10
    const val MIN_GAMES = 3
    const val MIN_SCALE = 0.75
    const val MAX_SCALE = 1.5

    /** @param userScores the user's results in adaptive games, oldest first: 1 win, 0.5 draw, 0 loss. */
    fun scaleFor(userScores: List<Double>): Double {
        val recent = userScores.takeLast(WINDOW)
        if (recent.size < MIN_GAMES) return 1.0
        val score = recent.average()
        return when {
            score < 0.4 -> 1 + (0.4 - score) * 1.25
            score > 0.6 -> 1 - (score - 0.6) * 0.6
            else -> 1.0
        }.coerceIn(MIN_SCALE, MAX_SCALE)
    }
}

object AdaptivePicker {
    /** Candidate moves whose loss is within this of the closest one count as equally good fits. */
    const val TIE_CP = 20

    /** Unless the drawn loss is at least this, the bot never walks into a forced mate. */
    const val ALLOW_MATED_FROM_CP = 500

    fun pick(fen: String, lines: List<PvLine>, engineMove: String, targetLoss: Int, random: Random): String {
        if (lines.isEmpty()) return engineMove
        val bestCp = lines.first().score.toCp()
        val candidates = lines.mapNotNull { line ->
            val move = line.move ?: return@mapNotNull null
            val cp = line.score.toCp()
            val walksIntoMate = cp <= -Score.MATE_CP + 1000 && bestCp > -Score.MATE_CP + 1000
            if (walksIntoMate && targetLoss < ALLOW_MATED_FROM_CP) return@mapNotNull null
            move to (bestCp - cp).coerceAtLeast(0)
        }
        if (candidates.isEmpty()) return engineMove
        val closest = candidates.minOf { abs(it.second - targetLoss) }
        val fits = candidates.filter { abs(it.second - targetLoss) <= closest + TIE_CP }
        if (fits.size == 1) return fits.first().first
        // Among equally good fits, prefer moves a person would play.
        val weights = fits.map { HumanizedPicker.naturalness(fen, it.first) }
        var r = random.nextDouble() * weights.sum()
        fits.forEachIndexed { i, f ->
            r -= weights[i]
            if (r <= 0) return f.first
        }
        return fits.last().first
    }
}
