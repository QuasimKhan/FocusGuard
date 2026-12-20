package com.focusguard.app

import java.time.Instant

@kotlinx.serialization.Serializable
enum class LockAction { ALLOW, PAUSE, BLOCK }
enum class LockReason { NONE, GLOBAL_BLOCK, DAILY_AUTO_LOCK, MINDFUL_PAUSE }
data class LockDecision(val action: LockAction, val reason: LockReason, val endsAt: Instant? = null)

object LockPolicy {
    fun combine(mode: LockAction, slot: SlotEvaluationResult, pass: Boolean) = when {
        mode == LockAction.BLOCK -> LockDecision(LockAction.BLOCK,LockReason.GLOBAL_BLOCK)
        slot.active -> LockDecision(LockAction.BLOCK,LockReason.DAILY_AUTO_LOCK,slot.endsAt)
        mode == LockAction.PAUSE && !pass -> LockDecision(LockAction.PAUSE,LockReason.MINDFUL_PAUSE)
        else -> LockDecision(LockAction.ALLOW,LockReason.NONE)
    }
}
