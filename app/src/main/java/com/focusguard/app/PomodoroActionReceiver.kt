package com.focusguard.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class PomodoroActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == "dismiss") {
            FocusNotifier.summary(context,intent.getIntExtra("id",-1))
            return
        }
        val id = intent.getStringExtra("phase") ?: return
        process(context) { app -> app.repo.transact { state, now -> applyAction(state,now,id,intent.action) } }
    }

    companion object {
        fun applyAction(state: FocusState, now: Now, id: String, action: String?): FocusState {
            val current = state.reconcile(now)
            val finished = current.runtime.lastFinished
            return when {
                action == "end" -> current.end(id)
                action == "next" && finished?.id == id && !finished.rest && current.runtime.session == null ->
                    current.start(now,finished.goal,rest = true)
                else -> current
            }
        }
    }
}
