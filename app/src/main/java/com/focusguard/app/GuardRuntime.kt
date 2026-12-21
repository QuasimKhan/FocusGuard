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
    val multiple get() = resumed.values.any { it.pkg != current?.pkg }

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
        val ordered = if ((1 until events.size).any { events[it].time < events[it - 1].time })
            events.sortedBy { it.time } else events
        for (event in ordered) {
            if (event.time < (current?.time ?: 0L) - 1500L) continue
            // Only the trailing lookback can reappear. An hour of history must not grow the set.
            if (event.time >= end - 3000) {
                if (!seen.add(event)) continue
            } else if (event in seen) continue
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

/** Cache only the last immutable schedule lookup. Pass expiry remains a per-event decision. */
internal class ScheduleLookup {
    private data class Entry(
        val pkg: String, val windows: List<StudyScheduleSlot>, val minute: Long,
        val zone: java.time.ZoneId, val result: SlotEvaluationResult
    )
    @Volatile private var recent: Entry? = null
    private val inactive = SlotEvaluationResult(false)

    fun evaluate(pkg: String, windows: List<StudyScheduleSlot>, now: Now): SlotEvaluationResult {
        if (windows.isEmpty()) return inactive
        val minute = Math.floorDiv(now.wall, 60_000L)
        recent?.let {
            if (it.pkg == pkg && it.windows == windows && it.minute == minute && it.zone == now.zone)
                return it.result
        }
        val local = now.local
        val result = ScheduleSlotEvaluator.evaluatePackage(pkg, windows, local.toLocalDateTime(),
            now.zone, local.toInstant())
        recent = Entry(pkg, windows, minute, now.zone, result)
        return result
    }
}

object GuardRuntime {
    private val schedule = ScheduleLookup()
    val passes = ConcurrentHashMap<String,Long>()
    const val PANE_WARNING = "Can’t confirm the focused pane. Return to full screen for app protection."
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
        val slot = schedule.evaluate(pkg, state.effectiveWindows(now), now)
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
            } else if (!useVpn) {
                DnsVpnService.disconnect(app)
            }
            if (active && (current.settings.web || current.settings.browserAdult && connected.value) &&
                DomainBlocklist.ensureLoaded(app) == 0) problem.value = "Website list unavailable. Retry protection."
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
        if (bounds?.isEmpty == true || ProtectedApps.contains(pkg) || (domain != null && bounds == null)) {
            context.intervention.remove()
            return
        }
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
