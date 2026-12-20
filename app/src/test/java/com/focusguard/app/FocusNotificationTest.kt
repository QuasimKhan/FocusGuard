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

class FocusNotificationTest {
    private val app = RuntimeEnvironment.getApplication()
    private val manager = app.getSystemService(NotificationManager::class.java)
    @Test fun channelGroups() {
        FocusNotifier.initializeChannels(app)
        assertEquals(5,manager.notificationChannelGroups.size)
        assertTrue(FocusNotifier.Kind.entries.all { manager.getNotificationChannel(it.id) != null })
    }
    @Test fun repeatedChannelRegistration() {
        repeat(2) { FocusNotifier.initializeChannels(app) }
        assertEquals(FocusNotifier.Kind.entries.size,manager.notificationChannels.size)
    }
    @Test fun allBuildersHaveArtworkAndCopy() {
        FocusNotifier.Kind.entries.forEach {
            val n = FocusNotifier.builder(app,it,"A".repeat(50),"Message",Route.HOME).build()
            assertEquals(R.drawable.ic_stat_focusguard,n.smallIcon.resId)
            assertEquals(app.getColor(R.color.notification_accent),n.color)
            assertEquals(Notification.VISIBILITY_PRIVATE,n.visibility)
            assertEquals(29,n.extras.getCharSequence(Notification.EXTRA_TITLE).length)
            assertEquals("Message",n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT))
            assertTrue(n.contentIntent.isImmutable)
        }
    }
    @Test fun quietServices() {
        listOf(true,false).forEach { vpn ->
            val service = FocusNotifier.service(app,vpn)
            assertEquals(Notification.CATEGORY_SERVICE,service.category)
            assertTrue(service.flags and Notification.FLAG_ONGOING_EVENT != 0)
        }
    }
    @Test fun tonesFit() {
        for (tone in CoachingTone.entries) {
            listOf(FocusCopyCatalog.appBlockedNotification(tone,"App",LockReason.GLOBAL_BLOCK),
                FocusCopyCatalog.scheduleTransition(tone,true),FocusCopyCatalog.scheduleTransition(tone,false),
                FocusCopyCatalog.pomodoroComplete(tone,25,"Music",false,"Ada"),
                FocusCopyCatalog.dailyDigest(tone,25,90,1,"Ada")).forEach { (title,body) ->
                assertTrue(title,title.length < 30 && !title.contains("FocusGuard"))
                assertTrue(body.isNotBlank())
            }
        }
    }
    @Test fun routesRoundTrip() = Route.entries.forEach { assertEquals(it,Route.resolve(it.intent(app))) }
    @Test fun invalidExtraIgnored() = assertNull(Route.resolve(Intent().putExtra("open_tab",999)))
    @Test fun oldRoute() = assertEquals(Route.WEB,Route.resolve(Intent().putExtra("open_tab",3)))
    @Test fun noIntentPass() = assertNull(Route.resolve(Intent().putExtra("grant_pass","com.example")))
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    @Test fun densities() {
        for (size in listOf(24,36,48,72,96)) {
            val drawable = requireNotNull(app.getDrawable(R.drawable.ic_stat_focusguard))
            val bitmap = android.graphics.Bitmap.createBitmap(size,size,android.graphics.Bitmap.Config.ARGB_8888)
            drawable.setBounds(0,0,size,size)
            drawable.draw(android.graphics.Canvas(bitmap))
            assertEquals(0,bitmap.getPixel(0,0))
            assertEquals(0,bitmap.getPixel(size-1,size-1))
            assertTrue((0 until size).any { bitmap.getPixel(size/2,it) == android.graphics.Color.WHITE })
        }
    }
}
