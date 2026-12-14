package com.focusguard.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsTamperGuardTest {
    private val pkg = "com.focusguard.app"
    private val label = "FocusGuard"

    @Test
    fun failsOpenWhenTamperProtectionIsInactive() {
        val decision = SettingsTamperGuard.evaluate(
            packageName = "com.android.settings",
            tamperProtectionActive = false,
            strictOrScheduleLocked = false,
            vpnLocked = false,
            focusGuardLabel = label,
            focusGuardPackage = pkg,
            visibleTexts = listOf("FocusGuard", "Force stop", "Uninstall", "Storage & cache")
        )
        assertFalse(decision.blocked)
    }

    @Test
    fun blocksFocusGuardAppInfoForceStopAndClearDataWhenProtectionIsActive() {
        val appInfo = SettingsTamperGuard.evaluate(
            packageName = "com.android.settings",
            tamperProtectionActive = true,
            strictOrScheduleLocked = false,
            vpnLocked = false,
            focusGuardLabel = label,
            focusGuardPackage = pkg,
            visibleTexts = listOf("App info", "FocusGuard", "Uninstall", "Force stop", "Storage & cache")
        )
        assertTrue(appInfo.blocked)
        assertEquals(TamperProtectionType.APP_INFO_OR_FORCE_STOP, appInfo.type)

        val forceStopDialog = SettingsTamperGuard.evaluate(
            packageName = "com.miui.securitycenter",
            tamperProtectionActive = true,
            strictOrScheduleLocked = true,
            vpnLocked = false,
            focusGuardLabel = label,
            focusGuardPackage = pkg,
            visibleTexts = listOf("Force stop FocusGuard?", "If you force stop an app, it may misbehave.", "Cancel", "OK")
        )
        assertTrue(forceStopDialog.blocked)
        assertTrue(forceStopDialog.preferDialogCancel)
    }

    @Test
    fun blocksAccessibilityDisableAndDeviceAdminDeactivationForFocusGuard() {
        val accessibility = SettingsTamperGuard.evaluate(
            packageName = "com.android.settings",
            tamperProtectionActive = true,
            strictOrScheduleLocked = false,
            vpnLocked = false,
            focusGuardLabel = label,
            focusGuardPackage = pkg,
            visibleTexts = listOf("Accessibility", "FocusGuard", "Use FocusGuard", "Stop FocusGuard?", "Cancel", "Stop")
        )
        assertTrue(accessibility.blocked)
        assertEquals(TamperProtectionType.ACCESSIBILITY_TOGGLE, accessibility.type)
        assertTrue(accessibility.preferDialogCancel)

        val admin = SettingsTamperGuard.evaluate(
            packageName = "com.android.settings",
            tamperProtectionActive = true,
            strictOrScheduleLocked = false,
            vpnLocked = false,
            focusGuardLabel = label,
            focusGuardPackage = pkg,
            visibleTexts = listOf("Device admin app", "FocusGuard", "Deactivate this device admin app")
        )
        assertTrue(admin.blocked)
        assertEquals(TamperProtectionType.DEVICE_ADMIN_DEACTIVATION, admin.type)
    }

    @Test
    fun allowsUnrelatedAppsInSettingsAndInstallers() {
        val otherAppInfo = SettingsTamperGuard.evaluate(
            packageName = "com.android.settings",
            tamperProtectionActive = true,
            strictOrScheduleLocked = true,
            vpnLocked = true,
            focusGuardLabel = label,
            focusGuardPackage = pkg,
            visibleTexts = listOf("App info", "Calculator", "Uninstall", "Force stop", "Clear data")
        )
        assertFalse(otherAppInfo.blocked)
    }

    @Test
    fun blocksPlayStoreUninstallAndLockedVpnDisconnectForFocusGuard() {
        val playStore = SettingsTamperGuard.evaluate(
            packageName = "com.android.vending",
            tamperProtectionActive = true,
            strictOrScheduleLocked = false,
            vpnLocked = false,
            focusGuardLabel = label,
            focusGuardPackage = pkg,
            visibleTexts = listOf("FocusGuard", "Uninstall", "Open")
        )
        assertTrue(playStore.blocked)
        assertEquals(TamperProtectionType.UNINSTALL_CONFIRMATION, playStore.type)

        val vpn = SettingsTamperGuard.evaluate(
            packageName = "com.android.settings",
            tamperProtectionActive = true,
            strictOrScheduleLocked = true,
            vpnLocked = true,
            focusGuardLabel = label,
            focusGuardPackage = pkg,
            visibleTexts = listOf("VPN", "FocusGuard", "Disconnect", "Cancel")
        )
        assertTrue(vpn.blocked)
        assertEquals(TamperProtectionType.VPN_DISCONNECT, vpn.type)
    }

    @Test
    fun allowsBrowsingGeneralAccessibilityListAndSearchResultsWithoutLockout() {
        val accessibilityList = SettingsTamperGuard.evaluate(
            packageName = "com.android.settings",
            tamperProtectionActive = true,
            strictOrScheduleLocked = true,
            vpnLocked = true,
            focusGuardLabel = label,
            focusGuardPackage = pkg,
            visibleTexts = listOf(
                "Accessibility",
                "Downloaded apps",
                "FocusGuard",
                "TalkBack",
                "Select to Speak",
                "Screen readers"
            )
        )
        assertFalse(accessibilityList.blocked)

        val settingsSearchMenu = SettingsTamperGuard.evaluate(
            packageName = "com.android.settings",
            tamperProtectionActive = true,
            strictOrScheduleLocked = true,
            vpnLocked = false,
            focusGuardLabel = label,
            focusGuardPackage = pkg,
            visibleTexts = listOf("Search settings", "System", "Date & time", "Device admin apps")
        )
        assertFalse(settingsSearchMenu.blocked)
    }

    @Test
    fun blocksActualDateTimeAndPrivateDnsSubpagesWhenStrictLocked() {
        val dateTimePage = SettingsTamperGuard.evaluate(
            packageName = "com.android.settings",
            tamperProtectionActive = true,
            strictOrScheduleLocked = true,
            vpnLocked = false,
            focusGuardLabel = label,
            focusGuardPackage = pkg,
            visibleTexts = listOf("Date & time", "Set time automatically", "Set date", "Set time")
        )
        assertTrue(dateTimePage.blocked)
        assertEquals(TamperProtectionType.PROTECTED_SYSTEM_SETTING, dateTimePage.type)

        val privateDnsPage = SettingsTamperGuard.evaluate(
            packageName = "com.android.settings",
            tamperProtectionActive = true,
            strictOrScheduleLocked = true,
            vpnLocked = false,
            focusGuardLabel = label,
            focusGuardPackage = pkg,
            visibleTexts = listOf("Private DNS", "Off", "Automatic", "Private DNS provider hostname")
        )
        assertTrue(privateDnsPage.blocked)
        assertEquals(TamperProtectionType.PROTECTED_SYSTEM_SETTING, privateDnsPage.type)
    }
}
