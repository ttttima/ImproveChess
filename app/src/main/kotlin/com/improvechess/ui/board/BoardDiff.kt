package com.improvechess.ui.board

import com.improvechess.chess.Pos

/**
 * What changed between two positions, so the board can animate any step: a move, a capture,
 * castling, promotion, a takeback, or stepping backwards and jumping in the review.
 *
 * @param slides destination square -> the square the piece comes from
 * @param gone pieces that leave the board (captured), by square
 * @param appeared squares whose piece comes from nowhere (a capture taken back)
 */
data class BoardDiff(val slides: Map<Int, Int>, val gone: Map<Int, Char>, val appeared: Set<Int>) {
    val isEmpty get() = slides.isEmpty() && gone.isEmpty() && appeared.isEmpty()

    companion object {
        val NONE = BoardDiff(emptyMap(), emptyMap(), emptySet())

        fun of(old: Pos, new: Pos): BoardDiff {
            val changed = (0 until 64).filter { old[it] != new[it] }
            val left = changed.filter { !old.isEmpty(it) }.toMutableSet()
            val arrived = changed.filter { !new.isEmpty(it) }.toMutableSet()
            val slides = HashMap<Int, Int>()
            fun match(fits: (from: Int, to: Int) -> Boolean) {
                arrived.flatMap { to -> left.filter { fits(it, to) }.map { it to to } }
                    .sortedBy { (from, to) -> distance(from, to) }
                    .forEach { (from, to) ->
                        if (from in left && to in arrived) { slides[to] = from; left -= from; arrived -= to }
                    }
            }
            match { from, to -> old[from] == new[to] }
            // Promotion, forwards or taken back: a pawn turns into a piece one step away.
            match { from, to ->
                old.colorAt(from) == new.colorAt(to) && distance(from, to) <= 2 &&
                    (old[from].lowercaseChar() == 'p') != (new[to].lowercaseChar() == 'p')
            }
            return BoardDiff(slides, left.associateWith { old[it] }, arrived)
        }

        private fun distance(a: Int, b: Int): Int {
            val df = Pos.file(a) - Pos.file(b)
            val dr = Pos.rank(a) - Pos.rank(b)
            return df * df + dr * dr
        }
    }
}
