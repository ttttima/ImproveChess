package com.improvechess.analysis

import com.improvechess.chess.Color
import com.improvechess.chess.GameSession
import com.improvechess.chess.Pos
import com.improvechess.data.AnalysisState
import com.improvechess.data.GameEntity
import com.improvechess.data.MoveAnalysisEntity
import com.improvechess.engine.Evaluator
import com.improvechess.engine.PvLine
import com.improvechess.engine.Score
import com.improvechess.engine.SearchLimits
import com.improvechess.engine.SearchResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private var nextId = 1L

private fun game(
    result: String,
    color: Color = Color.WHITE,
    level: Int = 3,
    accuracy: Double? = 80.0,
    at: Long = nextId,
) = GameEntity(
    id = nextId++,
    startedAt = at,
    userColor = color.name,
    botLevel = level,
    startFen = Pos.START_FEN,
    result = result,
    finished = true,
    analysisState = if (accuracy != null) AnalysisState.DONE else AnalysisState.PENDING,
    accuracy = accuracy,
)

private fun move(gameId: Long, ply: Int, cpLoss: Int, phase: Phase, accuracy: Double, vararg tags: Weakness) =
    MoveAnalysisEntity(
        gameId = gameId, ply = ply, isUser = true, san = "e4", uci = "e2e4", fenBefore = Pos.START_FEN,
        evalBefore = 0, evalAfter = -cpLoss, bestMoveUci = "d2d4", bestMoveSan = "d4", cpLoss = cpLoss,
        winPctLoss = 0.0, accuracy = accuracy, classification = MoveClass.MISTAKE.name, phase = phase.name,
        tags = tags.joinToString(",") { it.name }, thinkMs = 1000,
    )

class LevelAdvisorTest {
    @Test fun noGamesNoAdvice() = assertNull(LevelAdvisor.advise(emptyList()))

    @Test fun tooFewGamesKeepsLevel() {
        val a = LevelAdvisor.advise(listOf(game("1-0"), game("1-0")))!!
        assertEquals(0, a.change)
        assertEquals(1, a.reason.quantity) // exactly one more game
    }

    @Test fun winningStreakRaisesLevel() {
        val games = List(5) { game(if (it == 2) "0-1" else "1-0", level = 4) }
        assertEquals(5, LevelAdvisor.advise(games)!!.suggestedLevel)
    }

    @Test fun losingStreakLowersLevel() {
        val games = List(4) { game("0-1", level = 6) }
        assertEquals(5, LevelAdvisor.advise(games)!!.suggestedLevel)
    }

    @Test fun mixedResultsKeepLevel() {
        val games = listOf("1-0", "0-1", "1/2-1/2", "1-0", "0-1").map { game(it, level = 5) }
        assertEquals(5, LevelAdvisor.advise(games)!!.suggestedLevel)
    }

    @Test fun adaptiveGamesAreIgnored() {
        val fixed = List(4) { game("1-0", level = 4) }
        val adaptive = List(3) { game("0-1", level = com.improvechess.engine.BotLevels.ADAPTIVE) }
        assertEquals(5, LevelAdvisor.advise(fixed + adaptive)!!.suggestedLevel)
        assertNull(LevelAdvisor.advise(adaptive))
    }

    @Test fun onlyGamesAtTheCurrentLevelCount() {
        val old = List(5) { game("0-1", level = 2) }
        val now = List(3) { game("1-0", level = 3) }
        assertEquals(4, LevelAdvisor.advise(old + now)!!.suggestedLevel)
    }

    @Test fun colourMattersForOutcome() {
        val games = List(3) { game("0-1", color = Color.BLACK, level = 10) }
        // Black won three times at max level: cannot go higher.
        assertEquals(10, LevelAdvisor.advise(games)!!.suggestedLevel)
    }
}

class CoachAggregatorTest {
    @Test fun ranksWeaknessesByEvaluationCost() {
        val g1 = game("0-1")
        val g2 = game("1-0", color = Color.BLACK)
        val g3 = game("1/2-1/2", level = 4, accuracy = null) // not analysed yet
        val moves = listOf(
            move(g1.id, 10, 300, Phase.MIDDLEGAME, 40.0, Weakness.HUNG_PIECE),
            move(g1.id, 20, 50, Phase.OPENING, 70.0, Weakness.EARLY_QUEEN),
            move(g2.id, 30, 250, Phase.MIDDLEGAME, 45.0, Weakness.HUNG_PIECE, Weakness.TOO_FAST),
            move(g2.id, 40, 400, Phase.ENDGAME, 20.0, Weakness.PASSIVE_KING_ENDGAME),
            move(g2.id, 41, 30, Phase.ENDGAME, 90.0, Weakness.PAWN_STRUCTURE),
            move(g3.id, 5, 900, Phase.OPENING, 0.0, Weakness.MISSED_MATE), // ignored: game not analysed
        )
        val r = CoachAggregator.build(listOf(g1, g2, g3), moves)
        assertEquals(3, r.gamesPlayed)
        assertEquals(2, r.gamesAnalyzed)
        assertEquals(
            listOf(Weakness.HUNG_PIECE, Weakness.PASSIVE_KING_ENDGAME, Weakness.EARLY_QUEEN),
            r.topWeaknesses.map { it.weakness },
        )
        // TOO_FAST only appeared next to a tactical tag, which takes the cost: counted once.
        val tooFast = r.allWeaknesses.first { it.weakness == Weakness.TOO_FAST }
        assertEquals(0, tooFast.totalCost)
        assertEquals(1, tooFast.occurrences)
        val hung = r.topWeaknesses.first()
        assertEquals(550, hung.totalCost)
        assertEquals(2, hung.gamesAffected)
        assertEquals(g1.id to 10, hung.examples.first())
        assertEquals(55.0, r.phaseAccuracy.getValue(Phase.ENDGAME), 1e-9)
        assertEquals(1, r.resultsByColor.getValue(Color.WHITE).losses)
        assertEquals(1, r.resultsByColor.getValue(Color.BLACK).losses)
        assertEquals(1, r.resultsByLevel.getValue(4).draws)
    }

    @Test fun situationalTagsShareCostWhenNoTacticalTag() {
        val g = game("0-1")
        val moves = listOf(move(g.id, 30, 300, Phase.MIDDLEGAME, 40.0, Weakness.LATE_CASTLING, Weakness.UNDEVELOPED_PIECES))
        val r = CoachAggregator.build(listOf(g), moves)
        assertEquals(setOf(150), r.allWeaknesses.map { it.totalCost }.toSet())
    }

    @Test fun movesAfterTheGameIsDecidedAreIgnored() {
        val g = game("0-1")
        val lost = move(g.id, 50, 300, Phase.ENDGAME, 10.0, Weakness.HUNG_PIECE).copy(evalBefore = -800, evalAfter = -1100)
        val live = move(g.id, 20, 100, Phase.MIDDLEGAME, 60.0, Weakness.PAWN_STRUCTURE)
        val r = CoachAggregator.build(listOf(g), listOf(lost, live))
        assertEquals(listOf(Weakness.PAWN_STRUCTURE), r.allWeaknesses.map { it.weakness })
        assertNull(r.phaseAccuracy[Phase.ENDGAME])
    }

    @Test fun adaptiveStatsCompareBothSides() {
        val a1 = game("0-1", level = com.improvechess.engine.BotLevels.ADAPTIVE, accuracy = 70.0)
        val a2 = game("1-0", level = com.improvechess.engine.BotLevels.ADAPTIVE, accuracy = 80.0)
        val fixed = game("1-0", level = 5)
        val r = CoachAggregator.build(listOf(a1, a2, fixed), emptyList(), mapOf(a1.id to 90.0, a2.id to 70.0))
        val s = r.adaptive!!
        assertEquals(2, s.games)
        assertEquals(0.5, s.userScore, 1e-9)
        assertEquals(75.0, s.userAccuracy!!, 1e-9)
        assertEquals(80.0, s.botAccuracy!!, 1e-9)
        assertNull(CoachAggregator.build(listOf(fixed), emptyList()).adaptive)
    }

    @Test fun trendNeedsTenGames() {
        assertEquals(Trend.NOT_ENOUGH_DATA, CoachAggregator.trendOf(List(9) { 50.0 + it }))
        assertEquals(Trend.NOT_ENOUGH_DATA, CoachAggregator.trendOf(listOf(50.0, 60.0, 70.0)))
        assertEquals(Trend.IMPROVING, CoachAggregator.trendOf(List(5) { 50.0 } + List(5) { 60.0 }))
        assertEquals(Trend.DECLINING, CoachAggregator.trendOf(List(5) { 70.0 } + List(5) { 60.0 }))
        assertEquals(Trend.STEADY, CoachAggregator.trendOf(List(10) { 65.0 }))
    }

    @Test fun summaryWorksOffline() = runTest {
        val g = game("1-0")
        val report = CoachAggregator.build(listOf(g), listOf(move(g.id, 3, 200, Phase.OPENING, 50.0, Weakness.MISSED_FORK)))
        val s = RuleBasedSummaryProvider().summarize(report)
        assertEquals(com.improvechess.R.string.sum_growth_area, s.headline.id)
        assertEquals(com.improvechess.text.Msg.of(Weakness.MISSED_FORK.skill).lowercase(), s.headline.args.single())
        val empty = RuleBasedSummaryProvider().summarize(CoachAggregator.build(emptyList(), emptyList()))
        assertEquals(com.improvechess.R.string.sum_meet_coach, empty.headline.id)
    }
}

/** End-to-end analysis with a scripted engine: 1. f3 e5 2. g4?? Qh4# with the user as White. */
class GameAnalyzerTest {
    private val moves = listOf("f2f3", "e7e5", "g2g4", "d8h4")
    private val session = GameSession.fromMoves(Pos.START_FEN, moves)

    private val fake = object : Evaluator {
        override suspend fun search(fen: String, limits: SearchLimits, multiPv: Int): SearchResult {
            val ply = session.fens.indexOf(fen)
            val line = when (ply) {
                0 -> PvLine(1, 10, Score(cp = 30), listOf("e2e4"))
                1 -> PvLine(1, 10, Score(cp = 0), listOf("e7e5"))
                2 -> PvLine(1, 10, Score(cp = -40), listOf("e2e4"))
                3 -> PvLine(1, 10, Score(mate = 1), listOf("d8h4"))
                else -> error("unexpected position $fen")
            }
            val second = PvLine(2, 10, Score(cp = line.score.toCp() - 300), listOf("a2a3"))
            return SearchResult(line.move, if (multiPv > 1) listOf(line, second) else listOf(line))
        }
    }

    @Test fun findsTheBlunderThatAllowedMate() = runTest {
        val g = GameEntity(
            id = 7, startedAt = 0, userColor = "WHITE", botLevel = 1, startFen = Pos.START_FEN,
            movesUci = moves.joinToString(" "), moveTimesMs = "4000,500,900,300",
            result = "0-1", endReason = "CHECKMATE", finished = true,
        )
        val out = GameAnalyzer(fake, SearchLimits(depth = 1)).analyze(g)
        assertEquals(4, out.rows.size)
        assertEquals(2, out.rows.count { it.isUser })
        val g4 = out.rows[2]
        assertEquals("g4", g4.san)
        assertEquals(MoveClass.BLUNDER.name, g4.classification)
        assertTrue(g4.tagList.contains(Weakness.ALLOWED_MATE.name))
        assertEquals("e4", g4.bestMoveSan)
        assertEquals(5, out.evalSeries.size)
        assertEquals(-1000, out.evalSeries.last()) // White is mated
        assertNotNull(out.accuracy)
        assertTrue(out.accuracy!! < 60)
        assertTrue(out.rows.filter { !it.isUser }.all { it.tags.isEmpty() })
    }
}
