package com.focusguard.app

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import android.provider.Settings
import java.time.LocalDate
import java.time.ZoneId

object UsageAccessMonitor {
    fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun hasOverlayPermission(context: Context): Boolean =
        Settings.canDrawOverlays(context)

    fun queryTodayAppUsage(context: Context, today: LocalDate = LocalDate.now()): List<AppUsageStat> {
        if (!hasUsageAccess(context)) return emptyList()
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return emptyList()
        val startMs = today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val endMs = System.currentTimeMillis()
        if (endMs <= startMs) return emptyList()

        return runCatching {
            val events = usm.queryEvents(startMs, endMs) ?: return emptyList()
            val event = UsageEvents.Event()
            val activeStarts = HashMap<String, Long>()
            val totals = HashMap<String, Long>()

            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                val pkg = event.packageName ?: continue
                when (event.eventType) {
                    UsageEvents.Event.ACTIVITY_RESUMED -> {
                        activeStarts[pkg] = event.timeStamp
                    }
                    UsageEvents.Event.ACTIVITY_PAUSED,
                    UsageEvents.Event.ACTIVITY_STOPPED -> {
                        val started = activeStarts.remove(pkg)
                        if (started != null && event.timeStamp > started) {
                            totals[pkg] = (totals[pkg] ?: 0L) + (event.timeStamp - started)
                        }
                    }
                }
            }
            // Credit currently resumed app up to endMs
            activeStarts.forEach { (pkg, started) ->
                if (endMs > started) {
                    totals[pkg] = (totals[pkg] ?: 0L) + (endMs - started)
                }
            }
            totals.entries
                .filter { it.value >= 1_000L }
                .map { AppUsageStat(it.key, it.value) }
                .sortedByDescending { it.totalForegroundMs }
        }.getOrDefault(emptyList())
    }

    fun currentForegroundPackage(context: Context, lookbackMs: Long = 10_000L): String? {
        if (!hasUsageAccess(context)) return null
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return null
        val now = System.currentTimeMillis()
        return runCatching {
            val events = usm.queryEvents((now - lookbackMs).coerceAtLeast(0L), now) ?: return null
            val event = UsageEvents.Event()
            var latestPkg: String? = null
            var latestTs = 0L
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED && event.timeStamp >= latestTs) {
                    latestTs = event.timeStamp
                    latestPkg = event.packageName
                }
            }
            latestPkg
        }.getOrNull()
    }
}
