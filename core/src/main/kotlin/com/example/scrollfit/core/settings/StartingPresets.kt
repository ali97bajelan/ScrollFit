package com.example.scrollfit.core.settings

import com.example.scrollfit.core.data.AppPreferences
import com.example.scrollfit.core.data.TargetConfig
import com.example.scrollfit.core.exercise.Exercise
import com.example.scrollfit.core.exercise.ProductDefaults
import com.example.scrollfit.core.exercise.RewardRule

enum class StartingPreset {
    SUGGESTED,
    SHORT_ALLOWANCE,
}

data class StartingPresetPreview(
    val targetAllowanceMs: Long,
    val rewardRule: RewardRule,
)

data class StartingPresetApplication(
    val target: TargetConfig,
    val preferences: AppPreferences,
)

/** Optional starting values; applying them changes only one target and one exercise rule. */
object StartingPresets {
    const val SUGGESTED_ALLOWANCE_MS = 30L * 60 * 1_000
    const val SHORT_ALLOWANCE_MS = 15L * 60 * 1_000

    fun preview(preset: StartingPreset, exercise: Exercise): StartingPresetPreview =
        StartingPresetPreview(
            targetAllowanceMs = when (preset) {
                StartingPreset.SUGGESTED -> SUGGESTED_ALLOWANCE_MS
                StartingPreset.SHORT_ALLOWANCE -> SHORT_ALLOWANCE_MS
            },
            rewardRule = ProductDefaults.rewardRules.getValue(exercise),
        )

    /** Applies edited preset fields to copies, preserving every unrelated preference and target setting. */
    fun applyDraft(
        target: TargetConfig,
        preferences: AppPreferences,
        exercise: Exercise,
        targetAllowanceMs: Long,
        rewardRule: RewardRule,
    ): StartingPresetApplication {
        require(targetAllowanceMs >= 0L)
        require(rewardRule.repetitions > 0 && rewardRule.rewardSeconds > 0L)
        Math.multiplyExact(rewardRule.rewardSeconds, 1_000L)
        return StartingPresetApplication(
            target = target.copy(baseAllowanceMs = targetAllowanceMs),
            preferences = preferences.copy(rewardRules = preferences.rewardRules + (exercise to rewardRule)),
        )
    }
}
