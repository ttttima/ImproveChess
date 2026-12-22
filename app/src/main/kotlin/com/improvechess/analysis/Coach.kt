package com.improvechess.analysis

import com.improvechess.chess.Color
import com.improvechess.data.GameEntity
import com.improvechess.data.MoveAnalysisEntity
import com.improvechess.data.Outcome
import com.improvechess.engine.AdaptiveTuner
import com.improvechess.engine.BotLevels
import com.improvechess.R
import com.improvechess.text.Labels
import com.improvechess.text.Msg
import kotlin.math.ceil

data class Wdl(val wins: Int = 0, val draws: Int = 0, val losses: Int = 0) {
    val total get() = wins + draws + losses
    operator fun plus(o: Outcome) = when (o) {
        Outcome.WIN -> copy(wins = wins + 1)
        Outcome.DRAW -> copy(draws = draws + 1)
        Outcome.LOSS -> copy(losses = losses + 1)
    }
}

data class WeaknessStat(
    val weakness: Weakness,
    /** Centipawns this tag is responsible for; a move with several tags is shared, never double-counted. */
    val totalCost: Int,
    val occurrences: Int,
    val gamesAffected: Int,
    /** (gameId, ply) of the costliest examples, for "show me" links. */
    val examples: List<Pair<Long, Int>>,
)

/** How even adaptive games are: results and both sides' accuracy (moves before the game was decided). */
data class AdaptiveStats(
    val games: Int,
    val results: Wdl,
    val userAccuracy: Double?,
    val botAccuracy: Double?,
    /** Current correction applied to the bot's mistakes (1.0 = none, >1 weaker, <1 stronger). */
    val scale: Double,
) {
    val userScore: Double get() = if (results.total == 0) 0.0 else (results.wins + 0.5 * results.draws) / results.total
}

data class TrendPoint(val gameId: Long, val date: Long, val accuracy: Double)

enum class Trend { IMPROVING, STEADY, DECLINING, NOT_ENOUGH_DATA }

data class LevelAdvice(val currentLevel: Int, val suggestedLevel: Int, val reason: Msg) {
    val change get() = suggestedLevel - currentLevel
}

data class CoachReport(
    val gamesPlayed: Int,
    val gamesAnalyzed: Int,
    val topWeaknesses: List<WeaknessStat>,
    val allWeaknesses: List<WeaknessStat>,
    val phaseAccuracy: Map<Phase, Double>,
    val resultsByColor: Map<Color, Wdl>,
    val resultsByLevel: Map<Int, Wdl>,
    val trend: List<TrendPoint>,
    val trendDirection: Trend,
    val levelAdvice: LevelAdvice?,
    val adaptive: AdaptiveStats? = null,
    /** The user's analysed moves this report rests on, see [DataNeeds.PROFILE_MOVES]. */
    val movesCounted: Int = 0,
    val phaseMoves: Map<Phase, Int> = emptyMap(),
) {
    fun phaseIsReliable(p: Phase) = (phaseMoves[p] ?: 0) >= DataNeeds.PHASE_MOVES
}

object CoachAggregator {
    fun build(
        games: List<GameEntity>,
        userMoves: List<MoveAnalysisEntity>,
        botAccuracy: Map<Long, Double> = emptyMap(),
    ): CoachReport {
        val finished = games.filter { it.finished }.sortedBy { it.startedAt }
        val analysedIds = finished.filter { it.accuracy != null }.map { it.id }.toSet()
        // Moves made after the game was decided say little about skill (see MoveClassifier.isDecided).
        val moves = userMoves.filter { it.isUser && it.gameId in analysedIds && !it.decided }

        val byTag = HashMap<Weakness, MutableList<MoveAnalysisEntity>>()
        val cost = HashMap<Weakness, Double>()
        for (m in moves) {
            val tags = m.tagList.mapNotNull { t -> runCatching { Weakness.valueOf(t) }.getOrNull() }
            for (w in tags) byTag.getOrPut(w) { mutableListOf() } += m
            // Each move's cost is counted once: shared by its tactical tags if it has any
            // (the cause), otherwise by its situational tags.
            val owners = tags.filter { it.tactical }.ifEmpty { tags }
            for (w in owners) cost[w] = (cost[w] ?: 0.0) + m.cpLoss.toDouble() / owners.size
        }
        val stats = byTag.map { (w, list) ->
            WeaknessStat(
                weakness = w,
                totalCost = kotlin.math.round(cost[w] ?: 0.0).toInt(),
                occurrences = list.size,
                gamesAffected = list.map { it.gameId }.distinct().size,
                examples = list.sortedByDescending { it.cpLoss }.take(3).map { it.gameId to it.ply },
            )
        }.sortedWith(
            compareByDescending<WeaknessStat> { it.totalCost }
                .thenByDescending { it.occurrences }
                // Ties: the more specific explanation (earlier in the enum) first.
                .thenBy { it.weakness.ordinal }
        )

        val phaseAccuracy = moves.groupBy { runCatching { Phase.valueOf(it.phase) }.getOrNull() }
            .filterKeys { it != null }
            .mapKeys { it.key!! }
            .mapValues { (_, l) -> l.map { it.accuracy }.average() }

        val byColor = HashMap<Color, Wdl>()
        val byLevel = sortedMapOf<Int, Wdl>()
        for (g in finished) {
            val o = g.outcome ?: continue
            byColor[g.color] = (byColor[g.color] ?: Wdl()) + o
            byLevel[g.botLevel] = (byLevel[g.botLevel] ?: Wdl()) + o
        }

        val trend = finished.mapNotNull { g -> g.accuracy?.let { TrendPoint(g.id, g.startedAt, it) } }

        return CoachReport(
            gamesPlayed = finished.size,
            gamesAnalyzed = analysedIds.size,
            topWeaknesses = stats.filter { it.totalCost > 0 }.take(3),
            allWeaknesses = stats,
            phaseAccuracy = phaseAccuracy,
            resultsByColor = byColor,
            resultsByLevel = byLevel,
            trend = trend,
            trendDirection = trendOf(trend.map { it.accuracy }),
            levelAdvice = LevelAdvisor.advise(finished),
            adaptive = adaptiveStats(finished, botAccuracy),
            movesCounted = moves.size,
            phaseMoves = Phase.entries.associateWith { p -> moves.count { it.phase == p.name } },
        )
    }

    fun adaptiveStats(finished: List<GameEntity>, botAccuracy: Map<Long, Double>): AdaptiveStats? {
        val adaptive = finished.filter { BotLevels.isAdaptive(it.botLevel) }
        if (adaptive.isEmpty()) return null
        var wdl = Wdl()
        adaptive.forEach { g -> g.outcome?.let { wdl += it } }
        val analysed = adaptive.filter { it.accuracy != null && botAccuracy[it.id] != null }
        return AdaptiveStats(
            games = adaptive.size,
            results = wdl,
            userAccuracy = analysed.map { it.accuracy!! }.takeIf { it.isNotEmpty() }?.average(),
            botAccuracy = analysed.map { botAccuracy.getValue(it.id) }.takeIf { it.isNotEmpty() }?.average(),
            scale = AdaptiveTuner.scaleFor(adaptive.mapNotNull { it.outcome?.score }),
        )
    }

    /** Compares the mean of the last 5 games with the 5 before (needs all [DataNeeds.TREND_GAMES]). */
    fun trendOf(accuracies: List<Double>, window: Int = 5, threshold: Double = 3.0): Trend {
        if (accuracies.size < 2 * window) return Trend.NOT_ENOUGH_DATA
        val recent = accuracies.takeLast(window).average()
        val earlier = accuracies.dropLast(window).takeLast(window).average()
        return when {
            recent - earlier >= threshold -> Trend.IMPROVING
            earlier - recent >= threshold -> Trend.DECLINING
            else -> Trend.STEADY
        }
    }
}

object LevelAdvisor {
    const val WINDOW = 5
    const val MIN_GAMES = 3
    const val SHARE = 0.8

    /**
     * Looks at the latest games (up to [WINDOW]) at the level of the most recent game.
     * Winning at least 80 % of them (and at least 3 games) suggests one level up;
     * losing that many suggests one level down.
     */
    fun advise(finishedChronological: List<GameEntity>): LevelAdvice? {
        // Adaptive games follow the user automatically, so they say nothing about a fixed level.
        val fixed = finishedChronological.filterNot { BotLevels.isAdaptive(it.botLevel) }
        val latest = fixed.lastOrNull() ?: return null
        val level = latest.botLevel
        val recent = fixed.filter { it.botLevel == level }.takeLast(WINDOW)
        if (recent.size < MIN_GAMES) {
            val left = MIN_GAMES - recent.size
            return LevelAdvice(level, level, Msg.plural(R.plurals.advice_games_left, left, left, level))
        }
        val need = ceil(recent.size * SHARE).toInt()
        val wins = recent.count { it.outcome == Outcome.WIN }
        val losses = recent.count { it.outcome == Outcome.LOSS }
        return when {
            wins >= need && level < BotLevels.MAX ->
                LevelAdvice(level, level + 1, Msg.of(R.string.advice_up, wins, recent.size, level))
            losses >= need && level > BotLevels.MIN ->
                LevelAdvice(level, level - 1, Msg.of(R.string.advice_down, losses, recent.size, level))
            else -> LevelAdvice(level, level, Msg.of(R.string.advice_keep, level))
        }
    }
}

/** Plain-language text around a coach report or a single game, translated when shown. */
data class CoachSummary(val headline: Msg, val paragraphs: List<Msg>)

/**
 * Turns analysis numbers into words. v1 ships [RuleBasedSummaryProvider], which works
 * offline; an LLM-backed implementation can be dropped in later behind this interface.
 */
interface CoachSummaryProvider {
    suspend fun summarize(report: CoachReport): CoachSummary
    suspend fun summarizeGame(game: GameEntity, moves: List<MoveAnalysisEntity>): CoachSummary
}

class RuleBasedSummaryProvider : CoachSummaryProvider {
    override suspend fun summarize(report: CoachReport): CoachSummary {
        if (report.gamesAnalyzed == 0) {
            return CoachSummary(Msg.of(R.string.sum_meet_coach), listOf(Msg.of(R.string.sum_meet_coach_text)))
        }
        val paragraphs = mutableListOf<Msg>()
        val top = report.topWeaknesses
        val headline = if (top.isEmpty()) Msg.of(R.string.sum_clean_so_far)
        else Msg.of(R.string.sum_growth_area, Msg.of(top.first().weakness.skill).lowercase())
        if (top.isNotEmpty()) {
            paragraphs += Msg.plural(
                R.plurals.sum_across_games, report.gamesAnalyzed,
                report.gamesAnalyzed, top.map { Msg.of(it.weakness.skill).lowercase() },
            )
        }
        val phases = report.phaseAccuracy.filterKeys(report::phaseIsReliable)
        if (phases.size >= 2) {
            val weakest = phases.minBy { it.value }
            val strongest = phases.maxBy { it.value }
            if (weakest.key != strongest.key) {
                paragraphs += Msg.of(
                    R.string.sum_phases,
                    Msg.of(Labels.of(strongest.key)).lowercase(), kotlin.math.round(strongest.value).toInt(),
                    Msg.of(Labels.of(weakest.key)).lowercase(), kotlin.math.round(weakest.value).toInt(),
                )
            }
        }
        when (report.trendDirection) {
            Trend.IMPROVING -> paragraphs += Msg.of(R.string.sum_trend_up)
            Trend.DECLINING -> paragraphs += Msg.of(R.string.sum_trend_down)
            else -> Unit
        }
        return CoachSummary(headline, paragraphs)
    }

    override suspend fun summarizeGame(game: GameEntity, moves: List<MoveAnalysisEntity>): CoachSummary {
        val user = moves.filter { it.isUser }
        val counts = user.groupingBy { it.classification }.eachCount()
        val blunders = counts[MoveClass.BLUNDER.name] ?: 0
        val mistakes = counts[MoveClass.MISTAKE.name] ?: 0
        val headline = when {
            game.accuracy == null -> Msg.of(R.string.sum_pending)
            blunders == 0 && mistakes == 0 -> Msg.of(R.string.sum_clean_game)
            else -> Msg.of(
                R.string.sum_blunders_mistakes,
                Msg.plural(R.plurals.sum_blunders, blunders, blunders),
                Msg.plural(R.plurals.sum_mistakes, mistakes, mistakes),
            )
        }
        val tagCounts = user.flatMap { it.tagList }.groupingBy { it }.eachCount()
        val topTag = tagCounts.maxByOrNull { it.value }?.key?.let { runCatching { Weakness.valueOf(it) }.getOrNull() }
        val paragraphs = buildList {
            if (topTag != null) add(Msg.of(R.string.sum_main_theme, Msg.of(topTag.title).lowercase(), Msg.of(topTag.study)))
        }
        return CoachSummary(headline, paragraphs)
    }
}
