package com.focusguard.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilityServiceScopeBuilderTest {
    @Test
    fun scopeIncludesActiveRulesAndOmitsCompatibilityAndFocusGuardPackages() {
        val scope = AccessibilityServiceScopeBuilder.buildMonitoredPackages(
            blockedPackages = setOf("com.example.blocked", "cris.org.in.prs.ima"),
            pausedPackages = setOf("com.example.paused"),
            scheduledPackages = setOf("com.example.scheduled"),
            shortsBlocked = true,
            tamperProtectionActive = true
        )

        assertTrue("com.example.blocked" in scope)
        assertTrue("com.example.paused" in scope)
        assertTrue("com.example.scheduled" in scope)
        assertTrue("com.android.chrome" in scope)
        assertTrue("com.google.android.youtube" in scope)
        assertTrue("com.android.settings" in scope)
        assertFalse("cris.org.in.prs.ima" in scope)
        assertFalse("com.focusguard.app" in scope)
    }

    @Test
    fun optionalVideoAndTamperPackagesAreOnlyIncludedWhenEnabled() {
        val scope = AccessibilityServiceScopeBuilder.buildMonitoredPackages(
            blockedPackages = emptySet(),
            pausedPackages = emptySet(),
            scheduledPackages = emptySet(),
            shortsBlocked = false,
            tamperProtectionActive = false
        )

        assertFalse("com.google.android.youtube" in scope)
        assertFalse("com.android.settings" in scope)
        assertTrue(AccessibilityServiceScopeBuilder.supportedBrowserPackages.all { it in scope })
    }
}
