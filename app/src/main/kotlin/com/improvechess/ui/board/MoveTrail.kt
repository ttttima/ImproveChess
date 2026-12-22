package com.improvechess.ui.board

import com.improvechess.chess.Pos

/**
 * The game as it stood [back] moves ago, with the move that had just been played ([lastMove],
 * null at the start of the game) and the piece it took.
 */
data class PastPosition(val back: Int, val fen: String, val lastMove: String?, val byUser: Boolean, val captured: Char? = null)

/** Looking back at the last few positions of a game. Display only: it never touches the game. */
object MoveTrail {
    const val MAX = 5

    /**
     * The positions before the last [MAX] moves, newest first (one move ago, two moves ago, ...).
     * [fens] holds the position before each move and the current one last; [userMovedFirst]
     * says whether the first move of the game was the user's.
     */
    fun of(moves: List<String>, fens: List<String>, userMovedFirst: Boolean): List<PastPosition> =
        (1..minOf(MAX, moves.size)).map { back ->
            val at = moves.size - back
            val last = moves.getOrNull(at - 1)
            PastPosition(
                back, fens[at], last,
                byUser = last != null && ((at - 1) % 2 == 0) == userMovedFirst,
                captured = last?.let { capturedBy(it, Pos.fromFen(fens[at - 1])) },
            )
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
