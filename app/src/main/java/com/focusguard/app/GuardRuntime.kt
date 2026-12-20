package com.focusguard.app

import android.app.usage.UsageEvents
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.net.VpnService
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

data class UsageSignal(val pkg: String, val activity: String, val type: Int, val time: Long)

data class ObservedInterval(val pkg: String, val start: Long, val end: Long)

class ForegroundTracker(private val multiResume: Boolean = true) {
    private var lastPackage: String? = null
    private val resumed = linkedMapOf<Pair<String,String>,UsageSignal>()
    private val seen = mutableSetOf<UsageSignal>()
    var current: UsageSignal? = null
        private set
    var epoch = 0L
        private set
    val multiple get() = resumed.values.any { it.pkg != current?.pkg && !ProtectedApps.contains(it.pkg) }

    private var measuredThrough: Long? = null

    fun accept(events: List<UsageSignal>, end: Long): List<ObservedInterval> {
        // Lookback queries intentionally overlap. Never bill an interval twice, including
        // simultaneous resumes, delayed events or a fresh baseline after screen-off.
        val intervals = mutableListOf<ObservedInterval>()
        var cursor = measuredThrough?.coerceIn(end-2500,end) ?: end
        fun close(until: Long) {
            val pkg = current?.pkg
            if (until > cursor && pkg != null && !ProtectedApps.contains(pkg))
                intervals.add(ObservedInterval(pkg,cursor,until))
            cursor = maxOf(cursor,until)
        }
        for (event in events.sortedBy { it.time }) {
            if (!seen.add(event) || event.time < (current?.time ?: 0L) - 1500L) continue
            close(minOf(end,event.time))
            val key = event.pkg to event.activity
            val previous = current
            when (event.type) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    if (!multiResume) resumed.clear() else resumed.remove(key)
                    resumed[key] = event
                    if (event.time >= (previous?.time ?: 0)) current = event
                }
                UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED -> {
                    if ((resumed[key]?.time ?: 0) > event.time) continue
                    resumed.remove(key)
                    if (previous?.pkg == event.pkg && previous.activity == event.activity)
                        current = resumed.values.lastOrNull { it.pkg == event.pkg }
                }
                UsageEvents.Event.USER_INTERACTION -> {
                    val target = resumed.values.lastOrNull { it.pkg == event.pkg }
                    if (target != null && event.time >= (previous?.time ?: 0)) current = target.copy(time = event.time)
                }
            }
            current?.pkg?.let { pkg ->
                if (lastPackage != pkg) epoch++
                lastPackage = pkg
            }
        }
        close(end)
        measuredThrough = end
        seen.removeAll { it.time < end - 3000 }
        return intervals
    }
}

object GuardRuntime {
    val passes = ConcurrentHashMap<String,Long>()
    val problem = MutableStateFlow<String?>(null)
    val guard = MutableStateFlow(false)
    val connected = MutableStateFlow(false)
    @Volatile var repairUntil = 0L
    @Volatile var foreground: String? = null
    @Volatile var hybrid: HybridGuardService? = null
    @Volatile var accessibility: FocusAccessibilityService? = null

    fun decision(pkg: String, state: FocusState, now: Now): LockDecision {
        val settings = state.settings
        if (!state.runtime.ready || !settings.master || ProtectedApps.contains(pkg))
            return LockDecision(LockAction.ALLOW,LockReason.NONE)
        val slot = ScheduleSlotEvaluator.evaluatePackage(pkg,settings.windows,now.local.toLocalDateTime(),now.zone,now.local.toInstant())
        val mode = settings.modes[pkg] ?: LockAction.ALLOW
        val expiry = passes[pkg] ?: 0
        if (slot.active || mode != LockAction.PAUSE || now.elapsed >= expiry) passes.remove(pkg)
        return LockPolicy.combine(mode,slot,passes.containsKey(pkg))
    }

    private val refreshLock = Mutex()

    fun refresh(context: Context) {
        val app = context.applicationContext
        app.repo.scope.launch { refreshLock.withLock {
            val current = app.repo.state.value ?: return@withLock
            val active = current.runtime.ready && current.settings.master
            val useGuard = active && UsageAccessMonitor.hasUsageAccess(app)
            val useVpn = active && current.settings.web &&
                runCatching { VpnService.prepare(app) == null }.getOrDefault(false)
            if (useVpn && !DnsVpnService.isTunnelActive && !DnsVpnService.starting) {
                runCatching { app.startForegroundService(Intent(app,DnsVpnService::class.java)) }
                    .onFailure { problem.value = "Open Block to restart website protection." }
            } else if (!useVpn && (DnsVpnService.isTunnelActive || DnsVpnService.starting)) {
                app.stopService(Intent(app,DnsVpnService::class.java))
            }
            if (active && current.settings.web) DomainBlocklist.ensureLoaded(app)
            if (useGuard && hybrid == null) {
                runCatching { app.startForegroundService(Intent(app,HybridGuardService::class.java)) }
                    .onFailure { problem.value = "Open Settings to restart app protection." }
            } else if (!useGuard && hybrid != null) app.stopService(Intent(app,HybridGuardService::class.java))
            if (!active) passes.clear()
            else passes.keys.forEach { decision(it,current,app.repo.now()) }
            withContext(Dispatchers.Main.immediate) {
                if (!active) app.intervention.remove()
                accessibility?.refresh()
                hybrid?.wake()
            }
        } }
    }

    fun show(context: Context, pkg: String, decision: LockDecision, bounds: Rect?, domain: String? = null, visit: Long = 0) {
        val host = if (domain != null) accessibility
            else hybrid?.takeIf { UsageAccessMonitor.hasOverlayPermission(context) } ?: accessibility
        if (host == null) {
            context.intervention.remove()
            problem.value = "Allow display over other apps to show app rules."
            return
        }
        context.intervention.show(host,pkg,decision,bounds,domain,visit)
    }
}
