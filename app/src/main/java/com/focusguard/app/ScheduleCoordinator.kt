package com.focusguard.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

object ScheduleCoordinator {
    private const val REQUEST_CODE = 4301
    private const val POMO_REQUEST_CODE = 4302
    private const val BANKING_PAUSE_REQUEST_CODE = 4303
    private const val DAILY_DIGEST_REQUEST_CODE = 4304
    const val ACTION_BOUNDARY = "com.focusguard.app.action.SCHEDULE_BOUNDARY"
    const val ACTION_POMODORO_BOUNDARY = "com.focusguard.app.action.POMODORO_BOUNDARY"
    const val ACTION_BANKING_PAUSE_EXPIRY = "com.focusguard.app.action.BANKING_PAUSE_EXPIRY"
    const val ACTION_DAILY_DIGEST = "com.focusguard.app.action.DAILY_DIGEST"
    const val EXTRA_BOUNDARY_TOKEN = "schedule_boundary_token"
    const val EXTRA_BOUNDARY_KIND = "schedule_boundary_kind"

    fun canScheduleExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return alarms.canScheduleExactAlarms()
    }

    fun reschedule(context: Context, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = boundaryPendingIntent(context)
        alarmManager.cancel(pendingIntent)

        val slots = StudentPlannerStore.getScheduleSlots(context)
        val boundary = ScheduleSlotEvaluator.nextGlobalBoundary(slots, now, zone)
            ?: if (FocusPrefs.isScheduleEnabled(context) && FocusPrefs.getScheduledPackages(context).isNotEmpty()) {
                ScheduleBoundaryCalculator.nextBoundary(
                    now = now,
                    zone = zone,
                    startMinute = FocusPrefs.getScheduleStartMinutes(context),
                    endMinute = FocusPrefs.getScheduleEndMinutes(context)
                )
            } else {
                null
            } ?: return

        val intent = Intent(context, ScheduleBoundaryReceiver::class.java)
            .setAction(ACTION_BOUNDARY)
            .putExtra(EXTRA_BOUNDARY_TOKEN, boundary.token)
            .putExtra(EXTRA_BOUNDARY_KIND, boundary.kind.name)
        val receiverPendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val triggerAtMillis = boundary.at.toEpochMilli()
        val exactAccessGranted = canScheduleExact(context)
        val exactRequested = ScheduleBoundaryCalculator.useExactAlarms(Build.VERSION.SDK_INT, exactAccessGranted)
        if (exactRequested) {
            try {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, receiverPendingIntent)
                return
            } catch (_: SecurityException) {
                // Permission may be revoked between the check and the call; preserve a best-effort alert.
            }
        }
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, receiverPendingIntent)
    }

    fun onBoundaryDelivered(context: Context, token: String?, kind: String?) {
        if (token.isNullOrBlank() || kind.isNullOrBlank() || !FocusPrefs.claimScheduleBoundary(context, token)) return
        val boundaryKind = runCatching { ScheduleBoundaryKind.valueOf(kind) }.getOrNull() ?: return
        val windowActive = FocusPrefs.isStudyWindowCurrentlyActive(context)
        if (shouldNotifyTransition(FocusPrefs.isMasterActive(context), boundaryKind, windowActive)) {
            FocusNotifier.sendScheduleTransition(context, boundaryKind)
        }
        // Recompute from current preferences and local time; stale alarms cannot shift the schedule.
        reschedule(context)
        FocusAccessibilityService.requestActiveWindowReevaluation()
    }

    internal fun shouldNotifyTransition(
        masterActive: Boolean,
        boundaryKind: ScheduleBoundaryKind,
        windowActive: Boolean
    ): Boolean {
        if (!masterActive) return false
        return when (boundaryKind) {
            ScheduleBoundaryKind.START -> windowActive
            ScheduleBoundaryKind.END -> !windowActive
            ScheduleBoundaryKind.CLOCK_CHANGE -> false
        }
    }

    fun schedulePomodoroBoundary(context: Context, triggerAtMillis: Long) {
        if (triggerAtMillis <= 0L) return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pomodoroPendingIntent(context)
        alarmManager.cancel(pi)
        val exactRequested = ScheduleBoundaryCalculator.useExactAlarms(Build.VERSION.SDK_INT, canScheduleExact(context))
        if (exactRequested) {
            try {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
                return
            } catch (_: SecurityException) {
            }
        }
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
    }

    fun cancelPomodoroBoundary(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(pomodoroPendingIntent(context))
    }

    fun onPomodoroBoundaryDelivered(context: Context) {
        val phaseBefore = FocusPrefs.getPomodoroPhase(context)
        val plannedBefore = FocusPrefs.getPomodoroPlannedMinutes(context)
        val subjectBefore = FocusPrefs.getPomodoroSubject(context)
        val remaining = FocusPrefs.getPomodoroRemainingMs(context)
        if (remaining > 0L) {
            // Re-arm if delivered slightly early due to inexact alarms.
            schedulePomodoroBoundary(context, System.currentTimeMillis() + remaining)
            return
        }
        FocusNotifier.cancelPomodoroOngoing(context)
        val isBreakFinished = phaseBefore == FocusPrefs.POMO_PHASE_BREAK
        FocusNotifier.sendPomodoroComplete(
            context = context,
            minutes = plannedBefore,
            subject = subjectBefore,
            isBreakFinished = isBreakFinished
        )
        if (!isBreakFinished) {
            val cycle = StudentPlannerStore.getPomodoroCycle(context)
            if (cycle.autoStartBreak && cycle.breakMinutes > 0) {
                FocusPrefs.startPomodoro(
                    context = context,
                    minutes = cycle.breakMinutes,
                    phase = FocusPrefs.POMO_PHASE_BREAK,
                    subject = subjectBefore
                )
                FocusNotifier.updatePomodoroOngoing(
                    context = context,
                    remainingMs = cycle.breakMinutes * 60_000L,
                    subject = subjectBefore,
                    isBreak = true
                )
            }
        }
        FocusAccessibilityService.requestActiveWindowReevaluation()
    }

    fun scheduleBankingPauseExpiry(context: Context, triggerAtMillis: Long) {
        if (triggerAtMillis <= 0L) return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = bankingPausePendingIntent(context)
        alarmManager.cancel(pi)
        val exactRequested = ScheduleBoundaryCalculator.useExactAlarms(Build.VERSION.SDK_INT, canScheduleExact(context))
        if (exactRequested) {
            try {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
                return
            } catch (_: SecurityException) {
            }
        }
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
    }

    fun cancelBankingPauseExpiry(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(bankingPausePendingIntent(context))
    }

    fun scheduleDailyDigest(context: Context, now: ZonedDateTime = ZonedDateTime.now()) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = dailyDigestPendingIntent(context)
        alarmManager.cancel(pendingIntent)
        if (!PersonalizationPrefs.load(context).dailyDigestEnabled) return

        val todayAtEight = now.toLocalDate().atTime(LocalTime.of(20, 0)).atZone(now.zone)
        val nextDelivery = if (todayAtEight.isAfter(now)) todayAtEight else todayAtEight.plusDays(1)
        val triggerAtMillis = nextDelivery.toInstant().toEpochMilli()
        val exactRequested = ScheduleBoundaryCalculator.useExactAlarms(
            Build.VERSION.SDK_INT,
            canScheduleExact(context)
        )
        if (exactRequested) {
            try {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
                return
            } catch (_: SecurityException) {
                // Keep a best-effort daily recap if exact-alarm access changes.
            }
        }
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
    }

    fun onDailyDigestDelivered(context: Context) {
        FocusNotifier.sendDailyDigest(context)
        scheduleDailyDigest(context)
    }

    private fun bankingPausePendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        BANKING_PAUSE_REQUEST_CODE,
        Intent(context, BankingPauseExpiryReceiver::class.java).setAction(ACTION_BANKING_PAUSE_EXPIRY),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun pomodoroPendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        POMO_REQUEST_CODE,
        Intent(context, PomodoroBoundaryReceiver::class.java).setAction(ACTION_POMODORO_BOUNDARY),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun dailyDigestPendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        DAILY_DIGEST_REQUEST_CODE,
        Intent(context, DailyDigestReceiver::class.java).setAction(ACTION_DAILY_DIGEST),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun boundaryPendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_CODE,
        Intent(context, ScheduleBoundaryReceiver::class.java).setAction(ACTION_BOUNDARY),
        PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
    ) ?: PendingIntent.getBroadcast(
        context,
        REQUEST_CODE,
        Intent(context, ScheduleBoundaryReceiver::class.java).setAction(ACTION_BOUNDARY),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}
