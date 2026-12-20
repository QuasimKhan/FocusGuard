package com.focusguard.app

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class WindowEvidenceTest {
    @Test fun youtubeContentOnly() = assertTrue(WindowEvidence.feed("com.google.android.youtube",{ it.endsWith("reel_watch_fragment_root") }) { false })
    @Test fun instagramClips() = assertTrue(WindowEvidence.feed("com.instagram.android",{ it.endsWith("clips_viewer_view_pager") }) { false })
    @Test fun facebookSelected() = assertTrue(WindowEvidence.feed("com.facebook.katana",{ false }) { true })
    @Test fun unrelatedTab() = assertFalse(WindowEvidence.feed("com.facebook.lite",{ false }) { false })
    @Test fun ordinaryVideo() = assertFalse(WindowEvidence.feed("com.google.android.youtube",{ false }) { true })
    @Test fun noScanForOtherPackages() = assertFalse(WindowEvidence.feed("com.phonepe.app",{ error("Unexpected lookup") }) { error("Unexpected query") })
    @Test fun sensitiveWindow() = assertFalse(WindowEvidence.matches("com.phonepe.app","com.phonepe.app",1,1))
    @Test fun staleRoot() = assertFalse(WindowEvidence.matches("com.instagram.android","com.instagram.android",1,2))
    @Test fun mismatch() = assertFalse(WindowEvidence.matches("com.android.chrome","com.android.settings",1,1))
    @Test fun noFalseExit() = assertFalse(WindowEvidence.verifiedExit(null,"video",1000))
    @Test fun lateExit() = assertFalse(WindowEvidence.verifiedExit("video" to 1000L,"video",5000))
    @Test fun verifiedExit() = assertTrue(WindowEvidence.verifiedExit("video" to 1000L,"video",1400))
    @Test fun otherApp() = assertFalse(WindowEvidence.verifiedExit("video" to 1000L,"other",1400))
    @Test fun earlyResultReleasesAll() {
        val recycled = mutableListOf<Int>()
        val value = ownedResults(listOf(1,2,3),true,{ recycled.add(it) }) { it.first() }
        assertEquals(1,value)
        assertEquals(listOf(1,2,3),recycled)
    }
    @Test fun exceptionStillReleasesAll() {
        val recycled = mutableListOf<Int>()
        runCatching { ownedResults(listOf(1,2),true,{ recycled.add(it) }) { error("provider disconnected") } }
        assertEquals(listOf(1,2),recycled)
    }
    @Test fun noDeprecatedReleaseOnAndroid13() {
        var released = false
        ownedResults(listOf(1),false,{ released = true }) { it.single() }
        assertFalse(released)
    }
}
