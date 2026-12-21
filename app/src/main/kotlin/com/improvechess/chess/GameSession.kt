package com.improvechess.chess

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.PieceType
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move

enum class GameResult(val pgn: String) {
    WHITE_WINS("1-0"), BLACK_WINS("0-1"), DRAW("1/2-1/2"), ONGOING("*");

    companion object {
        fun fromPgn(s: String) = entries.firstOrNull { it.pgn == s } ?: ONGOING
        fun winFor(color: Color) = if (color == Color.WHITE) WHITE_WINS else BLACK_WINS
    }
}

enum class EndReason(val label: String) {
    CHECKMATE("Checkmate"),
    STALEMATE("Stalemate"),
    THREEFOLD_REPETITION("Threefold repetition"),
    FIFTY_MOVE_RULE("50-move rule"),
    INSUFFICIENT_MATERIAL("Insufficient material"),
    RESIGNATION("Resignation"),
    DRAW_AGREED("Draw agreed"),
}

data class GameStatus(val result: GameResult, val reason: EndReason?) {
    val isOver get() = result != GameResult.ONGOING
}

/**
 * The rules of a single game, backed by chesslib. Keeps the move list (UCI + SAN) and
 * the FEN after every ply so the UI and the recorder never need to replay moves.
 */
class GameSession(val startFen: String = Pos.START_FEN) {
    private val board = Board().apply { loadFromFen(startFen) }
    private val _uci = mutableListOf<String>()
    private val _san = mutableListOf<String>()
    private val _fens = mutableListOf(board.fen)

    val movesUci: List<String> get() = _uci
    val sanMoves: List<String> get() = _san
    /** fens[0] is the start position, fens[i] the position after i plies. */
    val fens: List<String> get() = _fens
    val ply: Int get() = _uci.size
    val fen: String get() = board.fen
    val sideToMove: Color get() = if (board.sideToMove == Side.WHITE) Color.WHITE else Color.BLACK
    val inCheck: Boolean get() = board.isKingAttacked
    val lastMoveUci: String? get() = _uci.lastOrNull()

    fun legalMovesUci(): List<String> = board.legalMoves().map { it.toString() }

    fun legalMovesFrom(square: Int): List<String> {
        val name = Pos.squareName(square)
        return legalMovesUci().filter { it.startsWith(name) }
    }

    fun isLegal(uci: String) = uci.lowercase() in legalMovesUci()

    /** True if a pawn move from→to needs a promotion piece. */
    fun needsPromotion(from: Int, to: Int): Boolean {
        val prefix = Pos.squareName(from) + Pos.squareName(to)
        return legalMovesUci().any { it.length == 5 && it.startsWith(prefix) }
    }

    fun play(uci: String): Boolean {
        val u = uci.lowercase()
        val move = board.legalMoves().firstOrNull { it.toString() == u } ?: return false
        val san = sanOf(board, move)
        board.doMove(move)
        _uci += u
        _san += san
        _fens += board.fen
        return true
    }

    fun playSan(san: String): Boolean {
        val wanted = normalizeSan(san)
        val move = board.legalMoves().firstOrNull { normalizeSan(sanOf(board, it)) == wanted } ?: return false
        return play(move.toString())
    }

    /** SAN of a legal move in the current position, or null if it is not legal. */
    fun sanFor(uci: String): String? {
        val move = board.legalMoves().firstOrNull { it.toString() == uci.lowercase() } ?: return null
        return sanOf(board, move)
    }

    fun undo(): Boolean {
        if (_uci.isEmpty()) return false
        board.undoMove()
        _uci.removeAt(_uci.lastIndex)
        _san.removeAt(_san.lastIndex)
        _fens.removeAt(_fens.lastIndex)
        return true
    }

    /** Game status from the rules alone (resign / agreed draws are decided by the caller). */
    fun status(): GameStatus {
        val toMove = sideToMove
        return when {
            board.isMated -> GameStatus(GameResult.winFor(toMove.opposite), EndReason.CHECKMATE)
            board.isStaleMate -> GameStatus(GameResult.DRAW, EndReason.STALEMATE)
            board.isInsufficientMaterial -> GameStatus(GameResult.DRAW, EndReason.INSUFFICIENT_MATERIAL)
            board.isRepetition -> GameStatus(GameResult.DRAW, EndReason.THREEFOLD_REPETITION)
            board.halfMoveCounter >= 100 -> GameStatus(GameResult.DRAW, EndReason.FIFTY_MOVE_RULE)
            else -> GameStatus(GameResult.ONGOING, null)
        }
    }

    companion object {
        fun fromMoves(startFen: String, uci: List<String>): GameSession {
            val s = GameSession(startFen)
            for (m in uci) require(s.play(m)) { "Illegal move $m in saved game" }
            return s
        }

        fun normalizeSan(san: String): String =
            san.trim().replace("0-0-0", "O-O-O").replace("0-0", "O-O")
                .replace("e.p.", "").trimEnd('+', '#', '!', '?').replace("=", "")

        /** Standard Algebraic Notation for a legal [move] on [board] (before it is played). */
        fun sanOf(board: Board, move: Move): String {
            val piece = board.getPiece(move.from)
            val type = piece.pieceType
            val from = move.from
            val to = move.to
            val sb = StringBuilder()
            if (type == PieceType.KING && kotlin.math.abs(from.file.ordinal - to.file.ordinal) == 2) {
                sb.append(if (to.file.ordinal > from.file.ordinal) "O-O" else "O-O-O")
            } else if (type == PieceType.PAWN) {
                val capture = from.file != to.file
                if (capture) sb.append(fileChar(from)).append('x')
                sb.append(to.value().lowercase())
                if (move.promotion != Piece.NONE) {
                    sb.append('=').append(move.promotion.pieceType.sanSymbol)
                }
            } else {
                sb.append(type.sanSymbol)
                val rivals = board.legalMoves().filter {
                    it.to == to && it.from != from && board.getPiece(it.from) == piece
                }
                if (rivals.isNotEmpty()) {
                    val sameFile = rivals.any { it.from.file == from.file }
                    val sameRank = rivals.any { it.from.rank == from.rank }
                    when {
                        !sameFile -> sb.append(fileChar(from))
                        !sameRank -> sb.append(rankChar(from))
                        else -> sb.append(from.value().lowercase())
                    }
                }
                if (board.getPiece(to) != Piece.NONE) sb.append('x')
                sb.append(to.value().lowercase())
            }
            board.doMove(move)
            val suffix = when {
                board.isMated -> "#"
                board.isKingAttacked -> "+"
                else -> ""
            }
            board.undoMove()
            return sb.append(suffix).toString()
        }

        private fun fileChar(sq: Square) = 'a' + sq.file.ordinal
        private fun rankChar(sq: Square) = '1' + sq.rank.ordinal
    }
}
