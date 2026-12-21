package com.focusguard.app

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class SettingsTamperGuardTest {
    private val visit = UsageSignal("com.android.settings","com.android.settings.datetime.DateTimeSettings",1,0)
    private fun match(activity: String) = SettingsTamperGuard.matches(visit.copy(activity=activity),strict,false)
    @Test fun dedicatedDateTime() = assertTrue(SettingsTamperGuard.matches(visit,strict,false))
    @Test fun accessWithoutStrict() = assertFalse(SettingsTamperGuard.matches(visit,enabled,false))
    @Test fun onboarding() = assertFalse(SettingsTamperGuard.matches(visit,strict.copy(runtime=RuntimeData(strict=true)),false))
    @Test fun repair() = assertFalse(SettingsTamperGuard.matches(visit,strict,true))
    @Test fun noGenericSettings() = assertFalse(match("com.android.settings.Settings"))
    @Test fun unknownTarget() = assertFalse(match("com.android.settings.applications.InstalledAppDetails"))
    @Test fun uninstallUncertain() = assertFalse(match("com.android.packageinstaller.UninstallerActivity"))
    @Test fun otherPackage() = assertFalse(SettingsTamperGuard.matches(visit.copy(pkg="malicious.settings"),strict,false))
    @Test fun privateDnsDisabled() = assertFalse(match("com.android.settings.network.PrivateDnsSettings"))
    @Test fun privateDnsEnabled() = assertTrue(SettingsTamperGuard.matches(visit.copy(activity="com.android.settings.network.PrivateDnsSettings"),
        strict.copy(settings=SettingsData(web=true)),false))

    @Test fun activitySignalsCannotIdentifyAnAppInfoTarget() {
        val modes = listOf(strict, strict.requestUnlock(noon), enabled.start(noon, ""),
            enabled.copy(settings = SettingsData(windows = listOf(allDay))))
        for (state in modes) for (repair in listOf(false, true)) {
            for (activity in listOf("", "Settings", "com.android.settings.SubSettings",
                "com.android.settings.applications.InstalledAppDetails", "FocusGuard",
                "com.focusguard.app", "com.focusguard.app.other")) {
                assertFalse(SettingsTamperGuard.matches(visit.copy(activity = activity), state, repair))
            }
            assertFalse(SettingsTamperGuard.matches(visit.copy(pkg = "com.android.settings.other"), state, repair))
        }
    }

}
