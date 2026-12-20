package com.focusguard.app

import kotlinx.serialization.Serializable

@Serializable
enum class FocusProfileType(val label: String, val defaultGoalMinutes: Int, val defaultMotto: String) {
    SCHOOL("School Student", 90, "One chapter at a time beats last-minute panic."),
    COLLEGE("College / University", 120, "Protect your focus hours—your future self will thank you."),
    EXAM_PREP("Competitive Exam", 240, "Consistency every single day wins the rank."),
    CODING_WORK("Coding & Deep Work", 150, "Deep work creates things distraction never can."),
    REDUCE_SCROLL("Reducing Scroll", 60, "A little space makes room for what matters."),
    GENERAL("Personal Focus", 90, "Attention is your superpower—spend it on what matters.")
}

@Serializable
enum class CoachingTone(val label: String, val description: String) {
    HINGLISH_FUN("Friendly Hinglish", "Playful desi reminders like 'Phone rakh de bhai!'"),
    COACH("Supportive Coach", "Warm, encouraging study & goal reminders"),
    CALM("Calm Minimal", "Short, quiet, distraction-free prompts"),
    STRICT("Strict Mentor", "Direct, no-excuses discipline cues")
}

@Serializable
data class UserPersonalization(
    val greeting: String = "",
    val displayName: String = "",
    val profileType: FocusProfileType = FocusProfileType.COLLEGE,
    val dailyGoalMinutes: Int = 120,
    val personalMotto: String = "",
    val coachingTone: CoachingTone = CoachingTone.HINGLISH_FUN,
    val studyToolboxPackages: Set<String> = emptySet(),
    val dailyDigestEnabled: Boolean = true,
    val allowBankingPauseDuringStrictLock: Boolean = false
) {
    val effectiveMotto: String
        get() = personalMotto.trim().ifBlank { profileType.defaultMotto }
}
