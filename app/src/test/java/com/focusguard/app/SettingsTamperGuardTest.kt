package com.focusguard.app

import org.junit.Assert.*
import org.junit.Test

class SettingsTamperGuardTest {
    private val visit = UsageSignal("com.android.settings", "com.android.settings.datetime.DateTimeSettings", 1, 0)
    private fun match(activity: String) = SettingsTamperGuard.matches(visit.copy(activity = activity), strict, false)

    @Test fun dedicatedDateTime() = assertTrue(SettingsTamperGuard.matches(visit, strict, false))
    @Test fun accessWithoutStrict() = assertFalse(SettingsTamperGuard.matches(visit, enabled, false))
    @Test fun onboarding() = assertFalse(SettingsTamperGuard.matches(visit, strict.copy(runtime = RuntimeData(strict = true)), false))
    @Test fun repair() = assertFalse(SettingsTamperGuard.matches(visit, strict, true))
    @Test fun noGenericSettings() = assertFalse(match("com.android.settings.Settings"))
    @Test fun unknownTarget() = assertFalse(match("com.android.settings.applications.InstalledAppDetails"))
    @Test fun uninstallUncertain() = assertFalse(match("com.android.packageinstaller.UninstallerActivity"))
    @Test fun otherPackage() = assertFalse(SettingsTamperGuard.matches(visit.copy(pkg = "malicious.settings"), strict, false))
    @Test fun privateDnsDisabled() = assertFalse(match("com.android.settings.network.PrivateDnsSettings"))
    @Test fun privateDnsEnabled() = assertTrue(SettingsTamperGuard.matches(
        visit.copy(activity = "com.android.settings.network.PrivateDnsSettings"),
        strict.copy(settings = SettingsData(web = true)),
        false
    ))

    @Test fun activitySignalsCannotIdentifyAnAppInfoTarget() {
        val modes = listOf(
            strict, strict.requestUnlock(noon), enabled.start(noon, ""),
            enabled.copy(settings = SettingsData(windows = listOf(allDay)))
        )
        for (state in modes) for (repair in listOf(false, true)) {
            for (activity in listOf(
                "", "Settings", "com.android.settings.SubSettings",
                "com.android.settings.applications.InstalledAppDetails", "FocusGuard",
                "com.focusguard.app", "com.focusguard.app.other"
            )) {
                assertFalse(SettingsTamperGuard.matches(visit.copy(activity = activity), state, repair))
            }
            assertFalse(SettingsTamperGuard.matches(visit.copy(pkg = "com.android.settings.other"), state, repair))
        }
    }

    @Test fun shouldGuardSettingsOnlyDuringLocksOrNonBreakWork() {
        val work = enabled.start(noon, "DSA")
        val stoppableWork = enabled.copy(settings = enabled.settings.copy(lockWork = false)).start(noon, "Reading")
        val restOnly = enabled.start(noon, "Rest", rest = true)
        val schedule = enabled.copy(settings = SettingsData(windows = listOf(allDay)))
        val bankingPaused = strict.copy(runtime = strict.runtime.copy(banking = noon.after(15)))

        assertTrue(SettingsTamperGuard.shouldGuardSettings(strict, noon))
        assertTrue(SettingsTamperGuard.shouldGuardSettings(strict.requestUnlock(noon), noon))
        assertTrue(SettingsTamperGuard.shouldGuardSettings(work, noon))
        assertTrue(SettingsTamperGuard.shouldGuardSettings(stoppableWork, noon))
        assertTrue(SettingsTamperGuard.shouldGuardSettings(schedule, noon))

        assertFalse(SettingsTamperGuard.shouldGuardSettings(enabled, noon))
        assertFalse(SettingsTamperGuard.shouldGuardSettings(restOnly, noon))
        assertFalse(SettingsTamperGuard.shouldGuardSettings(bankingPaused, noon))
        assertFalse(SettingsTamperGuard.shouldGuardSettings(strict, noon, repairing = true))
        assertFalse(SettingsTamperGuard.shouldGuardSettings(strict.copy(settings = SettingsData(master = false)), noon))
        assertFalse(SettingsTamperGuard.shouldGuardSettings(strict.copy(runtime = RuntimeData(strict = true)), noon))
    }

    @Test fun blocksFocusGuardAppInfoIncludingAndroid14WifiAndBatterySubtitles() {
        val result = SettingsTamperGuard.matchWindow(
            pkg = "com.android.settings",
            state = strict,
            now = noon,
            repairing = false,
            focusGuardLabel = "FocusGuard",
            focusGuardPackage = "com.focusguard.app",
            visibleTexts = listOf(
                "App info", "FocusGuard", "Open", "Uninstall", "Force stop",
                "Storage & cache", "Mobile data & Wi-Fi", "App battery usage"
            )
        )
        assertEquals(SettingsTamperGuard.TamperTarget.APP_INFO, result)

        val oemClearStorage = SettingsTamperGuard.matchWindow(
            pkg = "com.miui.securitycenter",
            state = enabled.start(noon, "Physics"),
            now = noon,
            repairing = false,
            focusGuardLabel = "FocusGuard",
            focusGuardPackage = "com.focusguard.app",
            visibleTexts = listOf("FocusGuard", "Clear storage", "Cancel")
        )
        assertEquals(SettingsTamperGuard.TamperTarget.APP_INFO, oemClearStorage)
    }

    @Test fun blocksFocusGuardDeviceAdminDeactivationOnly() {
        val deactivate = SettingsTamperGuard.matchWindow(
            pkg = "com.android.settings",
            state = strict,
            now = noon,
            repairing = false,
            focusGuardLabel = "FocusGuard",
            focusGuardPackage = "com.focusguard.app",
            visibleTexts = listOf("Device admin app", "FocusGuard", "Deactivate this device admin app", "Cancel")
        )
        assertEquals(SettingsTamperGuard.TamperTarget.DEVICE_ADMIN, deactivate)

        val activate = SettingsTamperGuard.matchWindow(
            pkg = "com.android.settings",
            state = strict,
            now = noon,
            repairing = false,
            focusGuardLabel = "FocusGuard",
            focusGuardPackage = "com.focusguard.app",
            visibleTexts = listOf("Device admin app", "FocusGuard", "Activate this device admin app", "Activate", "Cancel")
        )
        assertEquals(SettingsTamperGuard.TamperTarget.NONE, activate)

        val adminList = SettingsTamperGuard.matchWindow(
            pkg = "com.android.settings",
            state = strict,
            now = noon,
            repairing = false,
            focusGuardLabel = "FocusGuard",
            focusGuardPackage = "com.focusguard.app",
            visibleTexts = listOf("Device admin apps", "Find My Device", "FocusGuard")
        )
        assertEquals(SettingsTamperGuard.TamperTarget.NONE, adminList)
    }

    @Test fun allowsOtherAppsLookalikesWifiBatteryAndBankingPause() {
        val otherApp = SettingsTamperGuard.matchWindow(
            pkg = "com.android.settings",
            state = strict,
            now = noon,
            repairing = false,
            focusGuardLabel = "FocusGuard",
            focusGuardPackage = "com.focusguard.app",
            visibleTexts = listOf("App info", "Calculator", "Force stop", "Uninstall", "Clear storage")
        )
        assertEquals(SettingsTamperGuard.TamperTarget.NONE, otherApp)

        val lookalike = SettingsTamperGuard.matchWindow(
            pkg = "com.android.settings",
            state = strict,
            now = noon,
            repairing = false,
            focusGuardLabel = "FocusGuard",
            focusGuardPackage = "com.focusguard.app",
            visibleTexts = listOf("App info", "FocusGuard Clone", "com.focusguard.app.other", "Force stop", "Uninstall")
        )
        assertEquals(SettingsTamperGuard.TamperTarget.NONE, lookalike)

        val batteryPage = SettingsTamperGuard.matchWindow(
            pkg = "com.android.settings",
            state = strict,
            now = noon,
            repairing = false,
            focusGuardLabel = "FocusGuard",
            focusGuardPackage = "com.focusguard.app",
            visibleTexts = listOf("App battery usage", "FocusGuard", "Unrestricted", "Optimized", "Restricted", "Force stop")
        )
        assertEquals(SettingsTamperGuard.TamperTarget.NONE, batteryPage)

        val wifiPage = SettingsTamperGuard.matchWindow(
            pkg = "com.android.settings",
            state = strict,
            now = noon,
            repairing = false,
            focusGuardLabel = "FocusGuard",
            focusGuardPackage = "com.focusguard.app",
            visibleTexts = listOf("Wi-Fi", "Use Wi-Fi", "Saved networks", "Add network")
        )
        assertEquals(SettingsTamperGuard.TamperTarget.NONE, wifiPage)

        val bankingPaused = SettingsTamperGuard.matchWindow(
            pkg = "com.android.settings",
            state = strict.copy(runtime = strict.runtime.copy(banking = noon.after(15))),
            now = noon,
            repairing = false,
            focusGuardLabel = "FocusGuard",
            focusGuardPackage = "com.focusguard.app",
            visibleTexts = listOf("App info", "FocusGuard", "Force stop", "Uninstall", "Clear storage")
        )
        assertEquals(SettingsTamperGuard.TamperTarget.NONE, bankingPaused)
    }

    @Test fun settingsWindowMatcherAcceptsOnlyKnownSettingsPackages() {
        assertTrue(SettingsTamperGuard.isMatchingSettingsWindow("com.android.settings", "com.android.settings", 7, 7))
        assertTrue(SettingsTamperGuard.isMatchingSettingsWindow("com.samsung.android.lool", "com.samsung.android.lool", 3, 3))
        assertFalse(SettingsTamperGuard.isMatchingSettingsWindow("com.android.settings", "com.android.settings", 7, 8))
        assertFalse(SettingsTamperGuard.isMatchingSettingsWindow("com.phonepe.app", "com.phonepe.app", 1, 1))
        assertFalse(SettingsTamperGuard.isMatchingSettingsWindow("com.android.settings", "com.other", 1, 1))
    }
}
