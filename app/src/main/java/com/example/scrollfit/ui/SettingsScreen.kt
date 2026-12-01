package com.example.scrollfit.ui

import androidx.annotation.StringRes
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.scrollfit.R
import com.example.scrollfit.ScrollFitApplication
import com.example.scrollfit.challenge.label
import com.example.scrollfit.core.data.CameraChoice
import com.example.scrollfit.core.exercise.Exercise
import com.example.scrollfit.core.exercise.RewardRule
import com.example.scrollfit.core.settings.DurationInput
import com.example.scrollfit.core.settings.DurationUnit
import com.example.scrollfit.core.settings.SettingNumbers
import com.example.scrollfit.core.settings.StartingPreset
import com.example.scrollfit.core.settings.StartingPresets
import com.example.scrollfit.monitoring.MonitorRuntime
import com.example.scrollfit.monitoring.applyMonitoringSetupEdits
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private enum class SettingsAction { MONITORING, SAVE, DELETE_HISTORY }
private enum class SettingsSubmenu(@StringRes val title: Int) {
    MONITORING(R.string.settings_section_monitoring),
    REWARDS(R.string.settings_section_rewards),
    PREFERENCES(R.string.settings_section_preferences),
    DATA_PRIVACY(R.string.settings_section_data_privacy),
}

internal enum class RewardDraftInput { REPETITIONS, DURATION }
internal data class InvalidRewardDraft(val exercise: Exercise, val input: RewardDraftInput)

internal fun firstInvalidRewardDraft(
    rules: Map<Exercise, Pair<String, String>>,
    rewardUnits: Map<Exercise, String>,
    preservedMilliseconds: Map<String, Long>,
    preferredExercise: Exercise? = null,
): InvalidRewardDraft? {
    val order = listOfNotNull(preferredExercise) + Exercise.entries.filter { it != preferredExercise }
    for (exercise in order) {
        val rule = rules.getValue(exercise)
        if (SettingNumbers.positiveInt(rule.first) == null) {
            return InvalidRewardDraft(exercise, RewardDraftInput.REPETITIONS)
        }
        val durationValid = preservedMilliseconds[exercise.name]?.let { it > 0L }
            ?: (DurationInput.parse(rule.second, DurationUnit.valueOf(rewardUnits.getValue(exercise)), true) != null)
        if (!durationValid) return InvalidRewardDraft(exercise, RewardDraftInput.DURATION)
    }
    return null
}

@Composable
internal fun SettingsScreen(onSetup: () -> Unit, onWelcome: () -> Unit) {
    val context = LocalContext.current
    val persistence = (context.applicationContext as ScrollFitApplication).persistence
    val data = rememberProductData()
    val scope = rememberCoroutineScope()
    var activeAction by remember { mutableStateOf<SettingsAction?>(null) }
    var monitoringFailed by remember { mutableStateOf(false) }
    var saveFailed by remember { mutableStateOf(false) }
    var deleteFailed by remember { mutableStateOf(false) }
    var saveMessage by remember { mutableStateOf<Int?>(null) }
    var deleteMessage by remember { mutableStateOf<Int?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var submenu by rememberSaveable { mutableStateOf<SettingsSubmenu?>(null) }
    val busy = activeAction != null
    BackHandler(enabled = submenu != null && !confirmDelete) {
        if (!busy) submenu = null
    }
    fun perform(type: SettingsAction, action: suspend () -> Unit) {
        if (activeAction != null) return
        activeAction = type
        when (type) {
            SettingsAction.MONITORING -> monitoringFailed = false
            SettingsAction.SAVE -> { saveFailed = false; saveMessage = null }
            SettingsAction.DELETE_HISTORY -> { deleteFailed = false; deleteMessage = null }
        }
        scope.launch {
            try { action() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                when (type) {
                    SettingsAction.MONITORING -> monitoringFailed = true
                    SettingsAction.SAVE -> saveFailed = true
                    SettingsAction.DELETE_HISTORY -> deleteFailed = true
                }
            }
            finally { activeAction = null }
        }
    }
    ProductPage(submenu?.title ?: R.string.settings, scrollResetKey = submenu?.title ?: R.string.settings) {
        if (submenu != null) {
            TextButton(onClick = { submenu = null }, enabled = !busy) {
                Text(stringResource(R.string.product_back))
            }
        }
        ProductContent(data) { snapshot ->
            val initial = snapshot.preferences
            val initialRewardDrafts = remember(initial.rewardRules) { initial.rewardRules.mapValues { (_, rule) ->
                DurationDraft.fromMilliseconds(Math.multiplyExact(rule.rewardSeconds, 1_000L))
            } }
            var rules by rememberSaveable { mutableStateOf(initial.rewardRules.mapValues { (item, rule) ->
                rule.repetitions.toString() to initialRewardDrafts.getValue(item).value
            }) }
            var rewardUnits by rememberSaveable { mutableStateOf(initialRewardDrafts.mapValues { (_, draft) -> draft.unit.name }) }
            var rewardPreserved by rememberSaveable { mutableStateOf(initialRewardDrafts.mapNotNull { (item, draft) ->
                draft.preservedMilliseconds?.let { item.name to it }
            }.toMap()) }
            var speech by rememberSaveable { mutableStateOf(initial.speechEnabled) }
            var camera by rememberSaveable { mutableStateOf(initial.camera) }
            var exercise by rememberSaveable { mutableStateOf(initial.lastExercise) }
            var originalRules by remember { mutableStateOf(initial.rewardRules) }
            var targetAllowanceDrafts by rememberSaveable(stateSaver = durationDraftMapSaver) {
                mutableStateOf(snapshot.configs.associate { it.packageName to DurationDraft.fromMilliseconds(it.baseAllowanceMs) })
            }
            val startingTargetOptions = snapshot.configs.mapNotNull { config ->
                snapshot.apps.firstOrNull { it.packageName == config.packageName }?.let { config.packageName to it.label }
            }
            var presetTarget by rememberSaveable {
                mutableStateOf(startingTargetOptions.firstOrNull()?.first.orEmpty())
            }
            var presetExercise by rememberSaveable(initial.lastExercise) { mutableStateOf(initial.lastExercise) }
            var selectedPreset by rememberSaveable { mutableStateOf<StartingPreset?>(null) }
            var presetBackup by rememberSaveable { mutableStateOf<ArrayList<String>?>(null) }
            val presetAllowanceFocusRequester = remember { FocusRequester() }
            var speechDirty by rememberSaveable { mutableStateOf(false) }
            var cameraDirty by rememberSaveable { mutableStateOf(false) }
            var exerciseDirty by rememberSaveable { mutableStateOf(false) }
            val selectedPresetTarget = snapshot.configs.firstOrNull { it.packageName == presetTarget }
            val selectedPresetAllowance = selectedPresetTarget?.let { targetAllowanceDrafts[it.packageName] }
            val presetAllowanceValid = selectedPreset == null ||
                selectedPresetAllowance?.milliseconds(positive = false) != null
            val invalidReward = firstInvalidRewardDraft(
                rules, rewardUnits, rewardPreserved,
                preferredExercise = presetExercise.takeIf { selectedPreset != null },
            )
            val valid = invalidReward == null && presetAllowanceValid
            val repetitionFocusers = remember { Exercise.entries.associateWith { FocusRequester() } }
            val durationFocusers = remember { Exercise.entries.associateWith { FocusRequester() } }
            var pendingInvalidReward by remember { mutableStateOf<InvalidRewardDraft?>(null) }
            var pendingPresetAllowanceFocus by remember { mutableStateOf(false) }

            LaunchedEffect(snapshot.configs.map { it.packageName to it.baseAllowanceMs }) {
                val missingDrafts = snapshot.configs.filter { it.packageName !in targetAllowanceDrafts }
                    .associate { it.packageName to DurationDraft.fromMilliseconds(it.baseAllowanceMs) }
                if (missingDrafts.isNotEmpty()) targetAllowanceDrafts = targetAllowanceDrafts + missingDrafts
                if (startingTargetOptions.none { it.first == presetTarget }) {
                    presetTarget = startingTargetOptions.firstOrNull()?.first.orEmpty()
                }
            }

            fun focusFirstInvalidReward() {
                val invalid = invalidReward ?: return
                saveFailed = false
                saveMessage = R.string.settings_validation_focus
                pendingInvalidReward = invalid
                if (submenu != SettingsSubmenu.REWARDS) submenu = SettingsSubmenu.REWARDS
            }

            fun focusFirstInvalidSetting() {
                if (selectedPreset != null && !presetAllowanceValid) {
                    saveFailed = false
                    saveMessage = R.string.settings_validation_focus
                    pendingPresetAllowanceFocus = true
                    if (submenu != SettingsSubmenu.REWARDS) submenu = SettingsSubmenu.REWARDS
                } else {
                    focusFirstInvalidReward()
                }
            }

            fun cancelStartingPreset() {
                val backup = presetBackup
                if (backup != null && backup.size == 9) {
                    val targetName = backup[0]
                    val allowanceUnit = runCatching { DurationUnit.valueOf(backup[2]) }.getOrNull()
                    val exercise = runCatching { Exercise.valueOf(backup[4]) }.getOrNull()
                    val rewardUnit = runCatching { DurationUnit.valueOf(backup[7]) }.getOrNull()
                    if (allowanceUnit != null && exercise != null && rewardUnit != null) {
                        targetAllowanceDrafts = targetAllowanceDrafts + (targetName to DurationDraft(
                            backup[1], allowanceUnit, backup[3].toLongOrNull(),
                        ))
                        rules = rules + (exercise to (backup[5] to backup[6]))
                        rewardUnits = rewardUnits + (exercise to rewardUnit.name)
                        rewardPreserved = backup[8].toLongOrNull()?.let {
                            rewardPreserved + (exercise.name to it)
                        } ?: (rewardPreserved - exercise.name)
                        presetTarget = targetName
                        presetExercise = exercise
                    }
                }
                selectedPreset = null
                presetBackup = null
                saveFailed = false
                saveMessage = null
            }

            fun selectStartingPreset(preset: StartingPreset) {
                val target = selectedPresetTarget ?: return
                val allowance = selectedPresetAllowance ?: DurationDraft.fromMilliseconds(target.baseAllowanceMs)
                if (presetBackup == null) {
                    val rule = rules.getValue(presetExercise)
                    presetBackup = arrayListOf(
                        target.packageName,
                        allowance.value,
                        allowance.unit.name,
                        allowance.preservedMilliseconds?.toString().orEmpty(),
                        presetExercise.name,
                        rule.first,
                        rule.second,
                        rewardUnits.getValue(presetExercise),
                        rewardPreserved[presetExercise.name]?.toString().orEmpty(),
                    )
                }
                val preview = StartingPresets.preview(preset, presetExercise)
                val rewardDraft = DurationDraft.fromMilliseconds(
                    Math.multiplyExact(preview.rewardRule.rewardSeconds, 1_000L),
                )
                targetAllowanceDrafts = targetAllowanceDrafts +
                    (target.packageName to DurationDraft.fromMilliseconds(preview.targetAllowanceMs))
                rules = rules + (presetExercise to (
                    preview.rewardRule.repetitions.toString() to rewardDraft.value
                ))
                rewardUnits = rewardUnits + (presetExercise to rewardDraft.unit.name)
                rewardPreserved = rewardDraft.preservedMilliseconds?.let {
                    rewardPreserved + (presetExercise.name to it)
                } ?: (rewardPreserved - presetExercise.name)
                selectedPreset = preset
                saveFailed = false
                saveMessage = null
            }

            LaunchedEffect(submenu, pendingInvalidReward, pendingPresetAllowanceFocus) {
                if (submenu != SettingsSubmenu.REWARDS) return@LaunchedEffect
                if (pendingPresetAllowanceFocus) {
                    withFrameNanos { }
                    presetAllowanceFocusRequester.requestFocus()
                    pendingPresetAllowanceFocus = false
                    return@LaunchedEffect
                }
                val invalid = pendingInvalidReward ?: return@LaunchedEffect
                withFrameNanos { }
                when (invalid.input) {
                    RewardDraftInput.REPETITIONS -> repetitionFocusers.getValue(invalid.exercise).requestFocus()
                    RewardDraftInput.DURATION -> durationFocusers.getValue(invalid.exercise).requestFocus()
                }
                pendingInvalidReward = null
            }

            fun saveSettings() {
                if (!valid) {
                    focusFirstInvalidSetting()
                    return
                }
                val savedRules = rules.mapValues { (item, value) -> RewardRule(
                    requireNotNull(SettingNumbers.positiveInt(value.first)),
                    (rewardPreserved[item.name] ?: requireNotNull(DurationInput.parse(value.second,
                        DurationUnit.valueOf(rewardUnits.getValue(item)), true))) / 1000) }
                val changedRules = savedRules.filter { (item, rule) -> originalRules[item] != rule }
                val savedCamera = camera; val savedExercise = exercise; val savedSpeech = speech
                val changeCamera = cameraDirty; val changeExercise = exerciseDirty; val changeSpeech = speechDirty
                val targetName = presetTarget.takeIf { selectedPreset != null }
                val targetAllowanceMs = targetName?.let {
                    requireNotNull(targetAllowanceDrafts[it]?.milliseconds(positive = false))
                }
                val presetExerciseToSave = presetExercise
                val presetRuleToSave = savedRules.getValue(presetExerciseToSave)
                perform(SettingsAction.SAVE) {
                    val repository = persistence.repository()
                    val presetApplication = targetName?.let { packageName ->
                        val currentTarget = requireNotNull(repository.targets().firstOrNull {
                            it.packageName == packageName && it.selected
                        })
                        StartingPresets.applyDraft(
                            target = currentTarget,
                            preferences = initial,
                            exercise = presetExerciseToSave,
                            targetAllowanceMs = requireNotNull(targetAllowanceMs),
                            rewardRule = presetRuleToSave,
                        )
                    }
                    applyMonitoringSetupEdits(
                        removedTargets = emptySet(),
                        savedTargets = listOfNotNull(presetApplication?.target),
                        removeTarget = repository::removeTarget,
                        saveTarget = repository::saveTarget,
                        writePreferences = {
                            persistence.preferences.update { latest ->
                                val presetRule = presetApplication?.preferences?.rewardRules
                                    ?.get(presetExerciseToSave)
                                latest.copy(
                                    rewardRules = latest.rewardRules + changedRules +
                                        presetRule?.let { mapOf(presetExerciseToSave to it) }.orEmpty(),
                                    speechEnabled = if (changeSpeech) savedSpeech else latest.speechEnabled,
                                    camera = if (changeCamera) savedCamera else latest.camera,
                                    lastExercise = if (changeExercise) savedExercise else latest.lastExercise,
                                )
                            }
                        },
                        configurationChanged = MonitorRuntime::configurationChanged,
                    )
                    originalRules = savedRules
                    speechDirty = false; cameraDirty = false; exerciseDirty = false
                    selectedPreset = null; presetBackup = null
                    saveMessage = R.string.monitor_saved
                    data.refresh()
                }
            }
            when (submenu) {
                null -> SettingsContentCard {
                    MonitoringHealthInfo(initial.monitoringEnabled, refreshKey = data.revision, onSetup = onSetup)
                    SettingsMenuButton(SettingsSubmenu.MONITORING.title) { submenu = SettingsSubmenu.MONITORING }
                    SettingsMenuButton(SettingsSubmenu.REWARDS.title) { submenu = SettingsSubmenu.REWARDS }
                    SettingsMenuButton(SettingsSubmenu.PREFERENCES.title) { submenu = SettingsSubmenu.PREFERENCES }
                    SettingsMenuButton(SettingsSubmenu.DATA_PRIVACY.title) { submenu = SettingsSubmenu.DATA_PRIVACY }
                }
                SettingsSubmenu.MONITORING -> SettingsContentCard {
                    FocusScheduleSettings(startingTargetOptions)
                    MonitoringHealthInfo(initial.monitoringEnabled, refreshKey = data.revision, onSetup = onSetup)
                    Button(onClick = { submenu = null; onSetup() }, enabled = !busy) {
                        Text(stringResource(R.string.monitor_title))
                    }
                    if (initial.monitoringEnabled) {
                        Button(enabled = !busy, onClick = { perform(SettingsAction.MONITORING) {
                            MonitorRuntime.service?.pauseForDisable()
                            persistence.preferences.update { it.copy(monitoringEnabled = false) }
                            MonitorRuntime.configurationChanged(); data.refresh()
                        } }) { Text(stringResource(R.string.monitor_disable)) }
                    }
                    if (activeAction == SettingsAction.MONITORING) CircularProgressIndicator(Modifier.size(24.dp))
                    if (monitoringFailed) Text(stringResource(R.string.settings_monitoring_action_failed),
                        color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
                SettingsSubmenu.REWARDS -> SettingsContentCard {
                    Text(stringResource(R.string.product_defaults_notice))
                    val presetRule = rules.getValue(presetExercise)
                    val presetRewardDraft = DurationDraft(
                        value = presetRule.second,
                        unit = DurationUnit.valueOf(rewardUnits.getValue(presetExercise)),
                        preservedMilliseconds = rewardPreserved[presetExercise.name],
                    )
                    StartingPresetPanel(
                        targetOptions = startingTargetOptions,
                        selectedTarget = presetTarget,
                        onTargetSelected = { presetTarget = it; saveMessage = null },
                        exercise = presetExercise,
                        onExerciseSelected = { presetExercise = it; saveMessage = null },
                        preset = selectedPreset,
                        allowance = selectedPresetAllowance,
                        onAllowanceValueChange = { value ->
                            val targetName = selectedPresetTarget?.packageName
                            if (targetName != null) targetAllowanceDrafts = targetAllowanceDrafts +
                                (targetName to requireNotNull(selectedPresetAllowance).copy(
                                    value = value, preservedMilliseconds = null,
                                ))
                            saveMessage = null
                        },
                        onAllowanceUnitChange = { unit ->
                            val targetName = selectedPresetTarget?.packageName
                            val converted = selectedPresetAllowance?.convertedTo(unit, positive = false)
                            if (targetName != null && converted != null) {
                                targetAllowanceDrafts = targetAllowanceDrafts + (targetName to converted)
                                saveMessage = null
                            }
                        },
                        repetitions = presetRule.first,
                        repetitionsValid = SettingNumbers.positiveInt(presetRule.first) != null,
                        onRepetitionsChange = { value ->
                            rules = rules + (presetExercise to (value to presetRule.second))
                            saveMessage = null
                        },
                        rewardDuration = presetRewardDraft,
                        onRewardValueChange = { value ->
                            rules = rules + (presetExercise to (presetRule.first to value))
                            rewardPreserved = rewardPreserved - presetExercise.name
                            saveMessage = null
                        },
                        onRewardUnitChange = { unit ->
                            val milliseconds = presetRewardDraft.milliseconds(positive = true)
                            if (milliseconds != null && milliseconds % unit.milliseconds == 0L) {
                                rules = rules + (presetExercise to (
                                    presetRule.first to (milliseconds / unit.milliseconds).toString()
                                ))
                                rewardUnits = rewardUnits + (presetExercise to unit.name)
                                rewardPreserved = rewardPreserved - presetExercise.name
                                saveMessage = null
                            }
                        },
                        allowanceFocusRequester = presetAllowanceFocusRequester,
                        repetitionsFocusRequester = repetitionFocusers.getValue(presetExercise),
                        rewardFocusRequester = durationFocusers.getValue(presetExercise),
                        enabled = !busy,
                        onChoosePreset = ::selectStartingPreset,
                        onCancelPreset = ::cancelStartingPreset,
                        onOpenSetup = onSetup,
                    )
                    Exercise.entries.filter { selectedPreset == null || it != presetExercise }.forEach { item ->
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(item.label()), style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.semantics { heading() })
                            val rule = rules.getValue(item)
                            val rewardUnit = DurationUnit.valueOf(rewardUnits.getValue(item))
                            NumberSetting(rule.first, { rules = rules + (item to (it to rule.second)); saveMessage = null },
                                R.string.product_repetitions, SettingNumbers.positiveInt(rule.first) != null, !busy,
                                focusRequester = repetitionFocusers.getValue(item))
                            DurationSetting(
                                value = rule.second,
                                unit = rewardUnit,
                                onValueChange = {
                                    rules = rules + (item to (rule.first to it))
                                    rewardPreserved = rewardPreserved - item.name
                                    saveMessage = null
                                },
                                onUnitChange = { nextUnit ->
                                    val milliseconds = rewardPreserved[item.name]
                                        ?: DurationInput.parse(rule.second, rewardUnit, positive = true)
                                    if (milliseconds != null && milliseconds % nextUnit.milliseconds == 0L) {
                                        val converted = (milliseconds / nextUnit.milliseconds).toString()
                                        rules = rules + (item to (rule.first to converted))
                                        rewardUnits = rewardUnits + (item to nextUnit.name)
                                        rewardPreserved = rewardPreserved - item.name
                                        saveMessage = null
                                    }
                                },
                                label = R.string.product_reward_seconds,
                                positive = true,
                                enabled = !busy,
                                preservedMilliseconds = rewardPreserved[item.name],
                                focusRequester = durationFocusers.getValue(item),
                            )
                        }
                    }
                    SettingsSaveAction(
                        valid = valid,
                        busy = busy,
                        saving = activeAction == SettingsAction.SAVE,
                        failed = saveFailed,
                        failureMessage = R.string.settings_save_error_rewards,
                        message = saveMessage,
                        onInvalidSave = ::focusFirstInvalidSetting,
                        onSave = { saveSettings() },
                    )
                }
                SettingsSubmenu.PREFERENCES -> SettingsContentCard {
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(speech, enabled = !busy, role = Role.Switch,
                        onValueChange = { speech = it; speechDirty = true; saveMessage = null }), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Switch(checked = speech, onCheckedChange = null, enabled = !busy)
                        Text(stringResource(R.string.feedback_enabled), modifier = Modifier.weight(1f))
                    }
                    Text(stringResource(R.string.product_camera), style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() })
                    Column(Modifier.selectableGroup()) { CameraChoice.entries.forEach { item ->
                        SelectionRow(camera == item, !busy, stringResource(if (item == CameraChoice.FRONT) R.string.camera_front else R.string.camera_rear)) {
                            camera = item; cameraDirty = true; saveMessage = null
                        }
                    } }
                    Text(stringResource(R.string.product_last_exercise), style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() })
                    Column(Modifier.selectableGroup()) { Exercise.entries.forEach { item ->
                        SelectionRow(exercise == item, !busy, stringResource(item.label())) {
                            exercise = item; exerciseDirty = true; saveMessage = null
                        }
                    } }
                    SettingsSaveAction(
                        valid = valid,
                        busy = busy,
                        saving = activeAction == SettingsAction.SAVE,
                        failed = saveFailed,
                        failureMessage = R.string.settings_save_error_preferences,
                        message = saveMessage,
                        invalidSettingsLabel = R.string.settings_section_rewards,
                        onFixInvalidSettings = ::focusFirstInvalidSetting,
                        onInvalidSave = ::focusFirstInvalidSetting,
                        onSave = { saveSettings() },
                    )
                }
                SettingsSubmenu.DATA_PRIVACY -> SettingsContentCard {
                    Text(stringResource(R.string.product_delete_explanation))
                    OutlinedButton(onClick = { confirmDelete = true }, enabled = !busy) {
                        Text(stringResource(R.string.product_delete))
                    }
                    if (activeAction == SettingsAction.DELETE_HISTORY) CircularProgressIndicator(Modifier.size(24.dp))
                    if (deleteFailed) Text(stringResource(R.string.product_save_error), color = MaterialTheme.colorScheme.error)
                    deleteMessage?.let { Text(stringResource(it)) }
                    OutlinedButton(onClick = { submenu = null; onWelcome() }, enabled = !busy) {
                        Text(stringResource(R.string.product_about))
                    }
                }
            }
        }
    }
    if (confirmDelete) AlertDialog(onDismissRequest = { confirmDelete = false },
        title = { Text(stringResource(R.string.product_delete)) },
        text = { Text(stringResource(R.string.product_delete_explanation)) },
        confirmButton = { TextButton(onClick = {
            confirmDelete = false
            perform(SettingsAction.DELETE_HISTORY) {
                persistence.repository().clearHistory()
                MonitorRuntime.historyCleared()
                deleteMessage = R.string.product_deleted
            }
        }) { Text(stringResource(R.string.product_delete)) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.product_keep)) } })
}

@Composable
internal fun StartingPresetPanel(
    targetOptions: List<Pair<String, String>>,
    selectedTarget: String,
    onTargetSelected: (String) -> Unit,
    exercise: Exercise,
    onExerciseSelected: (Exercise) -> Unit,
    preset: StartingPreset?,
    allowance: DurationDraft?,
    onAllowanceValueChange: (String) -> Unit,
    onAllowanceUnitChange: (DurationUnit) -> Unit,
    repetitions: String,
    repetitionsValid: Boolean,
    onRepetitionsChange: (String) -> Unit,
    rewardDuration: DurationDraft,
    onRewardValueChange: (String) -> Unit,
    onRewardUnitChange: (DurationUnit) -> Unit,
    allowanceFocusRequester: FocusRequester,
    repetitionsFocusRequester: FocusRequester,
    rewardFocusRequester: FocusRequester,
    enabled: Boolean,
    onChoosePreset: (StartingPreset) -> Unit,
    onCancelPreset: () -> Unit,
    onOpenSetup: () -> Unit,
) {
    var targetMenuExpanded by rememberSaveable { mutableStateOf(false) }
    var exerciseMenuExpanded by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.settings_starting_presets_title), style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() })
        Text(stringResource(R.string.settings_starting_presets_explanation))
        if (targetOptions.isEmpty()) {
            Text(stringResource(R.string.settings_starting_no_target))
            OutlinedButton(
                onClick = onOpenSetup,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.monitor_title)) }
        } else {
            Box {
                OutlinedButton(
                    onClick = { targetMenuExpanded = true },
                    enabled = enabled && preset == null,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    val label = targetOptions.firstOrNull { it.first == selectedTarget }?.second
                        ?: targetOptions.first().second
                    Text(stringResource(R.string.settings_starting_target, label))
                }
                DropdownMenu(expanded = targetMenuExpanded, onDismissRequest = { targetMenuExpanded = false }) {
                    targetOptions.forEach { (packageName, label) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            enabled = enabled && preset == null,
                            onClick = {
                                targetMenuExpanded = false
                                onTargetSelected(packageName)
                            },
                        )
                    }
                }
            }
            Box {
                OutlinedButton(
                    onClick = { exerciseMenuExpanded = true },
                    enabled = enabled && preset == null,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.settings_starting_exercise, stringResource(exercise.label()))) }
                DropdownMenu(expanded = exerciseMenuExpanded, onDismissRequest = { exerciseMenuExpanded = false }) {
                    Exercise.entries.forEach { item ->
                        DropdownMenuItem(
                            text = { Text(stringResource(item.label())) },
                            enabled = enabled && preset == null,
                            onClick = {
                                exerciseMenuExpanded = false
                                onExerciseSelected(item)
                            },
                        )
                    }
                }
            }
        }
        StartingPreset.entries.forEach { option ->
            val preview = StartingPresets.preview(option, exercise)
            SelectionRow(
                selected = preset == option,
                enabled = enabled && preset == null && selectedTarget.isNotBlank() && targetOptions.isNotEmpty(),
                label = stringResource(if (option == StartingPreset.SUGGESTED)
                    R.string.settings_starting_suggested else R.string.settings_starting_short),
                onClick = { onChoosePreset(option) },
            )
            Text(stringResource(
                R.string.settings_starting_preview,
                duration(preview.targetAllowanceMs),
                number(preview.rewardRule.repetitions),
                duration(Math.multiplyExact(preview.rewardRule.rewardSeconds, 1_000L)),
            ))
        }
        if (preset != null) {
            Text(stringResource(R.string.settings_starting_edit_before_save))
            allowance?.let {
                DurationSetting(
                    value = it.value,
                    unit = it.unit,
                    onValueChange = onAllowanceValueChange,
                    onUnitChange = onAllowanceUnitChange,
                    label = R.string.monitor_allowance_seconds,
                    positive = false,
                    enabled = enabled,
                    preservedMilliseconds = it.preservedMilliseconds,
                    focusRequester = allowanceFocusRequester,
                )
            }
            NumberSetting(
                value = repetitions,
                onChange = onRepetitionsChange,
                label = R.string.product_repetitions,
                valid = repetitionsValid,
                enabled = enabled,
                focusRequester = repetitionsFocusRequester,
            )
            DurationSetting(
                value = rewardDuration.value,
                unit = rewardDuration.unit,
                onValueChange = onRewardValueChange,
                onUnitChange = onRewardUnitChange,
                label = R.string.product_reward_seconds,
                positive = true,
                enabled = enabled,
                preservedMilliseconds = rewardDuration.preservedMilliseconds,
                focusRequester = rewardFocusRequester,
            )
            OutlinedButton(
                onClick = onCancelPreset,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.settings_starting_cancel)) }
        }
    }
}

@Composable
private fun SettingsContentCard(content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            content()
        }
    }
}

@Composable
private fun SettingsMenuButton(@StringRes title: Int, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
internal fun SettingsSaveAction(
    valid: Boolean,
    busy: Boolean,
    saving: Boolean,
    failed: Boolean,
    message: Int?,
    @StringRes invalidSettingsLabel: Int? = null,
    onFixInvalidSettings: (() -> Unit)? = null,
    @StringRes failureMessage: Int = R.string.product_save_error,
    onInvalidSave: () -> Unit = {},
    onSave: () -> Unit,
) {
    if (!valid) {
        Text(stringResource(R.string.product_correct_fields), color = MaterialTheme.colorScheme.error,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        if (invalidSettingsLabel != null && onFixInvalidSettings != null) {
            TextButton(onClick = onFixInvalidSettings) { Text(stringResource(invalidSettingsLabel)) }
        }
    }
    Button(enabled = !busy, onClick = { if (valid) onSave() else onInvalidSave() }) {
        Text(stringResource(R.string.monitor_save))
    }
    if (saving) CircularProgressIndicator(Modifier.size(24.dp))
    if (failed) Text(stringResource(failureMessage), color = MaterialTheme.colorScheme.error,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    message?.let { Text(stringResource(it), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
}

@Composable
internal fun SelectionRow(selected: Boolean, enabled: Boolean, label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
        .padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        RadioButton(selected, onClick = null, enabled = enabled)
        Text(label, modifier = Modifier.weight(1f))
    }
}
