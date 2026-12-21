package com.focusguard.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Read-only bridge. An invalid section aborts migration before the first database write. */
object LegacyImport {
    private fun JSONArray.strings() = List(length()) { getString(it) }
    private fun JSONObject.ints(key: String) = if (!has(key)) emptyMap() else getJSONObject(key).let { o ->
        o.keys().asSequence().associateWith { o.getInt(it) }
    }

    fun load(context: Context, now: Now): FocusState {
        fun preferences(name: String) = context.getSharedPreferences("focus_guard_$name", Context.MODE_PRIVATE)
        val core = preferences("prefs")
        val profile = preferences("personalization")
        val planner = preferences("student_planner")
        val history = preferences("stats")
        fun packages(key: String) = core.getStringSet(key, emptySet()).orEmpty().toSet()
        val modes = packages("paused_packages").associateWith { LockAction.PAUSE } +
            packages("blocked_packages").associateWith { LockAction.BLOCK }
        val primary = StudyScheduleSlot("primary", "Study hours", core.getBoolean("schedule_enabled", false),
            core.getInt("schedule_start_min", 360), core.getInt("schedule_end_min", 1320),
            StudyScheduleSlot.ALL_DAYS_MASK, packages("scheduled_packages"))
        val slots = if (planner.getBoolean("schedule_slots_migrated", false)) {
            val list = JSONArray(requireNotNull(planner.getString("schedule_slots_json", null)))
            List(list.length()) { index ->
                val item = list.getJSONObject(index)
                StudyScheduleSlot(item.getString("id"), item.getString("label"), item.getBoolean("enabled"),
                    item.getInt("start"), item.getInt("end"), item.getInt("days"), item.getJSONArray("pkgs").strings().toSet())
            }
        } else if (core.contains("schedule_enabled") || core.contains("scheduled_packages") ||
            core.contains("schedule_start_min") || core.contains("schedule_end_min")) listOf(primary) else emptyList()
        val cycle = JSONObject(planner.getString("pomo_cycle_json", "{}")!!)
        val exams = JSONArray(planner.getString("exam_countdowns_json", "[]")!!)
        val person = UserPersonalization(
            displayName = profile.getString("display_name", "").orEmpty(),
            profileType = FocusProfileType.valueOf(profile.getString("profile_type", "COLLEGE")!!),
            dailyGoalMinutes = profile.getInt("daily_goal_minutes", 120).coerceIn(15,720),
            personalMotto = profile.getString("personal_motto", "").orEmpty(),
            coachingTone = CoachingTone.valueOf(profile.getString("coaching_tone", "HINGLISH_FUN")!!),
            studyToolboxPackages = profile.getStringSet("study_toolbox_packages", emptySet()).orEmpty().toSet(),
            dailyDigestEnabled = profile.getBoolean("daily_digest_enabled", true),
            allowBankingPauseDuringStrictLock = profile.getBoolean("banking_pause_during_strict", false)
        )
        val config = SettingsData(
            profile = person, master = core.getBoolean("master_active", true),
            feeds = core.getBoolean("block_shorts", true), web = core.getBoolean("vpn_enabled", false),
            browserAdult = !core.contains("onboarding_completed") || core.getBoolean("vpn_enabled", false),
            modes = modes, domains = packages("blocked_domains"), windows = slots,
            subjects = planner.getString("study_subjects_json", null)?.let { JSONArray(it).strings() } ?: SettingsData().subjects,
            subject = planner.getString("selected_subject", "General Study")!!,
            exams = List(exams.length()) { i ->
                val e = exams.getJSONObject(i)
                ExamCountdown(e.getString("id"), e.getString("title"), e.getLong("day"))
            },
            work = cycle.optInt("work",25), rest = cycle.optInt("brk",5), autoBreak = cycle.optBoolean("auto"),
            lockWork = core.getBoolean("pomo_lock_enabled",true), nudges = core.getBoolean("comic_nudges_enabled", true),
            cooldown = (core.getLong("cooldown_duration_ms",3600000L) / 60000).toInt().coerceIn(1,10080)
        )
        val days = history.all.filterKeys { it.startsWith("day_") }.map { (key, raw) ->
            val data = JSONObject(raw as String)
            val apps = data.optJSONObject("apps") ?: JSONObject()
            LocalDate.parse(key.removePrefix("day_")).toString() to Day(
                focused = data.getInt("focusedMins"), sessions = data.getInt("sessions"),
                subjects = data.ints("subjects"), previousAttempts = data.optInt("blocks"),
                exits = data.optInt("shorts"), dns = data.optInt("dns"),
                previousDistraction = data.optLong("distractionMs"),
                screen = apps.keys().asSequence().associateWith { apps.getLong(it) }
            )
        }.toMap().toMutableMap()
        core.getString("stats_date", null)?.let {
            val date = LocalDate.parse(it).toString()
            days.putIfAbsent(date, Day(core.getInt("today_focused_mins",0), core.getInt("today_sessions",0)))
        }

        core.getString("screen_usage_date", null)?.let {
            val date = LocalDate.parse(it).toString()
            val day = days[date] ?: Day()
            days[date] = day.copy(previousDistraction = maxOf(day.previousDistraction,core.getLong("today_usage_ms",0)))
        }

        val strict = core.getInt("lock_state", 0)
        val cooldown = if (strict == 2) {
            val last = core.getLong("cooldown_last_remaining_ms", 0).coerceIn(0,604800000L)
            val start = core.getLong("unlock_start_elapsed_ms", 0)
            val left = if (start in 1..now.elapsed) minOf(last, core.getLong("cooldown_duration_ms",0) - (now.elapsed-start)) else last
            Deadline(now.boot, now.elapsed, now.wall, left.coerceAtLeast(0))
        } else null
        val end = core.getLong("pomo_end_wall_ms",0)
        val session = if (end > 0) {
            val minutes = core.getInt("pomo_planned_mins",25).coerceIn(1,180)
            val rest = core.getInt("pomo_phase",0) == 1
            val timer = Deadline(-1,0,end - minutes * 60_000L, minutes * 60_000L)
            Session(timer, minutes, core.getString("pomo_subject","").orEmpty().ifBlank { "General Study" }, "", rest, !rest && config.lockWork)
        } else null
        val banking = (core.getLong("banking_pause_end_wall_ms",0) - now.wall).takeIf { it in 1..3600000L }
        return FocusState(config, RuntimeData(ready = core.getBoolean("onboarding_completed",false),
            strict = strict in 1..2, unlocking = cooldown, session = session,
            banking = banking?.let { Deadline(now.boot,now.elapsed,now.wall,it) },
            askedAlerts = core.getBoolean("notif_permission_asked",false)), days).reconcile(now)
    }
}
