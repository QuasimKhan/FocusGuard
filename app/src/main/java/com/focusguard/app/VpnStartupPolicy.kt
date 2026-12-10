package com.focusguard.app

internal object VpnStartupPolicy {
    fun shouldStart(masterActive: Boolean, vpnConfigured: Boolean, authorizationGranted: Boolean): Boolean =
        masterActive && vpnConfigured && authorizationGranted
}
