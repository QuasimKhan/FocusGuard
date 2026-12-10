package com.focusguard.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
