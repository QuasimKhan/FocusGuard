package com.focusguard.app

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

import java.time.ZoneId

@kotlinx.serialization.Serializable
data class StudyScheduleSlot(
    val id: String,
    val label: String,
    val enabled: Boolean,
    val startMinute: Int,
    val endMinute: Int,
    val daysOfWeekMask: Int = ALL_DAYS_MASK,
    val packages: Set<String> = emptySet()
) {
    fun isDayEnabled(dayOfWeek: DayOfWeek): Boolean {
        val bit = 1 shl (dayOfWeek.value - 1) // Monday = 1 -> bit 0 .. Sunday = 7 -> bit 6
        return (daysOfWeekMask and bit) != 0
    }

    companion object {
        const val ALL_DAYS_MASK = 0b1111111 // 127
        const val WEEKDAYS_MASK = 0b0011111 // Mon-Fri = 31
        const val WEEKENDS_MASK = 0b1100000 // Sat-Sun = 96
    }
}

data class SlotEvaluationResult(
    val active: Boolean,
    val activeSlotLabel: String? = null,
    val endsAt: Instant? = null
)

/** Snapshot of the launchable packages and essential roles at the last successful refresh. */
data class ScheduleEligibility(
    val installed: Set<String>? = null,
    val exempt: Set<String> = emptySet(),
    val uncertain: Boolean = false
) {
    fun refreshed(packages: Set<String>?, roles: Set<String>, rolesKnown: Boolean = true) =
        ScheduleEligibility(packages ?: installed ?: emptySet(), roles, !rolesKnown || packages == null)

    fun effective(slots: List<StudyScheduleSlot>): List<StudyScheduleSlot> = slots.mapNotNull { slot ->
        if (!slot.enabled || slot.daysOfWeekMask == 0) return@mapNotNull null
        val allowed = slot.packages.filterTo(mutableSetOf()) { it !in exempt && (installed == null || it in installed) }
        when {
            allowed.isEmpty() -> null
            allowed == slot.packages -> slot
            else -> slot.copy(packages = allowed)
        }
    }
}

object ScheduleSlotEvaluator {
    fun active(slot: StudyScheduleSlot, now: LocalDateTime) = slot.enabled && slot.packages.isNotEmpty() &&
        isSlotActiveAt(slot, now.toLocalDate(), now.hour * 60 + now.minute)


    fun evaluatePackage(
        packageName: String,
        slots: List<StudyScheduleSlot>,
        now: LocalDateTime,
        zone: ZoneId = ZoneId.systemDefault(),
        nowInstant: Instant? = null
    ): SlotEvaluationResult {
        val currentMinute = now.hour * 60 + now.minute
        val instant = nowInstant ?: now.atZone(zone).toInstant()
        val matchingActive = slots.filter { slot ->
            slot.enabled &&
                slot.packages.isNotEmpty() &&
                packageName in slot.packages &&
                isSlotActiveAt(slot, now.toLocalDate(), currentMinute)
        }
        if (matchingActive.isEmpty()) return SlotEvaluationResult(active = false)

        val relevant = slots.filter { it.enabled && packageName in it.packages }
        var cursor = instant
        val limit = instant.plusSeconds(9 * 86400L)
        var end: Instant? = null
        while (cursor < limit) {
            val boundary = nextGlobalBoundary(relevant, cursor, zone)?.at ?: break
            if (!isAnySlotCurrentlyActive(relevant, boundary.atZone(zone).toLocalDateTime())) {
                end = boundary
                break
            }
            cursor = boundary
        }
        return SlotEvaluationResult(true, matchingActive.first().label, end)
    }

    fun continuous(slots: List<StudyScheduleSlot>): Boolean {
        val enabled = slots.filter { it.enabled && it.packages.isNotEmpty() }
        val monday = LocalDate.of(2024, 1, 1)
        val edges = enabled.flatMap { listOf(0, it.startMinute, it.endMinute) }.distinct()
        return enabled.isNotEmpty() && (0..6).all { day ->
            edges.all { minute -> enabled.any { isSlotActiveAt(it, monday.plusDays(day.toLong()), minute) } }
        }
    }

    fun isAnySlotCurrentlyActive(
        slots: List<StudyScheduleSlot>,
        now: LocalDateTime = LocalDateTime.now()
    ): Boolean {
        return slots.any { active(it, now) }
    }

    fun nextGlobalBoundary(
        slots: List<StudyScheduleSlot>,
        now: Instant,
        zone: ZoneId
    ): ScheduleBoundary? {
        val enabledSlots = slots.filter { it.enabled && it.packages.isNotEmpty() }
        if (enabledSlots.isEmpty()) return null
        val candidates = enabledSlots.mapNotNull { slot -> nextBoundaryForSlot(slot, now, zone) }
        return candidates.minByOrNull { it.at }
    }

    private fun nextBoundaryForSlot(
        slot: StudyScheduleSlot,
        now: Instant,
        zone: ZoneId
    ): ScheduleBoundary? {
        val start = slot.startMinute.coerceIn(0, 1439)
        val end = slot.endMinute.coerceIn(0, 1439)
        val today = now.atZone(zone).toLocalDate()

        if (start == end) {
            if (slot.daysOfWeekMask == StudyScheduleSlot.ALL_DAYS_MASK) return null
            return (0L..7L).firstNotNullOfOrNull { offset ->
                val date = today.plusDays(offset)
                val boundaryAt = date.atStartOfDay(zone).toInstant()
                if (!boundaryAt.isAfter(now)) return@firstNotNullOfOrNull null
                val activeToday = slot.isDayEnabled(date.dayOfWeek)
                val activeYesterday = slot.isDayEnabled(date.minusDays(1).dayOfWeek)
                when {
                    !activeYesterday && activeToday -> ScheduleBoundary(
                        ScheduleBoundaryKind.START, date, 0, zone.id, boundaryAt
                    )
                    activeYesterday && !activeToday -> ScheduleBoundary(
                        ScheduleBoundaryKind.END, date, 0, zone.id, boundaryAt
                    )
                    else -> null
                }
            }
        }

        val crossesMidnight = start > end
        val candidates = mutableListOf<ScheduleBoundary>()
        for (offset in -1L..8L) {
            val date = today.plusDays(offset)
            if (!slot.isDayEnabled(date.dayOfWeek)) continue
            val endDate = if (crossesMidnight) date.plusDays(1) else date
            for ((day, minute, kind) in listOf(
                Triple(date, start, ScheduleBoundaryKind.START),
                Triple(endDate, end, ScheduleBoundaryKind.END)
            )) {
                for (at in ScheduleBoundaryCalculator.resolveLocalBoundaryInstants(day, minute, zone)) {
                    if (at.isAfter(now)) candidates += ScheduleBoundary(kind, day, minute, zone.id, at)
                }
            }
        }

        val transition = zone.rules.nextTransition(now)
        if (transition != null) {
            val before = transition.instant.minusNanos(1).atZone(zone).toLocalDateTime()
            val after = transition.instant.atZone(zone).toLocalDateTime()
            val activeBefore = isSlotActiveAt(slot, before.toLocalDate(), before.hour * 60 + before.minute)
            val activeAfter = isSlotActiveAt(slot, after.toLocalDate(), after.hour * 60 + after.minute)
            if (activeBefore != activeAfter) {
                candidates += ScheduleBoundary(
                    ScheduleBoundaryKind.CLOCK_CHANGE,
                    after.toLocalDate(),
                    after.hour * 60 + after.minute,
                    zone.id,
                    transition.instant
                )
            }
        }
        return candidates.minByOrNull { it.at }
    }

    internal fun isSlotActiveAt(slot: StudyScheduleSlot, date: LocalDate, currentMinute: Int): Boolean {
        val start = slot.startMinute.coerceIn(0, 1439)
        val end = slot.endMinute.coerceIn(0, 1439)
        return when {
            start == end -> slot.isDayEnabled(date.dayOfWeek)
            start < end -> slot.isDayEnabled(date.dayOfWeek) && currentMinute in start until end
            else -> {
                (slot.isDayEnabled(date.dayOfWeek) && currentMinute >= start) ||
                    (slot.isDayEnabled(date.minusDays(1).dayOfWeek) && currentMinute < end)
            }
        }
    }
}
