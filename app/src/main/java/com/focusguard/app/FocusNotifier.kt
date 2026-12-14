package com.focusguard.app

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import java.util.concurrent.TimeUnit
import kotlin.random.Random

data class NotificationReadiness(
    val appEnabled: Boolean,
    val permissionGranted: Boolean,
    val scheduleChannelEnabled: Boolean,
    val blockChannelEnabled: Boolean,
    val nudgeChannelEnabled: Boolean,
    val updateChannelEnabled: Boolean
) {
    private val systemEnabled get() = appEnabled && permissionGranted
    val scheduleAlertsAvailable get() = systemEnabled && scheduleChannelEnabled
    val appBlockAlertsAvailable get() = systemEnabled && blockChannelEnabled
    val nudgeAlertsAvailable get() = systemEnabled && nudgeChannelEnabled
    val canPost get() = systemEnabled
}

object FocusNotifier {
    private const val CHANNEL_NUDGE_ID = "focusguard_comic_nudges"
    private const val CHANNEL_UPDATE_ID = "focusguard_updates"
    private const val CHANNEL_SCHEDULE_ID = "focusguard_schedule_transitions"
    private const val CHANNEL_BLOCK_ID = "focusguard_app_block_alerts"
    private const val CHANNEL_TIMER_ONGOING_ID = "focusguard_timer_ongoing"
    private const val CHANNEL_TIMER_ALERTS_ID = "focusguard_timer_alerts"
    private const val CHANNEL_BANKING_PAUSE_ID = "focusguard_banking_pause"
    private const val CHANNEL_DIGEST_ID = "focusguard_daily_digest"

    private const val NOTIF_ID_NUDGE = 202
    private const val NOTIF_ID_UPDATE = 203
    private const val NOTIF_ID_SCHEDULE = 204
    private const val NOTIF_ID_TIMER_ONGOING = 205
    private const val NOTIF_ID_TIMER_COMPLETE = 206
    private const val NOTIF_ID_BANKING_PAUSE = 207
    private const val NOTIF_ID_DIGEST = 208
    const val ACTION_START_POMODORO = "com.focusguard.app.action.START_POMODORO"
    const val EXTRA_POMODORO_MINUTES = "pomodoro_minutes"
    const val EXTRA_POMODORO_PHASE = "pomodoro_phase"
    const val EXTRA_POMODORO_SUBJECT = "pomodoro_subject"

    const val EXTRA_OPEN_TAB = "open_tab"
    const val TAB_APPS = 0
    const val TAB_STUDY = 1
    const val TAB_INSIGHTS = 2
    const val TAB_WEB = 3
    const val TAB_ARMOR = 4

    private val sessionNudges = listOf(
        "Plot Twist: Your Goals Miss You" to "You've been scrolling for %d mins straight. Your textbook just filed a missing person report.",
        "Breaking News from Reality" to "%d mins on this app and zero chapters finished. Bold strategy, let's see if it pays off.",
        "Achievement Unlocked: Professional Scroller" to "You survived %d mins here! Unfortunately, exams and deadlines don't accept screen-time points.",
        "Your Future Self Called..." to "They asked why you spent %d mins here instead of building something legendary. I didn't snitch, go study.",
        "Thumb Workout Complete!" to "%d mins of cardio for your thumb. Now give your brain 25 minutes of actual work.",
        "Are You Waiting for a Sign?" to "This notification is it. Close this app (%d mins used) and knock out one real task."
    )

    private val heavyUsageNudges = listOf(
        "Screen Time Alert: Legendary Status" to "You've clocked %d mins on non-work apps today. Even your phone battery is judging you.",
        "Friendly Reality Check" to "%d mins of screen time today. Imagine if even half of that went into your main goal!",
        "Houston, We Have a Scroll Problem" to "%d mins on distracting apps today. Time to switch to Study Mode before the day disappears."
    )

    fun readiness(context: Context): NotificationReadiness {
        val manager = context.getSystemService(NotificationManager::class.java)
        val permissionGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return NotificationReadiness(
            appEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled(),
            permissionGranted = permissionGranted,
            scheduleChannelEnabled = isChannelEnabled(manager, CHANNEL_SCHEDULE_ID),
            blockChannelEnabled = isChannelEnabled(manager, CHANNEL_BLOCK_ID),
            nudgeChannelEnabled = isChannelEnabled(manager, CHANNEL_NUDGE_ID),
            updateChannelEnabled = isChannelEnabled(manager, CHANNEL_UPDATE_ID)
        )
    }

    private fun canNotify(context: Context): Boolean = readiness(context).canPost

    private fun isChannelEnabled(manager: NotificationManager?, channelId: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return true
        val channel = manager?.getNotificationChannel(channelId) ?: return true
        return channel.importance != NotificationManager.IMPORTANCE_NONE
    }

    fun initializeChannels(context: Context) = ensureChannels(context)

    private fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channels = listOf(
            NotificationChannel(
                CHANNEL_NUDGE_ID,
                "Friendly Focus Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Friendly reminders when you spend too long on distracting apps"
            },
            NotificationChannel(
                CHANNEL_UPDATE_ID,
                "App Updates",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Alerts when a newer version of FocusGuard is ready"
            },
            NotificationChannel(
                CHANNEL_SCHEDULE_ID,
                "Daily Study Hours",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Alerts when your Daily Study Hours start or finish"
            },
            NotificationChannel(
                CHANNEL_BLOCK_ID,
                "Blocked App Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts when a distracting app is paused by your focus rules"
            },
            NotificationChannel(
                CHANNEL_TIMER_ONGOING_ID,
                "Focus Timer Progress",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Ongoing countdown while a Focus Timer session is running"
            },
            NotificationChannel(
                CHANNEL_TIMER_ALERTS_ID,
                "Focus Timer Complete",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts when a Focus Timer or break finishes"
            },
            NotificationChannel(
                CHANNEL_BANKING_PAUSE_ID,
                "Banking Pause Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Reminds you to turn App & Screen Guard back on after a Banking/IRCTC pause"
            },
            NotificationChannel(
                CHANNEL_DIGEST_ID,
                "Daily Focus Recap",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Daily summary of your focused minutes and blocks resisted"
            }
        )
        channels.forEach(manager::createNotificationChannel)
    }

    fun sendComicSessionNudge(context: Context, continuousMinutes: Int) {
        if (!canNotify(context)) return
        ensureChannels(context)

        val (title, template) = sessionNudges[Random.nextInt(sessionNudges.size)]
        val body = String.format(template, continuousMinutes)
        postNotification(
            context = context,
            channelId = CHANNEL_NUDGE_ID,
            notifId = NOTIF_ID_NUDGE,
            title = title,
            body = body,
            customIntent = openTabIntent(context, TAB_STUDY)
        )
    }

    fun sendHeavyDailyUsageNudge(context: Context, totalDailyMinutes: Int) {
        if (!canNotify(context)) return
        ensureChannels(context)

        val (title, template) = heavyUsageNudges[Random.nextInt(heavyUsageNudges.size)]
        val body = String.format(template, totalDailyMinutes)
        postNotification(
            context = context,
            channelId = CHANNEL_NUDGE_ID,
            notifId = NOTIF_ID_NUDGE,
            title = title,
            body = body,
            customIntent = openTabIntent(context, TAB_INSIGHTS)
        )
    }

    fun sendUpdateNotification(context: Context, update: ReleaseUpdate) {
        if (!canNotify(context)) return
        ensureChannels(context)

        val downloadIntent = Intent(Intent.ACTION_VIEW, Uri.parse(update.downloadUrl))
        postNotification(
            context = context,
            channelId = CHANNEL_UPDATE_ID,
            notifId = NOTIF_ID_UPDATE,
            title = "FocusGuard ${update.latestTag} is Live!",
            body = "Tap to download the latest features & upgrades directly from GitHub.",
            customIntent = downloadIntent
        )
    }

    fun sendScheduleTransition(context: Context, kind: ScheduleBoundaryKind) {
        if (!canNotify(context)) return
        ensureChannels(context)
        val profile = PersonalizationPrefs.load(context)
        val starting = kind == ScheduleBoundaryKind.START
        val (title, body) = FocusCopyCatalog.scheduleTransition(profile.coachingTone, starting)
        postNotification(
            context = context,
            channelId = CHANNEL_SCHEDULE_ID,
            notifId = NOTIF_ID_SCHEDULE,
            title = title,
            body = body,
            customIntent = openTabIntent(context, TAB_STUDY)
        )
    }

    fun sendAppBlockAlert(context: Context, packageName: String, reason: LockReason) {
        if (!canNotify(context) || !FocusPrefs.claimAppBlockNotification(context, packageName)) return
        ensureChannels(context)
        val label = runCatching {
            context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(packageName, 0)).toString()
        }.getOrDefault(packageName)
        val profile = PersonalizationPrefs.load(context)
        val (title, body) = FocusCopyCatalog.appBlockedNotification(profile.coachingTone, label, reason)
        postNotification(
            context = context,
            channelId = CHANNEL_BLOCK_ID,
            notifId = appNotificationId(packageName),
            title = title,
            body = body,
            customIntent = openTabIntent(context, TAB_INSIGHTS),
            largeIcon = loadLargeIcon(context, packageName)
        )
    }

    fun updatePomodoroOngoing(
        context: Context,
        remainingMs: Long,
        subject: String,
        isBreak: Boolean
    ) {
        if (!canNotify(context) || remainingMs <= 0L) return
        ensureChannels(context)
        val mins = TimeUnit.MILLISECONDS.toMinutes(remainingMs + 59_000L).coerceAtLeast(1L)
        val subjectSuffix = subject.trim().takeIf { it.isNotEmpty() }?.let { " · $it" }.orEmpty()
        val title = if (isBreak) "Break Timer ($mins min left)" else "Focus Timer$subjectSuffix"
        val body = if (isBreak) {
            "Recharge away from social feeds—FocusGuard will alert you when break ends."
        } else {
            "About $mins min remaining. Stay locked in on your session!"
        }
        val pi = PendingIntent.getActivity(
            context,
            NOTIF_ID_TIMER_ONGOING,
            openTabIntent(context, TAB_STUDY),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(context, CHANNEL_TIMER_ONGOING_ID)
            .setSmallIcon(R.drawable.ic_stat_focusguard)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pi)
            .build()
        context.getSystemService(NotificationManager::class.java)?.notify(NOTIF_ID_TIMER_ONGOING, notification)
    }

    fun cancelPomodoroOngoing(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.cancel(NOTIF_ID_TIMER_ONGOING)
    }

    fun sendPomodoroComplete(
        context: Context,
        minutes: Int,
        subject: String,
        isBreakFinished: Boolean
    ) {
        if (!canNotify(context)) return
        ensureChannels(context)
        val profile = PersonalizationPrefs.load(context)
        val (title, body) = FocusCopyCatalog.pomodoroComplete(
            tone = profile.coachingTone,
            minutes = minutes,
            subject = subject,
            isBreakFinished = isBreakFinished,
            name = profile.displayName
        )
        val cycle = StudentPlannerStore.getPomodoroCycle(context)
        val nextPhase = if (isBreakFinished) FocusPrefs.POMO_PHASE_FOCUS else FocusPrefs.POMO_PHASE_BREAK
        val nextMinutes = if (isBreakFinished) cycle.workMinutes else cycle.breakMinutes
        val actions = if ((!isBreakFinished && cycle.autoStartBreak) || nextMinutes <= 0) {
            emptyList()
        } else {
            listOf(
                pomodoroAction(
                    context = context,
                    title = if (isBreakFinished) "Start Focus" else "Start Break",
                    minutes = nextMinutes,
                    phase = nextPhase,
                    subject = subject
                )
            )
        }
        postNotification(
            context = context,
            channelId = CHANNEL_TIMER_ALERTS_ID,
            notifId = NOTIF_ID_TIMER_COMPLETE,
            title = title,
            body = body,
            customIntent = openTabIntent(context, TAB_STUDY),
            actions = actions
        )
    }

    fun sendBankingPauseExpired(context: Context) {
        if (!canNotify(context)) return
        ensureChannels(context)
        val settingsIntent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        postNotification(
            context = context,
            channelId = CHANNEL_BANKING_PAUSE_ID,
            notifId = NOTIF_ID_BANKING_PAUSE,
            title = "Banking / Travel Pause Ended",
            body = "Done with IRCTC or payments? Tap to turn App & Screen Guard back ON for full protection.",
            customIntent = settingsIntent
        )
    }

    fun sendDailyDigest(context: Context) {
        val profile = PersonalizationPrefs.load(context)
        if (!canNotify(context) || !profile.dailyDigestEnabled) return
        ensureChannels(context)
        val stats = FocusStatsStore.getDailyStats(context)
        val (title, body) = FocusCopyCatalog.dailyDigest(
            tone = profile.coachingTone,
            focusedMins = stats.focusedMinutes,
            goalMins = profile.dailyGoalMinutes,
            blocksResisted = stats.blocksResisted + stats.shortsExited,
            name = profile.displayName
        )
        postNotification(
            context = context,
            channelId = CHANNEL_DIGEST_ID,
            notifId = NOTIF_ID_DIGEST,
            title = title,
            body = body,
            customIntent = openTabIntent(context, TAB_INSIGHTS)
        )
    }

    private fun openTabIntent(context: Context, tabIndex: Int): Intent =
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_TAB, tabIndex)
        }

    private fun pomodoroAction(
        context: Context,
        title: String,
        minutes: Int,
        phase: Int,
        subject: String
    ): Notification.Action {
        val intent = Intent(context, PomodoroActionReceiver::class.java).apply {
            action = ACTION_START_POMODORO
            putExtra(EXTRA_POMODORO_MINUTES, minutes)
            putExtra(EXTRA_POMODORO_PHASE, phase)
            putExtra(EXTRA_POMODORO_SUBJECT, subject)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            NOTIF_ID_TIMER_COMPLETE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Action.Builder(
            Icon.createWithResource(context, R.drawable.ic_stat_focusguard),
            title,
            pendingIntent
        ).build()
    }

    private fun postNotification(
        context: Context,
        channelId: String,
        notifId: Int,
        title: String,
        body: String,
        customIntent: Intent?,
        largeIcon: Bitmap? = null,
        actions: List<Notification.Action> = emptyList()
    ) {
        val targetIntent = customIntent ?: openTabIntent(context, TAB_APPS)
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            targetIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = Notification.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_focusguard)
            .setContentTitle(title)
            .setContentText(body)
            .setLargeIcon(largeIcon)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
        actions.forEach(builder::addAction)
        val notification = builder.build()

        val manager = context.getSystemService(NotificationManager::class.java)
        manager?.notify(notifId, notification)
    }

    internal fun loadLargeIcon(context: Context, targetPackage: String): Bitmap? {
        val drawable = runCatching { context.packageManager.getApplicationIcon(targetPackage) }.getOrNull()
            ?: runCatching { context.packageManager.getApplicationIcon(context.packageName) }.getOrNull()
            ?: runCatching { context.getDrawable(R.mipmap.ic_launcher) }.getOrNull()
            ?: runCatching { context.getDrawable(R.drawable.ic_stat_focusguard) }.getOrNull()
            ?: return null
        val width = drawable.intrinsicWidth.takeIf { it > 0 }?.coerceAtMost(256) ?: 96
        val height = drawable.intrinsicHeight.takeIf { it > 0 }?.coerceAtMost(256) ?: 96
        return runCatching {
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
                val canvas = Canvas(bitmap)
                drawable.setBounds(0, 0, width, height)
                drawable.draw(canvas)
            }
        }.getOrNull()
    }

    private fun appNotificationId(packageName: String): Int =
        10_000 + (packageName.hashCode() and 0x3fff_ffff)
}
