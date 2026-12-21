package com.improvechess.ui.board

/** One arrow of the recent-moves trail. [age] 0 is the move just played. */
data class TrailMove(val uci: String, val byUser: Boolean, val age: Int)

/** The last few moves of a game, drawn as arrows. Display only: it never touches the game. */
object MoveTrail {
    const val MAX = 5

    /**
     * The last [MAX] of [moves], oldest first so the newest arrow is drawn on top.
     * [userMovedFirst] says whether the first move of the game was the user's.
     */
    fun of(moves: List<String>, userMovedFirst: Boolean): List<TrailMove> {
        val start = (moves.size - MAX).coerceAtLeast(0)
        return (start until moves.size).map { i ->
            TrailMove(moves[i], byUser = (i % 2 == 0) == userMovedFirst, age = moves.size - 1 - i)
        }
    }

    /** Opacity of an arrow: the newest is strongest, older ones fade. */
    fun alpha(age: Int): Float = (0.85f - age * 0.15f).coerceAtLeast(0.2f)
}
