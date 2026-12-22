package com.improvechess.analysis

import com.improvechess.chess.Pos
import com.improvechess.data.GameEntity
import com.improvechess.data.MoveAnalysisEntity
import com.improvechess.data.PuzzleProgressEntity
import com.improvechess.engine.Score
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutolearnTest {
    private val day = 24 * 60 * 60 * 1000L

    private fun game(id: Long) = GameEntity(
        id = id, startedAt = id, userColor = "WHITE", botLevel = 3, startFen = Pos.START_FEN,
        movesUci = "e2e4 e7e5 g1f3", result = "0-1", finished = true, accuracy = 70.0,
    )

    /** Positions that differ only in where a black pawn stands (0..5). */
    private fun position(n: Int) = "4k3/8/8/8/8/${n + 1}p${6 - n}/8/4K2Q w - - 0 1"

    private fun move(
        gameId: Long, ply: Int, vararg tags: Weakness, position: Int = 0, loss: Double = 20.0, cp: Int = 200,
        before: Int = 0, after: Int = -cp, phase: Phase = Phase.MIDDLEGAME, best: String? = "h1h3", accuracy: Double = 50.0,
    ) = MoveAnalysisEntity(
        gameId, ply, true, "Qh2", "h1h2", position(position), before, after, best, "Qh3", cp, loss, accuracy,
        MoveClass.MISTAKE.name, phase.name, tags.joinToString(",") { it.name }, 1000,
    )

    private fun puzzle(move: MoveAnalysisEntity) = Autolearn.puzzles(listOf(game(1)), listOf(move)).single()

    @Test fun onlySeriousUndecidedMistakesBecomePuzzles() {
        val moves = listOf(
            move(1, 2, Weakness.HUNG_PIECE),
            move(1, 4, position = 1, loss = 6.0), // an inaccuracy
            move(1, 6, position = 2, before = -800, after = -1000), // already lost
            move(1, 8, position = 3, best = null), // no better move known
            move(1, 10, position = 4).copy(isUser = false), // the bot's
            move(9, 2, position = 5), // the game is gone
        )
        val p = Autolearn.puzzles(listOf(game(1)), moves).single()
        assertEquals(1L to 2, p.key)
        assertEquals("e7e5", p.previousMove)
        assertEquals(Weakness.HUNG_PIECE, p.weakness)
    }

    @Test fun samePositionTwiceIsOnePuzzleFromTheFirstGame() {
        val again = move(2, 2).let { it.copy(fenBefore = it.fenBefore.replace("0 1", "4 9")) }
        assertEquals(1L, Autolearn.puzzles(listOf(game(1), game(2)), listOf(again, move(1, 2))).single().gameId)
    }

    @Test fun biggestNeedComesFirstThenTheSubjectChanges() {
        val games = listOf(game(1))
        val moves = listOf(
            move(1, 2, Weakness.HUNG_PIECE, position = 0, cp = 300),
            move(1, 4, Weakness.HUNG_PIECE, position = 1, cp = 300),
            move(1, 6, Weakness.MISSED_FORK, position = 2, cp = 500),
        )
        val puzzles = Autolearn.puzzles(games, moves)
        val profile = Autolearn.profile(games, moves)
        assertEquals(Weakness.HUNG_PIECE, profile.needs.keys.first())
        val first = Autolearn.next(puzzles, emptyMap(), profile, 0)!!
        assertEquals(Weakness.HUNG_PIECE, first.weakness)
        assertEquals(Weakness.MISSED_FORK, Autolearn.next(puzzles, emptyMap(), profile, 0, first)!!.weakness)
    }

    @Test fun recentMistakesWeighMore() {
        val moves = listOf(move(1, 2, Weakness.HUNG_PIECE, cp = 400), move(31, 2, Weakness.MISSED_FORK, cp = 200))
        assertEquals(Weakness.MISSED_FORK, Autolearn.profile((1L..31L).map(::game), moves).needs.keys.first())
    }

    @Test fun weakestPhaseNeedsThirtyMovesInEach() {
        val moves = List(29) { move(1, it, phase = Phase.ENDGAME, accuracy = 20.0) } +
            List(30) { move(1, 100 + it, phase = Phase.OPENING, accuracy = 90.0) }
        assertNull(Autolearn.profile(listOf(game(1)), moves).style.weakestPhase)
        val style = Autolearn.profile(listOf(game(1)), moves + move(1, 99, phase = Phase.ENDGAME, accuracy = 20.0)).style
        assertEquals(Phase.ENDGAME, style.weakestPhase)
        assertEquals('q', style.costliestPiece)
        assertFalse(style.rushes)
    }

    @Test fun rushingShowsWhenAThirdOfMistakesWereFast() {
        val moves = List(4) { move(1, it, Weakness.HUNG_PIECE) } + List(2) { move(1, 10 + it, Weakness.HUNG_PIECE, Weakness.TOO_FAST) }
        assertTrue(Autolearn.profile(listOf(game(1)), moves).style.rushes)
    }

    @Test fun solvedPuzzlesComeBackLaterAndLater() {
        val p = puzzle(move(1, 2))
        val first = Autolearn.schedule(null, p, clean = true, now = 0)
        assertEquals(3 * day, first.dueAt)
        assertNull(Autolearn.next(listOf(p), mapOf(p.key to first), LearnerProfile(), now = day))
        assertEquals(p, Autolearn.next(listOf(p), mapOf(p.key to first), LearnerProfile(), now = day, ignoreDue = true))
        assertEquals("early practice changes nothing", first, Autolearn.schedule(first, p, clean = true, now = day))
        assertEquals(10 * day, Autolearn.schedule(first, p, clean = true, now = 3 * day).dueAt)
        assertEquals(PuzzleProgressEntity(1, 2, 0, 4 * day), Autolearn.schedule(first, p, clean = false, now = 3 * day))
    }

    @Test fun anyMoveAboutAsGoodAsTheBestSolves() {
        val p = puzzle(move(1, 2, before = 100, after = -200))
        assertTrue(Autolearn.solves(p, "h1h3", 0))
        assertTrue(Autolearn.solves(p, "h1h4", 80))
        assertFalse(Autolearn.solves(p, "h1h4", -50))
        assertFalse("the move from the game never does", Autolearn.solves(p, "h1h2", 100))
    }

    @Test fun missedMateNeedsAMate() {
        val p = puzzle(move(1, 2, Weakness.MISSED_MATE, before = Score.MATE_CP - 2, after = 100))
        assertFalse(Autolearn.solves(p, "h1h4", 1500))
        assertTrue(Autolearn.solves(p, "h1h4", Score.MATE_CP - 4))
    }

    @Test fun neverTheSamePuzzleTwiceInARow() {
        val puzzles = Autolearn.puzzles(listOf(game(1)), listOf(move(1, 2), move(1, 4, position = 1)))
        val a = Autolearn.next(puzzles, emptyMap(), LearnerProfile(), 0)!!
        assertNotEquals(a, Autolearn.next(puzzles, emptyMap(), LearnerProfile(), 0, a))
    }

    @Test fun saysExactlyHowMuchIsMissing() {
        assertEquals(116, DataNeeds.left(84, DataNeeds.PROFILE_MOVES))
        assertEquals(0, DataNeeds.left(250, DataNeeds.PROFILE_MOVES))
        assertEquals(6, DataNeeds.gamesFor(116, movesSoFar = 84, gamesSoFar = 4))
        assertNull(DataNeeds.gamesFor(200, 0, 0))
    }
}
