package com.focusguard.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.UserManager
import kotlinx.coroutines.*
import java.time.Instant

object ScheduleCoordinator {
    const val ACTION_BOUNDARY = "com.focusguard.app.action.SCHEDULE_BOUNDARY"

    fun canScheduleExact(context: Context) = Build.VERSION.SDK_INT < 31 ||
        context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    private fun alarm(context: Context) = PendingIntent.getBroadcast(context,4301,
        Intent(context,ScheduleBoundaryReceiver::class.java).setAction(ACTION_BOUNDARY),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun arm(context: Context, state: FocusState) {
        val now = context.repo.now()
        val manager = context.getSystemService(AlarmManager::class.java)
        val intent = alarm(context)
        val runtime = state.runtime
        val settings = state.settings
        val candidates = buildList {
            if (settings.master) ScheduleSlotEvaluator.nextGlobalBoundary(state.eligibleWindows(),Instant.ofEpochMilli(now.wall),now.zone)
                ?.let { add(it.at.toEpochMilli() - now.wall) }
            runtime.session?.let { session ->
                val left = session.timer.remaining(now)
                add(left)
                if (!session.rest && !session.checked && settings.checkIn) add(left - session.minutes * 30000L)
            }
            runtime.banking?.let { add(it.remaining(now)) }
            runtime.unlocking?.let { add(it.remaining(now,true)) }
            runtime.recovering?.remaining(now,true)?.takeIf { it > 0 || !state.modes(now).fixed }?.let { add(it) }
            if (settings.profile.dailyDigestEnabled && runtime.ready) {
                val evening = now.local.toLocalDate().atTime(20,0).atZone(now.zone)
                val next = if (evening.isAfter(now.local)) evening else evening.plusDays(1)
                add(next.toInstant().toEpochMilli() - now.wall)
            }
        }
        val delay = candidates.minOrNull()
        if (delay == null) return manager.cancel(intent)
        val at = now.elapsed + delay.coerceAtLeast(100L)
        if (canScheduleExact(context)) {
            try {
                manager.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,at,intent)
                return
            } catch (_: SecurityException) {
                // Access was revoked between the check and scheduling.
            }
        }
        manager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,at,intent)
    }

    fun changed(context: Context, old: FocusState, next: FocusState, now: Now) {
        val a = old.runtime
        val b = next.runtime
        if (a.session?.id != b.session?.id) {
            FocusNotifier.timer(context,b.session,now)
            val finished = b.lastFinished
            if (finished != null && finished.id == a.session?.id) FocusNotifier.complete(context,next,finished)
        } else if (b.session?.checked == true && a.session?.checked == false && next.settings.checkIn) {
            FocusNotifier.reminder(context,b.session.goal.ifBlank { b.session.subject } + " · Halfway there.")
        }
        if (a.banking != null && b.banking == null && !GuardRuntime.connected.value)
            FocusNotifier.reconnect(context)
        if (old.settings != next.settings || a.ready != b.ready || a.strict != b.strict || a.banking != b.banking ||
            a.session?.id != b.session?.id || a.session?.rest != b.session?.rest ||
            a.session?.locked != b.session?.locked || a.recovering != b.recovering) {
            GuardRuntime.refresh(context)
        }
        if (old.settings != next.settings || a.session != b.session || a.banking != b.banking ||
            a.unlocking != b.unlocking || a.recovering != b.recovering || a.ready != b.ready) arm(context,next)
    }

    suspend fun check(context: Context) {
        val repo = context.repo
        repo.initialize().join()
        repo.refreshEligibility()
        var active = false
        var transition = false
        var digest = false
        val next = repo.transact { previous, now ->
            val current = previous.reconcile(now)
            active = current.active(now)
            val mark = if (active) "on" else "off"
            val today = now.local.toLocalDate()
            val live = current.runtime
            transition = live.boundary.isNotEmpty() && live.boundary != mark && current.settings.master
            digest = live.ready && current.settings.profile.dailyDigestEnabled &&
                now.local.hour >= 20 && live.lastRecap != today.toString()
            current.copy(runtime = live.copy(boundary = mark, lastRecap = if (digest) today.toString() else live.lastRecap))
        }
        repo.ifCurrent(next) {
            val now = repo.now()
            val today = now.local.toLocalDate()
            if (transition) FocusNotifier.transition(context,next,active)
            if (digest) FocusNotifier.digest(context,next.settings.profile,next.day(today))
            FocusNotifier.timer(context,next.runtime.session,now)
            arm(context,next)
        }
        GuardRuntime.refresh(context)
    }
}

internal fun BroadcastReceiver.process(context: Context, action: suspend (Context) -> Unit) {
    if (!context.getSystemService(UserManager::class.java).isUserUnlocked) return
    val pending = goAsync()
    val app = context.applicationContext
    app.repo.scope.launch {
        try {
            withTimeout(8500L) {
                app.repo.initialize().join()
                action(app)
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            app.repo.error.value = "Timing needs attention. Open Settings to check access."
        } finally { pending?.finish() }
    }
}
