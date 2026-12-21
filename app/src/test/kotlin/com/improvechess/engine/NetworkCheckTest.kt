package com.improvechess.engine

import com.improvechess.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest

class NetworkCheckTest {
    @Test
    fun configuredNetworkIsConsistent() {
        assertTrue(NetworkCheck.nameFits(BuildConfig.NNUE_NAME, BuildConfig.NNUE_SHA256))
        assertEquals("net-" + BuildConfig.NNUE_SHA256.take(12), BuildConfig.NNUE_TAG)
        assertTrue(BuildConfig.NNUE_SIZE > 10_000_000)
    }

    @Test
    fun acceptsOnlyTheRightBytes() {
        val good = NetworkCheck.hex(MessageDigest.getInstance("SHA-256").digest("net".toByteArray()))
        assertTrue(NetworkCheck.matches(good, 3, good.uppercase(), 3))
        assertFalse(NetworkCheck.matches(good, 2, good, 3))
        assertFalse(NetworkCheck.matches(good.replaceRange(0, 1, "0"), 3, good.replaceRange(0, 1, "f"), 3))
    }

    @Test
    fun downloadsFromGitHubFirst() {
        assertTrue(EngineNetwork.SOURCES.first().startsWith("https://github.com/${BuildConfig.UPDATE_REPO}/releases/download/"))
        assertTrue(EngineNetwork.SOURCES.all { it.startsWith("https://") && it.endsWith(BuildConfig.NNUE_NAME) })
    }
}
