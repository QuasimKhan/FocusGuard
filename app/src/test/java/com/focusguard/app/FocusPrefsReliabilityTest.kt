package com.focusguard.app

import org.junit.Assert.*
import org.junit.Test
import java.time.*

internal val noon = Now(9900000,Instant.parse("2026-12-21T12:00:00Z").toEpochMilli(),7,ZoneOffset.UTC)
internal fun Now.later(minutes: Int) = copy(wall = wall + minutes*60000L,elapsed = elapsed + minutes*60000L)
internal val allDay = StudyScheduleSlot("a","Morning",true,0,0,packages=setOf("example"))
internal val enabled = FocusState(runtime = RuntimeData(ready=true))
internal val strict = enabled.copy(runtime=enabled.runtime.copy(strict=true))

class FocusPrefsReliabilityTest {
    private val off = SettingsData(master=false)
    private val cooling = strict.requestUnlock(noon)
    private val scheduled = enabled.copy(settings=SettingsData(windows=listOf(allDay)))
    private val running = enabled.start(noon,"Physics")
    @Test fun strictMaster() = assertEquals(strict,strict.changeSettings(off,noon))
    @Test fun coolingMaster() = assertEquals(cooling,cooling.changeSettings(off,noon))
    @Test fun releasedMaster() = assertEquals(off,cooling.reconcile(noon.later(60)).changeSettings(off,noon.later(60)).settings)
    @Test fun lockedWork() = assertEquals(running,running.changeSettings(off,noon))
    @Test fun lockedStudy() = assertEquals(scheduled,scheduled.changeSettings(off,noon))
    @Test fun existingPauseSurvivesLock() = assertFalse(enabled.copy(settings=off).start(noon,"").settings.master)
    @Test fun reboot() {
        val session = running.reconcile(noon.later(10).copy(boot=8,elapsed=100)).runtime.session!!
        assertTrue(session.locked)
        assertEquals("Physics",session.goal)
        assertEquals(900000L,session.timer.duration)
    }
    @Test fun expiredAfterRebootCreditsSubject() {
        val result = running.reconcile(noon.later(30).copy(boot=8,elapsed=100))
        assertEquals(25,result.days.values.single().subjects["General Study"])
    }
    @Test fun clockJump() = assertTrue(cooling.reconcile(noon.copy(wall=noon.wall+90000000)).runtime.strict)
    @Test fun rebootPreservesObservedWait() {
        val restarted = cooling.reconcile(noon.later(12)).reconcile(noon.later(120).copy(boot=8,elapsed=0))
        assertEquals(48*60000L,restarted.runtime.unlocking?.duration)
    }
    @Test fun invalidDeadline() = assertFalse(strict.copy(runtime=strict.runtime.copy(unlocking=noon.after(-1))).reconcile(noon).runtime.strict)
    @Test fun cannotStopLockedSession() = assertEquals(running,running.end(running.runtime.session!!.id))
    @Test fun onlyOneTimer() = assertEquals(running,running.start(noon,"New"))
    @Test fun bankingExpires() = assertNull(enabled.pauseBanking(noon).reconcile(noon.later(15)).runtime.banking)
    @Test fun strictBankingNeedsPriorConsent() = assertEquals(strict,strict.pauseBanking(noon))
    @Test fun priorConsentRespected() {
        val consent = SettingsData(profile=UserPersonalization(allowBankingPauseDuringStrictLock=true))
        assertNotNull(strict.copy(settings=consent).pauseBanking(noon).runtime.banking)
        assertEquals(strict,strict.changeSettings(consent,noon))
    }
    @Test fun activeWindowCanGrow() {
        val grown = scheduled.settings.copy(windows=listOf(allDay.copy(packages=setOf("example","other"))))
        assertEquals(grown,scheduled.changeSettings(grown,noon).settings)
    }
    @Test fun activeWindowCannotShrink() = assertEquals(scheduled,scheduled.changeSettings(SettingsData(),noon))
    @Test fun recoverySuspendsWindows() {
        val pending = scheduled.recover(noon)
        assertEquals(pending,pending.recover(noon.later(10)))
        assertFalse(pending.reconcile(noon.later(15)).settings.windows.single().enabled)
    }
    @Test fun recoveryWaitsForOtherLocks() {
        val waiting = scheduled.start(noon,"").recover(noon).reconcile(noon.later(15))
        assertTrue(waiting.active(noon))
        assertFalse(waiting.reconcile(noon.later(25)).active(noon))
    }
    @Test fun strictCannotReduceMode() {
        val blocked = strict.copy(settings=SettingsData(modes=mapOf("app" to LockAction.BLOCK)))
        assertEquals(blocked,blocked.changeSettings(SettingsData(),noon))
    }

    @Test fun weekdayRecoveryWaitsOnlyOnceThroughReboot() {
        val monday = allDay.copy(daysOfWeekMask=1,startMinute=600,endMinute=900)
        val config = SettingsData(windows=listOf(monday),cooldown=5)
        val waiting = strict.copy(settings=config).start(noon,"").recover(noon).reconcile(noon.later(16))
        assertTrue(waiting.active(noon))
        val reboot = noon.later(28).copy(boot=8,elapsed=1000)
        val cooling = waiting.reconcile(reboot).requestUnlock(reboot)
        assertTrue(cooling.runtime.strict)
        assertNull(cooling.runtime.session)
        val released = cooling.reconcile(reboot.later(5))
        assertFalse(released.locked(reboot.later(5)))
        assertNull(released.runtime.recovering)
        assertEquals(listOf(monday.copy(enabled=false)),released.settings.windows)
    }

    @Test fun inactiveScheduleCannotArmDelayedRemoval() {
        val future = enabled.copy(settings=SettingsData(windows=listOf(allDay.copy(daysOfWeekMask=2))))
        assertSame(future,future.recover(noon))
    }

    @Test fun invalidSessionDoesNotTrapOrEarnCredit() {
        val session = running.runtime.session!!.copy(timer=noon.after(181))
        val recovered = running.copy(runtime=running.runtime.copy(session=session)).reconcile(noon)
        assertFalse(recovered.locked(noon))
        assertTrue(recovered.days.isEmpty())
    }

    @Test fun invalidCooldownCannotExtendLock() {
        val damaged = cooling.copy(runtime=cooling.runtime.copy(unlocking=noon.after(1440)))
        assertFalse(damaged.reconcile(noon).locked(noon))
    }

    @Test fun removalWarningMatchesLiveLock() {
        assertTrue(UninstallProtection.warning(cooling,noon).contains("Strict Lock"))
        assertTrue(UninstallProtection.warning(running,noon).contains("locked focus"))
        assertTrue(UninstallProtection.warning(scheduled,noon).contains("study hours"))
        assertFalse(UninstallProtection.warning(running,noon.later(26)).contains("locked focus"))
    }
}
