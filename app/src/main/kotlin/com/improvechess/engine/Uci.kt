package com.improvechess.engine

/** Engine score from the side to move's point of view. Exactly one of cp / mate is set. */
data class Score(val cp: Int? = null, val mate: Int? = null) {
    /**
     * Centipawns with mates mapped far outside the normal range: mate in n → 10000 - n,
     * getting mated in n → -(10000 - n). "mate 0" means the side to move is already mated.
     */
    fun toCp(): Int = when {
        mate != null && mate > 0 -> MATE_CP - mate
        mate != null -> -(MATE_CP + mate) // mate <= 0: getting mated
        else -> cp ?: 0
    }

    fun negate() = Score(cp?.let { -it }, mate?.let { -it })

    companion object {
        const val MATE_CP = 10_000
        fun isMateCp(cp: Int) = kotlin.math.abs(cp) > MATE_CP - 1000
    }
}

data class PvLine(val multiPv: Int, val depth: Int, val score: Score, val pv: List<String>) {
    val move: String? get() = pv.firstOrNull()
}

data class SearchResult(val bestMove: String?, val lines: List<PvLine>) {
    /** Best line's score (side to move POV). */
    val score: Score? get() = lines.firstOrNull()?.score
}

data class SearchLimits(val depth: Int? = null, val moveTimeMs: Long? = null, val nodes: Long? = null) {
    fun toGoCommand(): String = buildString {
        append("go")
        depth?.let { append(" depth ").append(it) }
        moveTimeMs?.let { append(" movetime ").append(it) }
        nodes?.let { append(" nodes ").append(it) }
        if (depth == null && moveTimeMs == null && nodes == null) append(" depth 12")
    }
}

/** Anything that can evaluate a position: Stockfish in the app, fakes in tests. */
interface Evaluator {
    suspend fun search(fen: String, limits: SearchLimits, multiPv: Int = 1): SearchResult
}

/** Parses UCI "info" lines; kept separate from process handling so it can be unit tested. */
object UciParser {
    fun parseInfo(line: String): PvLine? {
        if (!line.startsWith("info ")) return null
        val t = line.split(' ')
        var depth = -1
        var multiPv = 1
        var score: Score? = null
        var bound = false
        var pv: List<String> = emptyList()
        var i = 1
        while (i < t.size) {
            when (t[i]) {
                "depth" -> { depth = t.getOrNull(i + 1)?.toIntOrNull() ?: -1; i += 2 }
                "multipv" -> { multiPv = t.getOrNull(i + 1)?.toIntOrNull() ?: 1; i += 2 }
                "score" -> {
                    val kind = t.getOrNull(i + 1)
                    val v = t.getOrNull(i + 2)?.toIntOrNull()
                    score = when (kind) {
                        "cp" -> Score(cp = v)
                        "mate" -> Score(mate = v)
                        else -> null
                    }
                    i += 3
                    if (t.getOrNull(i) == "lowerbound" || t.getOrNull(i) == "upperbound") { bound = true; i++ }
                }
                "pv" -> { pv = t.subList(i + 1, t.size).filter { it.isNotBlank() }; i = t.size }
                "string" -> return null
                else -> i++
            }
        }
        if (depth < 0 || score == null || pv.isEmpty() || bound) return null
        return PvLine(multiPv, depth, score, pv)
    }

    fun parseBestMove(line: String): String? {
        if (!line.startsWith("bestmove")) return null
        val m = line.split(' ').getOrNull(1)
        return if (m == null || m == "(none)" || m == "0000") null else m
    }
}
