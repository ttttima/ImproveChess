package com.improvechess.analysis

import com.improvechess.chess.Color
import com.improvechess.chess.Pos
import com.improvechess.data.GameEntity
import com.improvechess.data.MoveAnalysisEntity
import com.improvechess.data.PuzzleProgressEntity
import com.improvechess.engine.Score
import kotlin.math.pow

/** A position from one of the user's own games in which they went seriously wrong. */
data class Puzzle(
    val gameId: Long,
    val ply: Int,
    val fen: String,
    /** The opponent's move that led here, null at the start of a game. */
    val previousMove: String?,
    val color: Color,
    val playedUci: String,
    val playedSan: String,
    val bestUci: String,
    val bestSan: String,
    val evalBefore: Int,
    val winPctLoss: Double,
    val phase: Phase,
    val tags: List<Weakness>,
    val gameDate: Long,
) {
    val key: Pair<Long, Int> get() = gameId to ply

    /** The skill this puzzle trains. */
    val weakness: Weakness get() = primary(tags)

    companion object {
        /** A tactical cause first; haste only if nothing else explains the mistake. */
        fun primary(tags: List<Weakness>): Weakness =
            tags.firstOrNull { it.tactical } ?: tags.firstOrNull { it != Weakness.TOO_FAST } ?: tags.firstOrNull() ?: Weakness.CALCULATION
    }
}

/** Habits that decide which puzzles come first. A field is null or false until there is enough to tell. */
data class PlayStyle(
    val weakestPhase: Phase? = null,
    /** Many serious mistakes were played quickly at a critical moment. */
    val rushes: Boolean = false,
    /** The kind of piece (lower case) whose moves cost the most. */
    val costliestPiece: Char? = null,
)

/** What Autolearn knows about the user. */
data class LearnerProfile(
    /** Share (0..1) of recent losses each skill is behind, biggest first. */
    val needs: Map<Weakness, Double> = emptyMap(),
    val style: PlayStyle = PlayStyle(),
    val movesCounted: Int = 0,
    val gamesAnalyzed: Int = 0,
)

/** Builds puzzles from the user's mistakes and picks the one worth doing next. Pure: no engine, no clock. */
object Autolearn {
    private const val DAY = 24 * 60 * 60 * 1000L
    /** Days until a puzzle comes back, by how many times in a row it was solved without help. */
    private val INTERVAL_DAYS = intArrayOf(1, 3, 7, 21, 60)
    /** A mistake counts half as much for every this many games played since. */
    private const val HALF_LIFE_GAMES = 10.0
    private const val MIN_MISTAKES_FOR_STYLE = 5
    private const val MATE = Score.MATE_CP - 1000

    fun puzzles(games: List<GameEntity>, moves: List<MoveAnalysisEntity>): List<Puzzle> {
        val byId = games.filter { it.finished }.associateBy { it.id }
        return moves.asSequence()
            .filter { it.isUser && !it.decided && isSerious(it) }
            .mapNotNull { m ->
                val g = byId[m.gameId] ?: return@mapNotNull null
                val best = m.bestMoveUci?.takeIf { it != m.uci } ?: return@mapNotNull null
                Puzzle(
                    m.gameId, m.ply, m.fenBefore, g.moves.getOrNull(m.ply - 1), g.color,
                    m.uci, m.san, best, m.bestMoveSan ?: best, m.evalBefore, m.winPctLoss,
                    runCatching { Phase.valueOf(m.phase) }.getOrDefault(Phase.MIDDLEGAME), tagsOf(m), g.startedAt,
                )
            }
            .sortedWith(compareBy({ it.gameDate }, { it.ply }))
            // The same opening slip in several games is one puzzle.
            .distinctBy { it.fen.split(' ').take(4) }
            .toList()
    }

    fun profile(games: List<GameEntity>, moves: List<MoveAnalysisEntity>): LearnerProfile {
        val analysed = games.filter { it.finished && it.accuracy != null }.sortedByDescending { it.startedAt }
        val gamesAgo = analysed.withIndex().associate { (i, g) -> g.id to i }
        val counted = moves.filter { it.isUser && !it.decided && it.gameId in gamesAgo }
        val cost = HashMap<Weakness, Double>()
        for (m in counted) {
            val tags = tagsOf(m)
            if (tags.isEmpty()) continue
            val w = Puzzle.primary(tags)
            cost[w] = (cost[w] ?: 0.0) + m.cpLoss * 0.5.pow(gamesAgo.getValue(m.gameId) / HALF_LIFE_GAMES)
        }
        val total = cost.values.sum()
        val needs = if (total <= 0) emptyMap() else cost.entries.filter { it.value > 0 }
            .sortedByDescending { it.value }.associate { it.key to it.value / total }
        return LearnerProfile(needs, style(counted), counted.size, analysed.size)
    }

    private fun style(counted: List<MoveAnalysisEntity>): PlayStyle {
        val phases = counted.groupBy { it.phase }.filterValues { it.size >= DataNeeds.PHASE_MOVES }
        val weakest = if (phases.size < 2) null
        else Phase.valueOf(phases.entries.minBy { (_, l) -> l.map { it.accuracy }.average() }.key)
        val serious = counted.filter(::isSerious)
        if (serious.size < MIN_MISTAKES_FOR_STYLE) return PlayStyle(weakest)
        return PlayStyle(
            weakestPhase = weakest,
            rushes = serious.count { Weakness.TOO_FAST in tagsOf(it) } * 3 >= serious.size,
            costliestPiece = serious.groupBy { movedPiece(it.fenBefore, it.uci) }.entries.maxBy { (_, l) -> l.sumOf { it.cpLoss } }.key,
        )
    }

    fun isDue(p: PuzzleProgressEntity?, now: Long) = p == null || p.dueAt <= now

    /**
     * The most useful puzzle that is due, or null when all are done for now. With [ignoreDue]
     * the user practises on although nothing is due.
     */
    fun next(
        puzzles: List<Puzzle>, progress: Map<Pair<Long, Int>, PuzzleProgressEntity>, profile: LearnerProfile,
        now: Long, last: Puzzle? = null, ignoreDue: Boolean = false,
    ): Puzzle? {
        val open = puzzles.filter { ignoreDue || isDue(progress[it.key], now) }
        // Never the same one twice running, unless it is the only one.
        val pool = open.filter { it.key != last?.key }.ifEmpty { open }
        return pool.maxByOrNull { score(it, progress[it.key], profile, last) }
    }

    private fun score(p: Puzzle, seen: PuzzleProgressEntity?, profile: LearnerProfile, last: Puzzle?): Double {
        val style = profile.style
        var s = profile.needs[p.weakness] ?: 0.0
        if (p.phase == style.weakestPhase) s += 0.15
        if (style.rushes && Weakness.TOO_FAST in p.tags) s += 0.15
        if (movedPiece(p.fen, p.playedUci) == style.costliestPiece) s += 0.1
        s += p.winPctLoss / 1000 // between equals, the costlier mistake
        if (seen != null) s += 0.3 - 0.1 * seen.streak // the less it has sunk in, the sooner it is repeated
        if (last != null && p.weakness == last.weakness) s -= 0.25 // change the subject
        if (last != null && p.gameId == last.gameId) s -= 0.1
        return s
    }

    /** [clean]: found at the first try without a hint. Anything else brings the puzzle back tomorrow. */
    fun schedule(old: PuzzleProgressEntity?, puzzle: Puzzle, clean: Boolean, now: Long): PuzzleProgressEntity {
        // Extra practice before the time is up proves little, so it does not push the puzzle further away.
        if (clean && old != null && !isDue(old, now)) return old
        val streak = if (clean) (old?.streak ?: 0) + 1 else 0
        val days = INTERVAL_DAYS[streak.coerceAtMost(INTERVAL_DAYS.lastIndex)]
        return PuzzleProgressEntity(puzzle.gameId, puzzle.ply, streak, now + days * DAY)
    }

    /** Whether a move with this evaluation (user's side, centipawns) solves the puzzle: about as good as the best one. */
    fun solves(puzzle: Puzzle, uci: String, evalAfter: Int): Boolean = when {
        uci == puzzle.bestUci -> true
        uci == puzzle.playedUci -> false
        // Win chances treat a mate like any won position, so a missed mate has to be checked separately.
        puzzle.evalBefore > MATE -> evalAfter > MATE
        else -> MoveClassifier.winPctLoss(puzzle.evalBefore, evalAfter) < MoveClassifier.INACCURACY
    }

    private fun movedPiece(fen: String, uci: String): Char = Pos.fromFen(fen)[Pos.squareOf(uci.substring(0, 2))].lowercaseChar()

    private fun isSerious(m: MoveAnalysisEntity) = m.winPctLoss >= MoveClassifier.MISTAKE

    private fun tagsOf(m: MoveAnalysisEntity) = m.tagList.mapNotNull { t -> runCatching { Weakness.valueOf(t) }.getOrNull() }
}
