package com.focusguard.app

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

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

object ScheduleSlotEvaluator {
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

        var allDay = false
        var latestEnd: Instant? = null
        for (slot in matchingActive) {
            val start = slot.startMinute.coerceIn(0, 1439)
            val end = slot.endMinute.coerceIn(0, 1439)
            if (start == end && slot.daysOfWeekMask == StudyScheduleSlot.ALL_DAYS_MASK) {
                allDay = true
                break
            }
            val boundary = if (start == end) {
                // Single-day 24h block ends at midnight tonight
                now.toLocalDate().plusDays(1).atStartOfDay(zone).toInstant()
            } else {
                ScheduleBoundaryCalculator.nextBoundary(instant, zone, start, end)?.at
            }
            if (boundary != null && (latestEnd == null || boundary.isAfter(latestEnd))) {
                latestEnd = boundary
            }
        }
        return SlotEvaluationResult(
            active = true,
            activeSlotLabel = matchingActive.first().label,
            endsAt = if (allDay) null else latestEnd
        )
    }

    fun isAnySlotCurrentlyActive(
        slots: List<StudyScheduleSlot>,
        now: LocalDateTime = LocalDateTime.now()
    ): Boolean {
        val currentMinute = now.hour * 60 + now.minute
        val today = now.toLocalDate()
        return slots.any { slot ->
            slot.enabled &&
                slot.packages.isNotEmpty() &&
                isSlotActiveAt(slot, today, currentMinute)
        }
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
            val startAt = date.atTime(start / 60, start % 60).atZone(zone).toInstant()
            val endAt = endDate.atTime(end / 60, end % 60).atZone(zone).toInstant()
            if (startAt.isAfter(now)) {
                candidates += ScheduleBoundary(ScheduleBoundaryKind.START, date, start, zone.id, startAt)
            }
            if (endAt.isAfter(now)) {
                candidates += ScheduleBoundary(ScheduleBoundaryKind.END, endDate, end, zone.id, endAt)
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
