package com.focusguard.app

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class PomodoroActionReceiverTest {
    private val state = enabled.copy(settings=SettingsData(lockWork=false,autoBreak=true,checkIn=true)).start(noon,"History")
    private val id = state.runtime.session!!.id
    private val later = noon.later(25)
    private fun apply(action: String) = PomodoroActionReceiver.applyAction(state,noon,id,action)
    @Test fun endUnlocked() = assertNull(apply("end").runtime.session)
    @Test fun endEarlyNoCredit() = assertTrue(apply("end").days.isEmpty())
    @Test fun wrongPhaseIgnored() = assertEquals(state,PomodoroActionReceiver.applyAction(state,noon,"old","end"))
    @Test fun nextBeforeCompletionIgnored() = assertEquals(state,apply("next"))
    @Test fun halfway() = assertTrue(state.reconcile(noon.later(13)).runtime.session!!.checked)
    @Test fun onlyOneCredit() {
        val done = state.reconcile(later)
        assertEquals(done,done.reconcile(later))
        assertEquals(1,done.days.values.single().sessions)
        assertTrue(done.runtime.session!!.rest)
        assertFalse(done.runtime.session!!.locked)
    }
    @Test fun staleActionCannotStopBreak() {
        val done = state.reconcile(later)
        assertEquals(done,PomodoroActionReceiver.applyAction(done,later,id,"end"))
    }
    @Test fun lateReceiverSkipsElapsedBreak() = assertNull(state.reconcile(noon.later(31)).runtime.session)
    @Test fun noExtraCreditForBreak() = assertEquals(25,state.reconcile(later).reconcile(noon.later(31)).days.values.single().focused)
    @Test fun repeatedLateReceiversLeaveReplacementIntact() {
        val done = state.reconcile(later)
        val replacement = done.end(done.runtime.session!!.id).start(later,"New goal")
        for (action in listOf("next","end","next")) {
            assertEquals(replacement,PomodoroActionReceiver.applyAction(replacement,later,id,action))
        }
        assertEquals(1,replacement.days.values.single().sessions)
    }
}
