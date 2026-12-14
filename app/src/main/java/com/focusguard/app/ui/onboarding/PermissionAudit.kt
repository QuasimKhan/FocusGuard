package com.focusguard.app

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.net.VpnService
import android.os.Build

data class PermissionAudit(
    val accessibilityEnabledInSystem: Boolean,
    val accessibilityServiceConnected: Boolean,
    val batteryUnrestricted: Boolean,
    val deviceAdminActive: Boolean,
    val notificationsGranted: Boolean,
    val exactAlarmsGranted: Boolean,
    val oemAutoStartSupported: Boolean,
    val oemAutoStartAcknowledged: Boolean,
    val vpnPrepared: Boolean,
    val usageAccessGranted: Boolean = false,
    val overlayPermissionGranted: Boolean = false
) {
    val accessibilityReady: Boolean
        get() = accessibilityEnabledInSystem || accessibilityServiceConnected

    val accessibilityAlive: Boolean
        get() = accessibilityServiceConnected

    val isAccessibilityDisconnectedWarning: Boolean
        get() = accessibilityEnabledInSystem && !accessibilityServiceConnected

    val hybridGuardReady: Boolean
        get() = usageAccessGranted && overlayPermissionGranted

    val oemAutoStartReady: Boolean
        get() = !oemAutoStartSupported || oemAutoStartAcknowledged

    val alertsAndTimersReady: Boolean
        get() = notificationsGranted && exactAlarmsGranted

    val allMandatoryGranted: Boolean
        get() = accessibilityReady &&
            batteryUnrestricted &&
            deviceAdminActive &&
            notificationsGranted &&
            exactAlarmsGranted &&
            oemAutoStartReady

    val totalMandatorySteps: Int
        get() = if (oemAutoStartSupported) 5 else 4

    val completedMandatorySteps: Int
        get() = listOf(
            accessibilityReady,
            batteryUnrestricted,
            deviceAdminActive,
            alertsAndTimersReady
        ).count { it } + if (oemAutoStartSupported && oemAutoStartAcknowledged) 1 else 0

    companion object {
        fun inspect(context: Context): PermissionAudit {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            val adminComponent = ComponentName(context, FocusDeviceAdminReceiver::class.java)
            val deviceAdminActive = dpm?.isAdminActive(adminComponent) == true

            val notificationsGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                FocusNotifier.readiness(context).permissionGranted

            return PermissionAudit(
                accessibilityEnabledInSystem = SystemGuardIntents.isAccessibilityEnabledInSystem(context),
                accessibilityServiceConnected = FocusAccessibilityService.isConnected,
                batteryUnrestricted = SystemGuardIntents.isBatteryUnrestricted(context),
                deviceAdminActive = deviceAdminActive,
                notificationsGranted = notificationsGranted,
                exactAlarmsGranted = ScheduleCoordinator.canScheduleExact(context),
                oemAutoStartSupported = SystemGuardIntents.supportsOemAutoStart(context),
                oemAutoStartAcknowledged = FocusPrefs.isAutoStartAcknowledged(context),
                vpnPrepared = runCatching { VpnService.prepare(context) == null }.getOrDefault(false),
                usageAccessGranted = UsageAccessMonitor.hasUsageAccess(context),
                overlayPermissionGranted = UsageAccessMonitor.hasOverlayPermission(context)
            )
        }
    }
}

enum class OnboardingStage {
    WELCOME,
    PERMISSION_SETUP,
    RECOVERY,
    DASHBOARD
}

object OnboardingGate {
    fun resolveStage(
        onboardingCompleted: Boolean,
        welcomeDismissed: Boolean,
        audit: PermissionAudit,
        bankingPauseActive: Boolean = false
    ): OnboardingStage {
        if (!onboardingCompleted) {
            return when {
                audit.allMandatoryGranted -> OnboardingStage.DASHBOARD
                welcomeDismissed -> OnboardingStage.PERMISSION_SETUP
                else -> OnboardingStage.WELCOME
            }
        }
        if (!audit.accessibilityReady && !bankingPauseActive) {
            return OnboardingStage.RECOVERY
        }
        return OnboardingStage.DASHBOARD
    }
}
