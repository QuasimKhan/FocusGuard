package com.focusguard.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VpnStartupPolicyTest {
    @Test
    fun vpnStartsOnlyWhenMasterFeatureAndAuthorizationAreEnabled() {
        assertTrue(
            VpnStartupPolicy.shouldStart(
                masterActive = true,
                vpnConfigured = true,
                authorizationGranted = true
            )
        )
        assertFalse(
            VpnStartupPolicy.shouldStart(
                masterActive = false,
                vpnConfigured = true,
                authorizationGranted = true
            )
        )
        assertFalse(
            VpnStartupPolicy.shouldStart(
                masterActive = true,
                vpnConfigured = false,
                authorizationGranted = true
            )
        )
        assertFalse(
            VpnStartupPolicy.shouldStart(
                masterActive = true,
                vpnConfigured = true,
                authorizationGranted = false
            )
        )
    }
}
