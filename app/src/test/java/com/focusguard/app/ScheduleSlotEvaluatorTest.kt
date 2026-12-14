package com.focusguard.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class ScheduleSlotEvaluatorTest {
    @Test
    fun weekdayScheduleFindsNextEnabledDayBoundaryAcrossWeekend() {
        val slot = StudyScheduleSlot(
            id = "weekday",
            label = "Weekday study",
            enabled = true,
            startMinute = 6 * 60,
            endMinute = 8 * 60,
            daysOfWeekMask = StudyScheduleSlot.WEEKDAYS_MASK,
            packages = setOf("com.example.study")
        )
        val zone = ZoneId.of("UTC")
        val now = LocalDateTime.of(2026, 11, 21, 10, 0).atZone(zone).toInstant()

        val boundary = ScheduleSlotEvaluator.nextGlobalBoundary(listOf(slot), now, zone)

        assertEquals(Instant.parse("2026-11-23T06:00:00Z"), boundary?.at)
        assertEquals(ScheduleBoundaryKind.START, boundary?.kind)
    }

    @Test
    fun overnightSlotUsesPreviousEnabledDayForMorningEnd() {
        val slot = StudyScheduleSlot(
            id = "overnight",
            label = "Evening study",
            enabled = true,
            startMinute = 22 * 60,
            endMinute = 2 * 60,
            daysOfWeekMask = StudyScheduleSlot.WEEKDAYS_MASK,
            packages = setOf("com.example.study")
        )

        val active = ScheduleSlotEvaluator.evaluatePackage(
            packageName = "com.example.study",
            slots = listOf(slot),
            now = LocalDateTime.of(2026, 11, 24, 1, 0),
            zone = ZoneId.of("UTC")
        )
        val inactiveOnWeekend = ScheduleSlotEvaluator.evaluatePackage(
            packageName = "com.example.study",
            slots = listOf(slot),
            now = LocalDateTime.of(2026, 11, 22, 23, 0),
            zone = ZoneId.of("UTC")
        )

        assertTrue(active.active)
        assertFalse(inactiveOnWeekend.active)
        assertEquals(Instant.parse("2026-11-24T02:00:00Z"), active.endsAt)
    }
}
