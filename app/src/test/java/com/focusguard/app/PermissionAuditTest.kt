package com.focusguard.app

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class PermissionAuditTest {
    private val working = PermissionAudit(usage=true,guard=true,display=true)
    @Test fun displayOnly() = assertFalse(PermissionAudit(display=true).rulesReady)
    @Test fun accessibilityOnly() = assertFalse(PermissionAudit(connected=true).rulesReady)
    @Test fun serviceMissing() = assertFalse(working.copy(guard=false).rulesReady)
    @Test fun optionalAccessibility() = assertTrue(working.rulesReady)
    @Test fun accessibilityHost() = assertTrue(working.copy(connected=true,display=false).rulesReady)
    @Test fun connecting() = assertFalse(working.copy(accessibility=true,display=false).rulesReady)
    @Test fun adminDoesNotImplyBattery() = assertFalse(working.copy(admin=true).battery)
    @Test fun independentStartup() = assertTrue(PermissionAudit(admin=true,battery=true,hasOem=true).hasOem)
    @Test fun lockRequiresActualProtection() {
        val ready = working.copy(admin=true)
        assertTrue(ready.lockReady)
        assertFalse(working.lockReady)
        assertFalse(ready.copy(usage=false).lockReady)
        assertFalse(ready.copy(display=false).lockReady)
        assertFalse(ready.copy(guard=false).lockReady)
        assertNotNull(ready.missingForLock(SettingsData(master=false)))
        assertNull(ready.missingForLock(SettingsData()))
    }
    @Test fun dailyLockPreventsRuleDowngradeAndBrowserRemoval() {
        val settings = SettingsData(windows=listOf(allDay),modes=mapOf("example" to LockAction.BLOCK))
        val daily = enabled.copy(settings=settings)
        assertTrue(daily.protectingAccess(noon))
        assertEquals(daily,daily.changeSettings(settings.copy(browserAdult=false),noon))
        assertEquals(daily,daily.changeSettings(settings.copy(modes=emptyMap()),noon))
        assertEquals(daily,daily.pauseBanking(noon))
        assertFalse(daily.recover(noon).reconcile(noon.later(16)).protectingAccess(noon.later(16)))
    }
    @Test fun accessibleRecoveryWithNoAdmin() {
        val state = strict.requestUnlock(noon).reconcile(noon.later(60))
        assertFalse(state.protectingAccess(noon.later(60)))
        assertFalse(working.lockReady)
    }
    @Test fun unlockedFocusProtectsAdminUntilItEnds() {
        val running = enabled.copy(settings=SettingsData(lockWork=false)).start(noon,"")
        assertTrue(running.protectingAccess(noon))
        assertFalse(running.end(running.runtime.session!!.id).protectingAccess(noon))
    }
    @Test fun consentAndInstrumentationAreNotUsage() {
        assertTrue(ProtectedApps.contains("com.android.vpndialogs"))
        assertTrue(ProtectedApps.contains("com.focusguard.app.test"))
        assertEquals("<1s",duration(890))
        assertEquals("0s",duration(0))
    }
    @Test fun rankingSeparatesTimeFromInterventions() {
        val day = Day(screen=mapOf("a" to 4L,"b" to 8L,"c" to 0L),attempts=mapOf("a" to 4,"c" to 3))
        assertEquals(listOf("b","a"),rankedUsage(day,false).map { it.pkg })
        assertEquals(listOf("a","c"),rankedUsage(day,true).map { it.pkg })
        assertEquals(0L,rankedUsage(day,true).last().ms)
    }
    @Test fun manufacturerConfirmationNeedsResultAndOneResume() {
        val launched = StartupVisit.LAUNCHED
        assertEquals(StartupVisit.NONE,StartupVisit.NONE.paused().result().resumed())
        assertEquals(StartupVisit.NONE,launched.paused().resumed())
        assertEquals(StartupVisit.NONE,launched.result().resumed())
        val returned = launched.paused().result().resumed()
        assertEquals(StartupVisit.CONFIRM,returned)
        assertEquals(StartupVisit.NONE,returned.paused().resumed())
        assertEquals(StartupVisit.NONE,StartupVisit.NONE.result().resumed())
        assertFalse(working.copy(admin=true,adminKnown=false).lockReady)
    }
}
