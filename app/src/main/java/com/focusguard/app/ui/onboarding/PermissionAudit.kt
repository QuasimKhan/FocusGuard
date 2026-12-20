package com.focusguard.app

import android.content.Context
import android.net.VpnService

data class PermissionAudit(
    val alerts: Boolean = false, val usage: Boolean = false, val display: Boolean = false,
    val accessibility: Boolean = false, val connected: Boolean = false, val battery: Boolean = false,
    val hasOem: Boolean = false, val admin: Boolean = false, val exact: Boolean = false,
    val vpn: Boolean = false, val tunnel: Boolean = false, val loading: Boolean = false,
    val guard: Boolean = false
) {
    val rulesReady get() = guard && usage && (display || connected)
    companion object {
        fun read(app: Context): PermissionAudit {
            fun check(block: () -> Boolean) = runCatching(block).getOrDefault(false)
            return PermissionAudit(check { FocusNotifier.granted(app) },check { UsageAccessMonitor.hasUsageAccess(app) },
                check { UsageAccessMonitor.hasOverlayPermission(app) },check { SystemGuardIntents.isAccessibilityEnabledInSystem(app) },
                GuardRuntime.connected.value,check { SystemGuardIntents.isBatteryUnrestricted(app) },
                check { SystemGuardIntents.supportsOemAutoStart(app) },
                UninstallProtection.active(app),
                check { ScheduleCoordinator.canScheduleExact(app) },check { VpnService.prepare(app) == null },
                DnsVpnService.isTunnelActive,DnsVpnService.starting,GuardRuntime.guard.value)
        }
    }
}
