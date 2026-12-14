package com.focusguard.app

import android.content.Context
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class PersonalizationAndStatsStoreTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        listOf("focus_guard_personalization", "focus_guard_stats").forEach { name ->
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    @After
    fun tearDown() {
        listOf("focus_guard_personalization", "focus_guard_stats").forEach { name ->
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    @Test
    fun personalizationRoundTripsAndClampsUserValues() {
        PersonalizationPrefs.save(
            context,
            UserPersonalization(
                displayName = "  Sam  ",
                profileType = FocusProfileType.EXAM_PREP,
                dailyGoalMinutes = 900,
                personalMotto = "  Keep going  ",
                coachingTone = CoachingTone.COACH,
                studyToolboxPackages = setOf("com.example.notes")
            )
        )

        val loaded = PersonalizationPrefs.load(context)
        assertEquals("Sam", loaded.displayName)
        assertEquals(FocusProfileType.EXAM_PREP, loaded.profileType)
        assertEquals(720, loaded.dailyGoalMinutes)
        assertEquals("Keep going", loaded.effectiveMotto)
        assertEquals(CoachingTone.COACH, loaded.coachingTone)
        assertEquals(setOf("com.example.notes"), loaded.studyToolboxPackages)
    }

    @Test
    fun copyCatalogChangesByCoachingToneAndUsesPersonalizedName() {
        val coach = FocusCopyCatalog.pomodoroComplete(
            CoachingTone.COACH, 50, "Physics", false, "Sam"
        )
        val calm = FocusCopyCatalog.pomodoroComplete(
            CoachingTone.CALM, 50, "Physics", false, ""
        )

        assertTrue(coach.second.contains("Sam"))
        assertTrue(coach.first.contains("Physics"))
        assertNotEquals(coach.second, calm.second)
    }

    @Test
    fun statsAggregateSessionsAndKeepSevenDayRollingHistoryAndStreak() {
        val today = LocalDate.of(2026, 12, 14)
        FocusStatsStore.recordFocusSession(context, 25, "Math", today)
        FocusStatsStore.recordFocusSession(context, 30, "Math", today)
        FocusStatsStore.recordFocusSession(context, 20, "Math", today.minusDays(1))
        FocusStatsStore.recordBlockResisted(context, "com.example.social", today)
        FocusStatsStore.recordShortExited(context, today)
        FocusStatsStore.recordDnsBlocked(context, today)
        FocusStatsStore.recordDistractionUsage(context, "com.example.social", 12_000L, today)

        val daily = FocusStatsStore.getDailyStats(context, today)
        assertEquals(55, daily.focusedMinutes)
        assertEquals(2, daily.sessionsCompleted)
        assertEquals(55, daily.subjectMinutes["Math"])
        assertEquals(1, daily.blocksResisted)
        assertEquals(1, daily.shortsExited)
        assertEquals(1, daily.dnsBlockedCount)
        assertEquals(12_000L, daily.perAppDistractionMs["com.example.social"])
        assertEquals(7, FocusStatsStore.getLast7DaysStats(context, today).size)
        assertEquals(2, FocusStatsStore.getCurrentStreakDays(context, today = today))
    }

    @Test
    fun usageStatsReplaceDuplicateFallbackDurationsAndKeepFallbackOnlyApps() {
        val merged = FocusStatsStore.mergeAppUsage(
            osUsage = listOf(AppUsageStat("com.example.social", 60_000L)),
            fallbackUsage = listOf(
                AppUsageStat("com.example.social", 30_000L),
                AppUsageStat("com.example.reader", 15_000L)
            )
        ).associateBy { it.packageName }

        assertEquals(60_000L, merged["com.example.social"]?.totalForegroundMs)
        assertEquals(15_000L, merged["com.example.reader"]?.totalForegroundMs)
    }
}
