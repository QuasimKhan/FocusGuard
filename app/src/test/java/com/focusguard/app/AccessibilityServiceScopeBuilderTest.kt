package com.focusguard.app

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class AccessibilityServiceScopeBuilderTest {
    private fun scope(feed: Boolean,web: Boolean) = AccessibilityServiceScopeBuilder.buildMonitoredPackages(feed,web)
    @Test fun emptyDisabled() = assertTrue(scope(false,false).isEmpty())
    @Test fun noPayments() = assertTrue(scope(true,true).none(ProtectedApps::contains))
    @Test fun videoOnly() = assertEquals(AccessibilityServiceScopeBuilder.shortVideoPackages,scope(true,false))
    @Test fun browserOnly() = assertEquals(AccessibilityServiceScopeBuilder.supportedBrowserPackages,scope(false,true))
    @Test fun noSettings() = assertFalse("com.android.settings" in scope(true,true))

    @Test fun noSettingsOrInstallerTargetsInAnyConfiguration() {
        for (feeds in listOf(false,true)) for (web in listOf(false,true)) {
            val packages = scope(feeds,web)
            for (pkg in listOf("com.android.settings", "com.samsung.android.settings",
                "com.android.permissioncontroller", "com.android.packageinstaller",
                "com.miui.securitycenter", "com.android.settings.other", "com.focusguard.app")) {
                assertFalse(pkg, pkg in packages)
            }
        }
    }

}
