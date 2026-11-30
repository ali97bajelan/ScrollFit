package com.example.scrollfit.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.activity.ComponentActivity
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.scrollfit.R
import com.example.scrollfit.core.data.CameraChoice
import com.example.scrollfit.core.exercise.Exercise
import com.example.scrollfit.core.pose.FramingIssue
import com.example.scrollfit.core.settings.DurationUnit
import com.example.scrollfit.core.settings.StartingPreset
import com.example.scrollfit.core.settings.StartingPresets
import com.example.scrollfit.monitoring.MonitorReadinessState
import com.example.scrollfit.guide.ExerciseGuideContent
import com.example.scrollfit.guide.PositionContent
import com.example.scrollfit.guide.PositionUiState
import com.example.scrollfit.platform.pose.CameraPoseStatus
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProductAccessibilityTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun disabledStartExplainsTheCameraProblemAndRecoveryStaysReachable() {
        var retries = 0
        compose.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(1f, 2f),
                LocalLayoutDirection provides LayoutDirection.Rtl,
            ) {
                ScrollFitTheme {
                    Box(Modifier.requiredSize(640.dp, 360.dp).testTag("position_root")) {
                        PositionContent(
                            state = PositionUiState(
                                exercise = Exercise.SQUAT,
                                camera = CameraChoice.FRONT,
                                issue = FramingIssue.SHOW_REQUIRED_PARTS,
                                ready = false,
                                starting = false,
                                status = CameraPoseStatus.CAMERA_ERROR,
                                startAllowed = false,
                            ),
                            onStart = {}, onCameraChanged = {}, onHelp = {}, onClose = {},
                            preview = { modifier -> Box(modifier.testTag("position_preview")) },
                            onRequestPermission = {}, onOpenSettings = {}, onRetryCamera = { retries++ },
                        )
                    }
                }
            }
        }

        val expectedDescription = compose.activity.getString(R.string.position_start_disabled,
            compose.activity.getString(R.string.camera_error))
        val start = compose.onNodeWithText(compose.activity.getString(R.string.position_start))
        start.assertIsNotEnabled()
        assertEquals(expectedDescription, start.fetchSemanticsNode().config[SemanticsProperties.StateDescription])
        compose.onNodeWithText(compose.activity.getString(R.string.workout_help))
            .assertHasClickAction().assertHeightIsAtLeast(48.dp)
        val retry = compose.onNodeWithText(compose.activity.getString(R.string.camera_retry))
        retry.assertHasClickAction().assertHeightIsAtLeast(48.dp)
        retry.performSemanticsAction(SemanticsActions.OnClick) { it() }
        compose.runOnIdle { assertEquals(1, retries) }
    }

    @Test fun guidePlaybackControlsAreLabeledAndReachable() {
        compose.setContent {
            ScrollFitTheme {
                Box(Modifier.fillMaxSize()) {
                    ExerciseGuideContent(Exercise.JUMPING_JACK, onContinue = {}, onClose = {})
                }
            }
        }

        listOf(R.string.position_demo_previous, R.string.position_demo_play, R.string.position_demo_next)
            .forEach { resource ->
                compose.onNodeWithText(compose.activity.getString(resource))
                    .assertHasClickAction().assertHeightIsAtLeast(48.dp)
            }
        compose.onNodeWithText(compose.activity.getString(R.string.position_continue))
            .assertHasClickAction().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText(compose.activity.getString(R.string.position_demo_pause)).assertDoesNotExist()
    }

    @Test fun settingsWriteFailureKeepsDraftAndRetryAppliesOnce() {
        compose.setContent {
            ScrollFitTheme {
                var rewardTime by rememberSaveable { mutableStateOf("5") }
                var preferredCamera by rememberSaveable { mutableStateOf(CameraChoice.REAR) }
                var saving by remember { mutableStateOf(false) }
                var failed by remember { mutableStateOf(false) }
                var message by remember { mutableStateOf<Int?>(null) }
                var attempts by remember { mutableIntStateOf(0) }
                var writes by remember { mutableIntStateOf(0) }
                var savedReward by remember { mutableStateOf("5") }
                var savedCamera by rememberSaveable { mutableStateOf(CameraChoice.REAR) }
                val recordedUsageMs = 120_000L
                Column {
                    DurationSetting(
                        value = rewardTime,
                        unit = DurationUnit.MINUTES,
                        onValueChange = { rewardTime = it },
                        onUnitChange = {},
                        label = R.string.product_reward_seconds,
                        positive = true,
                        enabled = !saving,
                    )
                    Column(Modifier.selectableGroup()) {
                        SelectionRow(preferredCamera == CameraChoice.FRONT, !saving,
                            stringResource(R.string.camera_front)) { preferredCamera = CameraChoice.FRONT }
                        SelectionRow(preferredCamera == CameraChoice.REAR, !saving,
                            stringResource(R.string.camera_rear)) { preferredCamera = CameraChoice.REAR }
                    }
                    SettingsSaveAction(
                        valid = true,
                        busy = saving,
                        saving = saving,
                        failed = failed,
                        failureMessage = R.string.settings_save_error_rewards,
                        message = message,
                        onSave = {
                            saving = true
                            failed = false
                            message = null
                            attempts++
                            if (attempts == 1) {
                                failed = true
                                saving = false
                            } else {
                                savedReward = rewardTime
                                savedCamera = preferredCamera
                                writes++
                                message = R.string.monitor_saved
                                saving = false
                            }
                        },
                    )
                    Text("draft=$rewardTime", Modifier.testTag("settings_draft"))
                    Text("saved=" + savedReward + ":" + savedCamera.name + ";writes=" + writes,
                        Modifier.testTag("settings_saved"))
                    Text("usage=$recordedUsageMs", Modifier.testTag("settings_usage"))
                }
            }
        }

        compose.onNode(hasSetTextAction()).performTextClearance()
        compose.onNode(hasSetTextAction()).performTextInput("12")
        compose.onNodeWithText(compose.activity.getString(R.string.camera_front)).performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.monitor_save)).performClick()

        val failure = compose.activity.getString(R.string.settings_save_error_rewards)
        val failureNode = compose.onNodeWithText(failure).fetchSemanticsNode().config
        assertEquals(LiveRegionMode.Polite, failureNode[SemanticsProperties.LiveRegion])
        compose.onNodeWithTag("settings_draft").assertTextEquals("draft=12")
        compose.onNodeWithTag("settings_saved").assertTextEquals("saved=5:REAR;writes=0")
        compose.onNodeWithTag("settings_usage").assertTextEquals("usage=120000")
        compose.onNodeWithText(compose.activity.getString(R.string.monitor_save)).assertIsEnabled()

        compose.onNodeWithText(compose.activity.getString(R.string.monitor_save)).performClick()
        compose.onNodeWithTag("settings_draft").assertTextEquals("draft=12")
        compose.onNodeWithTag("settings_saved").assertTextEquals("saved=12:FRONT;writes=1")
        compose.onNodeWithTag("settings_usage").assertTextEquals("usage=120000")
    }

    @Test fun invalidSettingsSaveFocusesTheFirstInvalidField() {
        val firstExercise = Exercise.entries.first()
        val invalidReward = firstInvalidRewardDraft(
            rules = Exercise.entries.associateWith { "10" to "5" } + (firstExercise to ("" to "5")),
            rewardUnits = Exercise.entries.associateWith { DurationUnit.MINUTES.name },
            preservedMilliseconds = emptyMap(),
        )
        assertEquals(firstExercise, invalidReward?.exercise)
        assertEquals(RewardDraftInput.REPETITIONS, invalidReward?.input)

        compose.setContent {
            ScrollFitTheme {
                val firstInvalid = remember { FocusRequester() }
                val laterField = remember { FocusRequester() }
                Column {
                    NumberSetting("", {}, R.string.product_repetitions, valid = false,
                        focusRequester = firstInvalid)
                    DurationSetting(
                        value = "1",
                        unit = DurationUnit.MINUTES,
                        onValueChange = {}, onUnitChange = {},
                        label = R.string.product_reward_seconds,
                        positive = true, enabled = true,
                        focusRequester = laterField,
                    )
                    SettingsSaveAction(valid = false, busy = false, saving = false,
                        failed = false, message = null,
                        onInvalidSave = {
                            when (invalidReward?.input) {
                                RewardDraftInput.REPETITIONS -> firstInvalid.requestFocus()
                                RewardDraftInput.DURATION -> laterField.requestFocus()
                                null -> Unit
                            }
                        }, onSave = {})
                }
            }
        }
        compose.onNodeWithText(compose.activity.getString(R.string.monitor_save)).performClick()
        val textFields = compose.onAllNodes(hasSetTextAction())
        textFields[0].assertIsFocused()
        textFields[1].assertIsNotFocused()
    }

    @Test fun homeChoosesOneActionBeforeBudgetDetails() {
        fun target(
            packageName: String,
            label: String = packageName,
            spendable: Boolean = false,
            earnable: Boolean = false,
            paused: Boolean = false,
            reason: Int = R.string.challenge_cap,
        ) = HomeTargetOption(packageName, label, spendable, earnable, paused, reason)

        assertEquals(
            HomePrimaryAction.GuidedSetup,
            chooseHomePrimaryAction(false, MonitorReadinessState.OFF, emptyList()),
        )
        assertEquals(
            HomePrimaryAction.EnableMonitoring,
            chooseHomePrimaryAction(false, MonitorReadinessState.READY_TO_ENABLE, listOf(target("first"))),
        )
        assertEquals(
            HomePrimaryAction.RecoverMonitoring,
            chooseHomePrimaryAction(true, MonitorReadinessState.CONNECTING, listOf(target("first"))),
        )
        assertEquals(
            HomePrimaryAction.OpenTarget("first", "First"),
            chooseHomePrimaryAction(true, MonitorReadinessState.ACTIVE, listOf(
                target("first", "First", spendable = true),
                target("second", "Second", spendable = true),
            )),
        )
        assertEquals(
            HomePrimaryAction.OpenTarget("second", "Second"),
            chooseHomePrimaryAction(true, MonitorReadinessState.ACTIVE, listOf(
                target("first", "First", earnable = true),
                target("second", "Second", spendable = true),
            )),
        )
        assertEquals(
            HomePrimaryAction.EarnForTarget("first", "First"),
            chooseHomePrimaryAction(true, MonitorReadinessState.ACTIVE, listOf(
                target("first", "First", earnable = true),
                target("second", "Second", earnable = true),
            )),
        )
        val capped = chooseHomePrimaryAction(true, MonitorReadinessState.ACTIVE,
            listOf(target("first", reason = R.string.challenge_cap)))
        assertEquals(HomePrimaryAction.ExerciseOnly(R.string.challenge_cap), capped)
        assertEquals(
            HomePrimaryAction.ExerciseOnly(R.string.product_session_pending),
            chooseHomePrimaryAction(true, MonitorReadinessState.ACTIVE,
                listOf(target("first", paused = true, reason = R.string.product_session_pending))),
        )

        compose.setContent {
            ScrollFitTheme {
                Column {
                    HomePrimaryAction(
                        action = capped,
                        onSetup = {}, onOpenTarget = {}, onEarn = {}, onExerciseOnly = {},
                    )
                    Text("budget details", Modifier.testTag("budget_details"))
                }
            }
        }
        val primaryButton = compose.onNodeWithTag("home_primary_button")
        primaryButton.assertHasClickAction().assertHeightIsAtLeast(48.dp)
        assertEquals(1, compose.onAllNodesWithTag("home_primary_button").fetchSemanticsNodes().size)
        assert(
            compose.onNodeWithTag("home_primary_action").fetchSemanticsNode().boundsInRoot.top <
                compose.onNodeWithTag("budget_details").fetchSemanticsNode().boundsInRoot.top,
        )
        compose.onNodeWithText(compose.activity.getString(R.string.challenge_cap))
            .assertTextEquals(compose.activity.getString(R.string.challenge_cap))
    }

    @Test fun startingPresetPreviewsStayDraftedUntilSaveAndCancelRestoresPriorValues() {
        val usageMs = 72_000L
        val earnedCreditMs = 90_000L
        compose.setContent {
            ScrollFitTheme {
                var selectedPreset by remember { mutableStateOf<StartingPreset?>(null) }
                var allowance by remember { mutableStateOf(DurationDraft.fromMilliseconds(600_000L)) }
                var repetitions by remember { mutableStateOf("5") }
                var reward by remember { mutableStateOf(DurationDraft.fromMilliseconds(60_000L)) }
                var backup by remember { mutableStateOf<List<String>?>(null) }
                var savedAllowance by remember { mutableStateOf(allowance) }
                var savedRepetitions by remember { mutableStateOf(repetitions) }
                var savedReward by remember { mutableStateOf(reward) }
                val exercise = Exercise.SQUAT
                fun valueText(a: DurationDraft, reps: String, rewardDraft: DurationDraft) =
                    "${a.value}/${a.unit.name}:$reps:${rewardDraft.value}/${rewardDraft.unit.name}"

                Column {
                    StartingPresetPanel(
                        targetOptions = listOf("target.package" to "Target"),
                        selectedTarget = "target.package",
                        onTargetSelected = {},
                        exercise = exercise,
                        onExerciseSelected = {},
                        preset = selectedPreset,
                        allowance = allowance,
                        onAllowanceValueChange = {
                            allowance = allowance.copy(value = it, preservedMilliseconds = null)
                        },
                        onAllowanceUnitChange = { allowance = allowance.convertedTo(it, positive = false) ?: allowance },
                        repetitions = repetitions,
                        repetitionsValid = repetitions.toIntOrNull()?.let { it > 0 } == true,
                        onRepetitionsChange = { repetitions = it },
                        rewardDuration = reward,
                        onRewardValueChange = { reward = reward.copy(value = it, preservedMilliseconds = null) },
                        onRewardUnitChange = { reward = reward.convertedTo(it, positive = true) ?: reward },
                        allowanceFocusRequester = remember { FocusRequester() },
                        repetitionsFocusRequester = remember { FocusRequester() },
                        rewardFocusRequester = remember { FocusRequester() },
                        enabled = true,
                        onChoosePreset = { option ->
                            if (backup == null) backup = listOf(
                                allowance.value, allowance.unit.name, allowance.preservedMilliseconds?.toString().orEmpty(),
                                repetitions, reward.value, reward.unit.name, reward.preservedMilliseconds?.toString().orEmpty(),
                            )
                            val preview = StartingPresets.preview(option, exercise)
                            allowance = DurationDraft.fromMilliseconds(preview.targetAllowanceMs)
                            repetitions = preview.rewardRule.repetitions.toString()
                            reward = DurationDraft.fromMilliseconds(preview.rewardRule.rewardSeconds * 1_000L)
                            selectedPreset = option
                        },
                        onCancelPreset = {
                            backup?.let {
                                allowance = DurationDraft(it[0], DurationUnit.valueOf(it[1]), it[2].toLongOrNull())
                                repetitions = it[3]
                                reward = DurationDraft(it[4], DurationUnit.valueOf(it[5]), it[6].toLongOrNull())
                            }
                            backup = null
                            selectedPreset = null
                        },
                        onOpenSetup = {},
                    )
                    Button(onClick = {
                        savedAllowance = allowance
                        savedRepetitions = repetitions
                        savedReward = reward
                        backup = null
                        selectedPreset = null
                    }) { Text(stringResource(R.string.monitor_save)) }
                    Text(
                        "saved=${valueText(savedAllowance, savedRepetitions, savedReward)};" +
                            "draft=${valueText(allowance, repetitions, reward)};usage=$usageMs;credit=$earnedCreditMs",
                        Modifier.testTag("starting_preset_state"),
                    )
                }
            }
        }

        val suggested = compose.onNodeWithText(compose.activity.getString(R.string.settings_starting_suggested))
        suggested.assertHasClickAction().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText(compose.activity.getString(R.string.settings_starting_short))
            .assertHasClickAction().assertHeightIsAtLeast(48.dp)
        suggested.performClick()
        compose.onNodeWithTag("starting_preset_state")
            .assertTextEquals("saved=10/MINUTES:5:1/MINUTES;draft=30/MINUTES:10:2/MINUTES;usage=72000;credit=90000")

        val fields = compose.onAllNodes(hasSetTextAction())
        assertEquals(3, fields.fetchSemanticsNodes().size)
        fields[0].performTextClearance(); fields[0].performTextInput("20")
        fields[1].performTextClearance(); fields[1].performTextInput("6")
        fields[2].performTextClearance(); fields[2].performTextInput("3")
        compose.onNodeWithTag("starting_preset_state")
            .assertTextEquals("saved=10/MINUTES:5:1/MINUTES;draft=20/MINUTES:6:3/MINUTES;usage=72000;credit=90000")
        compose.onNodeWithText(compose.activity.getString(R.string.settings_starting_cancel))
            .assertHasClickAction().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText(compose.activity.getString(R.string.monitor_save)).performClick()
        compose.onNodeWithTag("starting_preset_state")
            .assertTextEquals("saved=20/MINUTES:6:3/MINUTES;draft=20/MINUTES:6:3/MINUTES;usage=72000;credit=90000")

        compose.onNodeWithText(compose.activity.getString(R.string.settings_starting_suggested)).performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.settings_starting_cancel)).performClick()
        compose.onNodeWithTag("starting_preset_state")
            .assertTextEquals("saved=20/MINUTES:6:3/MINUTES;draft=20/MINUTES:6:3/MINUTES;usage=72000;credit=90000")
    }
}
