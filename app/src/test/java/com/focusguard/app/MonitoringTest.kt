package com.focusguard.app

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class MonitoringTest {
    private val tracker = ForegroundTracker()
    private val a = UsageSignal("a","Main",1,1000)
    private val b = UsageSignal("b","Main",1,1150)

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
}
