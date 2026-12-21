package com.focusguard.app

import android.Manifest
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

enum class Destination(val label: String) {
    FOCUS("Focus"), BLOCK("Block"), STUDY("Study Mode"), INSIGHTS("Insights"), SETTINGS("Settings")
}

enum class Route(val page: Destination) {
    HOME(Destination.FOCUS), APPS(Destination.BLOCK), WEB(Destination.BLOCK), TIMER(Destination.STUDY),
    SCHEDULE(Destination.STUDY), STATS(Destination.INSIGHTS), HEALTH(Destination.SETTINGS),
    LOCK(Destination.SETTINGS), RELEASES(Destination.SETTINGS);

    fun intent(context: Context) = Intent(context, MainActivity::class.java)
        .setAction("com.focusguard.app.OPEN.$name")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    companion object {
        fun resolve(intent: Intent): Route? =
            entries.firstOrNull { intent.action == "com.focusguard.app.OPEN.${it.name}" }
                ?: listOf(APPS,TIMER,STATS,WEB,HEALTH).getOrNull(intent.getIntExtra("open_tab",-1))
    }
}

object FocusNotifier {
    private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    private const val BLOCK_GROUP = "focusguard.interventions"
    private const val SUMMARY = 209
    private val groups = listOf("Active Focus Timer","Protection Shield/VPN","Schedule Transitions","Smart Nudges","App Updates")
    enum class Kind(val suffix: String, val label: String, val section: Int, val importance: Int = NotificationManager.IMPORTANCE_DEFAULT) {
        TIMER("timer_ongoing","Live countdown",0,NotificationManager.IMPORTANCE_LOW),
        COMPLETE("timer_alerts","Session complete",0,NotificationManager.IMPORTANCE_HIGH),
        VPN("vpn_channel","Website protection",1,NotificationManager.IMPORTANCE_LOW),
        GUARD("hybrid_guard","App protection",1,NotificationManager.IMPORTANCE_LOW),
        BANK("banking_pause","Reconnect reminder",1),
        SCHEDULE("schedule_transitions","Study hours",2),
        BLOCK("app_block_alerts","Blocked apps",3,NotificationManager.IMPORTANCE_LOW),
        NUDGE("comic_nudges","Focus reminders",3,NotificationManager.IMPORTANCE_LOW),
        DIGEST("daily_digest","Daily recap",3),
        UPDATE("updates","New versions",4);
        val id get() = "focusguard_$suffix"
    }

    fun initializeChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        groups.forEachIndexed { i, name -> manager.createNotificationChannelGroup(NotificationChannelGroup("fg$i", name)) }
        manager.createNotificationChannels(Kind.entries.map { type ->
            val existing = manager.getNotificationChannel(type.id)
            NotificationChannel(type.id,type.label,existing?.importance ?: type.importance).apply {
                group = existing?.group ?: "fg${type.section}"
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
                setShowBadge(type.importance > NotificationManager.IMPORTANCE_LOW)
            }
        })
    }

    fun granted(context: Context) =
        (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    private fun link(context: Context, route: Route) =
        PendingIntent.getActivity(context,route.ordinal,route.intent(context),FLAGS)

    internal fun builder(context: Context, kind: Kind, title: String, body: String, route: Route): NotificationCompat.Builder {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(kind.id) == null) initializeChannels(context)
        return NotificationCompat.Builder(context,kind.id)
            .setSmallIcon(R.drawable.ic_stat_focusguard)
            .setColor(ContextCompat.getColor(context, R.color.notification_accent))
            .setContentTitle(title.take(29))
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setCategory(when(kind) {
                Kind.GUARD, Kind.VPN -> NotificationCompat.CATEGORY_SERVICE
                Kind.TIMER -> NotificationCompat.CATEGORY_PROGRESS
                else -> NotificationCompat.CATEGORY_REMINDER
            })
            .setContentIntent(link(context,route))
            .setOnlyAlertOnce(kind in setOf(Kind.TIMER, Kind.GUARD, Kind.VPN, Kind.BLOCK))
            .setAutoCancel(true)
    }

    private fun post(context: Context, id: Int, built: NotificationCompat.Builder) {
        if (!granted(context)) return
        val manager = context.getSystemService(NotificationManager::class.java)
        val notification = built.build()
        val channel = manager.getNotificationChannel(notification.channelId) ?: return
        if (channel.importance == NotificationManager.IMPORTANCE_NONE) return
        if (Build.VERSION.SDK_INT >= 28 && channel.group?.let { manager.getNotificationChannelGroup(it)?.isBlocked } == true) return
        try { manager.notify(id,notification) } catch (_: SecurityException) { return }
    }

    fun service(context: Context, vpn: Boolean, active: Boolean = true): Notification {
        val title = if (vpn) "Website protection" else "App protection"
        val body = when {
            !active -> "Starting protection…"
            vpn -> "Filtering website requests on this phone."
            else -> "Watching for your selected apps."
        }
        return builder(context,if (vpn) Kind.VPN else Kind.GUARD,title,body,if (vpn) Route.WEB else Route.HEALTH)
            .setOngoing(true).setAutoCancel(false).setSilent(true).build()
    }

    private fun command(context: Context, phase: Session, action: String) =
        PendingIntent.getBroadcast(context,phase.id.hashCode(),
            Intent(context,PomodoroActionReceiver::class.java).setAction(action)
                .putExtra("phase",phase.id),FLAGS)

    fun timer(context: Context, phase: Session?, now: Now) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (phase == null || phase.timer.remaining(now) == 0L) {
            manager.cancel(205)
            return
        }
        if (!phase.rest) manager.cancel(206)
        val body = if (phase.rest) "Take a moment to recharge." else listOf(phase.subject,phase.goal).filter(String::isNotBlank).joinToString(" · ")
        val n = builder(context,Kind.TIMER,if(phase.rest) "Break in progress" else "Focus in progress",body,Route.TIMER)
            .setOngoing(true).setAutoCancel(false).setWhen(now.wall + phase.timer.remaining(now))
            .setUsesChronometer(true).setChronometerCountDown(true).setShowWhen(true)
            .addAction(0,"Back to Focus",link(context,Route.TIMER))
        if (!phase.locked) n.addAction(0,if (phase.rest) "End break" else "End session",command(context,phase,"end"))
        post(context,205,n)
    }

    fun complete(context: Context, state: FocusState, phase: Session) {
        val profile = state.settings.profile
        val (title,body) = FocusCopyCatalog.pomodoroComplete(profile.coachingTone,phase.minutes,phase.subject,phase.rest,profile.displayName)
        val n = builder(context,Kind.COMPLETE,title,body,Route.TIMER)
        if (state.runtime.session == null && phase.rest)
            n.addAction(0,"Set up focus",link(context,Route.TIMER))
        else if (state.runtime.session == null && state.settings.rest > 0)
            n.addAction(0,"Start break",command(context,phase,"next"))
        post(context,206,n)
    }

    fun transition(context: Context, state: FocusState, active: Boolean) {
        val (title, body) = FocusCopyCatalog.scheduleTransition(state.settings.profile.coachingTone,active)
        post(context,204,builder(context,Kind.SCHEDULE,title,body,Route.SCHEDULE)
            .addAction(0,"Open Schedule",link(context,Route.SCHEDULE)))
    }

    fun reminder(context: Context, body: String) =
        post(context,202,builder(context,Kind.NUDGE,"A moment to refocus",body,Route.TIMER))

    fun lockReminder(context: Context, body: String, route: Route = Route.LOCK) =
        post(context,210,builder(context,Kind.NUDGE,"FocusGuard is locked",body,route))

    fun reconnect(context: Context) = post(context,207,builder(context,Kind.BANK,"Pause ended",
        "Turn on video and address filters when you’re ready.",Route.HEALTH))

    fun digest(context: Context, profile: UserPersonalization, day: Day) {
        if (!profile.dailyDigestEnabled) return
        val (title,body) = FocusCopyCatalog.dailyDigest(profile.coachingTone,day.focused,profile.dailyGoalMinutes,
            day.totalAttempts + day.exits,profile.displayName)
        post(context,208,builder(context,Kind.DIGEST,title,body,Route.STATS))
    }

    fun update(context: Context, version: String) = post(context,203,builder(context,Kind.UPDATE,"Update available",
        "Review $version and download the latest release.",Route.RELEASES))

    @Synchronized
    fun blocked(context: Context, pkg: String, label: String, tone: CoachingTone, reason: LockReason) {
        if (!granted(context)) return
        val prefs = context.getSharedPreferences("block_alerts",Context.MODE_PRIVATE)
        val now = SystemClock.elapsedRealtime()
        if (now - prefs.getLong(pkg,-300000L) in 0L until 300000L) return
        prefs.edit().putLong(pkg,now).apply()
        val manager = context.getSystemService(NotificationManager::class.java)
        val id = 10000 + (pkg.hashCode() and 0x3fffffff)
        val (title, body) = FocusCopyCatalog.appBlockedNotification(tone,label,reason)
        val others = manager.activeNotifications.filter {
            it.notification.group == BLOCK_GROUP && it.id != SUMMARY && it.id != id
        }.sortedByDescending { it.postTime }
        others.drop(2).forEach { manager.cancel(it.id) }
        val dismiss = PendingIntent.getBroadcast(context,id,Intent(context,PomodoroActionReceiver::class.java)
            .setAction("dismiss").putExtra("id",id),FLAGS)
        post(context,id,builder(context,Kind.BLOCK,title,"$label · $body",Route.STATS)
            .setGroup(BLOCK_GROUP).setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_SUMMARY).setDeleteIntent(dismiss))
        summary(context,-1)
    }

    @Synchronized
    fun summary(context: Context, exclude: Int) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val entries = manager.activeNotifications.filter {
            it.notification.group == BLOCK_GROUP && it.id != SUMMARY && it.id != exclude
        }
        if (entries.isEmpty()) return manager.cancel(SUMMARY)
        val list = NotificationCompat.InboxStyle()
        entries.take(3).forEach { list.addLine(it.notification.extras.getCharSequence(Notification.EXTRA_TEXT)) }
        post(context,SUMMARY,builder(context,Kind.BLOCK,"Blocked attempts","Review today’s interruptions.",Route.STATS)
            .setStyle(list).setGroup(BLOCK_GROUP).setGroupSummary(true).setSilent(true))
    }
}
