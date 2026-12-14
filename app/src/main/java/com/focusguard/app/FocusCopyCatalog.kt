package com.focusguard.app

object FocusCopyCatalog {
    fun dashboardGreeting(profile: UserPersonalization, hourOfDay: Int): String {
        val partOfDay = when (hourOfDay) {
            in 4..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..21 -> "Good evening"
            else -> "Late-night focus"
        }
        val nameSuffix = profile.displayName.trim().takeIf { it.isNotEmpty() }?.let { ", $it" }.orEmpty()
        return "$partOfDay$nameSuffix"
    }

    fun overlayWittyLine(tone: CoachingTone, name: String, isWebsite: Boolean = false): String {
        val who = name.trim().takeIf { it.isNotEmpty() }?.let { "$it, " }.orEmpty()
        return when (tone) {
            CoachingTone.HINGLISH_FUN -> if (isWebsite) {
                "${who}yeh site abhi band hai—apne goal pe wapas chalo!"
            } else {
                "Phone rakh de bhai, abhi focus ka time hai!"
            }
            CoachingTone.COACH -> if (isWebsite) {
                "${who}you blocked this site for a reason. Step back into deep work."
            } else {
                "${who}one small pause right now protects your whole study block."
            }
            CoachingTone.CALM -> if (isWebsite) {
                "Blocked during your focus time."
            } else {
                "Breathe, pause, and choose what matters next."
            }
            CoachingTone.STRICT -> if (isWebsite) {
                "${who}access denied. Return to your planned task immediately."
            } else {
                "${who}stay disciplined—close this app and finish your work."
            }
        }
    }

    fun appBlockedNotification(tone: CoachingTone, appLabel: String, reason: LockReason): Pair<String, String> {
        val reasonText = when (reason) {
            LockReason.DAILY_AUTO_LOCK -> "Study Schedule is active"
            LockReason.GLOBAL_BLOCK -> "Blocked by your focus rule"
            LockReason.MINDFUL_PAUSE -> "Mindful pause is active"
            LockReason.NONE -> "Focus protection is active"
        }
        val title = "$appLabel is taking a focus break"
        val body = when (tone) {
            CoachingTone.HINGLISH_FUN -> "${FocusNotificationCopy.appBlocked.random()} $reasonText."
            CoachingTone.COACH -> "Nice catch—staying off $appLabel keeps your momentum alive. ($reasonText.)"
            CoachingTone.CALM -> "$appLabel is paused. $reasonText."
            CoachingTone.STRICT -> "$appLabel blocked. $reasonText—get back to work."
        }
        return title to body
    }

    fun scheduleTransition(tone: CoachingTone, starting: Boolean): Pair<String, String> {
        val title = if (starting) "Study Hours Started" else "Study Hours Complete"
        val body = when (tone) {
            CoachingTone.HINGLISH_FUN ->
                if (starting) FocusNotificationCopy.scheduleStart.random()
                else FocusNotificationCopy.scheduleEnd.random()
            CoachingTone.COACH ->
                if (starting) "Your study window is active. Selected apps are guarded so you can lock in."
                else "Great job finishing your study block! Take a mindful breather."
            CoachingTone.CALM ->
                if (starting) "Scheduled focus window is now active."
                else "Scheduled focus window has ended."
            CoachingTone.STRICT ->
                if (starting) "Study hours locked. Distracting apps are now blocked."
                else "Study window ended. Review your progress before taking a break."
        }
        return title to body
    }

    fun pomodoroComplete(
        tone: CoachingTone,
        minutes: Int,
        subject: String,
        isBreakFinished: Boolean,
        name: String
    ): Pair<String, String> {
        val who = name.trim().takeIf { it.isNotEmpty() }?.let { "$it, " }.orEmpty()
        val subjectTag = subject.trim().takeIf { it.isNotEmpty() }?.let { " ($it)" }.orEmpty()
        if (isBreakFinished) {
            return "Break finished!" to when (tone) {
                CoachingTone.HINGLISH_FUN -> "${who}break over—ab agle focus sprint ke liye ready ho jao!"
                CoachingTone.COACH -> "${who}hope that refresh helped! Ready for your next focus session?"
                CoachingTone.CALM -> "Break timer completed."
                CoachingTone.STRICT -> "Break is over. Resume your next focus session now."
            }
        }
        return "${minutes}m Focus Complete$subjectTag!" to when (tone) {
            CoachingTone.HINGLISH_FUN -> "${who}shabaash! ${minutes}m ka solid session complete hua."
            CoachingTone.COACH -> "${who}awesome consistency! +${minutes}m added to your daily goal."
            CoachingTone.CALM -> "Completed ${minutes}m focus session$subjectTag."
            CoachingTone.STRICT -> "${minutes}m block done$subjectTag. Log your progress and stay sharp."
        }
    }

    fun dailyDigest(
        tone: CoachingTone,
        focusedMins: Int,
        goalMins: Int,
        blocksResisted: Int,
        name: String
    ): Pair<String, String> {
        val who = name.trim().takeIf { it.isNotEmpty() }?.let { "$it, " }.orEmpty()
        val pct = ((focusedMins * 100) / goalMins.coerceAtLeast(1)).coerceAtMost(999)
        return "Today's Focus Recap · ${focusedMins}m" to when (tone) {
            CoachingTone.HINGLISH_FUN ->
                "${who}aaj ${focusedMins}m (${pct}% goal) focus kiya aur $blocksResisted distractions roke!"
            CoachingTone.COACH ->
                "${who}you hit ${focusedMins}m of your ${goalMins}m goal ($pct%) and resisted $blocksResisted temptations."
            CoachingTone.CALM ->
                "${focusedMins}m focused ($pct% of ${goalMins}m goal) · $blocksResisted blocks resisted."
            CoachingTone.STRICT ->
                "Daily report: ${focusedMins}/${goalMins}m ($pct%). $blocksResisted distraction attempts stopped."
        }
    }
}
