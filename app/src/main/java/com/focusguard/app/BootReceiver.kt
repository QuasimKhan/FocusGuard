package com.focusguard.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            FocusPrefs.onDeviceReboot(context)
            val authorizationGranted = runCatching { VpnService.prepare(context) == null }.getOrDefault(false)
            if (VpnStartupPolicy.shouldStart(
                    masterActive = FocusPrefs.isMasterActive(context),
                    vpnConfigured = FocusPrefs.isVpnEnabled(context),
                    authorizationGranted = authorizationGranted
                )
            ) {
                runCatching {
                    context.startForegroundService(Intent(context, DnsVpnService::class.java))
                }
            }
        }
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            ACTION_EXACT_ALARM_PERMISSION_CHANGED -> ScheduleCoordinator.reschedule(context)
        }
    }

    companion object {
        private const val ACTION_EXACT_ALARM_PERMISSION_CHANGED =
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"
    }
}
