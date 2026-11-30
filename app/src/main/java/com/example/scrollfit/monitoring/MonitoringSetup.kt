package com.example.scrollfit.monitoring

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.example.scrollfit.ui.DurationDraft
import com.example.scrollfit.ui.DurationSetting
import com.example.scrollfit.ui.durationDraftMapSaver
import com.example.scrollfit.ui.durationDraftSaver
import com.example.scrollfit.ui.duration
import com.example.scrollfit.core.settings.TargetSettings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.scrollfit.R
import com.example.scrollfit.ScrollFitApplication
import com.example.scrollfit.core.budget.Budget
import com.example.scrollfit.core.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.collect

private val stringSetSaver: Saver<Set<String>, ArrayList<String>> = Saver(
    save = { ArrayList(it) }, restore = { it.toSet() }
)
/** Editable production setup; counters and sessions stay in the transactional repository. */
@Composable
fun MonitoringSetup() {
    val context = LocalContext.current
    val persistence = remember(context) { (context.applicationContext as ScrollFitApplication).persistence }
    val scope = rememberCoroutineScope()
    val status by MonitorRuntime.status.collectAsState()
    var prefs by remember { mutableStateOf<AppPreferences?>(null) }
    var preferenceRetry by remember { mutableStateOf(0) }
    var preferenceError by remember { mutableStateOf(false) }
    var apps by remember { mutableStateOf(emptyList<TargetApp>()) }
    var configs by remember { mutableStateOf(emptyList<TargetConfig>()) }
    var selected by rememberSaveable(stateSaver = stringSetSaver) { mutableStateOf<Set<String>>(emptySet()) }
    var guidedTarget by rememberSaveable { mutableStateOf<String?>(null) }
    var targetMenuExpanded by rememberSaveable { mutableStateOf(false) }
    var advancedExpanded by rememberSaveable { mutableStateOf(false) }
    var allowances by rememberSaveable(stateSaver = durationDraftMapSaver) { mutableStateOf<Map<String, DurationDraft>>(emptyMap()) }
    var caps by rememberSaveable(stateSaver = durationDraftMapSaver) { mutableStateOf<Map<String, DurationDraft>>(emptyMap()) }
    var query by rememberSaveable { mutableStateOf("") }
    var draftsInitialized by rememberSaveable { mutableStateOf(false) }
    var loadRetry by remember { mutableStateOf(0) }
    var loadFailed by remember { mutableStateOf(false) }
    var accessRevision by remember { mutableStateOf(0) }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) accessRevision++
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    var ceiling by rememberSaveable(stateSaver = durationDraftSaver) {
        mutableStateOf(DurationDraft.fromMilliseconds(3_600_000L))
    }
    var sessionBoundary by rememberSaveable(stateSaver = durationDraftSaver) {
        mutableStateOf(DurationDraft.fromMilliseconds(300_000L))
    }
    var zeroBase by rememberSaveable { mutableStateOf(false) }
    var budgets by remember { mutableStateOf(emptyMap<String, Budget>()) }
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }
    var saved by remember { mutableStateOf(false) }
    var validationMessage by remember { mutableStateOf(false) }
    val ceilingFocusRequester = remember { FocusRequester() }
    val sessionFocusRequester = remember { FocusRequester() }
    val allowanceFocusers = remember { mutableMapOf<String, FocusRequester>() }
    val capFocusers = remember { mutableMapOf<String, FocusRequester>() }
    var pendingFocus by remember { mutableStateOf<FocusRequester?>(null) }

    LaunchedEffect(persistence, preferenceRetry) {
        try {
            persistence.preferences.values.collect { prefs = it; preferenceError = false }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { preferenceError = true; error = R.string.monitor_storage_failed }
    }

    suspend fun refreshBudgets() {
        val engine = persistence.budgetEngine(MonitorAccess.bootIdentity(context))
        budgets = configs.filter { it.selected }.associate { it.packageName to engine.budget(it.packageName) }
    }
    LaunchedEffect(persistence, loadRetry) {
        loading = true; loadFailed = false
        try {
            val current = persistence.preferences.values.first()
            apps = withContext(Dispatchers.IO) { TargetApps.list(context) }
            configs = persistence.repository().targets()
            if (guidedTarget == null) {
                guidedTarget = configs.firstOrNull { it.selected }?.packageName ?: apps.firstOrNull()?.packageName
            }
            if (!draftsInitialized) {
                selected = configs.filter { it.selected }.map { it.packageName }.toSet()
                allowances = apps.associate { app -> app.packageName to DurationDraft.fromMilliseconds(
                    configs.find { it.packageName == app.packageName }?.baseAllowanceMs ?: 1_800_000L) }
                caps = apps.associate { app -> app.packageName to DurationDraft.fromMilliseconds(
                    configs.find { it.packageName == app.packageName }?.dailyAwardCapMs ?: 1_200_000L) }
                ceiling = DurationDraft.fromMilliseconds(current.combinedCeilingMs)
                zeroBase = current.zeroBaseEnabled
                sessionBoundary = DurationDraft.fromMilliseconds(current.sessionBoundaryMs)
                draftsInitialized = true
            }
            refreshBudgets()
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { loadFailed = true; error = R.string.monitor_action_failed }
        finally { loading = false }
    }
    // Service status changes/resume trigger updates; no UI polling of usage events.
    LaunchedEffect(status, prefs?.monitoringEnabled, accessRevision) {
        if (!loading) try { refreshBudgets() }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { error = R.string.monitor_action_failed }
    }

    LaunchedEffect(accessRevision, loading) {
        if (!loading) try {
            val refreshed = withContext(Dispatchers.IO) { TargetApps.list(context) }
            // Keep drafts; seed only fields for newly available apps.
            allowances = refreshed.associate { app -> app.packageName to DurationDraft.fromMilliseconds(
                configs.find { it.packageName == app.packageName }?.baseAllowanceMs ?: 1_800_000L) } + allowances
            caps = refreshed.associate { app -> app.packageName to DurationDraft.fromMilliseconds(
                configs.find { it.packageName == app.packageName }?.dailyAwardCapMs ?: 1_200_000L) } + caps
            apps = refreshed
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { error = R.string.monitor_action_failed }
    }

    fun perform(failureMessage: Int = R.string.monitor_action_failed, action: suspend () -> Unit) {
        if (busy) return
        busy = true; error = null; saved = false
        scope.launch {
            try { action() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { error = failureMessage }
            finally { busy = false }
        }
    }
    suspend fun save() {
        val ceilingMs = requireNotNull(ceiling.milliseconds(positive = true))
        val sessionBoundaryMs = requireNotNull(sessionBoundary.milliseconds(positive = true))
        val available = withContext(Dispatchers.IO) { TargetApps.list(context).map { it.packageName }.toSet() }
        val repository = persistence.repository()
        val selectedAvailable = selected.filter { it in available }
        val allowanceValues = selectedAvailable.associateWith {
            requireNotNull(allowances[it]?.milliseconds(positive = false))
        }
        val capValues = selectedAvailable.associateWith {
            requireNotNull(caps[it]?.milliseconds(positive = false))
        }
        val edits = TargetSettings.editsInMilliseconds(repository.targets(), selected, available, allowanceValues, capValues)
        applyMonitoringSetupEdits(
            removedTargets = edits.removed,
            savedTargets = edits.saved,
            removeTarget = repository::removeTarget,
            saveTarget = repository::saveTarget,
            writePreferences = {
                persistence.preferences.update { it.copy(combinedCeilingMs = ceilingMs, zeroBaseEnabled = zeroBase,
                    sessionBoundaryMs = sessionBoundaryMs) }
            },
            configurationChanged = MonitorRuntime::configurationChanged,
        )
        configs = repository.targets()
        refreshBudgets()
    }
    val fieldsValid = ceiling.milliseconds(positive = true) != null &&
        sessionBoundary.milliseconds(positive = true) != null &&
        selected.all { name -> apps.any { it.packageName == name } || configs.any { it.packageName == name && it.selected } } && selected.filter { name -> apps.any { it.packageName == name } }.all {
            allowances[it]?.milliseconds(positive = false) != null &&
                caps[it]?.milliseconds(positive = false) != null
        }
    val readiness = rememberMonitorReadiness(prefs?.monitoringEnabled == true, accessRevision)
    val guidedApp = apps.firstOrNull { it.packageName == guidedTarget }
    val guidedFieldsValid = guidedTarget?.let { name ->
        allowances[name]?.milliseconds(positive = false) != null &&
            caps[name]?.milliseconds(positive = false) != null
    } == true
    val editable = !busy && !loading && !loadFailed && prefs != null && !preferenceError
    fun firstInvalidSetupField(includeGuidedTarget: Boolean): FocusRequester? {
        if (ceiling.milliseconds(positive = true) == null) return ceilingFocusRequester
        if (sessionBoundary.milliseconds(positive = true) == null) return sessionFocusRequester
        val selectedForValidation = selected + if (includeGuidedTarget) listOfNotNull(guidedTarget) else emptyList()
        apps.filter { it.packageName in selectedForValidation }.forEach { app ->
            if (allowances[app.packageName]?.milliseconds(positive = false) == null) {
                return allowanceFocusers.getOrPut(app.packageName) { FocusRequester() }
            }
            if (caps[app.packageName]?.milliseconds(positive = false) == null) {
                return capFocusers.getOrPut(app.packageName) { FocusRequester() }
            }
        }
        return null
    }
    fun focusFirstInvalidSetupField(includeGuidedTarget: Boolean) {
        val requester = firstInvalidSetupField(includeGuidedTarget) ?: return
        validationMessage = true
        query = ""
        pendingFocus = requester
        advancedExpanded = true
    }
    LaunchedEffect(advancedExpanded, pendingFocus) {
        val requester = pendingFocus ?: return@LaunchedEffect
        if (!advancedExpanded) {
            advancedExpanded = true
            return@LaunchedEffect
        }
        withFrameNanos { }
        withFrameNanos { }
        requester.requestFocus()
        pendingFocus = null
    }
    val enableBlocker = when {
        prefs?.monitoringEnabled == true -> null
        loading || loadFailed -> null
        guidedApp == null -> R.string.monitor_enable_choose_target
        !fieldsValid || !guidedFieldsValid -> R.string.monitor_enable_prerequisites
        else -> when (readiness.blocker) {
            MonitorReadinessBlocker.NONE -> null
            MonitorReadinessBlocker.USAGE_ACCESS -> R.string.monitor_enable_blocked_usage
            MonitorReadinessBlocker.ACCESSIBILITY_SERVICE -> R.string.monitor_enable_blocked_accessibility
            MonitorReadinessBlocker.SERVICE_CONNECTION -> R.string.monitor_enable_blocked_service
            MonitorReadinessBlocker.INITIALIZATION -> R.string.monitor_enable_blocked_initialization
            MonitorReadinessBlocker.INITIALIZATION_FAILED -> R.string.monitor_enable_blocked_failure
        }
    }
    Column(Modifier.fillMaxSize()) {
      Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.monitor_title), style = MaterialTheme.typography.headlineMedium)
            Text(stringResource(R.string.monitor_explanation), style = MaterialTheme.typography.bodyMedium)
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.monitor_setup_target_step), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.monitor_setup_one_target))
                Box {
                    OutlinedButton(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        enabled = editable && apps.isNotEmpty(),
                        onClick = { targetMenuExpanded = true },
                    ) {
                        Text(guidedApp?.label ?: stringResource(R.string.monitor_setup_choose_target))
                    }
                    DropdownMenu(
                        expanded = targetMenuExpanded,
                        onDismissRequest = { targetMenuExpanded = false },
                    ) {
                        apps.forEach { app ->
                            DropdownMenuItem(
                                text = { Text(app.label) },
                                leadingIcon = { RadioButton(selected = app.packageName == guidedTarget, onClick = null) },
                                onClick = {
                                    guidedTarget = app.packageName
                                    targetMenuExpanded = false
                                    saved = false
                                },
                            )
                        }
                    }
                }
                if (guidedTarget != null && guidedApp == null) {
                    Text(stringResource(R.string.product_unavailable_target))
                }
                if (!loading && apps.isEmpty()) Text(stringResource(R.string.monitor_no_apps))

                Text(stringResource(R.string.monitor_setup_usage_step), style = MaterialTheme.typography.titleSmall)
                ReadinessLine(R.string.monitor_usage_readiness, readiness.usageAccessGranted)
                Text(stringResource(R.string.monitor_setup_accessibility_step), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.monitor_expected_service_label,
                    stringResource(R.string.monitor_service_label)))
                ReadinessLine(R.string.monitor_accessibility_readiness, readiness.accessibilityServiceEnabled)
                ReadinessLine(R.string.monitor_connection_readiness, readiness.serviceConnected)
                ReadinessLine(R.string.monitor_initialization_readiness,
                    readiness.initializationState == MonitorInitState.READY)
                Text(stringResource(readiness.state.label()), style = MaterialTheme.typography.titleMedium)
                if (readiness.failure != MonitorFailure.NONE) {
                    Text(stringResource(readiness.failure.message()), color = MaterialTheme.colorScheme.error)
                }
                if (readiness.status.hasUnmonitoredGap) Text(stringResource(R.string.monitor_gap))
                if (readiness.recoveryAction == MonitorRecoveryAction.OPEN_USAGE_SETTINGS) {
                    TextButton(enabled = !busy,
                        modifier = Modifier.heightIn(min = 48.dp),
                        onClick = { perform { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) } }) {
                        Text(stringResource(R.string.monitor_usage_settings))
                    }
                }
                if (readiness.recoveryAction == MonitorRecoveryAction.OPEN_ACCESSIBILITY_SETTINGS) {
                    TextButton(enabled = !busy,
                        modifier = Modifier.heightIn(min = 48.dp),
                        onClick = { perform { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } }) {
                        Text(stringResource(R.string.monitor_accessibility_settings))
                    }
                }
                if (readiness.recoveryAction == MonitorRecoveryAction.RETRY_INITIALIZATION) {
                    TextButton(enabled = !busy,
                        modifier = Modifier.heightIn(min = 48.dp),
                        onClick = { perform { MonitorRuntime.retryMonitoring() } }) {
                        Text(stringResource(R.string.monitor_retry_initialization))
                    }
                }
                if (loading) CircularProgressIndicator()
                if (loadFailed) Button(
                    enabled = !busy,
                    modifier = Modifier.heightIn(min = 48.dp),
                    onClick = { loadRetry++; preferenceRetry++ },
                ) { Text(stringResource(R.string.camera_retry)) }
                if (preferenceError) TextButton(
                    enabled = !busy,
                    modifier = Modifier.heightIn(min = 48.dp),
                    onClick = { preferenceRetry++; MonitorRuntime.configurationChanged() },
                ) { Text(stringResource(R.string.monitor_retry)) }
                if (!loading && !loadFailed && prefs?.monitoringEnabled != true) {
                    enableBlocker?.let { Text(stringResource(it), color = if (it == R.string.monitor_enable_prerequisites)
                        MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant) }
                    Button(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        enabled = editable && guidedApp != null &&
                            (readiness.canEnable || !fieldsValid || !guidedFieldsValid),
                        onClick = {
                            val target = guidedTarget
                            if (!fieldsValid || !guidedFieldsValid) {
                                if (target != null) selected = selected + target
                                focusFirstInvalidSetupField(includeGuidedTarget = true)
                            } else if (readiness.canEnable) {
                                perform(action = {
                                    selected = selected + requireNotNull(target)
                                    save()
                                    persistence.preferences.update { it.copy(monitoringEnabled = true) }
                                    saved = true
                                }, failureMessage = R.string.monitor_setup_save_failed)
                            }
                        },
                    ) {
                        Text(stringResource(if (error == R.string.monitor_setup_save_failed)
                            R.string.monitor_retry_setup_save else R.string.monitor_enable))
                    }
                }
                if (prefs?.monitoringEnabled == true) {
                    OutlinedButton(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        enabled = !busy,
                        onClick = { perform {
                            MonitorRuntime.service?.pauseForDisable()
                            persistence.preferences.update { it.copy(monitoringEnabled = false) }
                            preferenceRetry++
                            MonitorRuntime.configurationChanged()
                        } },
                    ) { Text(stringResource(R.string.monitor_disable)) }
                }
                if (validationMessage) Text(stringResource(R.string.monitor_setup_validation_focus),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
                if (saved) Text(stringResource(R.string.monitor_saved),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                Text(stringResource(R.string.monitor_reboot_notice), style = MaterialTheme.typography.bodySmall)
            }
        }
        TextButton(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            onClick = { advancedExpanded = !advancedExpanded },
        ) {
            Text(stringResource(if (advancedExpanded) R.string.monitor_hide_advanced else R.string.monitor_advanced_settings))
        }
        if (advancedExpanded) {
        DurationSetting(
            value = ceiling.value,
            unit = ceiling.unit,
            onValueChange = { ceiling = ceiling.copy(value = it, preservedMilliseconds = null); saved = false },
            onUnitChange = { unit -> ceiling.convertedTo(unit, positive = true)?.let { ceiling = it; saved = false } },
            label = R.string.monitor_ceiling_seconds,
            positive = true,
            enabled = editable,
            preservedMilliseconds = ceiling.preservedMilliseconds,
            focusRequester = ceilingFocusRequester,
        )
        DurationSetting(
            value = sessionBoundary.value,
            unit = sessionBoundary.unit,
            onValueChange = { sessionBoundary = sessionBoundary.copy(value = it, preservedMilliseconds = null); saved = false },
            onUnitChange = { unit -> sessionBoundary.convertedTo(unit, positive = true)?.let { sessionBoundary = it; saved = false } },
            label = R.string.session_boundary_seconds,
            positive = true,
            enabled = editable,
            preservedMilliseconds = sessionBoundary.preservedMilliseconds,
            focusRequester = sessionFocusRequester,
        )
        Text(stringResource(R.string.session_settings_explanation))
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(zeroBase, enabled = editable, role = Role.Checkbox,
            onValueChange = { zeroBase = it; saved = false }), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = zeroBase, onCheckedChange = null, enabled = editable)
            Text(stringResource(R.string.monitor_zero_base))
        }
        Text(stringResource(R.string.monitor_select_apps))
        if (!loading && apps.isEmpty()) Text(stringResource(R.string.monitor_no_apps))
        OutlinedButton(onClick = { accessRevision++ }, enabled = !busy && !loading) { Text(stringResource(R.string.product_refresh)) }
        OutlinedTextField(query, { query = it }, label = { Text(stringResource(R.string.product_search)) },
            modifier = Modifier.fillMaxWidth(), singleLine = true)
        val matches = apps.filter { it.label.contains(query, ignoreCase = true) || it.packageName.contains(query, ignoreCase = true) }
        if (!loading && apps.isNotEmpty() && matches.isEmpty()) Text(stringResource(R.string.product_no_matches))
        selected.filter { name -> apps.none { it.packageName == name } }.forEach { unavailable ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(unavailable)
                    Text(stringResource(R.string.product_unavailable_target))
                    OutlinedButton(enabled = editable, onClick = {
                        selected = selected - unavailable; saved = false
                    }) { Text(stringResource(R.string.product_remove_target)) }
                }
            }
        }
        matches.forEach { app ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(app.packageName in selected, enabled = editable,
                        role = Role.Checkbox, onValueChange = {
                            selected = if (it) selected + app.packageName else selected - app.packageName; saved = false
                        }), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = app.packageName in selected, onCheckedChange = null, enabled = editable)
                        Text(app.label)
                    }
                    if (app.packageName in selected) {
                        val allowance = allowances[app.packageName] ?: DurationDraft.fromMilliseconds(1_800_000L)
                        val allowanceFocusRequester = remember(app.packageName) {
                            allowanceFocusers.getOrPut(app.packageName) { FocusRequester() }
                        }
                        DurationSetting(
                            value = allowance.value,
                            unit = allowance.unit,
                            onValueChange = { value -> allowances = allowances + (app.packageName to
                                allowance.copy(value = value, preservedMilliseconds = null)); saved = false },
                            onUnitChange = { unit -> allowance.convertedTo(unit, positive = false)?.let {
                                allowances = allowances + (app.packageName to it); saved = false
                            } },
                            label = R.string.monitor_allowance_seconds,
                            positive = false,
                            enabled = editable,
                            preservedMilliseconds = allowance.preservedMilliseconds,
                            focusRequester = allowanceFocusRequester,
                        )
                        val cap = caps[app.packageName] ?: DurationDraft.fromMilliseconds(1_200_000L)
                        val capFocusRequester = remember(app.packageName) {
                            capFocusers.getOrPut(app.packageName) { FocusRequester() }
                        }
                        DurationSetting(
                            value = cap.value,
                            unit = cap.unit,
                            onValueChange = { value -> caps = caps + (app.packageName to
                                cap.copy(value = value, preservedMilliseconds = null)); saved = false },
                            onUnitChange = { unit -> cap.convertedTo(unit, positive = false)?.let {
                                caps = caps + (app.packageName to it); saved = false
                            } },
                            label = R.string.product_cap_seconds,
                            positive = false,
                            enabled = editable,
                            preservedMilliseconds = cap.preservedMilliseconds,
                            focusRequester = capFocusRequester,
                        )
                    }
                    budgets[app.packageName]?.let { budget -> Text(stringResource(R.string.monitor_budget,
                        duration(budget.baseRemainingMs), duration(budget.earnedRemainingMs), duration(budget.combinedRemainingMs))) }
                    TextButton(onClick = { perform {
                        val launch = requireNotNull(context.packageManager.getLaunchIntentForPackage(app.packageName))
                        context.startActivity(launch)
                    } }) { Text(stringResource(R.string.monitor_open_app)) }
                }
            }
        }
        Text(stringResource(R.string.product_cap_notice))
        Text(stringResource(R.string.monitor_limits_notice))
        }
      }
      if (advancedExpanded) Surface(tonalElevation = 3.dp) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!fieldsValid) Text(stringResource(R.string.product_correct_fields), color = MaterialTheme.colorScheme.error)
            if (selected.none { name -> apps.any { it.packageName == name } }) Text(stringResource(R.string.no_targets))
            if (saved) Text(stringResource(R.string.monitor_saved),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            Button(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = editable,
                onClick = {
                    if (!fieldsValid) focusFirstInvalidSetupField(includeGuidedTarget = false)
                    else perform(action = { save(); saved = true },
                        failureMessage = R.string.monitor_setup_save_failed)
                }) {
                Text(stringResource(if (error == R.string.monitor_setup_save_failed)
                    R.string.monitor_retry_setup_save else R.string.monitor_save))
            }
        }
      }
    }
}

@Composable
private fun ReadinessLine(@androidx.annotation.StringRes label: Int, ready: Boolean) {
    Text(stringResource(R.string.monitor_readiness_line, stringResource(label),
        stringResource(if (ready) R.string.monitor_ready else R.string.monitor_not_ready)))
}

@androidx.annotation.StringRes
private fun MonitorReadinessState.label(): Int = when (this) {
    MonitorReadinessState.OFF -> R.string.monitoring_disabled
    MonitorReadinessState.ACCESS_REQUIRED -> R.string.monitor_permission_missing
    MonitorReadinessState.CONNECTING -> R.string.monitor_starting
    MonitorReadinessState.READY_TO_ENABLE -> R.string.monitor_ready_to_enable
    MonitorReadinessState.ACTIVE -> R.string.monitor_healthy
    MonitorReadinessState.FAILED -> R.string.monitor_initialization_failed
}

internal fun MonitorFailure.message(): Int = when (this) {
    MonitorFailure.NONE, MonitorFailure.STARTING -> R.string.monitor_starting
    MonitorFailure.OWNER_BUSY -> R.string.monitor_owner_busy
    MonitorFailure.BOOT_ID -> R.string.monitor_boot_failed
    MonitorFailure.STORAGE -> R.string.monitor_storage_failed
    MonitorFailure.OVERLAY -> R.string.monitor_overlay_failed
    MonitorFailure.QUEUE -> R.string.monitor_queue_failed
    MonitorFailure.INTERRUPTED -> R.string.monitor_interrupted
    MonitorFailure.METADATA -> R.string.monitor_metadata_failed
    MonitorFailure.REGISTRATION -> R.string.monitor_registration_failed
    MonitorFailure.NAVIGATION -> R.string.monitor_navigation_failed
}

internal suspend fun applyMonitoringSetupEdits(
    removedTargets: Set<String>,
    savedTargets: List<TargetConfig>,
    removeTarget: suspend (String) -> Unit,
    saveTarget: suspend (TargetConfig) -> Unit,
    writePreferences: suspend () -> Unit,
    configurationChanged: () -> Unit,
) {
    try {
        removedTargets.forEach { removeTarget(it) }
        savedTargets.forEach { saveTarget(it) }
        writePreferences()
    } finally {
        configurationChanged()
    }
}
