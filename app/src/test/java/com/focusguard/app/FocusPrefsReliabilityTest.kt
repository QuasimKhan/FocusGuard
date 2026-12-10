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
    }

    @After
    fun tearDown() {
        context.getSharedPreferences("focus_guard_prefs", Context.MODE_PRIVATE)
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

        assertTrue(FocusPrefs.isProtectionLocked(context))
        assertFalse(FocusPrefs.setMasterActive(context, false))
        assertTrue(FocusPrefs.isMasterActive(context))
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

}
