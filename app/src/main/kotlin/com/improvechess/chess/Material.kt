package com.improvechess.chess

/** Captured pieces per side and the material difference, derived from a position. */
data class MaterialInfo(
    /** Pieces (FEN chars) that White has captured, i.e. missing black pieces, most valuable first. */
    val capturedByWhite: List<Char>,
    val capturedByBlack: List<Char>,
    /** Material balance in pawns from White's point of view. */
    val balance: Int,
)

object Material {
    private val START = mapOf('p' to 8, 'n' to 2, 'b' to 2, 'r' to 2, 'q' to 1)
    private val ORDER = listOf('q', 'r', 'b', 'n', 'p')

    fun of(fen: String): MaterialInfo {
        val pos = Pos.fromFen(fen)
        val counts = HashMap<Char, Int>()
        for (sq in 0 until 64) if (!pos.isEmpty(sq)) counts.merge(pos[sq], 1, Int::plus)
        fun missing(color: Color): List<Char> = ORDER.flatMap { t ->
            val ch = if (color == Color.WHITE) t.uppercaseChar() else t
            val n = (START.getValue(t) - (counts[ch] ?: 0)).coerceAtLeast(0)
            List(n) { ch }
        }
        return MaterialInfo(
            capturedByWhite = missing(Color.BLACK),
            capturedByBlack = missing(Color.WHITE),
            balance = pos.materialBalance(Color.WHITE),
        )
    }
}
