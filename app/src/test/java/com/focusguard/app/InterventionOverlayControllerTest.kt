package com.focusguard.app

import org.junit.Assert.assertTrue
import org.junit.Test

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
}
