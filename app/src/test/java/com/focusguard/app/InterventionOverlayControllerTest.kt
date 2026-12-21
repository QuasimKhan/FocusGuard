package com.focusguard.app

import org.junit.Assert.*
import org.junit.Test
import java.time.*

import android.content.Context
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import org.robolectric.Shadows.shadowOf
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
    @Test fun adjacentPaneNeedsCurrentBoundedEvidence() {
        val full = android.graphics.Rect(0,0,1080,1920)
        val pane = android.graphics.Rect(0,0,1080,900)
        assertFalse(safePane(null,1080,1920,true))
        assertFalse(safePane(full,1080,1920,true))
        assertFalse(safePane(android.graphics.Rect(),1080,1920,true))
        assertTrue(safePane(pane,1080,1920,true))
        assertFalse(safePane(full,1920,1080,false))
        assertTrue(safePane(full,1080,1920,false))
    }

    @Test fun rotationAndServiceLossDiscardBoundedWindow() {
        val service = Robolectric.buildService(HybridGuardService::class.java).create()
        val host = service.get()
        val decision = LockDecision(LockAction.BLOCK,LockReason.GLOBAL_BLOCK)
        fun show() = host.intervention.show(host,"example",decision,android.graphics.Rect(0,0,320,400),null,42)
        show()
        host.onConfigurationChanged(host.resources.configuration)
        assertNull(host.intervention.target)
        show()
        service.destroy()
        assertNull(host.intervention.target)
    }
    @Suppress("DEPRECATION")
    @Test fun pipFocusLossAndIntersectingNeighborInvalidateBounds() {
        val controller = Robolectric.buildService(FocusAccessibilityService::class.java).create()
        val service = controller.get()
        val window = AccessibilityWindowInfo.obtain()
        val target = shadowOf(window)
        target.setId(11)
        target.setType(AccessibilityWindowInfo.TYPE_APPLICATION)
        target.setFocused(true)
        target.setBoundsInScreen(Rect(0,0,120,200))
        val node = AccessibilityNodeInfo.obtain()
        node.packageName = "example"
        shadowOf(node).setAccessibilityWindowInfo(window)
        target.setRoot(node)
        val neighbor = AccessibilityWindowInfo.obtain()
        val other = shadowOf(neighbor)
        other.setType(AccessibilityWindowInfo.TYPE_APPLICATION)
        other.setId(12)
        // No neighbor root is provided. Geometry alone must be sufficient.
        other.setBoundsInScreen(Rect(120,0,240,200))
        shadowOf(service).setWindows(listOf(window,neighbor))
        GuardRuntime.foreground = "example"
        try {
            val display = shadowOf(service.getSystemService(android.view.WindowManager::class.java).defaultDisplay)
            display.setRealWidth(240)
            display.setRealHeight(400)
            assertEquals(Rect(0,0,120,200),service.verifiedBounds("example"))
            target.setPictureInPicture(true)
            assertNull(service.verifiedBounds("example"))
            target.setPictureInPicture(false)
            target.setFocused(false)
            assertNull(service.verifiedBounds("example"))
            target.setFocused(true)
            other.setBoundsInScreen(Rect(90,0,240,200))
            assertNull(service.verifiedBounds("example"))
            shadowOf(service).setWindows(listOf(window))
            assertNotNull(service.verifiedBounds("example"))
        } finally {
            GuardRuntime.foreground = null
            controller.destroy()
        }
    }

    @Test fun screenOffRemovesExistingPane() {
        val controller = Robolectric.buildService(HybridGuardService::class.java).create()
        val host = controller.get()
        host.intervention.show(host,"example",LockDecision(LockAction.BLOCK,LockReason.GLOBAL_BLOCK),
            Rect(0,0,120,200),null,42)
        assertEquals("example",host.intervention.target)
        host.sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF))
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertNull(host.intervention.target)
        controller.destroy()
    }
}
