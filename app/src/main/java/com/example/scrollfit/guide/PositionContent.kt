package com.example.scrollfit.guide

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.scrollfit.R
import com.example.scrollfit.core.data.CameraChoice
import com.example.scrollfit.core.exercise.Exercise
import com.example.scrollfit.core.pose.FramingIssue
import com.example.scrollfit.platform.pose.CameraPoseStatus

data class PositionUiState(
    val exercise: Exercise,
    val camera: CameraChoice,
    val issue: FramingIssue?,
    val ready: Boolean,
    val starting: Boolean,
    val status: CameraPoseStatus,
    val startAllowed: Boolean = true,
    val controlsEnabled: Boolean = true,
    val countdownText: String? = null,
    val trackingAvailable: Boolean = status == CameraPoseStatus.TRACKING,
    val runKey: String = "position",
    val availableLenses: Set<CameraChoice>? = null,
    val noCamera: Boolean = false,
)

/** Position camera content. The caller owns the camera session and its image-aligned overlay. */
@Composable
fun PositionContent(
    state: PositionUiState,
    onStart: () -> Unit,
    onCameraChanged: (CameraChoice) -> Unit,
    onHelp: () -> Unit,
    onClose: () -> Unit,
    preview: @Composable (Modifier) -> Unit,
    onRequestPermission: (() -> Unit)? = null,
    onOpenSettings: (() -> Unit)? = null,
    onRetryCamera: (() -> Unit)? = null,
    recoveryContent: @Composable ColumnScope.() -> Unit = {},
    headerContent: @Composable ColumnScope.() -> Unit = {},
    helpOpen: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val guideStatus = GuideStatusState(
        runKey = state.runKey,
        exercise = state.exercise,
        status = state.status,
        issue = state.issue,
        ready = state.ready,
        trackingAvailable = state.trackingAvailable,
        stage = if (state.countdownText != null) GuideStatusStage.COUNTDOWN else GuideStatusStage.POSITION,
        startAllowed = state.startAllowed,
        starting = state.starting,
    )
    val guideMessageId = rememberGuideStatusMessage(guideStatus)
    val statusMessageId = if (state.noCamera) R.string.camera_no_lens else guideMessageId
    val helpFocusRequester = remember { FocusRequester() }
    val helpWasOpen = remember { androidx.compose.runtime.mutableStateOf(false) }
    LaunchedEffect(helpOpen) {
        if (!helpOpen && helpWasOpen.value) {
            androidx.compose.runtime.withFrameNanos { }
            helpFocusRequester.requestFocus()
        }
        helpWasOpen.value = helpOpen
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val shortLandscape = maxWidth >= 560.dp && maxHeight < 420.dp
        if (shortLandscape) {
            Row(Modifier.fillMaxSize().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PositionPreview(Modifier.weight(1.15f).fillMaxHeight(), preview)
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PositionHeading(state.exercise)
                    headerContent()
                    PositionInformation(state, statusMessageId,
                        Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        PositionRecovery(state, onRequestPermission, onOpenSettings, onRetryCamera)
                        recoveryContent()
                    }
                    PositionCameraChoices(if (state.noCamera) null else state.camera, onCameraChanged, state.controlsEnabled, state.availableLenses)
                    PositionActions(state, onStart, onHelp, onClose, helpFocusRequester, statusMessageId)
                }
            }
        } else {
            Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PositionHeading(state.exercise)
                headerContent()
                PositionPreview(Modifier.weight(0.9f).fillMaxWidth(), preview)
                PositionInformation(state, statusMessageId,
                    Modifier.weight(0.8f, fill = false).fillMaxWidth().heightIn(max = 180.dp)
                        .verticalScroll(rememberScrollState())) {
                    PositionRecovery(state, onRequestPermission, onOpenSettings, onRetryCamera)
                    recoveryContent()
                }
                PositionCameraChoices(if (state.noCamera) null else state.camera, onCameraChanged, state.controlsEnabled, state.availableLenses)
                PositionActions(state, onStart, onHelp, onClose, helpFocusRequester, statusMessageId)
            }
        }
    }
}

@Composable
private fun PositionRecovery(
    state: PositionUiState,
    onRequestPermission: (() -> Unit)?,
    onOpenSettings: (() -> Unit)?,
    onRetryCamera: (() -> Unit)?,
) {
    when {
        state.status == CameraPoseStatus.PERMISSION_REQUIRED -> Row(
            Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            onRequestPermission?.let { action ->
                Button(onClick = action, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.camera_grant))
                }
            }
            onOpenSettings?.let { action ->
                OutlinedButton(onClick = action, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.camera_settings))
                }
            }
        }
        state.status in cameraErrors && onRetryCamera != null -> OutlinedButton(
            onClick = onRetryCamera, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) { Text(stringResource(R.string.camera_retry)) }
    }
}

@Composable
private fun PositionHeading(exercise: Exercise) {
    val resources = guideResources(exercise)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(stringResource(R.string.position_title), style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(resources.title), style = MaterialTheme.typography.titleLarge)
            Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.secondaryContainer) {
                Text(stringResource(resources.viewpoint), modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun PositionPreview(modifier: Modifier, preview: @Composable (Modifier) -> Unit) {
    Surface(modifier, shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceVariant) {
        Box(Modifier.fillMaxSize()) { preview(Modifier.fillMaxSize()) }
    }
}

@Composable
private fun PositionInformation(
    state: PositionUiState,
    statusMessageId: Int,
    modifier: Modifier = Modifier,
    recoveryContent: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PositionStatus(state, statusMessageId)
        if (state.countdownText != null) {
            Text(stringResource(R.string.position_countdown_hint, state.countdownText),
                style = MaterialTheme.typography.titleMedium)
        }
        recoveryContent()
    }
}

@Composable
private fun PositionStatus(state: PositionUiState, messageId: Int) {
    val message = stringResource(messageId)
    val error = state.status in setOf(CameraPoseStatus.PERMISSION_REQUIRED, CameraPoseStatus.CAMERA_UNAVAILABLE,
        CameraPoseStatus.CAMERA_ERROR, CameraPoseStatus.MODEL_ERROR, CameraPoseStatus.INFERENCE_ERROR)
    val color = if (error) MaterialTheme.colorScheme.error else if (state.isFramedReady) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.tertiary
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHighest, shape = MaterialTheme.shapes.medium) {
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top) {
            Text(if (state.isFramedReady) "✓" else if (error) "!" else "•", color = color,
                style = MaterialTheme.typography.titleMedium, modifier = Modifier.clearAndSetSemantics {})
            Text(message, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f)
                .semantics { liveRegion = LiveRegionMode.Polite }.testTag("position_status"))
        }
    }
}

@Composable
private fun PositionCameraChoices(camera: CameraChoice?, onCameraChanged: (CameraChoice) -> Unit, enabled: Boolean,
    availableLenses: Set<CameraChoice>?) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.camera_choose_lens), style = MaterialTheme.typography.titleSmall)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CameraChoiceOption(CameraChoice.FRONT, camera, R.string.camera_front, onCameraChanged,
                Modifier.weight(1f), enabled && (availableLenses == null || CameraChoice.FRONT in availableLenses))
            CameraChoiceOption(CameraChoice.REAR, camera, R.string.camera_rear, onCameraChanged,
                Modifier.weight(1f), enabled && (availableLenses == null || CameraChoice.REAR in availableLenses))
        }
        if (availableLenses != null && availableLenses.size < 2) {
            Text(stringResource(R.string.camera_lens_unavailable), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun CameraChoiceOption(
    choice: CameraChoice,
    selectedCamera: CameraChoice?,
    @StringRes label: Int,
    onCameraChanged: (CameraChoice) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val selected = choice == selectedCamera
    Surface(modifier.selectable(selected, enabled = enabled, onClick = { onCameraChanged(choice) }, role = Role.RadioButton),
        shape = MaterialTheme.shapes.medium,
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            RadioButton(selected = selected, onClick = null, enabled = enabled)
            Text(stringResource(label), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun PositionActions(
    state: PositionUiState,
    onStart: () -> Unit,
    onHelp: () -> Unit,
    onClose: () -> Unit,
    helpFocusRequester: FocusRequester,
    statusMessageId: Int,
) {
    val statusMessage = stringResource(statusMessageId)
    val disabledDescription = stringResource(R.string.position_start_disabled, statusMessage)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TextButton(onClick = onHelp, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .focusRequester(helpFocusRequester)) {
            Text(stringResource(R.string.workout_help))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.countdownText == null) {
                OutlinedButton(onClick = onClose, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.challenge_close))
                }
                val enabled = state.canStart && !state.starting
                Button(onClick = onStart, enabled = enabled,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics {
                        if (!enabled) stateDescription = disabledDescription
                    }) {
                    Text(stringResource(R.string.position_start))
                }
            } else {
                Button(onClick = onClose, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.challenge_close))
                }
            }
        }
    }
}

private val PositionUiState.canStart: Boolean
    get() = startAllowed && isFramedReady

private val PositionUiState.isFramedReady: Boolean
    get() = ready && trackingAvailable && issue == FramingIssue.FRAMED && status == CameraPoseStatus.TRACKING

private val cameraErrors = setOf(CameraPoseStatus.CAMERA_UNAVAILABLE, CameraPoseStatus.CAMERA_ERROR,
    CameraPoseStatus.MODEL_ERROR, CameraPoseStatus.INFERENCE_ERROR)
