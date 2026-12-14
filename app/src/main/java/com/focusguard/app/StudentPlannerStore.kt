package com.focusguard.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID

data class PomodoroCycleConfig(
    val workMinutes: Int = 50,
    val breakMinutes: Int = 10,
    val autoStartBreak: Boolean = false
)

data class ExamCountdown(
    val id: String,
    val title: String,
    val targetEpochDay: Long
) {
    fun daysRemaining(today: LocalDate = LocalDate.now()): Long =
        ChronoUnit.DAYS.between(today, LocalDate.ofEpochDay(targetEpochDay))
}

object StudentPlannerStore {
    private const val PREF_NAME = "focus_guard_student_planner"
    private const val KEY_SUBJECTS = "study_subjects_json"
    private const val KEY_SELECTED_SUBJECT = "selected_subject"
    private const val KEY_POMO_CYCLE = "pomo_cycle_json"
    private const val KEY_EXAMS = "exam_countdowns_json"
    private const val KEY_SLOTS = "schedule_slots_json"
    private const val KEY_SLOTS_MIGRATED = "schedule_slots_migrated"

    val defaultSubjects = listOf("General Study", "Math", "Science", "Coding", "Reading", "Revision")
    private val lock = Any()

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    // --- Study Subjects ---

    fun getSubjects(context: Context): List<String> = synchronized(lock) {
        val raw = prefs(context).getString(KEY_SUBJECTS, null) ?: return@synchronized defaultSubjects
        runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf(String::isNotBlank) }
                .ifEmpty { defaultSubjects }
        }.getOrDefault(defaultSubjects)
    }

    fun addSubject(context: Context, name: String): List<String> = synchronized(lock) {
        val clean = name.trim().take(28)
        if (clean.isBlank()) return@synchronized getSubjects(context)
        val list = getSubjects(context).toMutableList()
        if (list.none { it.equals(clean, ignoreCase = true) }) {
            list.add(clean)
            prefs(context).edit().putString(KEY_SUBJECTS, JSONArray(list).toString()).apply()
        }
        list
    }

    fun getSelectedSubject(context: Context): String =
        prefs(context).getString(KEY_SELECTED_SUBJECT, "General Study").orEmpty().ifBlank { "General Study" }

    fun setSelectedSubject(context: Context, subject: String) {
        prefs(context).edit().putString(KEY_SELECTED_SUBJECT, subject.trim().take(28)).apply()
    }

    // --- Pomodoro Cycle Config ---

    fun getPomodoroCycle(context: Context): PomodoroCycleConfig {
        val raw = prefs(context).getString(KEY_POMO_CYCLE, null) ?: return PomodoroCycleConfig()
        return runCatching {
            val obj = JSONObject(raw)
            PomodoroCycleConfig(
                workMinutes = obj.optInt("work", 50).coerceIn(5, 180),
                breakMinutes = obj.optInt("brk", 10).coerceIn(0, 45),
                autoStartBreak = obj.optBoolean("auto", false)
            )
        }.getOrDefault(PomodoroCycleConfig())
    }

    fun savePomodoroCycle(context: Context, config: PomodoroCycleConfig) {
        val obj = JSONObject().apply {
            put("work", config.workMinutes.coerceIn(5, 180))
            put("brk", config.breakMinutes.coerceIn(0, 45))
            put("auto", config.autoStartBreak)
        }
        prefs(context).edit().putString(KEY_POMO_CYCLE, obj.toString()).apply()
    }

    // --- Exam & Deadline Countdowns ---

    fun getExams(context: Context): List<ExamCountdown> = synchronized(lock) {
        val raw = prefs(context).getString(KEY_EXAMS, null) ?: return@synchronized emptyList()
        runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val id = o.optString("id")
                val title = o.optString("title")
                val epochDay = o.optLong("day", -1L)
                if (id.isBlank() || title.isBlank() || epochDay < 0L) null
                else ExamCountdown(id, title, epochDay)
            }.sortedBy { it.targetEpochDay }
        }.getOrDefault(emptyList())
    }

    fun addExam(context: Context, title: String, targetDate: LocalDate): List<ExamCountdown> = synchronized(lock) {
        val clean = title.trim().take(40)
        if (clean.isBlank()) return@synchronized getExams(context)
        val updated = (getExams(context) + ExamCountdown(UUID.randomUUID().toString(), clean, targetDate.toEpochDay()))
            .sortedBy { it.targetEpochDay }
        saveExamsLocked(context, updated)
        updated
    }

    fun removeExam(context: Context, examId: String): List<ExamCountdown> = synchronized(lock) {
        val updated = getExams(context).filterNot { it.id == examId }
        saveExamsLocked(context, updated)
        updated
    }

    fun nearestUpcomingExam(context: Context, today: LocalDate = LocalDate.now()): ExamCountdown? =
        getExams(context).firstOrNull { it.daysRemaining(today) >= 0L }

    private fun saveExamsLocked(context: Context, exams: List<ExamCountdown>) {
        val arr = JSONArray()
        exams.forEach { exam ->
            arr.put(JSONObject().apply {
                put("id", exam.id)
                put("title", exam.title)
                put("day", exam.targetEpochDay)
            })
        }
        prefs(context).edit().putString(KEY_EXAMS, arr.toString()).commit()
    }

    // --- Multi-Slot & Weekday-Aware Daily Study Schedules ---

    fun getScheduleSlots(context: Context): List<StudyScheduleSlot> = synchronized(lock) {
        val p = prefs(context)
        if (!p.getBoolean(KEY_SLOTS_MIGRATED, false)) {
            val legacySlot = StudyScheduleSlot(
                id = "primary",
                label = "Primary Study Hours",
                enabled = FocusPrefs.isScheduleEnabled(context),
                startMinute = FocusPrefs.getScheduleStartMinutes(context),
                endMinute = FocusPrefs.getScheduleEndMinutes(context),
                daysOfWeekMask = StudyScheduleSlot.ALL_DAYS_MASK,
                packages = FocusPrefs.getScheduledPackages(context)
            )
            val initial = listOf(legacySlot)
            saveSlotsLocked(context, initial, markMigrated = true)
            return@synchronized initial
        }

        val raw = p.getString(KEY_SLOTS, null) ?: return@synchronized emptyList()
        runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val pkgsArr = o.optJSONArray("pkgs") ?: JSONArray()
                val pkgs = (0 until pkgsArr.length()).mapNotNull {
                    pkgsArr.optString(it).takeIf(String::isNotBlank)
                }.toSet()
                StudyScheduleSlot(
                    id = o.optString("id", "slot_$i"),
                    label = o.optString("label", "Study Block").ifBlank { "Study Block" },
                    enabled = o.optBoolean("enabled", false),
                    startMinute = o.optInt("start", 360).coerceIn(0, 1439),
                    endMinute = o.optInt("end", 1320).coerceIn(0, 1439),
                    daysOfWeekMask = o.optInt("days", StudyScheduleSlot.ALL_DAYS_MASK),
                    packages = pkgs
                )
            }
        }.getOrDefault(emptyList())
    }

    fun syncPrimaryLegacySlot(context: Context) = synchronized(lock) {
        val slots = getScheduleSlots(context).toMutableList()
        val updatedPrimary = StudyScheduleSlot(
            id = "primary",
            label = slots.firstOrNull { it.id == "primary" }?.label ?: "Primary Study Hours",
            enabled = FocusPrefs.isScheduleEnabled(context),
            startMinute = FocusPrefs.getScheduleStartMinutes(context),
            endMinute = FocusPrefs.getScheduleEndMinutes(context),
            daysOfWeekMask = slots.firstOrNull { it.id == "primary" }?.daysOfWeekMask
                ?: StudyScheduleSlot.ALL_DAYS_MASK,
            packages = FocusPrefs.getScheduledPackages(context)
        )
        val idx = slots.indexOfFirst { it.id == "primary" }
        if (idx >= 0) slots[idx] = updatedPrimary else slots.add(0, updatedPrimary)
        saveSlotsLocked(context, slots, markMigrated = true)
    }

    fun upsertSlot(context: Context, slot: StudyScheduleSlot): List<StudyScheduleSlot> = synchronized(lock) {
        val slots = getScheduleSlots(context).toMutableList()
        val idx = slots.indexOfFirst { it.id == slot.id }
        val isLocked = FocusPrefs.isProtectionLocked(context)
        val safeSlot = if (idx >= 0 && isLocked) {
            val existing = slots[idx]
            existing.copy(
                label = slot.label,
                enabled = existing.enabled || slot.enabled,
                packages = existing.packages + slot.packages
            )
        } else {
            slot
        }
        if (idx >= 0) slots[idx] = safeSlot else slots.add(safeSlot)
        saveSlotsLocked(context, slots, markMigrated = true)
        ScheduleCoordinator.reschedule(context)
        FocusAccessibilityService.requestScopeAndWindowRefresh(context)
        slots
    }

    fun removeSlot(context: Context, slotId: String): List<StudyScheduleSlot> = synchronized(lock) {
        if (slotId == "primary" || FocusPrefs.isProtectionLocked(context)) {
            return@synchronized getScheduleSlots(context)
        }
        val updated = getScheduleSlots(context).filterNot { it.id == slotId }
        saveSlotsLocked(context, updated, markMigrated = true)
        ScheduleCoordinator.reschedule(context)
        FocusAccessibilityService.requestScopeAndWindowRefresh(context)
        updated
    }

    private fun saveSlotsLocked(
        context: Context,
        slots: List<StudyScheduleSlot>,
        markMigrated: Boolean
    ) {
        val arr = JSONArray()
        slots.forEach { slot ->
            arr.put(JSONObject().apply {
                put("id", slot.id)
                put("label", slot.label)
                put("enabled", slot.enabled)
                put("start", slot.startMinute)
                put("end", slot.endMinute)
                put("days", slot.daysOfWeekMask)
                put("pkgs", JSONArray(slot.packages.toList()))
            })
        }
        prefs(context).edit()
            .putString(KEY_SLOTS, arr.toString())
            .putBoolean(KEY_SLOTS_MIGRATED, markMigrated)
            .commit()
    }
}
