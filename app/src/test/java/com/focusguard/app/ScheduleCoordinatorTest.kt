package com.focusguard.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ScheduleCoordinatorTest {
    @Test
    fun masterOffSuppressesScheduleTransitionNotifications() {
        assertFalse(
            ScheduleCoordinator.shouldNotifyTransition(
                masterActive = false,
                boundaryKind = ScheduleBoundaryKind.START,
                windowActive = true
            )
        )
        assertFalse(
            ScheduleCoordinator.shouldNotifyTransition(
                masterActive = false,
                boundaryKind = ScheduleBoundaryKind.END,
                windowActive = false
            )
        )
    }

    @Test
    fun masterOnPreservesScheduleTransitionNotificationRules() {
        assertTrue(
            ScheduleCoordinator.shouldNotifyTransition(
                masterActive = true,
                boundaryKind = ScheduleBoundaryKind.START,
                windowActive = true
            )
        )
        assertTrue(
            ScheduleCoordinator.shouldNotifyTransition(
                masterActive = true,
                boundaryKind = ScheduleBoundaryKind.END,
                windowActive = false
            )
        )
    }

    @Test
    fun pomodoroBoundaryDeliveryReevaluatesAfterExpiry() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        context.getSharedPreferences("focus_guard_prefs", android.content.Context.MODE_PRIVATE)
            .edit().clear().commit()
        FocusPrefs.startPomodoro(context, minutes = 1, subject = "Math")
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMinutes(2))
        ScheduleCoordinator.onPomodoroBoundaryDelivered(context)
        assertEquals(0L, FocusPrefs.getPomodoroRemainingMs(context))
        assertEquals(1, FocusPrefs.getTodaySessions(context))
        assertEquals(1, FocusPrefs.getTodayFocusedMinutes(context))
    }
}
