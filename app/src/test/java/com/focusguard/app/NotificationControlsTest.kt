package com.focusguard.app

import org.junit.Assert.*
import org.junit.Test
import java.time.*

import android.content.Context
import android.content.Intent
import android.app.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.Config
import kotlinx.coroutines.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34],application = Application::class)

class NotificationControlsTest {
    private val app = RuntimeEnvironment.getApplication()
    private val manager = app.getSystemService(NotificationManager::class.java)
    private val phase = enabled.start(noon,"Study").runtime.session!!
    @org.junit.Before fun grant() {
        Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        FocusNotifier.initializeChannels(app)
    }
    private fun notification(id: Int) = manager.activeNotifications.firstOrNull { it.id == id }?.notification
    @Test fun lockedTimerIsReadOnly() {
        FocusNotifier.timer(app,phase,noon)
        val n = requireNotNull(notification(205))
        assertEquals(Notification.CATEGORY_PROGRESS,n.category)
        assertEquals(1,n.actions.size)
        assertTrue(n.actions[0].actionIntent.isImmutable)
        assertTrue(n.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
    }
    @Test fun unlockedTimerHasEndAction() {
        FocusNotifier.timer(app,phase.copy(locked=false),noon)
        assertEquals(2,notification(205)?.actions?.size)
        FocusNotifier.timer(app,null,noon)
        assertNull(notification(205))
    }
    @Test fun denialLeavesForegroundBuilderIntact() {
        Shadows.shadowOf(app).denyPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        FocusNotifier.reminder(app,"Hello")
        assertNull(notification(202))
        assertEquals(Notification.CATEGORY_SERVICE,FocusNotifier.service(app,true).category)
    }
    @Test fun blockSummaryIsBoundedAndClears() {
        repeat(5) { FocusNotifier.blocked(app,"app$it","App",CoachingTone.CALM,LockReason.GLOBAL_BLOCK) }
        val group = manager.activeNotifications.filter { it.notification.group == "focusguard.interventions" }
        assertEquals(4,group.size)
        assertEquals(1,group.count { it.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0 })
        group.filter { it.id != 209 }.forEach { manager.cancel(it.id) }
        FocusNotifier.summary(app,-1)
        assertNull(notification(209))
    }
    @Test fun repeatWithinCooldownIsSilent() {
        repeat(2) {
            FocusNotifier.blocked(app,"test","App",CoachingTone.CALM,LockReason.GLOBAL_BLOCK)
            if (it == 0) manager.cancelAll()
        }
        assertTrue(manager.activeNotifications.isEmpty())
    }
}
