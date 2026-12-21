package com.improvechess.ui.board

import com.improvechess.chess.Pos

/** One of the recent moves. [age] 0 is the move just played; [captured] is the piece it took. */
data class TrailMove(val uci: String, val byUser: Boolean, val age: Int, val captured: Char? = null)

/** The last few moves of a game, looked at one by one. Display only: it never touches the game. */
object MoveTrail {
    const val MAX = 5

    /**
     * The last [MAX] of [moves], newest first, so the index is how far back the move is.
     * [fens] holds the position before each move (and the current one last); [userMovedFirst]
     * says whether the first move of the game was the user's.
     */
    fun of(moves: List<String>, fens: List<String>, userMovedFirst: Boolean): List<TrailMove> =
        moves.indices.reversed().take(MAX).mapIndexed { age, i ->
            TrailMove(moves[i], (i % 2 == 0) == userMovedFirst, age, capturedBy(moves[i], Pos.fromFen(fens[i])))
        }

    private fun capturedBy(uci: String, before: Pos): Char? {
        val from = Pos.squareOf(uci.substring(0, 2))
        val to = Pos.squareOf(uci.substring(2, 4))
        if (!before.isEmpty(to)) return before[to]
        // En passant: a pawn changes file onto an empty square; the taken pawn stands beside it.
        val enPassant = before[from].lowercaseChar() == 'p' && Pos.file(from) != Pos.file(to)
        return if (enPassant) before[Pos.rank(from) * 8 + Pos.file(to)] else null
    }
}
