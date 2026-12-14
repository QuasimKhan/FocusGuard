package com.focusguard.app

import android.content.Context
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class StudentPlannerStoreTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        listOf("focus_guard_prefs", "focus_guard_student_planner").forEach { name ->
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    @After
    fun tearDown() {
        listOf("focus_guard_prefs", "focus_guard_student_planner").forEach { name ->
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    @Test
    fun legacyScheduleMigratesOnceWithoutDroppingExistingPackagesOrTimes() {
        context.getSharedPreferences("focus_guard_prefs", Context.MODE_PRIVATE).edit()
            .putBoolean("schedule_enabled", true)
            .putInt("schedule_start_min", 390)
            .putInt("schedule_end_min", 510)
            .putStringSet("scheduled_packages", setOf("com.example.study"))
            .commit()

        val migrated = StudentPlannerStore.getScheduleSlots(context)
        val reread = StudentPlannerStore.getScheduleSlots(context)

        assertEquals(1, migrated.size)
        assertEquals(migrated, reread)
        assertTrue(migrated.single().enabled)
        assertEquals(390, migrated.single().startMinute)
        assertEquals(510, migrated.single().endMinute)
        assertEquals(setOf("com.example.study"), migrated.single().packages)
        assertEquals(StudyScheduleSlot.ALL_DAYS_MASK, migrated.single().daysOfWeekMask)
    }

    @Test
    fun subjectsPomodoroCycleAndExamCountdownPersist() {
        StudentPlannerStore.addSubject(context, "Biology")
        StudentPlannerStore.setSelectedSubject(context, "Biology")
        StudentPlannerStore.savePomodoroCycle(context, PomodoroCycleConfig(45, 10, true))
        val exam = StudentPlannerStore.addExam(
            context,
            "Finals",
            java.time.LocalDate.of(2026, 12, 20)
        ).single()

        assertTrue("Biology" in StudentPlannerStore.getSubjects(context))
        assertEquals("Biology", StudentPlannerStore.getSelectedSubject(context))
        assertEquals(PomodoroCycleConfig(45, 10, true), StudentPlannerStore.getPomodoroCycle(context))
        assertEquals(exam, StudentPlannerStore.nearestUpcomingExam(context, java.time.LocalDate.of(2026, 12, 14)))
        assertEquals(6L, exam.daysRemaining(java.time.LocalDate.of(2026, 12, 14)))
    }
}
