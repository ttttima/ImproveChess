package com.improvechess.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class BotLevelsTest {
    @Test fun tableHasTenLevelsInOrder() {
        assertEquals(10, BotLevels.TABLE.size)
        BotLevels.TABLE.forEachIndexed { i, l -> assertEquals(i + 1, l.level) }
    }

    @Test fun strengthIsMonotonic() {
        BotLevels.TABLE.zipWithNext().forEach { (a, b) ->
            assertTrue("skill ${a.level}->${b.level}", b.skill >= a.skill)
            assertTrue("depth ${a.level}->${b.level}", b.depth >= a.depth)
            assertTrue("time ${a.level}->${b.level}", b.moveTimeMs >= a.moveTimeMs)
            assertTrue("error ${a.level}->${b.level}", b.humanErrorChance <= a.humanErrorChance)
        }
    }

    @Test fun skillLevelsAreValidUciValues() {
        BotLevels.TABLE.forEach { assertTrue(it.skill in 0..20) }
    }

    @Test fun onlyLevelsOneToThreeMakeHumanMistakes() {
        BotLevels.TABLE.forEach { l ->
            if (l.level <= 3) {
                assertTrue(l.humanErrorChance > 0)
                assertTrue(l.multiPv >= 2)
                assertTrue(l.humanErrorMaxCp > HumanizedPicker.MIN_LOSS_CP)
            } else {
                assertEquals(0.0, l.humanErrorChance, 0.0)
            }
        }
    }

    @Test fun levelOneIsWeakAndLevelTenIsFullStrength() {
        val one = BotLevels.forLevel(1)
        assertEquals(0, one.skill)
        assertTrue(one.depth <= 2)
        val ten = BotLevels.forLevel(10)
        assertEquals(20, ten.skill)
        assertTrue(ten.depth >= 20)
    }

    @Test fun outOfRangeLevelsAreClamped() {
        assertEquals(1, BotLevels.forLevel(-3).level)
        assertEquals(10, BotLevels.forLevel(42).level)
    }

    @Test fun limitsBecomeGoCommand() {
        assertEquals("go depth 5 movetime 150", BotLevels.forLevel(4).limits.toGoCommand())
    }
}

class HumanizedPickerTest {
    private val fen = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1"
    private val lines = listOf(
        PvLine(1, 10, Score(cp = 50), listOf("e7e5")),
        PvLine(2, 10, Score(cp = 40), listOf("c7c5")),   // loss 10: too small to count as a mistake
        PvLine(3, 10, Score(cp = -100), listOf("g8f6")), // loss 150: a plausible weaker move
        PvLine(4, 10, Score(cp = -600), listOf("f7f6")), // loss 650: too bad
        PvLine(5, 10, Score(mate = -2), listOf("g7g5")), // walks into mate: never
    )
    private val alwaysZero = object : Random() { override fun nextBits(bitCount: Int) = 0 }
    private val alwaysHigh = object : Random() { override fun nextBits(bitCount: Int) = (1 shl bitCount) - 1 }

    @Test fun strongLevelsAlwaysPlayTheEngineMove() {
        assertEquals("e7e5", HumanizedPicker.pick(fen, lines, "e7e5", BotLevels.forLevel(10), alwaysZero))
    }

    @Test fun weakLevelPicksPlausibleWeakerMove() {
        assertEquals("g8f6", HumanizedPicker.pick(fen, lines, "e7e5", BotLevels.forLevel(1), alwaysZero))
    }

    @Test fun weakLevelUsuallyPlaysEngineMoveWhenDiceSayNo() {
        assertEquals("e7e5", HumanizedPicker.pick(fen, lines, "e7e5", BotLevels.forLevel(1), alwaysHigh))
    }

    @Test fun noCandidatesFallsBackToEngineMove() {
        val forced = listOf(lines[0], lines[3])
        assertEquals("e7e5", HumanizedPicker.pick(fen, forced, "e7e5", BotLevels.forLevel(1), alwaysZero))
    }

    @Test fun capturesAreMoreNatural() {
        val f = "4k3/8/8/3p4/4P3/8/8/4K3 w - - 0 1"
        assertTrue(HumanizedPicker.naturalness(f, "e4d5") > HumanizedPicker.naturalness(f, "e1e2"))
    }

    @Test fun drawPolicy() {
        assertTrue(DrawPolicy.accepts(botScoreCp = -200, fullMove = 10))
        assertFalse(DrawPolicy.accepts(botScoreCp = 0, fullMove = 10))
        assertTrue(DrawPolicy.accepts(botScoreCp = 5, fullMove = 45))
        assertFalse(DrawPolicy.accepts(botScoreCp = 300, fullMove = 60))
    }
}

class UciParserTest {
    @Test fun parsesCentipawnLine() {
        val pv = UciParser.parseInfo("info depth 14 seldepth 20 multipv 2 score cp -35 nodes 12345 nps 1000 pv e7e5 g1f3 b8c6")!!
        assertEquals(14, pv.depth)
        assertEquals(2, pv.multiPv)
        assertEquals(-35, pv.score.cp)
        assertEquals(listOf("e7e5", "g1f3", "b8c6"), pv.pv)
    }

    @Test fun parsesMateAndIgnoresBounds() {
        assertEquals(3, UciParser.parseInfo("info depth 9 score mate 3 pv d1h5")!!.score.mate)
        assertNull(UciParser.parseInfo("info depth 9 score cp 20 lowerbound pv d1h5"))
        assertNull(UciParser.parseInfo("info string NNUE evaluation using nn.nnue"))
        assertNull(UciParser.parseInfo("info depth 1 currmove e2e4 currmovenumber 1"))
    }

    @Test fun parsesBestMove() {
        assertEquals("e2e4", UciParser.parseBestMove("bestmove e2e4 ponder e7e5"))
        assertNull(UciParser.parseBestMove("bestmove (none)"))
    }

    @Test fun mateScoresMapOutsideNormalRange() {
        assertEquals(9_999, Score(mate = 1).toCp())
        assertEquals(-9_998, Score(mate = -2).toCp())
        assertEquals(-10_000, Score(mate = 0).toCp())
        assertTrue(Score.isMateCp(9_990))
        assertFalse(Score.isMateCp(800))
    }
}
