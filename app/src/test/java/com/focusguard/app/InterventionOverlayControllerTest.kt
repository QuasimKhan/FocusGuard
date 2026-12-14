package com.focusguard.app

import android.os.Handler
import android.os.Looper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class InterventionOverlayControllerTest {
    @Test
    fun protectionNoticeUsesNonTechnicalLockAwareCopy() {
        val (lockedTitle, lockedMsg) = InterventionOverlayController.protectionNoticeContent(
            TamperProtectionType.APP_INFO_OR_FORCE_STOP,
            isHardLocked = true
        )
        assertTrue(lockedTitle.contains("protected", ignoreCase = true))
        assertTrue(lockedMsg.contains("active focus lock ends", ignoreCase = true))

        val (shieldTitle, shieldMsg) = InterventionOverlayController.protectionNoticeContent(
            TamperProtectionType.UNINSTALL_CONFIRMATION,
            isHardLocked = false
        )
        assertTrue(shieldTitle.contains("Uninstall", ignoreCase = true))
        assertTrue(shieldMsg.contains("pause your Main Shield first", ignoreCase = true))
    }

    @Test
    fun robolectricOverlaySupportsBlockedWebsiteModeAndCleanup() {
        val serviceController = Robolectric.buildService(FocusAccessibilityService::class.java).create()
        val service = serviceController.get()
        val controller = InterventionOverlayController(
            service = service,
            mainHandler = Handler(Looper.getMainLooper()),
            lockDecisionProvider = { LockDecision(LockAction.BLOCK, LockReason.GLOBAL_BLOCK) },
            onReevaluateForeground = {},
            onExitToHome = {},
            onTemporaryPassGranted = {},
            onOpenFocusGuard = {}
        )

        controller.showBlockedWebsiteOverlay(
            browserPackage = "com.android.chrome",
            blockedDomain = "blocked.example",
            onGoBack = {}
        )
        assertEquals("blocked.example", controller.overlayWebsiteDomain)
        org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idle()
        val overlayViewField = controller.javaClass.getDeclaredField("overlayView").apply {
            isAccessible = true
        }
        val firstView = overlayViewField.get(controller)

        controller.showBlockedWebsiteOverlay(
            browserPackage = "com.android.chrome",
            blockedDomain = "blocked.example",
            onGoBack = {}
        )
        assertSame(firstView, overlayViewField.get(controller))

        controller.showBlockedWebsiteOverlay(
            browserPackage = "com.android.chrome",
            blockedDomain = "blocked.example",
            onGoBack = {},
            forceRebuild = true
        )
        assertNotSame(firstView, overlayViewField.get(controller))

        controller.removeInterventionOverlay()
        assertEquals(null, controller.overlayTarget)
        serviceController.destroy()
    }
}
