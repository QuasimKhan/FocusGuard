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
}
