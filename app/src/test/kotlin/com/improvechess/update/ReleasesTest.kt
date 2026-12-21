package com.improvechess.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleasesTest {
    @Test fun versionCodesMatchCi() {
        assertEquals(10000, Releases.versionCodeFor("v1.0.0"))
        assertEquals(10203, Releases.versionCodeFor("v1.2.3"))
        assertEquals(20100, Releases.versionCodeFor("2.1"))
        assertEquals(10100, Releases.versionCodeFor("v1.1.0-beta"))
        assertNull(Releases.versionCodeFor("nightly"))
        assertNull(Releases.versionCodeFor("v1.100.0"))
    }

    private fun json(tag: String, assetName: String = "app-release.apk", prerelease: Boolean = false) = """
        {
          "tag_name": "$tag",
          "html_url": "https://github.com/ttttima/ImproveChess/releases/tag/$tag",
          "draft": false,
          "prerelease": $prerelease,
          "body": "Adaptive bot and backups",
          "assets": [
            {"name": "notes.txt", "size": 10, "browser_download_url": "https://github.com/x/notes.txt"},
            {"name": "$assetName", "size": 100891797,
             "browser_download_url": "https://github.com/ttttima/ImproveChess/releases/download/$tag/$assetName"}
          ]
        }
    """.trimIndent()

    @Test fun parsesLatestRelease() {
        val r = Releases.parseLatest(json("v1.1.0"))!!
        assertEquals("v1.1.0", r.tag)
        assertEquals("1.1.0", r.versionName)
        assertEquals(10100, r.versionCode)
        assertEquals(100891797, r.apkSize)
        assertTrue(r.apkUrl.endsWith("/v1.1.0/app-release.apk"))
        assertEquals("Adaptive bot and backups", r.notes)
    }

    @Test fun ignoresReleasesWithoutApkOrPrereleases() {
        assertNull(Releases.parseLatest(json("v1.1.0", assetName = "source.zip")))
        assertNull(Releases.parseLatest(json("v1.1.0", prerelease = true)))
        assertNull(Releases.parseLatest("{}"))
    }

    @Test fun releaseNotesLoseMarkdownMarks() =
        assertEquals("Full Changelog: https://x/y\nFixes", Releases.plainText("**Full Changelog**: https://x/y\n## Fixes"))

    @Test fun newerOnlyWhenVersionCodeIsHigher() {
        val r = Releases.parseLatest(json("v1.1.0"))!!
        assertTrue(Releases.isNewer(r, installedVersionCode = 10000))
        assertFalse(Releases.isNewer(r, installedVersionCode = 10100))
        assertTrue(Releases.isNewer(r, installedVersionCode = 1)) // local dev builds
    }
}
