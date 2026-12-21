package com.improvechess.analysis

import com.improvechess.chess.Color
import com.improvechess.chess.Pos
import com.improvechess.engine.Score
import kotlin.math.abs
import kotlin.math.max

/**
 * Everything a detector may look at for one of the user's moves. Evaluations are from the
 * user's point of view; [evalBefore] assumes best play, [evalAfter] is after the move played.
 */
data class MoveContext(
    val user: Color,
    val fenBefore: String,
    val uci: String,
    val evalBefore: Int,
    val evalAfter: Int,
    /** Engine's best move in [fenBefore]. */
    val bestMove: String?,
    /** Engine's best reply for the opponent after the move played. */
    val opponentBestReply: String?,
    val classification: MoveClass,
    val phase: Phase,
    val thinkMs: Long = 0,
    /** Median think time of the user in this game, ms (0 if unknown). */
    val medianThinkMs: Long = 0,
    /** Best minus second-best line in [fenBefore], centipawns (null if unknown). */
    val secondBestGapCp: Int? = null,
    /** The user's earlier moves in this game, UCI, oldest first. */
    val previousUserMoves: List<String> = emptyList(),
    /** Engine's principal line after the move played (opponent first), UCI. */
    val opponentLine: List<String> = emptyList(),
) {
    val before: Pos by lazy { Pos.fromFen(fenBefore) }
    val after: Pos by lazy { before.play(uci) }
    val from: Int get() = Pos.squareOf(uci.substring(0, 2))
    val to: Int get() = Pos.squareOf(uci.substring(2, 4))
    val movedPiece: Char get() = before[from]
    val playedBest: Boolean get() = bestMove != null && bestMove == uci
    val cpLoss: Int get() = MoveClassifier.cpLoss(evalBefore, evalAfter)
    val fullMove: Int get() = before.fullMove
    val opponent: Color get() = user.opposite
    /** A move that cost something: flagged by the classifier or losing ≥ 20 cp. */
    val costly: Boolean get() = classification.isFlawed || cpLoss >= 20
}

/** A rule that explains (part of) why a move was bad. Pure function of the context. */
fun interface Detector {
    fun detect(ctx: MoveContext): Boolean
}

object Detectors {
    private const val MATE_THRESHOLD = Score.MATE_CP - 1000

    val missedMate = Detector { c ->
        // Had mate in 1-3 (10000 - n with n ≤ 3), and after the move no forced mate remains.
        c.evalBefore >= Score.MATE_CP - 3 && c.evalAfter < MATE_THRESHOLD
    }

    val allowedMate = Detector { c ->
        c.evalAfter <= -MATE_THRESHOLD && c.evalBefore > -MATE_THRESHOLD
    }

    val hungPiece = Detector { c ->
        if (!c.classification.isSerious) return@Detector false
        val reply = c.opponentBestReply ?: return@Detector false
        val pos = c.after
        val rFrom = Pos.squareOf(reply.substring(0, 2))
        val rTo = Pos.squareOf(reply.substring(2, 4))
        val victim = pos[rTo]
        val directHang = pos.colorAt(rTo) == c.user && pos.colorAt(rFrom) == c.opponent && run {
            val value = Pos.pieceValue(victim)
            val defended = pos.attackers(rTo, c.user).isNotEmpty()
            // An undefended pawn counts too; a defended piece only if taken by something cheaper.
            value >= 1 && (!defended || Pos.pieceValue(pos[rFrom]) < value)
        }
        directHang || lineMaterialLoss(c) >= HUNG_LINE_LOSS
    }

    /** Net material the engine's line wins from the user within [HUNG_LINE_PLIES] plies (pawns). */
    const val HUNG_LINE_PLIES = 3
    const val HUNG_LINE_LOSS = 2

    fun lineMaterialLoss(c: MoveContext): Int {
        val line = c.opponentLine.take(HUNG_LINE_PLIES)
        if (line.isEmpty()) return 0
        var pos = c.after
        val start = pos.materialBalance(c.user)
        for (m in line) pos = runCatching { pos.play(m) }.getOrNull() ?: break
        return start - pos.materialBalance(c.user)
    }

    val missedFreeCapture = Detector { c ->
        if (!c.classification.isFlawed || c.playedBest) return@Detector false
        val best = c.bestMove ?: return@Detector false
        val pos = c.before
        val bFrom = Pos.squareOf(best.substring(0, 2))
        val bTo = Pos.squareOf(best.substring(2, 4))
        if (pos.colorAt(bTo) != c.opponent) return@Detector false
        if (c.to == bTo) return@Detector false // user captured there too, just differently
        val value = Pos.pieceValue(pos[bTo])
        val capturer = Pos.pieceValue(pos[bFrom]).let { if (it == 0) 100 else it } // king captures only undefended
        val undefended = pos.attackers(bTo, c.opponent).isEmpty()
        (undefended && value >= 1) || (value >= 3 && value > capturer)
    }

    /** Opponent pieces that the piece on [sq] attacks and that make a worthwhile fork target. */
    private fun forkTargets(pos: Pos, sq: Int, attacker: Color): List<Int> {
        val moverValue = Pos.pieceValue(pos[sq])
        return pos.attacksFrom(sq).filter { t ->
            if (pos.colorAt(t) != attacker.opposite) return@filter false
            val p = pos[t]
            p.lowercaseChar() == 'k' ||
                (Pos.pieceValue(p) >= 3 && (Pos.pieceValue(p) > moverValue || pos.attackers(t, attacker.opposite).isEmpty()))
        }
    }

    val missedFork = Detector { c ->
        if (!c.classification.isFlawed || c.playedBest) return@Detector false
        val best = c.bestMove ?: return@Detector false
        val after = c.before.play(best)
        val sq = Pos.squareOf(best.substring(2, 4))
        forkTargets(after, sq, c.user).size >= 2 && forkTargets(c.after, c.to, c.user).size < 2
    }

    private enum class LineTactic { PIN, SKEWER }

    /** Pins / skewers created by the slider standing on [sq]. */
    private fun lineTactics(pos: Pos, sq: Int, attacker: Color): Set<LineTactic> {
        val p = pos[sq].lowercaseChar()
        val dirs = when (p) {
            'b' -> Pos.DIAG
            'r' -> Pos.ORTHO
            'q' -> Pos.DIAG + Pos.ORTHO
            else -> return emptySet()
        }
        val out = mutableSetOf<LineTactic>()
        for ((df, dr) in dirs) {
            var f = Pos.file(sq) + df
            var r = Pos.rank(sq) + dr
            var first = -1
            while (f in 0..7 && r in 0..7) {
                val s = r * 8 + f
                if (!pos.isEmpty(s)) {
                    if (pos.colorAt(s) != attacker.opposite) break
                    if (first < 0) first = s else {
                        val a = pos[first]
                        val b = pos[s]
                        val va = if (a.lowercaseChar() == 'k') 100 else Pos.pieceValue(a)
                        val vb = if (b.lowercaseChar() == 'k') 100 else Pos.pieceValue(b)
                        val sliderValue = Pos.pieceValue(pos[sq])
                        if (vb > va && va >= 3 && (vb == 100 || vb > sliderValue)) out += LineTactic.PIN
                        if (va > vb && vb >= 3 && (va == 100 || va > sliderValue)) out += LineTactic.SKEWER
                        break
                    }
                }
                f += df
                r += dr
            }
        }
        return out
    }

    private fun missedLine(tactic: LineTactic) = Detector { c ->
        if (!c.classification.isFlawed || c.playedBest) return@Detector false
        val best = c.bestMove ?: return@Detector false
        val sq = Pos.squareOf(best.substring(2, 4))
        tactic in lineTactics(c.before.play(best), sq, c.user) &&
            tactic !in lineTactics(c.after, c.to, c.user)
    }

    val missedPin = missedLine(LineTactic.PIN)
    val missedSkewer = missedLine(LineTactic.SKEWER)

    val samePieceTwice = Detector { c ->
        val type = c.movedPiece.lowercaseChar()
        c.costly && c.phase == Phase.OPENING && c.fullMove <= 10 &&
            type != 'p' && type != 'k' && c.before.isEmpty(c.to) &&
            c.previousUserMoves.any { it.substring(2, 4) == c.uci.substring(0, 2) } &&
            undevelopedMinors(c.before, c.user) > 0
    }

    private fun isCastle(uci: String, pos: Pos): Boolean {
        val from = Pos.squareOf(uci.substring(0, 2))
        val to = Pos.squareOf(uci.substring(2, 4))
        return pos[from].lowercaseChar() == 'k' && abs(Pos.file(from) - Pos.file(to)) == 2
    }

    val lateCastling = Detector { c ->
        if (!c.classification.isFlawed || c.fullMove <= 12 || c.fullMove > 30) return@Detector false
        if (isCastle(c.uci, c.before)) return@Detector false
        // Replay is not needed: a castled king never stands on d/e/f of its home rank with rooks unmoved,
        // so "king still in the centre of the back rank" is a good proxy for "has not castled".
        val k = c.before.kingSquare(c.user)
        val home = if (c.user == Color.WHITE) 0 else 7
        val castledBefore = c.previousUserMoves.any {
            val f = Pos.file(Pos.squareOf(it.substring(0, 2)))
            val t = Pos.file(Pos.squareOf(it.substring(2, 4)))
            it.substring(0, 2) == (if (c.user == Color.WHITE) "e1" else "e8") && abs(f - t) == 2
        }
        !castledBefore && Pos.rank(k) == home && Pos.file(k) in 3..5 && c.before.hasQueen(c.opponent)
    }

    private val MINOR_HOMES = mapOf(
        Color.WHITE to listOf("b1" to 'N', "g1" to 'N', "c1" to 'B', "f1" to 'B'),
        Color.BLACK to listOf("b8" to 'n', "g8" to 'n', "c8" to 'b', "f8" to 'b'),
    )

    fun undevelopedMinors(pos: Pos, color: Color): Int =
        MINOR_HOMES.getValue(color).count { (sq, p) -> pos[Pos.squareOf(sq)] == p }

    val undevelopedPieces = Detector { c ->
        c.classification.isFlawed && c.fullMove in 13..25 && undevelopedMinors(c.before, c.user) >= 2
    }

    val earlyQueen = Detector { c ->
        c.costly && c.fullMove <= 8 && c.movedPiece.lowercaseChar() == 'q' &&
            Pos.pieceValue(c.before[c.to]) < 3
    }

    val badTradeWhenBehind = Detector { c ->
        if (!c.classification.isFlawed) return@Detector false
        if (c.before.materialBalance(c.user) > -2) return@Detector false
        if (c.before.colorAt(c.to) != c.opponent || Pos.pieceValue(c.before[c.to]) < 3) return@Detector false
        val reply = c.opponentBestReply ?: return@Detector false
        reply.substring(2, 4) == c.uci.substring(2, 4) // opponent recaptures: a trade
    }

    val pawnStructure = Detector { c ->
        c.classification.isFlawed &&
            c.after.pawnWeaknesses(c.user) > c.before.pawnWeaknesses(c.user)
    }

    val failedToConvert = Detector { c ->
        c.classification.isSerious && c.evalBefore >= 300 && c.evalAfter < 150
    }

    private fun centerDistance(sq: Int): Double =
        max(abs(Pos.file(sq) - 3.5), abs(Pos.rank(sq) - 3.5))

    val passiveKing = Detector { c ->
        if (!c.classification.isFlawed || c.phase != Phase.ENDGAME || c.playedBest) return@Detector false
        val best = c.bestMove ?: return@Detector false
        val k = c.before.kingSquare(c.user)
        val bFrom = Pos.squareOf(best.substring(0, 2))
        val bTo = Pos.squareOf(best.substring(2, 4))
        bFrom == k && c.from != k && centerDistance(bTo) < centerDistance(bFrom)
    }

    val tooFast = Detector { c ->
        if (!c.classification.isSerious || c.thinkMs <= 0) return@Detector false
        val critical = (c.secondBestGapCp ?: 0) >= 100 || c.cpLoss >= 200
        critical && c.thinkMs < max(2500L, c.medianThinkMs / 2)
    }

    /** Ordered: the first matches are the most specific explanations. */
    val ALL: List<Pair<Weakness, Detector>> = listOf(
        Weakness.MISSED_MATE to missedMate,
        Weakness.ALLOWED_MATE to allowedMate,
        Weakness.HUNG_PIECE to hungPiece,
        Weakness.MISSED_FREE_CAPTURE to missedFreeCapture,
        Weakness.MISSED_FORK to missedFork,
        Weakness.MISSED_PIN to missedPin,
        Weakness.MISSED_SKEWER to missedSkewer,
        Weakness.FAILED_TO_CONVERT to failedToConvert,
        Weakness.BAD_TRADE_WHEN_BEHIND to badTradeWhenBehind,
        Weakness.PAWN_STRUCTURE to pawnStructure,
        Weakness.PASSIVE_KING_ENDGAME to passiveKing,
        Weakness.SAME_PIECE_TWICE to samePieceTwice,
        Weakness.LATE_CASTLING to lateCastling,
        Weakness.UNDEVELOPED_PIECES to undevelopedPieces,
        Weakness.EARLY_QUEEN to earlyQueen,
        Weakness.TOO_FAST to tooFast,
    )

    /** All tags for a move; a serious mistake nothing else explains is tagged as a calculation slip. */
    fun tag(ctx: MoveContext): List<Weakness> {
        val tags = ALL.filter { (_, d) -> runCatching { d.detect(ctx) }.getOrDefault(false) }.map { it.first }
        val explained = tags.any { it != Weakness.TOO_FAST }
        return if (!explained && ctx.classification.isSerious) tags + Weakness.CALCULATION else tags
    }
}
