package com.focusguard.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionAuditTest {
    private fun baseAudit(
        accessibilitySystem: Boolean = true,
        accessibilityConnected: Boolean = true,
        battery: Boolean = true,
        admin: Boolean = true,
        notifications: Boolean = true,
        exactAlarms: Boolean = true,
        oemSupported: Boolean = false,
        oemAck: Boolean = false
    ) = PermissionAudit(
        accessibilityEnabledInSystem = accessibilitySystem,
        accessibilityServiceConnected = accessibilityConnected,
        batteryUnrestricted = battery,
        deviceAdminActive = admin,
        notificationsGranted = notifications,
        exactAlarmsGranted = exactAlarms,
        oemAutoStartSupported = oemSupported,
        oemAutoStartAcknowledged = oemAck,
        vpnPrepared = false
    )

    @Test
    fun freshInstallStartsAtWelcomeThenMovesToSetup() {
        val audit = baseAudit(accessibilitySystem = false, accessibilityConnected = false, battery = false, admin = false)
        assertEquals(
            OnboardingStage.WELCOME,
            OnboardingGate.resolveStage(onboardingCompleted = false, welcomeDismissed = false, audit = audit)
        )
        assertEquals(
            OnboardingStage.PERMISSION_SETUP,
            OnboardingGate.resolveStage(onboardingCompleted = false, welcomeDismissed = true, audit = audit)
        )
    }

    @Test
    fun existingUserWithAllCorePermissionsSkipsOnboardingAutomatically() {
        val audit = baseAudit()
        assertTrue(audit.allMandatoryGranted)
        assertEquals(
            OnboardingStage.DASHBOARD,
            OnboardingGate.resolveStage(onboardingCompleted = false, welcomeDismissed = false, audit = audit)
        )
    }

    @Test
    fun accessibilityEnabledInSystemSufficesBeforeServiceFinishesBinding() {
        val audit = baseAudit(accessibilitySystem = true, accessibilityConnected = false)
        assertTrue(audit.accessibilityReady)
        assertFalse(audit.accessibilityAlive)
        assertTrue(audit.isAccessibilityDisconnectedWarning)
        assertTrue(audit.allMandatoryGranted)
    }

    @Test
    fun bankingPausePreventsRecoveryDeadlockWhileAccessibilityTemporarilyPaused() {
        val paused = baseAudit(accessibilitySystem = false, accessibilityConnected = false)
        assertEquals(
            OnboardingStage.DASHBOARD,
            OnboardingGate.resolveStage(
                onboardingCompleted = true,
                welcomeDismissed = true,
                audit = paused,
                bankingPauseActive = true
            )
        )
    }

    @Test
    fun optionalHybridPermissionsDoNotBlockOnboarding() {
        val withoutOptionalAccess = baseAudit().copy(
            usageAccessGranted = false,
            overlayPermissionGranted = false
        )
        val withOptionalAccess = baseAudit().copy(
            usageAccessGranted = true,
            overlayPermissionGranted = true
        )

        assertTrue(withoutOptionalAccess.allMandatoryGranted)
        assertFalse(withoutOptionalAccess.hybridGuardReady)
        assertTrue(withOptionalAccess.hybridGuardReady)
        assertTrue(withOptionalAccess.allMandatoryGranted)
    }

    @Test
    fun oemAutoStartOnlyRequiredWhenDeviceSupportsIt() {
        val stockAudit = baseAudit(oemSupported = false, oemAck = false)
        assertTrue(stockAudit.allMandatoryGranted)
        assertEquals(4, stockAudit.totalMandatorySteps)

        val miuiAudit = baseAudit(oemSupported = true, oemAck = false)
        assertFalse(miuiAudit.allMandatoryGranted)
        assertEquals(5, miuiAudit.totalMandatorySteps)

        val miuiDone = baseAudit(oemSupported = true, oemAck = true)
        assertTrue(miuiDone.allMandatoryGranted)
    }

    @Test
    fun revokedAccessibilityAfterOnboardingRoutesToRecovery() {
        val revoked = baseAudit(accessibilitySystem = false, accessibilityConnected = false)
        assertEquals(
            OnboardingStage.RECOVERY,
            OnboardingGate.resolveStage(onboardingCompleted = true, welcomeDismissed = true, audit = revoked)
        )
    }
}
