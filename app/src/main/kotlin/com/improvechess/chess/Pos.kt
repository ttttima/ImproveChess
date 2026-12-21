package com.improvechess.chess

/**
 * Small immutable chess position parsed from FEN, used by the analysis detectors.
 *
 * Legality and game rules come from chesslib ([GameSession]); this class only answers
 * geometric questions (who attacks what, material, pawn structure) on a fixed position,
 * which keeps the weakness detectors pure and easy to unit test.
 *
 * Squares are indexed 0..63 as `rank * 8 + file` (a1 = 0, h1 = 7, a8 = 56), the same order
 * as chesslib's `Square` enum.
 */
class Pos private constructor(
    private val board: CharArray,
    val whiteToMove: Boolean,
    val castling: String,
    val enPassant: Int,
    val halfMove: Int,
    val fullMove: Int,
) {
    operator fun get(sq: Int): Char = board[sq]

    fun isEmpty(sq: Int) = board[sq] == EMPTY
    fun isWhite(sq: Int) = board[sq].isUpperCase()
    fun isBlack(sq: Int) = board[sq].isLowerCase()
    fun colorAt(sq: Int): Color? = when {
        board[sq] == EMPTY -> null
        board[sq].isUpperCase() -> Color.WHITE
        else -> Color.BLACK
    }

    val sideToMove: Color get() = if (whiteToMove) Color.WHITE else Color.BLACK

    fun squares(color: Color): List<Int> = (0 until 64).filter { colorAt(it) == color }

    fun kingSquare(color: Color): Int {
        val k = if (color == Color.WHITE) 'K' else 'k'
        return board.indexOf(k)
    }

    /** Squares attacked by the piece standing on [from] (pseudo-attacks, pins ignored). */
    fun attacksFrom(from: Int): List<Int> {
        val p = board[from]
        if (p == EMPTY) return emptyList()
        val f = file(from)
        val r = rank(from)
        val out = ArrayList<Int>(8)
        fun add(df: Int, dr: Int) {
            val nf = f + df
            val nr = r + dr
            if (nf in 0..7 && nr in 0..7) out += nr * 8 + nf
        }
        fun ray(df: Int, dr: Int) {
            var nf = f + df
            var nr = r + dr
            while (nf in 0..7 && nr in 0..7) {
                val s = nr * 8 + nf
                out += s
                if (board[s] != EMPTY) break
                nf += df
                nr += dr
            }
        }
        when (p.lowercaseChar()) {
            'p' -> if (p.isUpperCase()) { add(-1, 1); add(1, 1) } else { add(-1, -1); add(1, -1) }
            'n' -> KNIGHT.forEach { (df, dr) -> add(df, dr) }
            'k' -> KING.forEach { (df, dr) -> add(df, dr) }
            'b' -> DIAG.forEach { (df, dr) -> ray(df, dr) }
            'r' -> ORTHO.forEach { (df, dr) -> ray(df, dr) }
            'q' -> (DIAG + ORTHO).forEach { (df, dr) -> ray(df, dr) }
        }
        return out
    }

    /** Squares of [by]'s pieces that attack [target]. */
    fun attackers(target: Int, by: Color): List<Int> =
        squares(by).filter { target in attacksFrom(it) }

    fun isAttacked(target: Int, by: Color) = attackers(target, by).isNotEmpty()

    fun inCheck(color: Color): Boolean {
        val k = kingSquare(color)
        return k >= 0 && isAttacked(k, color.opposite)
    }

    /** Material in pawns for [color] (kings excluded). */
    fun material(color: Color): Int = squares(color).sumOf { pieceValue(board[it]) }

    /** Material balance from [color]'s point of view. */
    fun materialBalance(color: Color): Int = material(color) - material(color.opposite)

    /** Non-pawn, non-king material for both sides together. */
    fun nonPawnMaterial(): Int = (0 until 64).sumOf {
        val c = board[it].lowercaseChar()
        if (c == 'p' || c == 'k' || board[it] == EMPTY) 0 else pieceValue(board[it])
    }

    fun hasQueen(color: Color) = board.contains(if (color == Color.WHITE) 'Q' else 'q')

    /** Doubled + isolated pawn count for [color]; higher is worse. */
    fun pawnWeaknesses(color: Color): Int {
        val pawn = if (color == Color.WHITE) 'P' else 'p'
        val perFile = IntArray(8)
        for (s in 0 until 64) if (board[s] == pawn) perFile[file(s)]++
        var doubled = 0
        var isolated = 0
        for (f in 0..7) {
            if (perFile[f] > 1) doubled += perFile[f] - 1
            if (perFile[f] > 0) {
                val left = if (f > 0) perFile[f - 1] else 0
                val right = if (f < 7) perFile[f + 1] else 0
                if (left == 0 && right == 0) isolated += perFile[f]
            }
        }
        return doubled + isolated
    }

    /**
     * Applies a UCI move without legality checks (castling, en passant and promotion
     * are handled). Counters are updated loosely; good enough for geometry.
     */
    fun play(uci: String): Pos {
        val from = squareOf(uci.substring(0, 2))
        val to = squareOf(uci.substring(2, 4))
        val b = board.copyOf()
        val piece = b[from]
        val isPawn = piece.lowercaseChar() == 'p'
        val capture = b[to] != EMPTY
        // En passant
        if (isPawn && to == enPassant && b[to] == EMPTY && file(from) != file(to)) {
            val capSq = if (piece.isUpperCase()) to - 8 else to + 8
            b[capSq] = EMPTY
        }
        // Castling: move the rook too
        if (piece.lowercaseChar() == 'k' && kotlin.math.abs(file(to) - file(from)) == 2) {
            val r = rank(from)
            if (file(to) == 6) { b[r * 8 + 5] = b[r * 8 + 7]; b[r * 8 + 7] = EMPTY }
            else { b[r * 8 + 3] = b[r * 8 + 0]; b[r * 8 + 0] = EMPTY }
        }
        b[to] = if (uci.length >= 5) {
            val promo = uci[4]
            if (piece.isUpperCase()) promo.uppercaseChar() else promo.lowercaseChar()
        } else piece
        b[from] = EMPTY
        val ep = if (isPawn && kotlin.math.abs(rank(to) - rank(from)) == 2) (from + to) / 2 else -1
        var c = castling
        fun drop(vararg chars: Char) { c = c.filterNot { it in chars } }
        if (piece == 'K') drop('K', 'Q')
        if (piece == 'k') drop('k', 'q')
        if (from == 0 || to == 0) drop('Q')
        if (from == 7 || to == 7) drop('K')
        if (from == 56 || to == 56) drop('q')
        if (from == 63 || to == 63) drop('k')
        return Pos(
            b, !whiteToMove, c, ep,
            if (isPawn || capture) 0 else halfMove + 1,
            if (whiteToMove) fullMove else fullMove + 1,
        )
    }

    fun toFen(): String {
        val sb = StringBuilder()
        for (r in 7 downTo 0) {
            var empty = 0
            for (f in 0..7) {
                val p = board[r * 8 + f]
                if (p == EMPTY) empty++ else {
                    if (empty > 0) { sb.append(empty); empty = 0 }
                    sb.append(p)
                }
            }
            if (empty > 0) sb.append(empty)
            if (r > 0) sb.append('/')
        }
        sb.append(if (whiteToMove) " w " else " b ")
        sb.append(castling.ifEmpty { "-" })
        sb.append(' ').append(if (enPassant >= 0) squareName(enPassant) else "-")
        sb.append(' ').append(halfMove).append(' ').append(fullMove)
        return sb.toString()
    }

    companion object {
        const val EMPTY = '.'
        const val START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

        private val KNIGHT = listOf(1 to 2, 2 to 1, 2 to -1, 1 to -2, -1 to -2, -2 to -1, -2 to 1, -1 to 2)
        private val KING = listOf(1 to 0, 1 to 1, 0 to 1, -1 to 1, -1 to 0, -1 to -1, 0 to -1, 1 to -1)
        val DIAG = listOf(1 to 1, 1 to -1, -1 to 1, -1 to -1)
        val ORTHO = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)

        fun file(sq: Int) = sq and 7
        fun rank(sq: Int) = sq shr 3
        fun squareOf(name: String): Int = (name[1] - '1') * 8 + (name[0] - 'a')
        fun squareName(sq: Int): String = "${'a' + file(sq)}${'1' + rank(sq)}"

        /** Conventional piece values in pawns; king is 0 (never traded). */
        fun pieceValue(p: Char): Int = when (p.lowercaseChar()) {
            'p' -> 1
            'n', 'b' -> 3
            'r' -> 5
            'q' -> 9
            else -> 0
        }

        fun fromFen(fen: String): Pos {
            val parts = fen.trim().split(Regex("\\s+"))
            val b = CharArray(64) { EMPTY }
            var r = 7
            var f = 0
            for (ch in parts[0]) {
                when {
                    ch == '/' -> { r--; f = 0 }
                    ch.isDigit() -> f += ch - '0'
                    else -> { b[r * 8 + f] = ch; f++ }
                }
            }
            return Pos(
                board = b,
                whiteToMove = parts.getOrElse(1) { "w" } == "w",
                castling = parts.getOrElse(2) { "-" }.let { if (it == "-") "" else it },
                enPassant = parts.getOrElse(3) { "-" }.let { if (it == "-") -1 else squareOf(it) },
                halfMove = parts.getOrElse(4) { "0" }.toIntOrNull() ?: 0,
                fullMove = parts.getOrElse(5) { "1" }.toIntOrNull() ?: 1,
            )
        }
    }
}

enum class Color {
    WHITE, BLACK;

    val opposite: Color get() = if (this == WHITE) BLACK else WHITE
    val sign: Int get() = if (this == WHITE) 1 else -1
}
