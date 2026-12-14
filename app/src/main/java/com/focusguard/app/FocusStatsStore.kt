package com.focusguard.app

import android.content.Context
import org.json.JSONObject
import java.time.LocalDate

data class DailyFocusStats(
    val date: LocalDate,
    val focusedMinutes: Int = 0,
    val sessionsCompleted: Int = 0,
    val distractionMs: Long = 0L,
    val blocksResisted: Int = 0,
    val shortsExited: Int = 0,
    val dnsBlockedCount: Int = 0,
    val subjectMinutes: Map<String, Int> = emptyMap(),
    val perAppDistractionMs: Map<String, Long> = emptyMap()
)

data class AppUsageStat(
    val packageName: String,
    val totalForegroundMs: Long
)

object FocusStatsStore {
    private const val PREF_NAME = "focus_guard_stats"
    private const val KEY_DAY_PREFIX = "day_"
    private const val MAX_HISTORY_DAYS = 14
    private val lock = Any()

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun recordFocusSession(
        context: Context,
        minutes: Int,
        subject: String = "",
        date: LocalDate = LocalDate.now()
    ) = synchronized(lock) {
        if (minutes <= 0) return@synchronized
        val current = getDailyStatsLocked(context, date)
        val cleanSubject = subject.trim().ifBlank { "General Study" }
        val updatedSubjects = current.subjectMinutes.toMutableMap().apply {
            this[cleanSubject] = (this[cleanSubject] ?: 0) + minutes
        }
        saveDailyStatsLocked(
            context,
            current.copy(
                focusedMinutes = current.focusedMinutes + minutes,
                sessionsCompleted = current.sessionsCompleted + 1,
                subjectMinutes = updatedSubjects
            )
        )
        pruneOldDaysLocked(context, date)
    }

    fun recordDistractionUsage(
        context: Context,
        packageName: String,
        deltaMs: Long,
        date: LocalDate = LocalDate.now()
    ) = synchronized(lock) {
        if (deltaMs <= 0L) return@synchronized
        val current = getDailyStatsLocked(context, date)
        val updatedApps = current.perAppDistractionMs.toMutableMap().apply {
            this[packageName] = (this[packageName] ?: 0L) + deltaMs
        }
        saveDailyStatsLocked(
            context,
            current.copy(
                distractionMs = current.distractionMs + deltaMs,
                perAppDistractionMs = updatedApps
            )
        )
    }

    fun recordBlockResisted(
        context: Context,
        packageName: String,
        date: LocalDate = LocalDate.now()
    ) = synchronized(lock) {
        val current = getDailyStatsLocked(context, date)
        saveDailyStatsLocked(
            context,
            current.copy(blocksResisted = current.blocksResisted + 1)
        )
    }

    fun recordShortExited(
        context: Context,
        date: LocalDate = LocalDate.now()
    ) = synchronized(lock) {
        val current = getDailyStatsLocked(context, date)
        saveDailyStatsLocked(
            context,
            current.copy(shortsExited = current.shortsExited + 1)
        )
    }

    fun recordDnsBlocked(
        context: Context,
        date: LocalDate = LocalDate.now()
    ) = synchronized(lock) {
        val current = getDailyStatsLocked(context, date)
        saveDailyStatsLocked(
            context,
            current.copy(dnsBlockedCount = current.dnsBlockedCount + 1)
        )
    }

    fun getDailyStats(context: Context, date: LocalDate = LocalDate.now()): DailyFocusStats =
        synchronized(lock) { getDailyStatsLocked(context, date) }

    fun getLast7DaysStats(context: Context, today: LocalDate = LocalDate.now()): List<DailyFocusStats> =
        synchronized(lock) {
            (6L downTo 0L).map { offset ->
                getDailyStatsLocked(context, today.minusDays(offset))
            }
        }

    fun getCurrentStreakDays(
        context: Context,
        minDailyMinutes: Int = 15,
        today: LocalDate = LocalDate.now()
    ): Int = synchronized(lock) {
        val todayStats = getDailyStatsLocked(context, today)
        var cursor = if (todayStats.focusedMinutes >= minDailyMinutes) today else today.minusDays(1)
        var streak = 0
        for (i in 0 until MAX_HISTORY_DAYS) {
            val stats = getDailyStatsLocked(context, cursor)
            if (stats.focusedMinutes >= minDailyMinutes) {
                streak++
                cursor = cursor.minusDays(1)
            } else {
                break
            }
        }
        streak
    }

    fun getTopTrackedApps(context: Context, today: LocalDate = LocalDate.now()): List<AppUsageStat> {
        val osUsage = UsageAccessMonitor.queryTodayAppUsage(context)
        val local = getDailyStats(context, today).perAppDistractionMs
        return mergeAppUsage(
            osUsage = osUsage,
            fallbackUsage = local.map { AppUsageStat(it.key, it.value) }
        )
            .filterNot { it.packageName == context.packageName }
            .sortedByDescending { it.totalForegroundMs }
    }

    internal fun mergeAppUsage(
        osUsage: List<AppUsageStat>,
        fallbackUsage: List<AppUsageStat>
    ): List<AppUsageStat> {
        val merged = fallbackUsage.associateBy { it.packageName }.toMutableMap()
        osUsage.forEach { merged[it.packageName] = it }
        return merged.values.toList()
    }

    private fun getDailyStatsLocked(context: Context, date: LocalDate): DailyFocusStats {
        val raw = prefs(context).getString(KEY_DAY_PREFIX + date.toString(), null)
            ?: return DailyFocusStats(date = date)
        return runCatching {
            val obj = JSONObject(raw)
            val subjects = mutableMapOf<String, Int>()
            obj.optJSONObject("subjects")?.let { subjObj ->
                subjObj.keys().forEach { key -> subjects[key] = subjObj.optInt(key, 0) }
            }
            val apps = mutableMapOf<String, Long>()
            obj.optJSONObject("apps")?.let { appObj ->
                appObj.keys().forEach { key -> apps[key] = appObj.optLong(key, 0L) }
            }
            DailyFocusStats(
                date = date,
                focusedMinutes = obj.optInt("focusedMins", 0),
                sessionsCompleted = obj.optInt("sessions", 0),
                distractionMs = obj.optLong("distractionMs", 0L),
                blocksResisted = obj.optInt("blocks", 0),
                shortsExited = obj.optInt("shorts", 0),
                dnsBlockedCount = obj.optInt("dns", 0),
                subjectMinutes = subjects,
                perAppDistractionMs = apps
            )
        }.getOrDefault(DailyFocusStats(date = date))
    }

    private fun saveDailyStatsLocked(context: Context, stats: DailyFocusStats) {
        val obj = JSONObject().apply {
            put("focusedMins", stats.focusedMinutes)
            put("sessions", stats.sessionsCompleted)
            put("distractionMs", stats.distractionMs)
            put("blocks", stats.blocksResisted)
            put("shorts", stats.shortsExited)
            put("dns", stats.dnsBlockedCount)
            put("subjects", JSONObject().apply {
                stats.subjectMinutes.forEach { (k, v) -> put(k, v) }
            })
            put("apps", JSONObject().apply {
                stats.perAppDistractionMs.forEach { (k, v) -> put(k, v) }
            })
        }
        prefs(context).edit().putString(KEY_DAY_PREFIX + stats.date.toString(), obj.toString()).apply()
    }

    private fun pruneOldDaysLocked(context: Context, today: LocalDate) {
        val cutoff = today.minusDays(MAX_HISTORY_DAYS.toLong())
        val p = prefs(context)
        val staleKeys = p.all.keys.filter { key ->
            if (!key.startsWith(KEY_DAY_PREFIX)) return@filter false
            val dateStr = key.removePrefix(KEY_DAY_PREFIX)
            val parsed = runCatching { LocalDate.parse(dateStr) }.getOrNull() ?: return@filter true
            parsed.isBefore(cutoff)
        }
        if (staleKeys.isNotEmpty()) {
            val editor = p.edit()
            staleKeys.forEach { editor.remove(it) }
            editor.apply()
        }
    }
}
