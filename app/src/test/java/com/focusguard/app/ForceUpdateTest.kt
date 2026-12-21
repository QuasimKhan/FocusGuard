package com.focusguard.app

import android.content.Context
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ForceUpdateTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("focus_guard_updates", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun parsesValidReleaseAndIgnoresDebugUnsignedAndTestApks() {
        val json = """
            {
              "tag_name": "v9.9.9",
              "draft": false,
              "prerelease": false,
              "body": "- Mandatory fix\n- Performance boost",
              "assets": [
                {"browser_download_url": "https://github.com/quasimkhan/FocusGuard/releases/download/v9.9.9/FocusGuard-debug.apk"},
                {"browser_download_url": "https://github.com/quasimkhan/FocusGuard/releases/download/v9.9.9/FocusGuard-unsigned.apk"},
                {"browser_download_url": "https://github.com/quasimkhan/FocusGuard/releases/download/v9.9.9/FocusGuard-androidTest.apk"},
                {"browser_download_url": "https://github.com/quasimkhan/FocusGuard/releases/download/v9.9.9/FocusGuard-v9.9.9-release.apk"}
              ]
            }
        """.trimIndent()
        val result = UpdateChecker.parseLatestRelease(json, installedVersion = "2.0.0")
        assertTrue(result is UpdateCheckResult.UpdateAvailable)
        val update = (result as UpdateCheckResult.UpdateAvailable).update
        assertEquals("v9.9.9", update.latestTag)
        assertTrue(update.releaseNotes.contains("Mandatory fix"))
        assertEquals(
            "https://github.com/quasimkhan/FocusGuard/releases/download/v9.9.9/FocusGuard-v9.9.9-release.apk",
            update.downloadUrl
        )
    }

    @Test
    fun ignoresDraftPrereleaseAndOlderOrEqualVersions() {
        val draft = """{"tag_name":"v9.9.9","draft":true,"prerelease":false,"assets":[]}"""
        val pre = """{"tag_name":"v9.9.9","draft":false,"prerelease":true,"assets":[]}"""
        val same = """{"tag_name":"v2.0.0","draft":false,"prerelease":false,"assets":[]}"""
        val older = """{"tag_name":"v1.9.9","draft":false,"prerelease":false,"assets":[]}"""

        assertTrue(UpdateChecker.parseLatestRelease(draft, "2.0.0") is UpdateCheckResult.UpToDate)
        assertTrue(UpdateChecker.parseLatestRelease(pre, "2.0.0") is UpdateCheckResult.UpToDate)
        assertTrue(UpdateChecker.parseLatestRelease(same, "2.0.0") is UpdateCheckResult.UpToDate)
        assertTrue(UpdateChecker.parseLatestRelease(older, "2.0.0") is UpdateCheckResult.UpToDate)
    }

    @Test
    fun rejectsInvalidUrlsAndMissingApkAssets() {
        assertFalse(UpdateChecker.isValidReleaseApkUrl("https://evil.example/app.apk"))
        assertFalse(UpdateChecker.isValidReleaseApkUrl("https://github.com/quasimkhan/FocusGuard/releases/download/v9.9.9/app-debug.apk"))
        assertFalse(UpdateChecker.isValidReleaseApkUrl("https://github.com/quasimkhan/FocusGuard/releases/download/v9.9.9/app.apk?foo=bar"))
        assertTrue(UpdateChecker.isValidReleaseApkUrl("https://github.com/quasimkhan/focusguard/releases/download/v9.9.9/FocusGuard.apk"))

        val noAssets = """{"tag_name":"v9.9.9","draft":false,"prerelease":false,"assets":[]}"""
        assertTrue(UpdateChecker.parseLatestRelease(noAssets, "2.0.0") is UpdateCheckResult.Error)
    }

    @Test
    fun cachesPendingUpdateOfflineAndClearsAfterUpgrade() {
        val fake = ReleaseUpdate(
            latestTag = "v9.9.9",
            releaseNotes = "Critical update",
            downloadUrl = "https://github.com/quasimkhan/FocusGuard/releases/download/v9.9.9/FocusGuard-v9.9.9.apk"
        )
        UpdateChecker.cachePendingUpdate(context, fake)

        assertEquals(fake, UpdateChecker.getPendingUpdate(context, installedVersion = "2.0.0"))
        assertNull(UpdateChecker.getPendingUpdate(context, installedVersion = "9.9.9"))
        // Cleared once upgraded so downgrading or re-reading stays clean.
        assertNull(UpdateChecker.getPendingUpdate(context, installedVersion = "2.0.0"))
    }

    @Test
    fun comparesSemverProperly() {
        assertTrue(UpdateChecker.isNewerVersion("v2.1.0", "2.0.9"))
        assertTrue(UpdateChecker.isNewerVersion("2.0.10", "2.0.2"))
        assertTrue(UpdateChecker.isNewerVersion("v9.9.9", "2.0.0"))
        assertFalse(UpdateChecker.isNewerVersion("v2.0.0", "2.0.0"))
        assertFalse(UpdateChecker.isNewerVersion("v1.9.9", "2.0.0"))
    }
}
