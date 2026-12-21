package com.focusguard.app

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class MonitoringTest {
    private val tracker = ForegroundTracker()
    private val a = UsageSignal("a","Main",1,1000)
    private val b = UsageSignal("b","Main",1,1150)

    @Test fun cachedScheduleChangesWithPackageTimeZoneRuleAndMinute() {
        val cache = ScheduleLookup()
        val slots = listOf(allDay.copy(startMinute = 720, endMinute = 721))
        val active = cache.evaluate("example", slots, noon)
        assertTrue(active.active)
        assertSame(active, cache.evaluate("example", slots, noon.copy(wall = noon.wall + 59_999)))
        assertFalse(cache.evaluate("example", slots, noon.later(1)).active)
        assertTrue(cache.evaluate("example", slots, noon).active)
        assertFalse(cache.evaluate("example", slots, noon.copy(zone = ZoneOffset.ofHours(1))).active)
        assertTrue(cache.evaluate("example", slots, noon).active)
        assertFalse(cache.evaluate("other", slots, noon).active)
        assertTrue(cache.evaluate("example", slots, noon).active)
        assertFalse(cache.evaluate("example", listOf(slots.first().copy(enabled = false)), noon).active)
        assertFalse(cache.evaluate("example", emptyList(), noon).active)
    }

    @Test fun passExpiryIsNeverCachedWithTheSchedule() {
        val state = enabled.copy(settings = SettingsData(modes = mapOf("example" to LockAction.PAUSE),
            windows = listOf(allDay.copy(startMinute = 721, endMinute = 722))))
        GuardRuntime.passes["example"] = noon.elapsed + 1000
        try {
            assertEquals(LockAction.ALLOW, GuardRuntime.decision("example", state, noon).action)
            val later = noon.copy(elapsed = noon.elapsed + 1000, wall = noon.wall + 1000)
            assertEquals(LockAction.PAUSE, GuardRuntime.decision("example", state, later).action)
            assertEquals(LockAction.BLOCK, GuardRuntime.decision("example", state, noon.later(1)).action)
        } finally {
            GuardRuntime.passes.remove("example")
        }
    }

    @Test fun repeatedLookbackIsBilledOnce() {
        tracker.accept(listOf(a),1000)
        assertEquals(200L,tracker.accept(listOf(a),1200).sumOf { it.end - it.start })
        assertTrue(tracker.accept(listOf(a),1200).isEmpty())
    }
    @Test fun overlappingAppsUseTheForegroundInterval() {
        tracker.accept(listOf(a),1000)
        val split = tracker.accept(listOf(a,b),1250)
        assertEquals(listOf(ObservedInterval("a",1000,1150),ObservedInterval("b",1150,1250)),split)
    }
    @Test fun protectedIntervalsHaveNoAttribution() {
        tracker.accept(listOf(a),1000)
        val events = listOf(b.copy(pkg="com.phonepe.app"),b.copy(time=1190))
        assertEquals(160L,tracker.accept(events,1200).sumOf { it.end - it.start })
    }
    @Test fun screenOffAndWakeStartFresh() {
        assertTrue(tracker.accept(listOf(a),15000).isEmpty())
        assertTrue(ForegroundTracker().accept(listOf(a),90000).isEmpty())
    }
    @Test fun delayedPollDoesNotReplayOldVisits() {
        val visit = listOf(a, b, b.copy(type = 2, time = 1200))
        tracker.accept(visit, 1300)
        val before = tracker.epoch
        tracker.accept(visit, 7000)
        assertEquals(before, tracker.epoch)
        assertNull(tracker.current)
    }

    @Test fun quickVisitsCount() {
        tracker.accept(listOf(a),1000)
        val visits = tracker.accept(listOf(a.copy(type=2,time=1080),b,b.copy(type=2,time=1190)),1200)
        assertEquals(120L,visits.sumOf { it.end - it.start })
        assertNull(tracker.current)
    }
    @Test fun hoursWithNoSignalAreNeverBilledOnResume() {
        tracker.accept(listOf(a),1000)
        assertEquals(2500L,tracker.accept(emptyList(),600000L).single().let { it.end-it.start })
    }
    @Test fun essentialFocusSwapAndReturnDoNotBillTheNeighbor() {
        val settings = b.copy(pkg="com.android.settings")
        tracker.accept(listOf(a,settings),1200)
        assertTrue(tracker.multiple)
        assertTrue(tracker.accept(emptyList(),1700).isEmpty())
        val resumed = tracker.accept(listOf(a.copy(type=7,time=1800),
            settings.copy(type=2,time=1900)),2000)
        assertFalse(tracker.multiple)
        assertEquals(200L,resumed.sumOf { it.end-it.start })
        assertTrue(resumed.all { it.pkg=="a" })
    }
    @Test fun recoveryDeadlineReleasesBlockingEvenBeforeReconcile() {
        val pending = enabled.copy(settings=SettingsData(windows=listOf(allDay))).recover(noon)
        assertEquals(LockAction.BLOCK,GuardRuntime.decision("example",pending,noon.later(14)).action)
        assertEquals(LockAction.ALLOW,GuardRuntime.decision("example",pending,noon.later(15)).action)
        assertTrue(pending.settings.windows.single().enabled)
    }
}
