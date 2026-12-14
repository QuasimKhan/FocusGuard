package com.focusguard.app

import android.content.Context
import android.os.SystemClock
import java.time.LocalDate
import java.time.LocalTime
import java.util.concurrent.ConcurrentHashMap

object FocusPrefs {
    private const val PREF_NAME = "focus_guard_prefs"
    private const val KEY_BLOCKED_PACKAGES = "blocked_packages"
    private const val KEY_PAUSED_PACKAGES = "paused_packages"
    private const val KEY_BLOCKED_DOMAINS = "blocked_domains"
    private const val KEY_BLOCK_SHORTS = "block_shorts"
    private const val KEY_MASTER_ACTIVE = "master_active"
    private const val KEY_VPN_ENABLED = "vpn_enabled"

    // Strict Lock & Cooldown Keys
    private const val KEY_LOCK_STATE = "lock_state"
    private const val KEY_COOLDOWN_DURATION_MS = "cooldown_duration_ms"
    private const val KEY_COOLDOWN_LAST_REMAINING_MS = "cooldown_last_remaining_ms"
    private const val KEY_UNLOCK_WALL_MS = "unlock_wall_ms"
    private const val KEY_UNLOCK_START_ELAPSED_MS = "unlock_start_elapsed_ms"
    private const val KEY_CLOCK_BASELINE_WALL_MS = "clock_baseline_wall_ms"
    private const val KEY_CLOCK_BASELINE_ELAPSED_MS = "clock_baseline_elapsed_ms"

    // Daily Study Schedule Keys
    private const val KEY_SCHEDULE_ENABLED = "schedule_enabled"
    private const val KEY_SCHEDULE_START_MIN = "schedule_start_min"
    private const val KEY_SCHEDULE_END_MIN = "schedule_end_min"
    private const val KEY_SCHEDULED_PACKAGES = "scheduled_packages"
    private const val KEY_LAST_SCHEDULE_BOUNDARY_TOKEN = "last_schedule_boundary_token"
    private const val KEY_LAST_APP_BLOCK_NOTIFICATION_PREFIX = "last_app_block_notification_"

    // Pomodoro & Daily Stats Keys
    private const val KEY_POMO_END_ELAPSED_MS = "pomo_end_elapsed_ms"
    private const val KEY_POMO_START_ELAPSED_MS = "pomo_start_elapsed_ms"
    private const val KEY_POMO_END_WALL_MS = "pomo_end_wall_ms"
    private const val KEY_POMO_PLANNED_MINS = "pomo_planned_mins"
    private const val KEY_POMO_PHASE = "pomo_phase"
    private const val KEY_POMO_SUBJECT = "pomo_subject"
    private const val KEY_POMO_LOCK_ENABLED = "pomo_lock_enabled"
    private const val KEY_STATS_DATE = "stats_date"
    private const val KEY_TODAY_FOCUSED_MINS = "today_focused_mins"
    private const val KEY_TODAY_SESSIONS = "today_sessions"
    private const val KEY_COMIC_NUDGES_ENABLED = "comic_nudges_enabled"
    private const val KEY_SCREEN_USAGE_DATE = "screen_usage_date"
    private const val KEY_TODAY_USAGE_MS = "today_usage_ms"
    private const val KEY_LAST_NUDGE_ELAPSED_MS = "last_nudge_elapsed_ms"
    private const val KEY_AUTO_START_ACK = "auto_start_acknowledged"
    private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
    private const val KEY_NOTIF_PERMISSION_ASKED = "notif_permission_asked"
    private const val KEY_BANKING_PAUSE_END_WALL_MS = "banking_pause_end_wall_ms"
    private const val KEY_HYBRID_FALLBACK_ENABLED = "hybrid_fallback_enabled"

    const val POMO_PHASE_FOCUS = 0
    const val POMO_PHASE_BREAK = 1

    const val LOCK_UNLOCKED = 0
    const val LOCK_ENGAGED = 1
    const val LOCK_COOLING_DOWN = 2

    const val APP_MODE_OPEN = 0
    const val APP_MODE_PAUSE = 1
    const val APP_MODE_BLOCKED = 2

    // In-memory 5-minute passes after completing the 15-second breathing pause
    private val temporaryPasses = ConcurrentHashMap<String, Long>()
    private val boundaryTokenLock = Any()
    private val notificationTokenLock = Any()
    private val pomodoroLock = Any()
    private val cooldownLock = Any()

    private fun prefs(context: Context) =
            context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun isMasterActive(context: Context): Boolean =
            prefs(context).getBoolean(KEY_MASTER_ACTIVE, true)

    fun setMasterActive(context: Context, active: Boolean): Boolean {
        if (!active && isMasterActive(context) && isProtectionLocked(context)) return false
        prefs(context).edit().putBoolean(KEY_MASTER_ACTIVE, active).apply()
        return true
    }

    fun isEnforcementActive(context: Context): Boolean =
            isMasterActive(context)

    fun isShortsBlocked(context: Context): Boolean =
            prefs(context).getBoolean(KEY_BLOCK_SHORTS, true)

    fun setShortsBlocked(context: Context, blocked: Boolean) {
        if (!blocked && isProtectionLocked(context)) return
        prefs(context).edit().putBoolean(KEY_BLOCK_SHORTS, blocked).apply()
        FocusAccessibilityService.requestScopeAndWindowRefresh(context)
    }

    fun isVpnEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_VPN_ENABLED, false)

    fun setVpnEnabled(context: Context, enabled: Boolean) {
        if (!enabled && isProtectionLocked(context)) return
        prefs(context).edit().putBoolean(KEY_VPN_ENABLED, enabled).apply()
    }

    // --- 3-Mode App Control (Open = 0, 15s Pause = 1, Blocked = 2) ---

    fun getBlockedPackages(context: Context): Set<String> =
            prefs(context).getStringSet(KEY_BLOCKED_PACKAGES, emptySet())?.toSet() ?: emptySet()

    fun getPausedPackages(context: Context): Set<String> =
            prefs(context).getStringSet(KEY_PAUSED_PACKAGES, emptySet())?.toSet() ?: emptySet()

    fun getAppMode(context: Context, packageName: String): Int {
        return when {
            getBlockedPackages(context).contains(packageName) -> APP_MODE_BLOCKED
            getPausedPackages(context).contains(packageName) -> APP_MODE_PAUSE
            else -> APP_MODE_OPEN
        }
    }

    fun setAppMode(context: Context, packageName: String, targetMode: Int) {
        val currentMode = getAppMode(context, packageName)
        // Daily Auto-Lock is an independent policy layer. It can continue blocking a selected
        // app during its active window without preventing edits to that app's global mode.
        if ((isStrictLockActive(context) || isPomodoroLockCurrentlyActive(context)) &&
                        targetMode < currentMode
        )
                return

        val blocked = getBlockedPackages(context).toMutableSet()
        val paused = getPausedPackages(context).toMutableSet()
        blocked.remove(packageName)
        paused.remove(packageName)

        when (targetMode) {
            APP_MODE_PAUSE -> paused.add(packageName)
            APP_MODE_BLOCKED -> blocked.add(packageName)
        }

        prefs(context)
                .edit()
                .putStringSet(KEY_BLOCKED_PACKAGES, blocked)
                .putStringSet(KEY_PAUSED_PACKAGES, paused)
                .apply()
        FocusAccessibilityService.requestScopeAndWindowRefresh(context)
    }

    fun grantTemporaryPass(packageName: String, durationMs: Long = 5 * 60_000L) {
        temporaryPasses[packageName] = SystemClock.elapsedRealtime() + durationMs
    }

    fun hasActivePass(packageName: String): Boolean {
        val expiry = temporaryPasses[packageName] ?: return false
        if (SystemClock.elapsedRealtime() < expiry) return true
        temporaryPasses.remove(packageName)
        return false
    }

    // --- Custom Domain Rules ---

    fun getCustomBlockedDomains(context: Context): Set<String> =
            prefs(context).getStringSet(KEY_BLOCKED_DOMAINS, emptySet())?.toSet() ?: emptySet()

    fun addBlockedDomain(context: Context, rawDomain: String) {
        val clean =
                rawDomain
                        .trim()
                        .lowercase()
                        .removePrefix("https://")
                        .removePrefix("http://")
                        .removePrefix("www.")
                        .substringBefore("/")
                        .trimEnd('.')
        if (clean.isBlank() || (!clean.contains(".") && !clean.contains("*"))) return

        val current = getCustomBlockedDomains(context).toMutableSet()
        current.add(clean)
        prefs(context).edit().putStringSet(KEY_BLOCKED_DOMAINS, current).apply()
    }

    fun removeBlockedDomain(context: Context, domain: String) {
        if (isProtectionLocked(context)) return
        val current = getCustomBlockedDomains(context).toMutableSet()
        current.remove(domain)
        prefs(context).edit().putStringSet(KEY_BLOCKED_DOMAINS, current).apply()
    }

    // --- Daily Study Window ---

    fun isScheduleEnabled(context: Context): Boolean =
            prefs(context).getBoolean(KEY_SCHEDULE_ENABLED, false)

    fun setScheduleEnabled(context: Context, enabled: Boolean) {
        if (!enabled && isProtectionLocked(context)) return
        prefs(context).edit().putBoolean(KEY_SCHEDULE_ENABLED, enabled).apply()
        StudentPlannerStore.syncPrimaryLegacySlot(context)
        ScheduleCoordinator.reschedule(context)
        FocusAccessibilityService.requestScopeAndWindowRefresh(context)
    }

    fun getScheduleStartMinutes(context: Context): Int =
            prefs(context).getInt(KEY_SCHEDULE_START_MIN, 6 * 60) // Default 06:00

    fun getScheduleEndMinutes(context: Context): Int =
            prefs(context).getInt(KEY_SCHEDULE_END_MIN, 22 * 60) // Default 22:00

    fun setScheduleTimeMinutes(context: Context, isStart: Boolean, minutes: Int) {
        if (isProtectionLocked(context)) return
        val key = if (isStart) KEY_SCHEDULE_START_MIN else KEY_SCHEDULE_END_MIN
        prefs(context).edit().putInt(key, minutes.coerceIn(0, 1439)).apply()
        StudentPlannerStore.syncPrimaryLegacySlot(context)
        ScheduleCoordinator.reschedule(context)
    }

    /** Apps selected for the Daily Auto-Lock Window, independent of global app modes. */
    fun getScheduledPackages(context: Context): Set<String> =
            prefs(context).getStringSet(KEY_SCHEDULED_PACKAGES, emptySet())?.toSet() ?: emptySet()

    fun setScheduledPackages(context: Context, packages: Set<String>) {
        val current = getScheduledPackages(context)
        val finalPackages =
                if (isStudyWindowCurrentlyActive(context) ||
                                isStrictLockActive(context) ||
                                isPomodoroLockCurrentlyActive(context)
                ) {
                    // Keep selected apps in place while the schedule or another protection lock
                    // is active.
                    current + packages
                } else {
                    packages.toSet()
                }
        prefs(context).edit().putStringSet(KEY_SCHEDULED_PACKAGES, finalPackages).apply()
        StudentPlannerStore.syncPrimaryLegacySlot(context)
        ScheduleCoordinator.reschedule(context)
        FocusAccessibilityService.requestScopeAndWindowRefresh(context)
    }

    fun adjustScheduleMinutes(context: Context, isStart: Boolean, deltaMinutes: Int) {
        if (isProtectionLocked(context)) return
        val key = if (isStart) KEY_SCHEDULE_START_MIN else KEY_SCHEDULE_END_MIN
        val current = prefs(context).getInt(key, if (isStart) 360 else 1320)
        val updated = ((current + deltaMinutes) % 1440 + 1440) % 1440
        prefs(context).edit().putInt(key, updated).apply()
        StudentPlannerStore.syncPrimaryLegacySlot(context)
        ScheduleCoordinator.reschedule(context)
    }

    fun claimScheduleBoundary(context: Context, token: String): Boolean =
            synchronized(boundaryTokenLock) {
                if (token.isBlank()) return@synchronized false
                val p = prefs(context)
                if (p.getString(KEY_LAST_SCHEDULE_BOUNDARY_TOKEN, null) == token)
                        return@synchronized false
                p.edit().putString(KEY_LAST_SCHEDULE_BOUNDARY_TOKEN, token).commit()
            }

    fun claimAppBlockNotification(
            context: Context,
            packageName: String,
            cooldownMs: Long = 5 * 60_000L
    ): Boolean =
            synchronized(notificationTokenLock) {
                val key = KEY_LAST_APP_BLOCK_NOTIFICATION_PREFIX + packageName
                val p = prefs(context)
                val now = SystemClock.elapsedRealtime().coerceAtLeast(1L)
                val previous = p.getLong(key, 0L)
                if (previous > 0L && now >= previous && now - previous < cooldownMs)
                        return@synchronized false
                p.edit().putLong(key, now).commit()
            }

    fun isStudyWindowCurrentlyActive(context: Context): Boolean {
        val legacyActive = if (isScheduleEnabled(context) && getScheduledPackages(context).isNotEmpty()) {
            val start = getScheduleStartMinutes(context)
            val end = getScheduleEndMinutes(context)
            val now = LocalTime.now()
            val nowMins = now.hour * 60 + now.minute
            when {
                start == end -> true
                start < end -> nowMins in start until end
                else -> nowMins >= start || nowMins < end
            }
        } else {
            false
        }
        if (legacyActive) return true
        val slots = StudentPlannerStore.getScheduleSlots(context)
        return ScheduleSlotEvaluator.isAnySlotCurrentlyActive(slots)
    }

    // --- Pomodoro Deep-Work Timer ---

    fun isPomodoroLockEnabled(context: Context): Boolean =
            prefs(context).getBoolean(KEY_POMO_LOCK_ENABLED, true)

    fun setPomodoroLockEnabled(context: Context, enabled: Boolean) {
        if (!enabled && isPomodoroLockCurrentlyActive(context)) return
        prefs(context).edit().putBoolean(KEY_POMO_LOCK_ENABLED, enabled).apply()
        mirrorRebootState(context)
    }

    fun getPomodoroPlannedMinutes(context: Context): Int =
            prefs(context).getInt(KEY_POMO_PLANNED_MINS, 25).coerceAtLeast(1)

    fun getPomodoroPhase(context: Context): Int =
            prefs(context).getInt(KEY_POMO_PHASE, POMO_PHASE_FOCUS)

    fun getPomodoroSubject(context: Context): String =
            prefs(context).getString(KEY_POMO_SUBJECT, "").orEmpty()

    fun startPomodoro(
            context: Context,
            minutes: Int,
            phase: Int = POMO_PHASE_FOCUS,
            subject: String = ""
    ) {
        val clampedMins = minutes.coerceAtLeast(1)
        val durationMs = clampedMins * 60_000L
        val endWall = System.currentTimeMillis() + durationMs
        synchronized(pomodoroLock) {
            val nowElapsed = SystemClock.elapsedRealtime()
            val endElapsed = nowElapsed + durationMs
            prefs(context)
                    .edit()
                    .putLong(KEY_POMO_START_ELAPSED_MS, nowElapsed)
                    .putLong(KEY_POMO_END_ELAPSED_MS, endElapsed)
                    .putLong(KEY_POMO_END_WALL_MS, endWall)
                    .putInt(KEY_POMO_PLANNED_MINS, clampedMins)
                    .putInt(KEY_POMO_PHASE, phase)
                    .putString(KEY_POMO_SUBJECT, subject.trim())
                    .commit()
        }
        mirrorRebootState(context)
        ScheduleCoordinator.schedulePomodoroBoundary(context, endWall)
        FocusAccessibilityService.requestActiveWindowReevaluation()
    }

    fun stopPomodoro(context: Context) {
        val stopped = synchronized(pomodoroLock) {
            if (isPomodoroLockCurrentlyActive(context)) return@synchronized false
            prefs(context)
                    .edit()
                    .putLong(KEY_POMO_END_ELAPSED_MS, 0L)
                    .putLong(KEY_POMO_END_WALL_MS, 0L)
                    .putLong(KEY_POMO_START_ELAPSED_MS, 0L)
                    .commit()
            true
        }
        if (stopped) {
            ScheduleCoordinator.cancelPomodoroBoundary(context)
            mirrorRebootState(context)
            FocusAccessibilityService.requestActiveWindowReevaluation()
        }
    }

    /** Returns remaining timer ms, completing and recording the session once if expired. */
    fun getPomodoroRemainingMs(context: Context): Long =
            synchronized(pomodoroLock) {
                val p = prefs(context)
                val endElapsed = p.getLong(KEY_POMO_END_ELAPSED_MS, 0L)
                val endWall = p.getLong(KEY_POMO_END_WALL_MS, 0L)
                if (endElapsed <= 0L && endWall <= 0L) return@synchronized 0L

                val startElapsed = p.getLong(KEY_POMO_START_ELAPSED_MS, 0L)
                val planned = p.getInt(KEY_POMO_PLANNED_MINS, 25).coerceAtLeast(1)
                val maxDurationMs = planned * 60_000L
                val nowElapsed = SystemClock.elapsedRealtime()

                val remaining = if (endElapsed > 0L && nowElapsed >= startElapsed) {
                    endElapsed - nowElapsed
                } else if (endWall > 0L) {
                    (endWall - System.currentTimeMillis()).coerceAtMost(maxDurationMs)
                } else {
                    0L
                }

                if (remaining <= 0L) {
                    val phase = p.getInt(KEY_POMO_PHASE, POMO_PHASE_FOCUS)
                    val subject = p.getString(KEY_POMO_SUBJECT, "").orEmpty()
                    if (phase == POMO_PHASE_FOCUS) {
                        recordCompletedSession(context, planned, subject)
                    }
                    p.edit()
                            .putLong(KEY_POMO_END_ELAPSED_MS, 0L)
                            .putLong(KEY_POMO_END_WALL_MS, 0L)
                            .putLong(KEY_POMO_START_ELAPSED_MS, 0L)
                            .commit()
                    mirrorRebootState(context)
                    return@synchronized 0L
                }
                mirrorRebootState(context)
                remaining
            }

    fun isPomodoroRunning(context: Context): Boolean = getPomodoroRemainingMs(context) > 0L

    fun isPomodoroLockCurrentlyActive(context: Context): Boolean =
            isPomodoroLockEnabled(context) && isPomodoroRunning(context)

    private fun recordCompletedSession(context: Context, minutes: Int, subject: String = "") {
        val p = prefs(context)
        val today = LocalDate.now().toString()
        val savedDate = p.getString(KEY_STATS_DATE, today)
        val prevMins = if (savedDate == today) p.getInt(KEY_TODAY_FOCUSED_MINS, 0) else 0
        val prevSessions = if (savedDate == today) p.getInt(KEY_TODAY_SESSIONS, 0) else 0

        p.edit()
                .putString(KEY_STATS_DATE, today)
                .putInt(KEY_TODAY_FOCUSED_MINS, prevMins + minutes)
                .putInt(KEY_TODAY_SESSIONS, prevSessions + 1)
                .apply()
        FocusStatsStore.recordFocusSession(context, minutes, subject)
    }

    fun getTodayFocusedMinutes(context: Context): Int {
        val p = prefs(context)
        val today = LocalDate.now().toString()
        return if (p.getString(KEY_STATS_DATE, today) == today) {
            p.getInt(KEY_TODAY_FOCUSED_MINS, 0)
        } else 0
    }

    fun getTodaySessions(context: Context): Int {
        val p = prefs(context)
        val today = LocalDate.now().toString()
        return if (p.getString(KEY_STATS_DATE, today) == today) {
            p.getInt(KEY_TODAY_SESSIONS, 0)
        } else 0
    }

    // --- Anti-Cheat Strict Lock & Cooldown State Machine ---

    fun engageStrictLock(context: Context, cooldownMinutes: Int) {
        synchronized(cooldownLock) {
                val durationMs = cooldownMinutes * 60_000L
                prefs(context)
                        .edit()
                        .putInt(KEY_LOCK_STATE, LOCK_ENGAGED)
                        .putLong(KEY_COOLDOWN_DURATION_MS, durationMs)
                        .putLong(KEY_UNLOCK_WALL_MS, 0L)
                        .putLong(KEY_UNLOCK_START_ELAPSED_MS, 0L)
                        .apply()
        }
        mirrorRebootState(context)
    }

    fun requestUnlock(context: Context) =
            synchronized(cooldownLock) {
                val p = prefs(context)
                if (p.getInt(KEY_LOCK_STATE, LOCK_UNLOCKED) != LOCK_ENGAGED) return@synchronized
                val durationMs = p.getLong(KEY_COOLDOWN_DURATION_MS, 60 * 60_000L)
                val nowWall = System.currentTimeMillis()
                val nowElapsed = SystemClock.elapsedRealtime()
                p.edit()
                        .putInt(KEY_LOCK_STATE, LOCK_COOLING_DOWN)
                        .putLong(KEY_UNLOCK_WALL_MS, nowWall + durationMs)
                        .putLong(KEY_COOLDOWN_LAST_REMAINING_MS, durationMs)
                        .putLong(KEY_UNLOCK_START_ELAPSED_MS, nowElapsed)
                        .putLong(KEY_CLOCK_BASELINE_WALL_MS, nowWall)
                        .putLong(KEY_CLOCK_BASELINE_ELAPSED_MS, nowElapsed)
                        .commit()
                mirrorRebootState(context)
            }

    fun cancelUnlockRequest(context: Context) =
            synchronized(cooldownLock) {
                val p = prefs(context)
                if (p.getInt(KEY_LOCK_STATE, LOCK_UNLOCKED) != LOCK_COOLING_DOWN)
                        return@synchronized
                p.edit()
                        .putInt(KEY_LOCK_STATE, LOCK_ENGAGED)
                        .putLong(KEY_UNLOCK_WALL_MS, 0L)
                        .putLong(KEY_COOLDOWN_LAST_REMAINING_MS, 0L)
                        .putLong(KEY_UNLOCK_START_ELAPSED_MS, 0L)
                        .putLong(KEY_CLOCK_BASELINE_WALL_MS, 0L)
                        .putLong(KEY_CLOCK_BASELINE_ELAPSED_MS, 0L)
                        .commit()
                mirrorRebootState(context)
            }

    fun onTimeTamperCheck(context: Context) =
            synchronized(cooldownLock) {
                val p = prefs(context)
                if (p.getInt(KEY_LOCK_STATE, LOCK_UNLOCKED) != LOCK_COOLING_DOWN) return@synchronized
                val baselineWall = p.getLong(KEY_CLOCK_BASELINE_WALL_MS, 0L)
                val baselineElapsed = p.getLong(KEY_CLOCK_BASELINE_ELAPSED_MS, 0L)
                val nowElapsed = SystemClock.elapsedRealtime()
                if (baselineWall <= 0L || nowElapsed < baselineElapsed) return@synchronized

                val expectedWall = baselineWall + (nowElapsed - baselineElapsed)
                val actualWall = System.currentTimeMillis()
                val jumpMs = actualWall - expectedWall
                if (jumpMs > 120_000L) {
                    // Compensate unlockWallMs when wall clock is pushed forward before a reboot.
                    val unlockWall = p.getLong(KEY_UNLOCK_WALL_MS, 0L)
                    p.edit()
                            .putLong(KEY_UNLOCK_WALL_MS, unlockWall + jumpMs)
                            .putLong(KEY_CLOCK_BASELINE_WALL_MS, actualWall)
                            .putLong(KEY_CLOCK_BASELINE_ELAPSED_MS, nowElapsed)
                            .commit()
                    mirrorRebootState(context)
                }
            }

    fun onDeviceReboot(context: Context, useDeviceProtectedStorage: Boolean = false) {
        val p = if (useDeviceProtectedStorage) {
            deviceProtectedPrefs(context)
        } else {
            prefs(context)
        }
        synchronized(cooldownLock) {
            if (p.getInt(KEY_LOCK_STATE, LOCK_UNLOCKED) == LOCK_COOLING_DOWN) {
                val durationMs = p.getLong(KEY_COOLDOWN_DURATION_MS, 0L)
                val wallRemaining =
                        (p.getLong(KEY_UNLOCK_WALL_MS, 0L) - System.currentTimeMillis())
                                .coerceIn(0L, durationMs)
                val remaining = maxOf(
                        wallRemaining,
                        p.getLong(KEY_COOLDOWN_LAST_REMAINING_MS, 0L).coerceIn(0L, durationMs)
                )
                val nowWall = System.currentTimeMillis()
                val nowElapsed = SystemClock.elapsedRealtime()
                p.edit()
                        .putLong(KEY_COOLDOWN_DURATION_MS, remaining)
                        .putLong(KEY_COOLDOWN_LAST_REMAINING_MS, remaining)
                        .putLong(KEY_UNLOCK_WALL_MS, nowWall + remaining)
                        .putLong(KEY_UNLOCK_START_ELAPSED_MS, nowElapsed)
                        .putLong(KEY_CLOCK_BASELINE_WALL_MS, nowWall)
                        .putLong(KEY_CLOCK_BASELINE_ELAPSED_MS, nowElapsed)
                        .commit()
            }
        }
        var activePomoEndWall = 0L
        synchronized(pomodoroLock) {
            val endWall = p.getLong(KEY_POMO_END_WALL_MS, 0L)
            val plannedMs = p.getInt(KEY_POMO_PLANNED_MINS, 25).coerceAtLeast(1) * 60_000L
            val lockEnabled = p.getBoolean(KEY_POMO_LOCK_ENABLED, true)
            if (endWall > 0L && lockEnabled) {
                val remaining = (endWall - System.currentTimeMillis()).coerceIn(0L, plannedMs)
                if (remaining > 0L) {
                    val nowElapsed = SystemClock.elapsedRealtime()
                    p.edit()
                            .putLong(KEY_POMO_START_ELAPSED_MS, nowElapsed)
                            .putLong(KEY_POMO_END_ELAPSED_MS, nowElapsed + remaining)
                            .commit()
                    activePomoEndWall = endWall
                } else {
                    if (useDeviceProtectedStorage) {
                        activePomoEndWall = endWall
                    } else if (p.getInt(KEY_POMO_PHASE, POMO_PHASE_FOCUS) == POMO_PHASE_FOCUS) {
                        recordCompletedSession(
                                context,
                                (plannedMs / 60_000L).toInt(),
                                p.getString(KEY_POMO_SUBJECT, "").orEmpty()
                        )
                    }
                    p.edit()
                            .putLong(KEY_POMO_END_ELAPSED_MS, 0L)
                            .putLong(KEY_POMO_END_WALL_MS, 0L)
                            .putLong(KEY_POMO_START_ELAPSED_MS, 0L)
                            .commit()
                }
            } else {
                p.edit()
                        .putLong(KEY_POMO_END_ELAPSED_MS, 0L)
                        .putLong(KEY_POMO_END_WALL_MS, 0L)
                        .putLong(KEY_POMO_START_ELAPSED_MS, 0L)
                        .commit()
            }
        }
        if (!useDeviceProtectedStorage) mirrorRebootState(context)
        if (activePomoEndWall > 0L) {
            ScheduleCoordinator.schedulePomodoroBoundary(context, activePomoEndWall)
        }
    }

    fun getRemainingCooldownMs(context: Context): Long =
            synchronized(cooldownLock) {
                val p = prefs(context)
                if (p.getInt(KEY_LOCK_STATE, LOCK_UNLOCKED) != LOCK_COOLING_DOWN)
                        return@synchronized 0L

                onTimeTamperCheck(context)

                val durationMs = p.getLong(KEY_COOLDOWN_DURATION_MS, 0L)
                val unlockWallMs = p.getLong(KEY_UNLOCK_WALL_MS, 0L)
                val startElapsedMs = p.getLong(KEY_UNLOCK_START_ELAPSED_MS, 0L)

                val wallRemaining = (unlockWallMs - System.currentTimeMillis()).coerceAtLeast(0L)
                val nowElapsed = SystemClock.elapsedRealtime()
                val monotonicRemaining =
                        if (nowElapsed >= startElapsedMs) {
                            (durationMs - (nowElapsed - startElapsedMs)).coerceAtLeast(0L)
                        } else {
                            wallRemaining
                        }

                val remaining = maxOf(wallRemaining, monotonicRemaining)
                if (remaining <= 0L) {
                    p.edit()
                            .putInt(KEY_LOCK_STATE, LOCK_UNLOCKED)
                            .putLong(KEY_UNLOCK_WALL_MS, 0L)
                            .putLong(KEY_COOLDOWN_LAST_REMAINING_MS, 0L)
                            .putLong(KEY_UNLOCK_START_ELAPSED_MS, 0L)
                            .putLong(KEY_CLOCK_BASELINE_WALL_MS, 0L)
                            .putLong(KEY_CLOCK_BASELINE_ELAPSED_MS, 0L)
                            .commit()
                    mirrorRebootState(context)
                    return@synchronized 0L
                }
                p.edit().putLong(KEY_COOLDOWN_LAST_REMAINING_MS, remaining).apply()
                mirrorRebootState(context)
                remaining
            }

    private fun deviceProtectedPrefs(context: Context) =
            context.createDeviceProtectedStorageContext()
                    .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    private fun mirrorRebootState(context: Context) {
        val source = prefs(context)
        val editor = deviceProtectedPrefs(context).edit()
        listOf(
                KEY_LOCK_STATE,
                KEY_COOLDOWN_DURATION_MS,
                KEY_COOLDOWN_LAST_REMAINING_MS,
                KEY_UNLOCK_WALL_MS,
                KEY_UNLOCK_START_ELAPSED_MS,
                KEY_CLOCK_BASELINE_WALL_MS,
                KEY_CLOCK_BASELINE_ELAPSED_MS,
                KEY_POMO_END_ELAPSED_MS,
                KEY_POMO_START_ELAPSED_MS,
                KEY_POMO_END_WALL_MS,
                KEY_POMO_PLANNED_MINS,
                KEY_POMO_PHASE,
                KEY_POMO_SUBJECT,
                KEY_POMO_LOCK_ENABLED
        ).forEach { key ->
            when (source.all[key]) {
                is Boolean -> editor.putBoolean(key, source.getBoolean(key, false))
                is Int -> editor.putInt(key, source.getInt(key, 0))
                is Long -> editor.putLong(key, source.getLong(key, 0L))
                is String -> editor.putString(key, source.getString(key, null))
            }
        }
        editor.apply()
    }

    fun getLockState(context: Context): Int =
            synchronized(cooldownLock) {
                getRemainingCooldownMs(context)
                prefs(context).getInt(KEY_LOCK_STATE, LOCK_UNLOCKED)
            }

    fun isStrictLockActive(context: Context): Boolean = getLockState(context) != LOCK_UNLOCKED

    fun isProtectionLocked(context: Context): Boolean =
            isStrictLockActive(context) ||
                    isStudyWindowCurrentlyActive(context) ||
                    isPomodoroLockCurrentlyActive(context)

    // --- Comic Focus Nudges & Usage Tracking ---

    fun isComicNudgesEnabled(context: Context): Boolean =
            prefs(context).getBoolean(KEY_COMIC_NUDGES_ENABLED, true)

    fun setComicNudgesEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_COMIC_NUDGES_ENABLED, enabled).apply()
    }

    fun addDistractionUsageMs(context: Context, deltaMs: Long): Long {
        val p = prefs(context)
        val today = LocalDate.now().toString()
        val savedDate = p.getString(KEY_SCREEN_USAGE_DATE, today)
        val currentTotal = if (savedDate == today) p.getLong(KEY_TODAY_USAGE_MS, 0L) else 0L
        val updated = currentTotal + deltaMs
        p.edit()
                .putString(KEY_SCREEN_USAGE_DATE, today)
                .putLong(KEY_TODAY_USAGE_MS, updated)
                .apply()
        return updated
    }

    fun canSendComicNudgeNow(context: Context, minCooldownMs: Long = 20 * 60_000L): Boolean {
        val p = prefs(context)
        val last = p.getLong(KEY_LAST_NUDGE_ELAPSED_MS, 0L)
        val now = SystemClock.elapsedRealtime()
        if (last > 0L && now >= last && (now - last) < minCooldownMs) return false
        p.edit().putLong(KEY_LAST_NUDGE_ELAPSED_MS, now).apply()
        return true
    }

    fun getConfiguredCooldownMinutes(context: Context): Int =
            (prefs(context).getLong(KEY_COOLDOWN_DURATION_MS, 60 * 60_000L) / 60_000L).toInt()

    // --- OEM Auto-Start Setup Acknowledgment ---

    fun isAutoStartAcknowledged(context: Context): Boolean =
            prefs(context).getBoolean(KEY_AUTO_START_ACK, false)

    fun setAutoStartAcknowledged(context: Context, acknowledged: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_START_ACK, acknowledged).apply()
    }

    // --- Onboarding, Permission Prompts & Anti-Tamper Scope ---

    fun isOnboardingCompleted(context: Context): Boolean =
            prefs(context).getBoolean(KEY_ONBOARDING_COMPLETED, false)

    fun setOnboardingCompleted(context: Context, completed: Boolean) {
        prefs(context).edit().putBoolean(KEY_ONBOARDING_COMPLETED, completed).apply()
    }

    fun wasNotificationPermissionAsked(context: Context): Boolean =
            prefs(context).getBoolean(KEY_NOTIF_PERMISSION_ASKED, false)

    fun markNotificationPermissionAsked(context: Context) {
        prefs(context).edit().putBoolean(KEY_NOTIF_PERMISSION_ASKED, true).apply()
    }

    /** Anti-tamper enforcement is unavailable whenever the master protection switch is off. */
    fun isTamperProtectionActive(context: Context): Boolean =
            isOnboardingCompleted(context) && isMasterActive(context)

    // --- Banking / Travel Pause & Hybrid Usage-Access Fallback ---

    fun isHybridFallbackEnabled(context: Context): Boolean =
            prefs(context).getBoolean(KEY_HYBRID_FALLBACK_ENABLED, true)

    fun setHybridFallbackEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_HYBRID_FALLBACK_ENABLED, enabled).apply()
        HybridGuardService.syncWithState(context)
    }

    fun startBankingPause(context: Context, minutes: Int): Boolean {
        val allowDuringStrict = PersonalizationPrefs.load(context).allowBankingPauseDuringStrictLock
        if (isStrictLockActive(context) && !allowDuringStrict) return false
        val endWall = System.currentTimeMillis() + minutes.coerceIn(5, 60) * 60_000L
        prefs(context).edit().putLong(KEY_BANKING_PAUSE_END_WALL_MS, endWall).commit()
        ScheduleCoordinator.scheduleBankingPauseExpiry(context, endWall)
        FocusAccessibilityService.pauseForBanking()
        HybridGuardService.syncWithState(context)
        return true
    }

    fun clearBankingPause(context: Context) {
        prefs(context).edit().putLong(KEY_BANKING_PAUSE_END_WALL_MS, 0L).commit()
        ScheduleCoordinator.cancelBankingPauseExpiry(context)
        HybridGuardService.syncWithState(context)
    }

    fun getRemainingBankingPauseMs(context: Context): Long {
        val endWall = prefs(context).getLong(KEY_BANKING_PAUSE_END_WALL_MS, 0L)
        if (endWall <= 0L) return 0L
        val remaining = endWall - System.currentTimeMillis()
        if (remaining <= 0L) {
            prefs(context).edit().putLong(KEY_BANKING_PAUSE_END_WALL_MS, 0L).commit()
            return 0L
        }
        return remaining
    }

    fun isBankingPauseActive(context: Context): Boolean = getRemainingBankingPauseMs(context) > 0L
}
