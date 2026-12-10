package com.focusguard.app

import org.junit.Assert.assertEquals
import org.junit.Test

class WindowContentEventThrottleTest {
    @Test
    fun coalescesRepeatedEventsForSamePackageUntilIntervalExpires() {
        val throttle = WindowContentEventThrottle(minimumIntervalMs = 250L)

        assertEquals(true, throttle.shouldProcess("com.example.app", 1_000L))
        assertEquals(false, throttle.shouldProcess("com.example.app", 1_249L))
        assertEquals(true, throttle.shouldProcess("com.example.app", 1_250L))
    }

    @Test
    fun acceptsPackageChangesAndMonotonicClockReset() {
        val throttle = WindowContentEventThrottle(minimumIntervalMs = 250L)

        assertEquals(true, throttle.shouldProcess("com.example.app", 1_000L))
        assertEquals(true, throttle.shouldProcess("com.example.other", 1_010L))
        assertEquals(true, throttle.shouldProcess("com.example.other", 900L))
    }

    @Test
    fun resetAllowsImmediateContentEventAfterWindowStateChange() {
        val throttle = WindowContentEventThrottle(minimumIntervalMs = 250L)

        assertEquals(true, throttle.shouldProcess("com.example.app", 1_000L))
        assertEquals(false, throttle.shouldProcess("com.example.app", 1_100L))
        throttle.reset()
        assertEquals(true, throttle.shouldProcess("com.example.app", 1_101L))
    }
}
