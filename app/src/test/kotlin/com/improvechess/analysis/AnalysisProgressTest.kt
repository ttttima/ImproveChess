package com.improvechess.analysis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AnalysisProgressTest {
    @Test
    fun overallCountsFinishedGamesAndTheRunningOne() {
        assertEquals(0.75f, AnalysisProgress.overall(2, setOf(2L), mapOf(2L to 0.5f))!!, 1e-4f)
        // Two of four still pending, one of them half done.
        assertEquals(0.625f, AnalysisProgress.overall(4, setOf(3L, 4L), mapOf(3L to 0.5f))!!, 1e-4f)
    }

    @Test
    fun unknownUntilAPendingGameStarts() {
        assertNull(AnalysisProgress.overall(2, setOf(2L), emptyMap()))
        assertNull(AnalysisProgress.overall(2, setOf(2L), mapOf(1L to 0.5f)))
        assertNull(AnalysisProgress.overall(0, emptySet(), emptyMap()))
    }

    @Test
    fun clearedWhenDone() {
        val p = AnalysisProgress()
        p.set(1, 0.4f)
        assertEquals(mapOf(1L to 0.4f), p.running.value)
        p.clear(1)
        assertEquals(emptyMap<Long, Float>(), p.running.value)
    }
}
