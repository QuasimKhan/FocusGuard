package com.focusguard.app

import android.content.Context
import android.os.SystemClock
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadows.ShadowSystemClock

@RunWith(RobolectricTestRunner::class)
class FocusPrefsReliabilityTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("focus_guard_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        context.getSharedPreferences("focus_guard_stats", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        context.getSharedPreferences("focus_guard_personalization", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        context.createDeviceProtectedStorageContext()
            .getSharedPreferences("focus_guard_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @After
    fun tearDown() {
        context.getSharedPreferences("focus_guard_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        context.getSharedPreferences("focus_guard_stats", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        context.getSharedPreferences("focus_guard_personalization", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        context.createDeviceProtectedStorageContext()
            .getSharedPreferences("focus_guard_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun completedPomodoroIsRecordedOnlyOnceUnderConcurrentReads() {
        FocusPrefs.startPomodoro(context, minutes = 25)
        ShadowSystemClock.advanceBy(java.time.Duration.ofMinutes(26))

        val threads = 6
        val latch = CountDownLatch(1)
        val done = CountDownLatch(threads)
        val pool = Executors.newFixedThreadPool(threads)
        repeat(threads) {
            pool.execute {
                latch.await()
                FocusPrefs.getPomodoroRemainingMs(context)
                done.countDown()
            }
        }
        latch.countDown()
        done.await()
        pool.shutdownNow()

        assertEquals(1, FocusPrefs.getTodaySessions(context))
        assertEquals(25, FocusPrefs.getTodayFocusedMinutes(context))
    }

    @Test
    fun tamperProtectionStaysOffDuringOnboardingAndActivatesAfterCompletion() {
        assertFalse(FocusPrefs.isOnboardingCompleted(context))
        assertFalse(FocusPrefs.isTamperProtectionActive(context))

        FocusPrefs.setOnboardingCompleted(context, true)
        assertTrue(FocusPrefs.isTamperProtectionActive(context))

        FocusPrefs.setMasterActive(context, false)
        assertFalse(FocusPrefs.isTamperProtectionActive(context))

        FocusPrefs.engageStrictLock(context, cooldownMinutes = 15)
        assertFalse(FocusPrefs.isTamperProtectionActive(context))

        FocusPrefs.setMasterActive(context, true)
        assertTrue(FocusPrefs.isTamperProtectionActive(context))
    }

    @Test
    fun masterCannotBeTurnedOffDuringStrictLockOrCooldown() {
        FocusPrefs.engageStrictLock(context, cooldownMinutes = 15)

        assertFalse(FocusPrefs.setMasterActive(context, false))

        assertTrue(FocusPrefs.isMasterActive(context))
        assertTrue(FocusPrefs.isEnforcementActive(context))
        assertTrue(FocusPrefs.isProtectionLocked(context))

        FocusPrefs.requestUnlock(context)
        assertTrue(FocusPrefs.isProtectionLocked(context))
        assertFalse(FocusPrefs.setMasterActive(context, false))
    }

    @Test
    fun masterCanBeTurnedOffAfterStrictLockCooldownReachesZero() {
        FocusPrefs.engageStrictLock(context, cooldownMinutes = 0)
        FocusPrefs.requestUnlock(context)

        assertFalse(FocusPrefs.isProtectionLocked(context))
        assertTrue(FocusPrefs.setMasterActive(context, false))
        assertFalse(FocusPrefs.isMasterActive(context))
        assertFalse(FocusPrefs.isProtectionLocked(context))
    }

    @Test
    fun masterCannotBeTurnedOffDuringPomodoroOrScheduledStudyLock() {
        FocusPrefs.startPomodoro(context, minutes = 1)

        assertFalse(FocusPrefs.setMasterActive(context, false))
        assertTrue(FocusPrefs.isMasterActive(context))

        ShadowSystemClock.advanceBy(java.time.Duration.ofMinutes(2))
        assertFalse(FocusPrefs.isProtectionLocked(context))
        assertTrue(FocusPrefs.setMasterActive(context, false))

        assertTrue(FocusPrefs.setMasterActive(context, true))
        FocusPrefs.setScheduleTimeMinutes(context, isStart = true, minutes = 0)
        FocusPrefs.setScheduleTimeMinutes(context, isStart = false, minutes = 0)
        FocusPrefs.setScheduleEnabled(context, true)

        // Empty schedule must not cause self-lockout.
        assertFalse(FocusPrefs.isStudyWindowCurrentlyActive(context))
        assertFalse(FocusPrefs.isProtectionLocked(context))

        FocusPrefs.setScheduledPackages(context, setOf("com.example.distraction"))
        assertTrue(FocusPrefs.isStudyWindowCurrentlyActive(context))
        assertTrue(FocusPrefs.isProtectionLocked(context))
        assertFalse(FocusPrefs.setMasterActive(context, false))
        assertTrue(FocusPrefs.isMasterActive(context))
    }

    @Test
    fun lockedPomodoroSurvivesDeviceRebootUsingWallClock() {
        FocusPrefs.setPomodoroLockEnabled(context, true)
        FocusPrefs.startPomodoro(context, minutes = 30)

        // Simulate reboot where elapsedRealtime resets before wall deadline.
        ShadowSystemClock.reset()
        FocusPrefs.onDeviceReboot(context)

        val remainingAfterReboot = FocusPrefs.getPomodoroRemainingMs(context)
        assertTrue(remainingAfterReboot in (25 * 60_000L)..(30 * 60_000L))
        assertTrue(FocusPrefs.isPomodoroLockCurrentlyActive(context))
    }

    @Test
    fun pomodoroPhaseAndSubjectSurviveReboot() {
        FocusPrefs.setPomodoroLockEnabled(context, true)
        FocusPrefs.startPomodoro(
            context,
            minutes = 10,
            phase = FocusPrefs.POMO_PHASE_BREAK,
            subject = "Physics"
        )

        ShadowSystemClock.reset()
        FocusPrefs.onDeviceReboot(context)

        assertEquals(FocusPrefs.POMO_PHASE_BREAK, FocusPrefs.getPomodoroPhase(context))
        assertEquals("Physics", FocusPrefs.getPomodoroSubject(context))
        assertTrue(FocusPrefs.getPomodoroRemainingMs(context) > 0L)
    }

    @Test
    fun lockedBootStateIsMirroredToDeviceProtectedStorage() {
        FocusPrefs.setPomodoroLockEnabled(context, true)
        FocusPrefs.startPomodoro(context, minutes = 25, subject = "Math")
        FocusPrefs.engageStrictLock(context, cooldownMinutes = 60)
        FocusPrefs.requestUnlock(context)

        val devicePrefs = context.createDeviceProtectedStorageContext()
            .getSharedPreferences("focus_guard_prefs", Context.MODE_PRIVATE)
        assertTrue(devicePrefs.getLong("pomo_end_wall_ms", 0L) > System.currentTimeMillis())
        assertEquals("Math", devicePrefs.getString("pomo_subject", null))
        assertTrue(devicePrefs.getLong("cooldown_last_remaining_ms", 0L) > 0L)
    }

    @Test
    fun expiredPomodoroAfterRebootRecordsSubject() {
        val prefs = context.getSharedPreferences("focus_guard_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .putLong("pomo_end_wall_ms", System.currentTimeMillis() - 1_000L)
            .putLong("pomo_end_elapsed_ms", 1L)
            .putLong("pomo_start_elapsed_ms", 1L)
            .putInt("pomo_planned_mins", 25)
            .putInt("pomo_phase", FocusPrefs.POMO_PHASE_FOCUS)
            .putString("pomo_subject", "Chemistry")
            .putBoolean("pomo_lock_enabled", true)
            .commit()

        FocusPrefs.onDeviceReboot(context)

        assertEquals(25, FocusStatsStore.getDailyStats(context).subjectMinutes["Chemistry"])
    }

    @Test
    fun strictLockWaitTimerResistsWallClockAdvanceBeforeReboot() {
        FocusPrefs.engageStrictLock(context, cooldownMinutes = 60)
        FocusPrefs.requestUnlock(context)
        ShadowSystemClock.advanceBy(java.time.Duration.ofMinutes(2))

        // Simulate advancing system clock forward by 2 hours before reboot check.
        val prefs = context.getSharedPreferences("focus_guard_prefs", Context.MODE_PRIVATE)
        val baselineWall = prefs.getLong("clock_baseline_wall_ms", 0L)
        prefs.edit().putLong("clock_baseline_wall_ms", baselineWall - 120 * 60_000L).commit()

        FocusPrefs.onTimeTamperCheck(context)
        val remaining = FocusPrefs.getRemainingCooldownMs(context)
        assertTrue(remaining >= 57 * 60_000L)
    }

    @Test
    fun strictLockWaitTimerDoesNotExpireOnUnobservedClockAdvanceBeforeReboot() {
        FocusPrefs.engageStrictLock(context, cooldownMinutes = 60)
        FocusPrefs.requestUnlock(context)
        FocusPrefs.getRemainingCooldownMs(context)

        val prefs = context.getSharedPreferences("focus_guard_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .putLong("unlock_wall_ms", System.currentTimeMillis() - 2 * 60 * 60_000L)
            .commit()

        FocusPrefs.onDeviceReboot(context)

        assertTrue(FocusPrefs.getRemainingCooldownMs(context) >= 55 * 60_000L)
    }

    @Test
    fun startingLocksOrTimersDoesNotTurnMasterBackOn() {
        FocusPrefs.setMasterActive(context, false)

        FocusPrefs.engageStrictLock(context, cooldownMinutes = 15)
        FocusPrefs.startPomodoro(context, minutes = 25)

        assertFalse(FocusPrefs.isMasterActive(context))
        assertFalse(FocusPrefs.isEnforcementActive(context))
        assertTrue(FocusPrefs.isProtectionLocked(context))
    }

    @Test
    fun defensiveStringSetCopiesDoNotMutatePreferences() {
        FocusPrefs.setAppMode(context, "com.example.one", FocusPrefs.APP_MODE_BLOCKED)
        FocusPrefs.addBlockedDomain(context, "example.com")

        val blocked = FocusPrefs.getBlockedPackages(context)
        val domains = FocusPrefs.getCustomBlockedDomains(context)
        assertTrue(blocked.contains("com.example.one"))
        assertTrue(domains.contains("example.com"))
    }

    @Test
    fun bankingPauseExpiresAndCanBeCleared() {
        assertTrue(FocusPrefs.startBankingPause(context, minutes = 15))
        assertTrue(FocusPrefs.isBankingPauseActive(context))
        assertTrue(FocusPrefs.getRemainingBankingPauseMs(context) in (14 * 60_000L)..(15 * 60_000L))

        FocusPrefs.clearBankingPause(context)

        assertFalse(FocusPrefs.isBankingPauseActive(context))
    }

    @Test
    fun strictLockRequiresExplicitBankingPauseOverride() {
        FocusPrefs.engageStrictLock(context, cooldownMinutes = 60)
        assertFalse(FocusPrefs.startBankingPause(context, minutes = 10))

        PersonalizationPrefs.save(
            context,
            UserPersonalization(allowBankingPauseDuringStrictLock = true)
        )

        assertTrue(FocusPrefs.startBankingPause(context, minutes = 10))
        assertTrue(FocusPrefs.isBankingPauseActive(context))
    }

}
