package com.focusguard.app

import android.content.Context
import android.net.VpnService

data class PermissionAudit(
    val alerts: Boolean = false, val usage: Boolean = false, val display: Boolean = false,
    val accessibility: Boolean = false, val connected: Boolean = false, val battery: Boolean = false,
    val hasOem: Boolean = false, val admin: Boolean = false, val exact: Boolean = false,
    val vpn: Boolean = false, val tunnel: Boolean = false, val loading: Boolean = false,
    val guard: Boolean = false, val listReady: Boolean = false, val adminKnown: Boolean = true
) {
    val appAccess get() = usage && (display || connected)
    val rulesReady get() = guard && appAccess
    val lockReady get() = rulesReady && adminKnown && admin

    fun missingForLock(settings: SettingsData): String? = when {
        !settings.master -> "Turn on protection"
        !usage -> "Allow Usage Access"
        !display && !connected -> "Allow display over apps"
        !guard -> "Restart app protection"
        !adminKnown -> "Couldn’t check device admin. Retry access."
        !admin -> "Enable device admin"
        else -> null
    }

    fun issue(state: FocusState, now: Now): String? = when {
        !state.settings.master -> "Protection paused"
        !rulesReady -> missingForLock(state.settings)
        state.eligibility.uncertain && state.settings.windows.isNotEmpty() -> "Couldn’t verify installed apps. Retry access."
        !adminKnown -> "Couldn’t check device admin. Retry access."
        !admin && (state.protectingAccess(now) || state.eligibleWindows().isNotEmpty()) ->
            "Enable device admin"
        state.settings.web && !tunnel && !loading -> "Reconnect DNS shield in Block → Web"
        state.runtime.banking != null -> "Browser and video filters paused"
        !connected && (state.settings.feeds || state.settings.inspectBrowsers) -> "Connect video and browser filters"
        !battery -> "Check battery restrictions"
        hasOem && !state.runtime.autoStart -> "Review auto-start"
        else -> null
    }

    companion object {
        fun read(app: Context): PermissionAudit {
            fun check(block: () -> Boolean) = runCatching(block).getOrDefault(false)
            val admin = UninstallProtection.status(app)
            return PermissionAudit(check { FocusNotifier.granted(app) },check { UsageAccessMonitor.hasUsageAccess(app) },
                check { UsageAccessMonitor.hasOverlayPermission(app) },check { SystemGuardIntents.isAccessibilityEnabledInSystem(app) },
                GuardRuntime.connected.value,check { SystemGuardIntents.isBatteryUnrestricted(app) },
                check { SystemGuardIntents.supportsOemAutoStart(app) },
                admin == true,
                check { ScheduleCoordinator.canScheduleExact(app) },check { VpnService.prepare(app) == null },
                DnsVpnService.isTunnelActive,DnsVpnService.starting,GuardRuntime.guard.value,DomainBlocklist.loaded,admin != null)
        }
    }
}

/** One non-persisted manufacturer round trip. Only its own activity result may grant a prompt. */
enum class StartupVisit {
    NONE, LAUNCHED, AWAY, RETURNED, CONFIRM;
    fun paused() = if (this == LAUNCHED) AWAY else NONE
    fun result() = if (this == AWAY) RETURNED else NONE
    fun resumed() = if (this == RETURNED) CONFIRM else NONE
}
