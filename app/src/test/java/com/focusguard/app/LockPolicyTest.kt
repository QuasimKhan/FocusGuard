package com.focusguard.app

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class LockPolicyTest {
    private val pause = enabled.copy(settings=SettingsData(modes=mapOf("example" to LockAction.PAUSE)))
    private val scheduled = pause.copy(settings=pause.settings.copy(windows=listOf(allDay)))
    private fun policy(state: FocusState) = GuardRuntime.decision("example",state,noon)
    @org.junit.Before fun clear() = GuardRuntime.passes.clear()
    @Test fun openByDefault() = assertEquals(LockAction.ALLOW,policy(enabled).action)
    @Test fun pause() = assertEquals(LockReason.MINDFUL_PAUSE,policy(pause).reason)
    @Test fun off() = assertEquals(LockAction.ALLOW,policy(pause.copy(settings=pause.settings.copy(master=false))).action)
    @Test fun beforeSetup() = assertEquals(LockAction.ALLOW,policy(pause.copy(runtime=RuntimeData())).action)
    @Test fun activeSlot() = assertEquals(LockReason.DAILY_AUTO_LOCK,policy(scheduled).reason)
    @Test fun pass() {
        GuardRuntime.passes["example"] = noon.elapsed + PASS_MS
        assertEquals(LockAction.ALLOW,policy(pause).action)
    }
    @Test fun unrelatedPass() {
        GuardRuntime.passes["other"] = noon.elapsed + PASS_MS
        assertEquals(LockAction.PAUSE,policy(pause).action)
    }
    @Test fun expiryIsExclusive() {
        GuardRuntime.passes["example"] = noon.elapsed
        assertEquals(LockAction.PAUSE,policy(pause).action)
    }
    @Test fun slotRevokesPass() {
        GuardRuntime.passes["example"] = noon.elapsed + PASS_MS
        assertEquals(LockAction.BLOCK,policy(scheduled).action)
        assertTrue(GuardRuntime.passes.isEmpty())
    }
    @Test fun blockBeatsPassAndSlot() = assertEquals(LockReason.GLOBAL_BLOCK,
        LockPolicy.combine(LockAction.BLOCK,SlotEvaluationResult(true),true).reason)
    @Test fun exemptionsEvenWithStaleRules() {
        (BuiltInCompatibilityPackages.packages + listOf("com.android.phone","com.android.settings","com.android.camera","com.android.systemui")).forEach {
            val state = enabled.copy(settings=SettingsData(modes=mapOf(it to LockAction.BLOCK)))
            assertEquals(LockAction.ALLOW,GuardRuntime.decision(it,state,noon).action)
            assertTrue(ProtectedApps.sanitize(state.settings).modes.isEmpty())
        }
    }
    @Test fun lookalikesRemainEligible() = assertFalse(ProtectedApps.contains("com.phonepe.app.clone"))
    @Test fun bankingMaintainsRules() = assertEquals(policy(pause),policy(pause.pauseBanking(noon)))
    @Test fun packageSpecificWindow() = assertEquals(LockAction.ALLOW,GuardRuntime.decision("other",scheduled,noon).action)
}
