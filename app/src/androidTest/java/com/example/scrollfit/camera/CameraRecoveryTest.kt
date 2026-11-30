package com.example.scrollfit.camera

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.scrollfit.R
import com.example.scrollfit.core.data.CameraChoice
import com.example.scrollfit.core.exercise.Exercise
import com.example.scrollfit.guide.PositionContent
import com.example.scrollfit.guide.PositionUiState
import com.example.scrollfit.platform.pose.CameraPoseStatus
import com.example.scrollfit.ui.ScrollFitTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CameraRecoveryTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun singleLensStartsAvailableCamera() {
        val lenses = setOf(CameraChoice.FRONT)
        val selected = requireNotNull(resolveCamera(CameraChoice.REAR, lenses))
        compose.setContent {
            ScrollFitTheme {
                PositionContent(
                    state = PositionUiState(Exercise.SQUAT, selected, null, false, false,
                        CameraPoseStatus.INITIALIZING, availableLenses = lenses),
                    onStart = {}, onCameraChanged = {}, onHelp = {}, onClose = {}, preview = { Box(it) },
                )
            }
        }
        compose.onNodeWithText(compose.activity.getString(R.string.camera_front)).assertIsEnabled().assertIsSelected()
        compose.onNodeWithText(compose.activity.getString(R.string.camera_rear)).assertIsNotEnabled()
        compose.onNodeWithText(compose.activity.getString(R.string.position_start)).assertIsNotEnabled()
    }

    @Test fun denialAndNoLensExposeDifferentRecovery() {
        var denied by mutableStateOf(true)
        compose.setContent {
            ScrollFitTheme {
                PositionContent(
                    state = PositionUiState(Exercise.SQUAT, CameraChoice.REAR, null, false, false,
                        if (denied) CameraPoseStatus.PERMISSION_REQUIRED else CameraPoseStatus.CAMERA_UNAVAILABLE,
                        startAllowed = false, availableLenses = if (denied) null else emptySet(), noCamera = !denied),
                    onStart = {}, onCameraChanged = {}, onHelp = {}, onClose = {}, preview = { Box(it) },
                    onRequestPermission = {}, onOpenSettings = {}, onRetryCamera = {},
                )
            }
        }
        compose.onNodeWithText(compose.activity.getString(R.string.camera_grant)).assertExists()
        compose.onNodeWithText(compose.activity.getString(R.string.camera_settings)).assertExists()
        compose.onNodeWithText(compose.activity.getString(R.string.position_start)).assertIsNotEnabled()
        compose.runOnIdle { denied = false }
        compose.onNodeWithText(compose.activity.getString(R.string.camera_no_lens)).assertExists()
        compose.onNodeWithText(compose.activity.getString(R.string.camera_retry)).assertExists()
        compose.onNodeWithText(compose.activity.getString(R.string.camera_grant)).assertDoesNotExist()
        compose.onNodeWithText(compose.activity.getString(R.string.camera_front)).assertIsNotEnabled()
        compose.onNodeWithText(compose.activity.getString(R.string.camera_rear)).assertIsNotEnabled()
    }
}
