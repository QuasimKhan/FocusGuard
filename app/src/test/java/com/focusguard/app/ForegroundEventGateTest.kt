package com.focusguard.app

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class ForegroundEventGateTest {
    private val a = UsageSignal("a","Activity",1,10000)
    private val b = a.copy(pkg="b",time=10020)
    private val tracker = ForegroundTracker()
    private fun feed(vararg event: UsageSignal) = tracker.accept(event.toList(),10500)
    @Test fun first() { feed(a); assertEquals(a,tracker.current) }
    @Test fun rapidSwitch() { feed(a,b,a.copy(time=10030)); assertEquals("a",tracker.current?.pkg) }
    @Test fun lateDelivery() { feed(b,a); assertEquals("b",tracker.current?.pkg) }
    @Test fun noDuplicates() { feed(a); feed(a); assertEquals(1L,tracker.epoch) }
    @Test fun multiResume() { feed(a,b); assertTrue(tracker.multiple) }
    @Test fun oldPause() { feed(b,a.copy(type=2,time=10030)); assertEquals(b,tracker.current) }
    @Test fun recents() { feed(a,a.copy(type=2,time=10030)); assertNull(tracker.current) }
    @Test fun longVisit() { feed(a); tracker.accept(emptyList(),Long.MAX_VALUE); assertEquals(a,tracker.current) }
    @Test fun newInteraction() { feed(a,b,a.copy(type=7,time=10040)); assertEquals("a",tracker.current?.pkg) }
    @Test fun oldInteractionIgnored() { feed(b,a.copy(type=7,time=10040)); assertEquals("b",tracker.current?.pkg) }
    @Test fun staleResumeBeforeAndroidQ() {
        val legacy = ForegroundTracker(false)
        legacy.accept(listOf(a,b),10500)
        assertFalse(legacy.multiple)
        assertEquals(b,legacy.current)
    }
    @Test fun rotationKeepsEncounter() {
        feed(a,a.copy(type=2,time=10010),a.copy(time=10030))
        assertEquals(1L,tracker.epoch)
    }
    @Test fun essentialNeighborIsAmbiguousInEitherOrder() {
        for (pkg in listOf("com.android.settings","com.focusguard.app","com.android.permissioncontroller")) {
            for (first in listOf(true,false)) {
                val panes = ForegroundTracker()
                val essential = b.copy(pkg=pkg,time=if (first) 9999 else 10020)
                panes.accept(listOf(essential,a),10500)
                assertTrue(panes.multiple)
                val usage = panes.accept(listOf(a.copy(type=7,time=10600)),11000)
                assertTrue(panes.multiple)
                assertTrue(usage.all { it.pkg == "a" })
                panes.accept(listOf(essential.copy(type=2,time=11100)),11200)
                assertFalse(panes.multiple)
                assertEquals("a",panes.current?.pkg)
            }
        }
    }
}
