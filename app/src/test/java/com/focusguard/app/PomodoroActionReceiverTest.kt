package com.focusguard.app

import android.content.Context
import android.content.Intent
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class PomodoroActionReceiverTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("focus_guard_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @After
    fun tearDown() {
        context.getSharedPreferences("focus_guard_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun notificationActionStartsTheRequestedPomodoroPhase() {
        val intent = Intent(context, PomodoroActionReceiver::class.java).apply {
            action = FocusNotifier.ACTION_START_POMODORO
            putExtra(FocusNotifier.EXTRA_POMODORO_MINUTES, 10)
            putExtra(FocusNotifier.EXTRA_POMODORO_PHASE, FocusPrefs.POMO_PHASE_BREAK)
            putExtra(FocusNotifier.EXTRA_POMODORO_SUBJECT, "Biology")
        }

        PomodoroActionReceiver().onReceive(context, intent)

        assertEquals(FocusPrefs.POMO_PHASE_BREAK, FocusPrefs.getPomodoroPhase(context))
        assertEquals("Biology", FocusPrefs.getPomodoroSubject(context))
        assertEquals(10, FocusPrefs.getPomodoroPlannedMinutes(context))
    }
}
