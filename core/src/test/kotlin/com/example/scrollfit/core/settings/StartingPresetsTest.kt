package com.example.scrollfit.core.settings

import com.example.scrollfit.core.data.AppPreferences
import com.example.scrollfit.core.data.CameraChoice
import com.example.scrollfit.core.data.Challenge
import com.example.scrollfit.core.data.ChallengeMode
import com.example.scrollfit.core.data.ChallengeStatus
import com.example.scrollfit.core.data.DurableRepository
import com.example.scrollfit.core.data.MemoryStore
import com.example.scrollfit.core.data.TargetConfig
import com.example.scrollfit.core.exercise.Exercise
import com.example.scrollfit.core.exercise.ProductDefaults
import com.example.scrollfit.core.exercise.RewardRule
import com.example.scrollfit.core.time.WallClock
import java.time.LocalDate
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import org.junit.Assert.assertEquals
import org.junit.Test

class StartingPresetsTest {
    @Test fun bothPresetsPreviewAllowanceAndTheSelectedExercisesDefaultRule() {
        Exercise.entries.forEach { exercise ->
            val suggested = StartingPresets.preview(StartingPreset.SUGGESTED, exercise)
            val short = StartingPresets.preview(StartingPreset.SHORT_ALLOWANCE, exercise)

            assertEquals(StartingPresets.SUGGESTED_ALLOWANCE_MS, suggested.targetAllowanceMs)
            assertEquals(StartingPresets.SHORT_ALLOWANCE_MS, short.targetAllowanceMs)
            assertEquals(ProductDefaults.rewardRules.getValue(exercise), suggested.rewardRule)
            assertEquals(suggested.rewardRule, short.rewardRule)
        }
    }

    @Test fun editedPresetDraftChangesOnlyTheSelectedTargetAndExercise() {
        val target = TargetConfig(
            packageName = "selected",
            selected = true,
            baseAllowanceMs = 420_000,
            dailyAwardCapMs = 900_000,
        )
        val preferences = AppPreferences(
            monitoringEnabled = true,
            combinedCeilingMs = 2_400_000,
            zeroBaseEnabled = true,
            speechEnabled = false,
            camera = CameraChoice.FRONT,
            lastExercise = Exercise.SQUAT,
            sessionBoundaryMs = 210_000,
        )
        val selectedExercise = Exercise.PUSH_UP
        val editedRule = RewardRule(repetitions = 7, rewardSeconds = 75)

        val applied = StartingPresets.applyDraft(
            target = target,
            preferences = preferences,
            exercise = selectedExercise,
            targetAllowanceMs = 510_000,
            rewardRule = editedRule,
        )

        assertEquals(target.copy(baseAllowanceMs = 510_000), applied.target)
        assertEquals(
            preferences.copy(rewardRules = preferences.rewardRules + (selectedExercise to editedRule)),
            applied.preferences,
        )
        assertEquals(420_000L, target.baseAllowanceMs)
        assertEquals(ProductDefaults.rewardRules.getValue(selectedExercise),
            preferences.rewardRules.getValue(selectedExercise))
    }

    @Test fun previewLeavesSavedInputsUntouchedUntilDraftIsApplied() {
        val target = TargetConfig("selected", baseAllowanceMs = 600_000)
        val preferences = AppPreferences(rewardRules = ProductDefaults.rewardRules)

        StartingPresets.preview(StartingPreset.SHORT_ALLOWANCE, Exercise.SQUAT)

        assertEquals(TargetConfig("selected", baseAllowanceMs = 600_000), target)
        assertEquals(AppPreferences(rewardRules = ProductDefaults.rewardRules), preferences)
    }

    @Test fun savingPresetTargetKeepsAccruedUsageAndAwardCredit() = runSuspend {
        val day = LocalDate.of(2026, 11, 30)
        val clock = object : WallClock {
            override fun localDate() = day
            override fun epochMillis() = 1_234L
        }
        val store = MemoryStore()
        val repository = DurableRepository(store, clock)
        val target = TargetConfig(
            packageName = "selected",
            baseAllowanceMs = StartingPresets.SUGGESTED_ALLOWANCE_MS,
            dailyAwardCapMs = 900_000,
        )
        repository.saveTarget(target)
        val challenge = Challenge(
            id = "preset-challenge",
            packageName = target.packageName,
            day = day.toString(),
            exercise = Exercise.SQUAT,
            mode = ChallengeMode.ADVANCE,
            repetitionsRequired = 10,
            rewardMs = 120_000,
            startedAtEpochMs = 1_000,
        )
        repository.startChallenge(challenge)
        val award = requireNotNull(repository.awardCompletedChallenge(challenge.id, 10))
        repository.recordUsage(target.packageName, day.toString(), 60_000, 45_000)
        repository.saveSession(repository.session(target.packageName).copy(promptPending = true))
        val usageBefore = repository.dailyUsage(target.packageName)
        val combinedBefore = repository.combinedUsage()
        val sessionBefore = repository.session(target.packageName)

        val applied = StartingPresets.applyDraft(
            target = target,
            preferences = AppPreferences(),
            exercise = Exercise.SQUAT,
            targetAllowanceMs = StartingPresets.SHORT_ALLOWANCE_MS,
            rewardRule = RewardRule(12, 90),
        )
        repository.saveTarget(applied.target)

        assertEquals(StartingPresets.SHORT_ALLOWANCE_MS,
            repository.targets().single().baseAllowanceMs)
        assertEquals(usageBefore, repository.dailyUsage(target.packageName))
        assertEquals(combinedBefore, repository.combinedUsage())
        assertEquals(sessionBefore, repository.session(target.packageName))
        assertEquals(75_000L, usageBefore.awardedMs - usageBefore.earnedConsumedMs)
        assertEquals(award, store.awards[challenge.id])
        assertEquals(challenge.copy(status = ChallengeStatus.COMPLETED),
            repository.challenge(challenge.id))
    }

    private fun runSuspend(block: suspend () -> Unit) {
        var completion: Result<Unit>? = null
        block.startCoroutine(object : Continuation<Unit> {
            override val context = EmptyCoroutineContext
            override fun resumeWith(result: Result<Unit>) { completion = result }
        })
        checkNotNull(completion) { "Test adapter must complete synchronously" }.getOrThrow()
    }
}
