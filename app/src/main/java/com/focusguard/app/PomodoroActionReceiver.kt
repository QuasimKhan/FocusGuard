package com.focusguard.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class PomodoroActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != FocusNotifier.ACTION_START_POMODORO) return
        val minutes = intent.getIntExtra(FocusNotifier.EXTRA_POMODORO_MINUTES, 0)
            .coerceIn(1, 180)
        val phase = intent.getIntExtra(FocusNotifier.EXTRA_POMODORO_PHASE, FocusPrefs.POMO_PHASE_FOCUS)
            .takeIf { it == FocusPrefs.POMO_PHASE_FOCUS || it == FocusPrefs.POMO_PHASE_BREAK }
            ?: FocusPrefs.POMO_PHASE_FOCUS
        val subject = intent.getStringExtra(FocusNotifier.EXTRA_POMODORO_SUBJECT).orEmpty()
        FocusPrefs.startPomodoro(context, minutes, phase, subject)
        FocusNotifier.updatePomodoroOngoing(
            context,
            remainingMs = minutes * 60_000L,
            subject = subject,
            isBreak = phase == FocusPrefs.POMO_PHASE_BREAK
        )
    }
}
