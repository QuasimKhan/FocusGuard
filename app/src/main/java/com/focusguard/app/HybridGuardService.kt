package com.focusguard.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import java.time.ZonedDateTime

/**
 * Lightweight screen-on-only UsageStats + Overlay guard active when the user opts into
 * Hybrid Banking-Safe Mode or temporarily pauses Accessibility for strict railway/payment apps.
 */
class HybridGuardService : Service() {
    companion object {
        private const val CHANNEL_ID = "focusguard_hybrid_guard"
        private const val NOTIF_ID = 105
        private const val POLL_INTERVAL_MS = 1000L

        @Volatile
        var isRunning: Boolean = false
            private set

        fun shouldRun(context: Context): Boolean {
            if (!FocusPrefs.isMasterActive(context)) return false
            if (!UsageAccessMonitor.hasUsageAccess(context) || !UsageAccessMonitor.hasOverlayPermission(context)) {
                return false
            }
            val bankingPauseWithFallback = FocusPrefs.isBankingPauseActive(context)
            val hybridAlwaysActive = FocusPrefs.isHybridFallbackEnabled(context) && !FocusAccessibilityService.isConnected
            return bankingPauseWithFallback || hybridAlwaysActive
        }

        fun syncWithState(context: Context) {
            val appCtx = context.applicationContext
            if (shouldRun(appCtx)) {
                runCatching { appCtx.startForegroundService(Intent(appCtx, HybridGuardService::class.java)) }
            } else if (isRunning) {
                runCatching { appCtx.stopService(Intent(appCtx, HybridGuardService::class.java)) }
            }
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var screenInteractive = true
    private var dismissedTarget: String? = null
    private var lastForegroundPkg: String? = null
    private var lastTickElapsed = 0L

    private val overlayController by lazy {
        InterventionOverlayController(
            service = this,
            mainHandler = handler,
            useSystemAlertOverlay = true,
            lockDecisionProvider = { pkg -> evaluateLock(pkg) },
            onReevaluateForeground = { checkForegroundNow() },
            onExitToHome = { targetPkg ->
                dismissedTarget = targetPkg
                val home = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_HOME)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { startActivity(home) }
            },
            onTemporaryPassGranted = { targetPackage ->
                FocusPrefs.grantTemporaryPass(targetPackage)
                dismissedTarget = null
                checkForegroundNow()
            },
            onOpenFocusGuard = {
                val homeIntent = Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                runCatching { startActivity(homeIntent) }
            },
            onOpenStudyApp = {
                val toolbox = PersonalizationPrefs.load(this).studyToolboxPackages.firstOrNull()
                val launch = toolbox?.let { packageManager.getLaunchIntentForPackage(it) }
                    ?: Intent(this, MainActivity::class.java)
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                runCatching { startActivity(launch) }
            }
        )
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    screenInteractive = false
                    handler.removeCallbacks(pollRunnable)
                }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    screenInteractive = true
                    lastTickElapsed = SystemClock.elapsedRealtime()
                    scheduleNextPoll(200L)
                }
            }
        }
    }

    private val pollRunnable = object : Runnable {
        override fun run() {
            if (!shouldRun(this@HybridGuardService)) {
                stopSelf()
                return
            }
            if (screenInteractive) {
                checkForegroundNow()
                scheduleNextPoll(POLL_INTERVAL_MS)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        val pm = getSystemService(PowerManager::class.java)
        screenInteractive = pm?.isInteractive ?: true
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(screenReceiver, filter)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!shouldRun(this)) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        startForegroundNotif()
        lastTickElapsed = SystemClock.elapsedRealtime()
        scheduleNextPoll(250L)
        return START_STICKY
    }

    private fun scheduleNextPoll(delayMs: Long) {
        handler.removeCallbacks(pollRunnable)
        handler.postDelayed(pollRunnable, delayMs)
    }

    private fun checkForegroundNow() {
        if (!FocusPrefs.isMasterActive(this)) {
            overlayController.removeInterventionOverlay()
            return
        }
        val fg = UsageAccessMonitor.currentForegroundPackage(this, lookbackMs = 12_000L) ?: return
        if (fg == packageName || BuiltInCompatibilityPackages.contains(fg)) {
            overlayController.removeInterventionOverlay()
            dismissedTarget = null
            lastForegroundPkg = fg
            return
        }

        val nowElapsed = SystemClock.elapsedRealtime()
        if (lastForegroundPkg == fg && lastTickElapsed > 0L && nowElapsed > lastTickElapsed) {
            val delta = (nowElapsed - lastTickElapsed).coerceAtMost(5_000L)
            if (fg !in AccessibilityServiceScopeBuilder.launcherPackages) {
                FocusStatsStore.recordDistractionUsage(this, fg, delta)
            }
        }
        lastForegroundPkg = fg
        lastTickElapsed = nowElapsed

        dismissedTarget = InterventionOverlayRules.clearDismissalAfterFocusChange(dismissedTarget, fg)
        val decision = evaluateLock(fg)
        if (decision.action == LockAction.BLOCK || decision.action == LockAction.PAUSE) {
            if (!InterventionOverlayRules.isDismissedFor(fg, dismissedTarget)) {
                overlayController.showInterventionOverlay(fg, decision)
            }
        } else if (overlayController.overlayTarget == fg) {
            overlayController.removeInterventionOverlay()
        }
    }

    private fun evaluateLock(pkg: String): LockDecision {
        val now = ZonedDateTime.now()
        val slots = StudentPlannerStore.getScheduleSlots(this)
        val slotResult = ScheduleSlotEvaluator.evaluatePackage(pkg, slots, now.toLocalDateTime(), now.zone, now.toInstant())
        val baseDecision = LockPolicy.evaluate(
            LockPolicyInput(
                packageName = pkg,
                now = now.toLocalDateTime(),
                masterActive = FocusPrefs.isMasterActive(this),
                protectionLocked = FocusPrefs.isProtectionLocked(this),
                globalMode = FocusPrefs.getAppMode(this, pkg),
                scheduleEnabled = FocusPrefs.isScheduleEnabled(this),
                scheduledPackages = FocusPrefs.getScheduledPackages(this),
                scheduleStartMinute = FocusPrefs.getScheduleStartMinutes(this),
                scheduleEndMinute = FocusPrefs.getScheduleEndMinutes(this),
                temporaryPassActive = FocusPrefs.hasActivePass(pkg),
                timeZone = now.zone,
                nowInstant = now.toInstant(),
                builtInPackageExempt = BuiltInCompatibilityPackages.contains(pkg)
            )
        )
        if (baseDecision.action == LockAction.BLOCK) return baseDecision
        if (FocusPrefs.isMasterActive(this) && !BuiltInCompatibilityPackages.contains(pkg) && slotResult.active) {
            return LockDecision(LockAction.BLOCK, LockReason.DAILY_AUTO_LOCK, slotResult.endsAt)
        }
        return baseDecision
    }

    private fun startForegroundNotif() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Banking-Safe Hybrid Guard", NotificationManager.IMPORTANCE_LOW)
        )
        val pi = PendingIntent.getActivity(
            this,
            NOTIF_ID,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val body = if (FocusPrefs.isBankingPauseActive(this)) {
            "Accessibility paused for banking/IRCTC — Hybrid app blocking active"
        } else {
            "Usage-Access app guard active"
        }
        val notif = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("FocusGuard Hybrid Shield")
            .setContentText(body)
            .setSmallIcon(R.drawable.ic_stat_focusguard)
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
        startForeground(NOTIF_ID, notif)
    }

    override fun onDestroy() {
        isRunning = false
        handler.removeCallbacks(pollRunnable)
        runCatching { unregisterReceiver(screenReceiver) }
        overlayController.removeInterventionOverlay()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
