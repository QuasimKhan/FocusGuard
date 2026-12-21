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

    @Test fun effectiveMembershipChangesWithoutChangingSavedRules() {
        val state = enabled.copy(settings=SettingsData(windows=listOf(allDay)))
        val installed = ScheduleEligibility(setOf("example"))
        val lost = installed.refreshed(null, emptySet())
        val absent = installed.refreshed(emptySet(), emptySet())
        val exempt = installed.refreshed(setOf("example"), setOf("example"))
        assertTrue(lost.uncertain)
        assertTrue(state.copy(eligibility=lost).active(noon))
        for (inventory in listOf(absent,exempt)) {
            val idle = state.copy(eligibility=inventory)
            assertFalse(idle.active(noon))
            assertTrue(idle.eligibleWindows().isEmpty())
            assertEquals(idle,idle.recover(noon))
            assertTrue(idle.copy(eligibility=installed).active(noon))
            assertEquals(listOf(allDay), idle.settings.windows)
        }
        assertTrue(installed.effective(listOf(allDay.copy(enabled=false),allDay.copy(daysOfWeekMask=0),
            allDay.copy(packages=emptySet()))).isEmpty())
    }

    @Test fun touchingWindowsAndDstBoundariesUseLocalMinutes() {
        val zone = ZoneId.of("America/New_York")
        val slots = listOf(allDay.copy(startMinute=90,endMinute=150),
            allDay.copy(id="b",startMinute=150,endMinute=180))
        val state = enabled.copy(settings=SettingsData(windows=slots))
        fun at(time: String) = noon.copy(wall=Instant.parse(time).toEpochMilli(),zone=zone)
        assertTrue(state.active(at("2026-01-10T07:30:00Z")))
        assertTrue(state.active(at("2026-03-08T06:59:00Z")))
        assertFalse(state.active(at("2026-03-08T07:00:00Z")))
        assertTrue(state.active(at("2026-11-01T05:30:00Z")))
        assertFalse(state.active(at("2026-11-01T06:00:00Z")))
        assertTrue(state.active(at("2026-11-01T06:30:00Z")))
        assertFalse(state.active(at("2026-11-01T06:30:00Z").copy(zone=ZoneId.of("UTC"))))
    }

}
