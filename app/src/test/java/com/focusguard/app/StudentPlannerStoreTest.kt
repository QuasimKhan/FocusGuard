package com.focusguard.app

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class StudentPlannerStoreTest {
    @Test fun dateCountdown() = assertEquals(2L,ExamCountdown("id","Mock",noon.local.toLocalDate().toEpochDay()+2).daysRemaining(noon.local.toLocalDate()))
    @Test fun clockMinutes() = assertEquals(1439,parseMinute("23:59"))
    @Test fun invalidClock() = assertNull(parseMinute("24:00"))
    @Test fun noDays() = assertFalse(ScheduleSlotEvaluator.continuous(listOf(allDay.copy(daysOfWeekMask=0))))
    @Test fun noMembers() = assertFalse(ScheduleSlotEvaluator.continuous(listOf(allDay.copy(packages=emptySet()))))
    @Test fun overlappingCoverage() = assertTrue(ScheduleSlotEvaluator.continuous(listOf(allDay.copy(endMinute=720),allDay.copy(id="b",startMinute=700))))
    @Test fun weekdaysOnly() = assertFalse(ScheduleSlotEvaluator.continuous(listOf(allDay.copy(daysOfWeekMask=31))))
    @Test fun overnightOverlap() {
        val slots = listOf(allDay.copy(startMinute=1320,endMinute=360,daysOfWeekMask=16),
            allDay.copy(id="b",startMinute=300,endMinute=420,daysOfWeekMask=32))
        val result = ScheduleSlotEvaluator.evaluatePackage("example",slots,LocalDateTime.parse("2026-12-18T23:00"),noon.zone)
        assertEquals(Instant.parse("2026-12-19T07:00:00Z"),result.endsAt)
    }
}
