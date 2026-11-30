package com.example.scrollfit.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.activity.ComponentActivity
import androidx.compose.foundation.selection.selectableGroup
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
}
