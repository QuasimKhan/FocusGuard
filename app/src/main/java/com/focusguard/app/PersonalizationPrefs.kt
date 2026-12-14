package com.focusguard.app

import android.content.Context
import org.json.JSONArray

enum class FocusProfileType(val label: String, val defaultGoalMinutes: Int, val defaultMotto: String) {
    SCHOOL("School Student", 90, "One chapter at a time beats last-minute panic."),
    COLLEGE("College / University", 120, "Protect your focus hours—your future self will thank you."),
    EXAM_PREP("Competitive Exam", 240, "Consistency every single day wins the rank."),
    CODING_WORK("Coding & Deep Work", 150, "Deep work creates things distraction never can."),
    GENERAL("Personal Focus", 90, "Attention is your superpower—spend it on what matters.")
}

enum class CoachingTone(val label: String, val description: String) {
    HINGLISH_FUN("Friendly Hinglish", "Playful desi reminders like 'Phone rakh de bhai!'"),
    COACH("Supportive Coach", "Warm, encouraging study & goal reminders"),
    CALM("Calm Minimal", "Short, quiet, distraction-free prompts"),
    STRICT("Strict Mentor", "Direct, no-excuses discipline cues")
}

data class UserPersonalization(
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

object PersonalizationPrefs {
    private const val PREF_NAME = "focus_guard_personalization"
    private const val KEY_DISPLAY_NAME = "display_name"
    private const val KEY_PROFILE_TYPE = "profile_type"
    private const val KEY_DAILY_GOAL_MINS = "daily_goal_minutes"
    private const val KEY_MOTTO = "personal_motto"
    private const val KEY_COACHING_TONE = "coaching_tone"
    private const val KEY_TOOLBOX_PACKAGES = "study_toolbox_packages"
    private const val KEY_DAILY_DIGEST = "daily_digest_enabled"
    private const val KEY_BANKING_DURING_STRICT = "banking_pause_during_strict"
    private const val KEY_PERSONALIZATION_BANNER_DISMISSED = "personalization_banner_dismissed"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun load(context: Context): UserPersonalization {
        val p = prefs(context)
        val profile = runCatching {
            FocusProfileType.valueOf(p.getString(KEY_PROFILE_TYPE, FocusProfileType.COLLEGE.name).orEmpty())
        }.getOrDefault(FocusProfileType.COLLEGE)
        val tone = runCatching {
            CoachingTone.valueOf(p.getString(KEY_COACHING_TONE, CoachingTone.HINGLISH_FUN.name).orEmpty())
        }.getOrDefault(CoachingTone.HINGLISH_FUN)
        val goal = p.getInt(KEY_DAILY_GOAL_MINS, profile.defaultGoalMinutes).coerceIn(15, 720)
        val toolbox = p.getStringSet(KEY_TOOLBOX_PACKAGES, emptySet())?.toSet() ?: emptySet()

        return UserPersonalization(
            displayName = p.getString(KEY_DISPLAY_NAME, "").orEmpty(),
            profileType = profile,
            dailyGoalMinutes = goal,
            personalMotto = p.getString(KEY_MOTTO, "").orEmpty(),
            coachingTone = tone,
            studyToolboxPackages = toolbox,
            dailyDigestEnabled = p.getBoolean(KEY_DAILY_DIGEST, true),
            allowBankingPauseDuringStrictLock = p.getBoolean(KEY_BANKING_DURING_STRICT, false)
        )
    }

    fun save(context: Context, data: UserPersonalization) {
        prefs(context).edit()
            .putString(KEY_DISPLAY_NAME, data.displayName.trim().take(32))
            .putString(KEY_PROFILE_TYPE, data.profileType.name)
            .putInt(KEY_DAILY_GOAL_MINS, data.dailyGoalMinutes.coerceIn(15, 720))
            .putString(KEY_MOTTO, data.personalMotto.trim().take(120))
            .putString(KEY_COACHING_TONE, data.coachingTone.name)
            .putStringSet(KEY_TOOLBOX_PACKAGES, data.studyToolboxPackages.toSet())
            .putBoolean(KEY_DAILY_DIGEST, data.dailyDigestEnabled)
            .putBoolean(KEY_BANKING_DURING_STRICT, data.allowBankingPauseDuringStrictLock)
            .apply()
        ScheduleCoordinator.scheduleDailyDigest(context)
    }

    fun toggleToolboxPackage(context: Context, packageName: String): Set<String> {
        val current = load(context).studyToolboxPackages.toMutableSet()
        if (!current.add(packageName)) current.remove(packageName)
        prefs(context).edit().putStringSet(KEY_TOOLBOX_PACKAGES, current).apply()
        return current
    }

    fun isPersonalizationBannerDismissed(context: Context): Boolean =
        prefs(context).getBoolean(KEY_PERSONALIZATION_BANNER_DISMISSED, false)

    fun dismissPersonalizationBanner(context: Context) {
        prefs(context).edit().putBoolean(KEY_PERSONALIZATION_BANNER_DISMISSED, true).apply()
    }
}
