package com.focusguard.app

import org.junit.Assert.*
import org.junit.Test
import java.time.*

import android.content.Context
import android.content.Intent
import android.app.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.Config
import kotlinx.coroutines.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34],application = FocusApplication::class)

class InterventionOverlayControllerTest {
    private val overlay = InterventionOverlayController()
    @org.junit.After fun stop() = RuntimeEnvironment.getApplication().finishServiceWork()
    @Test fun protectedDoesNotCreateAWindow() {
        overlay.show(RuntimeEnvironment.getApplication(),"com.android.settings",LockDecision(LockAction.BLOCK,LockReason.GLOBAL_BLOCK),null,null,1)
        assertNull(overlay.target)
    }
    @Test fun removalIsIdempotent() { repeat(3) { overlay.remove() }; assertNull(overlay.target) }
    @Test fun pauseLength() = assertEquals(15000L,BREATH_MS)
    @Test fun passLength() = assertEquals(300000L,PASS_MS)
    @Test fun disconnectedServiceReleasesWebWindow() {
        val service = Robolectric.buildService(FocusAccessibilityService::class.java).create().get()
        overlay.show(service,"com.android.chrome",LockDecision(LockAction.BLOCK,LockReason.GLOBAL_BLOCK),null,"example.org",1)
        assertEquals("example.org",overlay.domain)
        overlay.removeFor(service)
        assertNull(overlay.domain)
        assertNull(overlay.target)
    }
}
