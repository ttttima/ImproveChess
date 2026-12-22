package com.improvechess.analysis

import com.improvechess.R
import com.improvechess.text.Msg
import kotlin.math.ceil

/**
 * How much play each kind of advice needs, so the app can say exactly how much is missing.
 * Moves are the user's own analysed moves, made before the game was decided.
 */
object DataNeeds {
    /** Weaknesses and play style: with fewer moves one bad game can still turn the picture around. */
    const val PROFILE_MOVES = 200
    /** Accuracy in one phase of the game. */
    const val PHASE_MOVES = 30
    /** Accuracy trend: the last 5 games against the 5 before. */
    const val TREND_GAMES = 10

    fun left(have: Int, need: Int) = (need - have).coerceAtLeast(0)

    /** Games it takes to make [moves] more moves at the user's usual game length; null before the first game. */
    fun gamesFor(moves: Int, movesSoFar: Int, gamesSoFar: Int): Int? =
        if (movesSoFar <= 0 || gamesSoFar <= 0) null
        else ceil(moves.toDouble() * gamesSoFar / movesSoFar).toInt()

    /** "12 more moves" */
    fun moreMoves(n: Int) = Msg.plural(R.plurals.need_more_moves, n, n)
}
