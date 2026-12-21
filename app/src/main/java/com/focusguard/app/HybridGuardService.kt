package com.focusguard.app

import android.app.KeyguardManager
import android.app.Service
import android.content.*
import android.os.*
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import java.util.UUID
import kotlin.math.abs

// Accessibility frames use physical screen coordinates. App metrics can exclude the system bars.
@Suppress("DEPRECATION")
internal fun Context.screenBounds(): android.graphics.Rect? = runCatching {
    val manager = getSystemService(android.view.WindowManager::class.java)
    // Service configurations can report empty maximum metrics. In that case use the
    // physical display only to validate a window frame, never as the frame itself.
    val metrics = if (Build.VERSION.SDK_INT >= 30) manager.maximumWindowMetrics.bounds else null
    metrics?.takeUnless { it.isEmpty } ?: android.graphics.Point().also(manager.defaultDisplay::getRealSize)
        .let { android.graphics.Rect(0,0,it.x,it.y) }.takeUnless { it.isEmpty }
}.getOrNull()

/** A competing window rules out a display-sized intervention, including a stale frame. */
internal fun safePane(bounds: android.graphics.Rect?, width: Int, height: Int, multiple: Boolean): Boolean {
    if (bounds == null || bounds.isEmpty || bounds.left < 0 || bounds.top < 0 ||
        bounds.right > width || bounds.bottom > height) return false
    return !multiple || bounds.width() < width * 0.9 || bounds.height() < height * 0.9
}

class HybridGuardService : Service() {
    @Volatile private var displayVersion = 0L

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        displayVersion++
        intervention.remove()
        wake()
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val signal = Channel<Unit>(Channel.CONFLATED)
    private var tracking: Job? = null
    private val screen = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) {
                displayVersion++
                GuardRuntime.foreground = null
                intervention.remove()
            }
            wake()
        }
    }
    fun wake() { signal.trySend(Unit) }

    override fun onCreate() {
        super.onCreate()
        GuardRuntime.hybrid = this
        ContextCompat.registerReceiver(this,screen,IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        },ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            startForeground(105,FocusNotifier.service(this,false))
        } catch (_: RuntimeException) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (tracking?.isActive != true) tracking = scope.launch {
            try {
                repo.initialize().join()
                monitor()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                GuardRuntime.problem.value = "App protection stopped. Reopen Settings to retry."
            } finally { stopSelf() }
        }
        wake()
        return START_STICKY
    }

    private suspend fun monitor() {
        val power = getSystemService(PowerManager::class.java)
        val keyguard = getSystemService(KeyguardManager::class.java)
        var tracker = ForegroundTracker(Build.VERSION.SDK_INT >= 29)
        var last: Now? = null
        var lastVisit = -1L
        var lastPkg: String? = null
        var switchedAt = 0L
        var notice: String? = null
        var lastWrite = 0L
        var refreshRolesAt = 0L
        var lastSettingsScope: Boolean? = null
        val pending = mutableListOf<ObservedInterval>()
        val instance = UUID.randomUUID().mostSignificantBits
        while (currentCoroutineContext().isActive) {
            val base = repo.state.value ?: return
            if (!base.settings.master || !base.runtime.ready || !UsageAccessMonitor.hasUsageAccess(this)) return
            if (!power.isInteractive || keyguard.isKeyguardLocked) {
                last = null
                lastPkg = null
                GuardRuntime.foreground = null
                withContext(Dispatchers.Main) { intervention.remove() }
                signal.receive()
                continue
            }
            val display = displayVersion
            val now = repo.now()
            val before = last
            val reset = before == null || abs(now.wall - before.wall - (now.elapsed - before.elapsed)) > 2000
            if (reset) tracker = ForegroundTracker(Build.VERSION.SDK_INT >= 29)
            val start = if (reset) now.wall - 3600000 else before!!.wall - 1500
            val events = UsageAccessMonitor.queryAfterAccessCheck(this,start,now.wall)
            if (now.elapsed >= refreshRolesAt) {
                repo.refreshEligibility()
                refreshRolesAt = now.elapsed + 60000L
            }
            if (events != null) pending += tracker.accept(events,now.wall)
            else tracker = ForegroundTracker(Build.VERSION.SDK_INT >= 29)
            val active = if (events == null) null else tracker.current
            GuardRuntime.guard.value = events != null
            val state = repo.reconcile()
            val settingsScopeNow = SettingsTamperGuard.shouldGuardSettings(
                state, now, now.elapsed < GuardRuntime.repairUntil
            )
            if (settingsScopeNow != lastSettingsScope) {
                lastSettingsScope = settingsScopeNow
                withContext(Dispatchers.Main.immediate) { GuardRuntime.accessibility?.refresh() }
            }
            val pkg = active?.pkg
            GuardRuntime.foreground = pkg
            if (pkg == null) {
                withContext(Dispatchers.Main) { intervention.remove() }
            } else {
                val changed = tracker.epoch != lastVisit || lastPkg != pkg || reset
                if (changed) {
                    switchedAt = now.elapsed
                    lastVisit = tracker.epoch
                }
                val policy = GuardRuntime.decision(pkg,state,now)
                val protected = ProtectedApps.contains(pkg)
                val watch = state.modes(now).strict && SettingsTamperGuard.matches(active,state,now.elapsed < GuardRuntime.repairUntil)
                if (!watch) notice = null
                val visit = instance xor tracker.epoch
                withContext(Dispatchers.Main.immediate) {
                    val overlay = intervention
                    val scoped = GuardRuntime.accessibility
                    if (displayVersion != display || !power.isInteractive || keyguard.isKeyguardLocked ||
                        GuardRuntime.hybrid !== this@HybridGuardService) {
                        overlay.remove()
                        return@withContext
                    }
                    if (!tracker.multiple) GuardRuntime.problem.compareAndSet(GuardRuntime.PANE_WARNING,null)
                    if (overlay.target != pkg) overlay.remove()
                    if (protected) {
                        overlay.remove()
                        if (watch && notice != active.activity) {
                            notice = active.activity
                            FocusNotifier.reminder(this@HybridGuardService,"Strict Lock is active. You can start the wait timer in Settings.")
                        }
                    } else if (policy.action != LockAction.ALLOW) {
                        val bounds = scoped?.verifiedBounds(pkg)
                        val displayBounds = if (bounds != null) screenBounds() else null
                        if ((tracker.multiple || scoped != null) &&
                            (displayBounds == null || !safePane(bounds,displayBounds.width(),displayBounds.height(),tracker.multiple))) {
                            overlay.remove()
                            GuardRuntime.problem.compareAndSet(null,GuardRuntime.PANE_WARNING)
                        } else {
                            GuardRuntime.problem.compareAndSet(GuardRuntime.PANE_WARNING,null)
                            GuardRuntime.show(this@HybridGuardService,pkg,policy,bounds,visit = visit)
                        }
                    } else {
                        if (overlay.domain == null || scoped?.verifiedBounds(pkg) == null) overlay.remove()
                        scoped?.inspect(pkg)
                    }
                }
                if (!protected && !changed && pkg in state.settings.modes && state.settings.nudges && now.elapsed - switchedAt >= 900000 &&
                        (now.elapsed - state.runtime.lastNudge >= 1200000 || state.runtime.lastNudge !in 1..now.elapsed)) {
                        repo.update { s,t -> s.copy(runtime=s.runtime.copy(lastNudge=t.elapsed)) }
                        FocusNotifier.reminder(this,"You’ve been here for 15 minutes. Ready for a focus session?")
                }
            }
            if (pending.isNotEmpty() && (now.elapsed - lastWrite >= 800L || pkg != lastPkg)) {
                repo.transact { current,_ ->
                    pending.fold(current) { result, interval ->
                        val at = java.time.Instant.ofEpochMilli(interval.start).atZone(now.zone)
                        val distracting = interval.pkg in current.settings.modes || current.eligibleWindows().any {
                            it.enabled && interval.pkg in it.packages &&
                                ScheduleSlotEvaluator.isSlotActiveAt(it,at.toLocalDate(),at.hour * 60 + at.minute)
                        }
                        result.usage(interval.pkg,interval.start,interval.end,now.zone,distracting)
                    }
                }
                lastWrite = now.elapsed
                pending.clear()
            }
            lastPkg = pkg
            // A failed query invalidates the baseline. Rebuild it on the next successful read.
            last = if (events == null) null else now
            val delay = when {
                events == null -> 1500L
                pkg == null -> 500L
                now.elapsed - switchedAt < 3000 || tracker.multiple -> 250L
                else -> 750L
            }
            withTimeoutOrNull(delay) { signal.receive() }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        runCatching { unregisterReceiver(screen) }
        if (GuardRuntime.hybrid === this) {
            GuardRuntime.hybrid = null
            GuardRuntime.guard.value = false
            GuardRuntime.foreground = null
            intervention.remove()
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
    override fun onBind(intent: Intent?) = null
}
