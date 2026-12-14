package com.focusguard.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class DailyDigestReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ScheduleCoordinator.ACTION_DAILY_DIGEST) return
        ScheduleCoordinator.onDailyDigestDelivered(context)
    }
}
