package com.focusguard.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BankingPauseExpiryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ScheduleCoordinator.ACTION_BANKING_PAUSE_EXPIRY) return
        FocusPrefs.clearBankingPause(context)
        if (!FocusAccessibilityService.isConnected) {
            FocusNotifier.sendBankingPauseExpired(context)
        }
        HybridGuardService.syncWithState(context)
    }
}
