package com.improvechess.chess

/**
 * A recorded game in PGN terms. [moveTimesMs] has one entry per ply (null when unknown) and
 * is written as `{[%emt h:mm:ss]}` comments, which most PGN tools understand.
 */
data class PgnGame(
    val headers: Map<String, String>,
    val sanMoves: List<String>,
    val result: GameResult,
    val moveTimesMs: List<Long?> = emptyList(),
) {
    val startFen: String get() = headers["FEN"] ?: Pos.START_FEN

    /** Replays the SAN moves and returns them as UCI, or throws on an illegal move. */
    fun toUci(): List<String> {
        val s = GameSession(startFen)
        for (san in sanMoves) require(s.playSan(san)) { "Illegal or ambiguous move '$san'" }
        return s.movesUci
    }
}

object Pgn {
    private val SEVEN_TAG_ROSTER = listOf("Event", "Site", "Date", "Round", "White", "Black", "Result")

    fun write(game: PgnGame): String {
        val sb = StringBuilder()
        val headers = LinkedHashMap<String, String>()
        for (k in SEVEN_TAG_ROSTER) headers[k] = game.headers[k] ?: if (k == "Result") game.result.pgn else "?"
        headers["Result"] = game.result.pgn
        for ((k, v) in game.headers) if (k !in headers) headers[k] = v
        if (game.startFen != Pos.START_FEN) {
            headers["SetUp"] = "1"
            headers["FEN"] = game.startFen
        }
        for ((k, v) in headers) sb.append('[').append(k).append(" \"").append(escape(v)).append("\"]\n")
        sb.append('\n')

        val startPos = Pos.fromFen(game.startFen)
        var moveNo = startPos.fullMove
        var white = startPos.whiteToMove
        val tokens = mutableListOf<String>()
        game.sanMoves.forEachIndexed { i, san ->
            if (white) tokens += "$moveNo." else if (i == 0) tokens += "$moveNo..."
            tokens += san
            game.moveTimesMs.getOrNull(i)?.let { tokens += "{[%emt ${formatEmt(it)}]}" }
            if (!white) moveNo++
            white = !white
        }
        tokens += game.result.pgn
        // Wrap movetext at ~80 columns.
        var line = 0
        tokens.forEachIndexed { i, t ->
            if (i > 0) {
                if (line + 1 + t.length > 80) { sb.append('\n'); line = 0 } else { sb.append(' '); line++ }
            }
            sb.append(t)
            line += t.length
        }
        sb.append('\n')
        return sb.toString()
    }

    /** Splits a file of several games (a header block starts each game) and reads each one. */
    fun readAll(text: String): List<PgnGame> {
        val chunks = mutableListOf<StringBuilder>()
        var current: StringBuilder? = null
        var inMoves = false
        for (line in text.lines()) {
            val isHeader = line.trimStart().startsWith("[")
            if (isHeader && (current == null || inMoves)) {
                current = StringBuilder().also { chunks += it }
                inMoves = false
            }
            if (!isHeader && line.isNotBlank()) inMoves = true
            current?.append(line)?.append('\n')
        }
        return chunks.map { read(it.toString()) }
    }

    fun read(text: String): PgnGame {
        val headers = LinkedHashMap<String, String>()
        val headerRegex = Regex("""^\s*\[(\w+)\s+"((?:[^"\\]|\\.)*)"\s*]\s*$""")
        val movetext = StringBuilder()
        for (line in text.lines()) {
            val m = headerRegex.matchEntire(line)
            if (m != null) headers[m.groupValues[1]] = unescape(m.groupValues[2])
            else if (!line.trimStart().startsWith("%")) movetext.append(line).append('\n')
        }

        val sans = mutableListOf<String>()
        val times = mutableListOf<Long?>()
        var result = GameResult.fromPgn(headers["Result"] ?: "*")
        val s = movetext.toString()
        var i = 0
        var variationDepth = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c.isWhitespace() -> i++
                c == '{' -> {
                    val end = s.indexOf('}', i).let { if (it < 0) s.length else it }
                    val comment = s.substring(i + 1, end)
                    if (variationDepth == 0 && sans.isNotEmpty()) {
                        Regex("""\[%emt\s+([0-9:.]+)]""").find(comment)?.let {
                            times[times.lastIndex] = parseEmt(it.groupValues[1])
                        }
                    }
                    i = end + 1
                }
                c == ';' -> i = s.indexOf('\n', i).let { if (it < 0) s.length else it }
                c == '(' -> { variationDepth++; i++ }
                c == ')' -> { variationDepth--; i++ }
                else -> {
                    var j = i
                    while (j < s.length && !s[j].isWhitespace() && s[j] !in "{}();") j++
                    val token = s.substring(i, j)
                    i = j
                    if (variationDepth > 0) continue
                    val res = GameResult.entries.firstOrNull { it.pgn == token }
                    when {
                        res != null -> result = res
                        token.startsWith("$") -> Unit // NAG
                        token.matches(Regex("""\d+\.+""")) -> Unit
                        else -> {
                            val san = token.replace(Regex("""^\d+\.+"""), "")
                            if (san.isNotEmpty()) { sans += san; times += null }
                        }
                    }
                }
            }
        }
        return PgnGame(headers, sans, result, times)
    }

    private fun escape(v: String) = v.replace("\\", "\\\\").replace("\"", "\\\"")
    private fun unescape(v: String) = v.replace("\\\"", "\"").replace("\\\\", "\\")

    fun formatEmt(ms: Long): String {
        val totalSec = ms / 1000
        val tenths = (ms % 1000) / 100
        return "%d:%02d:%02d.%d".format(java.util.Locale.ROOT, totalSec / 3600, (totalSec / 60) % 60, totalSec % 60, tenths)
    }

    fun parseEmt(s: String): Long? {
        val parts = s.split(':')
        if (parts.isEmpty() || parts.size > 3) return null
        var sec = 0.0
        for (p in parts) sec = sec * 60 + (p.toDoubleOrNull() ?: return null)
        return Math.round(sec * 1000)
    }
}
