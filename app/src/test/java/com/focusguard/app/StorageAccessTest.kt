package com.focusguard.app

import org.junit.Assert.*
import org.junit.Test

class StorageAccessTest {
    @Test fun lockSummaryNamesEveryRestrictionUntilItEnds() {
        val state = strict.copy(settings = SettingsData(cooldown = 5, windows = listOf(allDay)))
            .start(noon, "").requestUnlock(noon)
        assertEquals(3, state.activeLockLabels(noon).size)
        val warning = UninstallProtection.warning(state, noon)
        assertTrue(warning.contains("Strict Lock"))
        assertTrue(warning.contains("locked focus"))
        assertTrue(warning.contains("study hours"))
        val remaining = state.reconcile(noon.later(6))
        assertEquals(2, remaining.activeLockLabels(noon.later(6)).size)
        assertFalse(UninstallProtection.warning(state, noon.later(26)).contains("locked focus"))
        assertTrue(enabled.start(noon, "", rest = true).activeLockLabels(noon).isEmpty())
    }

    @Test fun noTimersNeedNoReconciliationAllocation() {
        assertSame(enabled, enabled.reconcile(noon))
        assertSame(strict, strict.reconcile(noon))
    }

    @Test fun administratorGatesErasureAfterSession() {
        val focus = enabled.start(noon,"Read")
        assertEquals(StorageAccess.PROTECTED, storageAccess(focus,noon,true))
        assertEquals(StorageAccess.ADMIN, storageAccess(focus,noon.later(25),true))
        assertEquals(StorageAccess.AVAILABLE, storageAccess(focus,noon.later(25),false))
    }

    @Test fun allFocusTimersProtectSettingsUntilTheyEnd() {
        val settings = SettingsData(lockWork = false, modes = mapOf("example" to LockAction.BLOCK))
        val work = enabled.copy(settings = settings).start(noon,"")
        assertEquals(StorageAccess.PROTECTED,storageAccess(work,noon,false))
        assertEquals(work,work.changeSettings(settings.copy(modes = emptyMap()),noon))
        assertEquals(work,work.changeSettings(settings.copy(browserAdult = false),noon))
        val ended = work.end(work.runtime.session!!.id)
        assertTrue(storageAccess(ended,noon,false).canErase)
    }

    @Test fun bankingPauseDoesNotEndStrictProtection() {
        val settings = SettingsData(profile = UserPersonalization(allowBankingPauseDuringStrictLock = true))
        val state = strict.copy(settings = settings).pauseBanking(noon).requestUnlock(noon)
        assertNotNull(state.runtime.banking)
        assertFalse(storageAccess(state,noon,false).canErase)
        assertNull(state.reconcile(noon.later(15)).runtime.banking)
        assertFalse(storageAccess(state,noon.later(59),false).canErase)
        assertTrue(storageAccess(state,noon.later(60),false).canErase)
    }

    @Test fun overlappingWindowOutlastsTimerAndCooldown() {
        val state = strict.copy(settings = SettingsData(cooldown = 5,
            windows = listOf(allDay.copy(startMinute = 720,endMinute = 760))))
            .start(noon,"").requestUnlock(noon)
        assertFalse(storageAccess(state,noon.later(7),false).canErase)
        assertFalse(storageAccess(state,noon.later(30),false).canErase)
        assertTrue(storageAccess(state,noon.later(40),false).canErase)
    }

    @Test fun scheduledProtectionWorksEvenWithoutAnOpenApp() {
        val state = enabled.copy(settings = SettingsData(windows = listOf(allDay)))
        assertFalse(storageAccess(state,noon,false).canErase)
        assertTrue(storageAccess(state.recover(noon),noon.later(15),false).canErase)
    }

    @Test fun breakAndSavedRulesAloneDoNotCausePermanentLocks() {
        val state = enabled.copy(settings = SettingsData(modes=mapOf("example" to LockAction.BLOCK)))
        assertTrue(storageAccess(state,noon,false).canErase)
        assertTrue(storageAccess(state.start(noon,"",rest = true),noon,false).canErase)
    }

    @Test fun exactBoundariesAgreeBeforeAnyCallback() {
        val state = strict.copy(settings = SettingsData(cooldown = 5, autoBreak = true,
            windows = listOf(allDay.copy(startMinute = 720, endMinute = 760))))
            .requestUnlock(noon).start(noon, "Read")
        for ((minute,count) in listOf(0 to 3, 5 to 2, 25 to 1, 40 to 0)) {
            val time = noon.later(minute)
            assertEquals(count, state.activeLockLabels(time).size)
            assertEquals(count > 0, state.protectingAccess(time))
            assertEquals(count == 0, storageAccess(state,time,false).canErase)
            assertEquals(minute < 5, UninstallProtection.warning(state,time).contains("Strict Lock"))
        }
        assertFalse(state.runtime.session!!.rest)
        assertNull(state.runtime.lastFinished)
        assertTrue(state.days.isEmpty())
    }

    @Test fun unknownStatusCannotAuthorizeDeletion() {
        assertFalse(StorageAccess.LOADING.canErase)
        assertFalse(storageAccess(null,noon,false).canErase)
        assertFalse(storageAccess(enabled,noon,null).canErase)
        assertFalse(storageAccess(enabled.copy(eligibility=ScheduleEligibility(uncertain=true)),noon,false).canErase)
        assertTrue(storageAccess(enabled,noon,false).canErase)
    }
}
