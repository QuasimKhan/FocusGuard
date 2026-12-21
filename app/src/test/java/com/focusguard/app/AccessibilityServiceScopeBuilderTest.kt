package com.focusguard.app

import org.junit.Assert.*
import org.junit.Test

class AccessibilityServiceScopeBuilderTest {
    private fun scope(feed: Boolean, web: Boolean, settingsGuard: Boolean = false) =
        AccessibilityServiceScopeBuilder.buildMonitoredPackages(feed, web, settingsGuard)

    @Test fun emptyDisabled() = assertTrue(scope(false, false).isEmpty())
    @Test fun noPayments() = assertTrue(scope(true, true, true).none(BuiltInCompatibilityPackages::contains))
    @Test fun videoOnly() = assertEquals(AccessibilityServiceScopeBuilder.shortVideoPackages, scope(true, false))
    @Test fun browserOnly() = assertEquals(AccessibilityServiceScopeBuilder.supportedBrowserPackages, scope(false, true))
    @Test fun noSettingsWhenUnlocked() = assertFalse("com.android.settings" in scope(true, true, false))

    @Test fun noSettingsOrInstallerTargetsWhenSettingsGuardIsOff() {
        for (feeds in listOf(false, true)) for (web in listOf(false, true)) {
            val packages = scope(feeds, web, settingsGuard = false)
            for (pkg in listOf(
                "com.android.settings", "com.samsung.android.settings", "com.samsung.android.lool",
                "com.android.permissioncontroller", "com.android.packageinstaller",
                "com.miui.securitycenter", "com.coloros.safecenter",
                "com.android.settings.other", "com.focusguard.app"
            )) {
                assertFalse(pkg, pkg in packages)
            }
        }
    }

    @Test fun addsSettingsAndOemPackagesOnlyWhenSettingsGuardIsOn() {
        val packages = scope(false, false, settingsGuard = true)
        assertTrue("com.android.settings" in packages)
        assertTrue("com.miui.securitycenter" in packages)
        assertTrue("com.coloros.safecenter" in packages)
        assertTrue("com.samsung.android.lool" in packages)
        assertFalse("com.focusguard.app" in packages)
        assertFalse("com.focusguard.app.test" in packages)
        assertTrue(packages.none(BuiltInCompatibilityPackages::contains))
    }
}
