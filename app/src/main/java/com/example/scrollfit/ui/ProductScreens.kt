package com.example.scrollfit.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import com.example.scrollfit.R
import com.example.scrollfit.challenge.label
import com.example.scrollfit.core.budget.BudgetBlock
import com.example.scrollfit.core.exercise.Exercise
import com.example.scrollfit.monitoring.MonitorReadinessState
import com.example.scrollfit.monitoring.rememberMonitorReadiness
import com.example.scrollfit.ScrollFitApplication
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect

internal data class HomeTargetOption(
    val packageName: String,
    val label: String,
    val spendable: Boolean,
    val earnable: Boolean,
    val paused: Boolean,
    @StringRes val blockedReason: Int,
)

internal sealed interface HomePrimaryAction {
    data object GuidedSetup : HomePrimaryAction
    data object EnableMonitoring : HomePrimaryAction
    data object RecoverMonitoring : HomePrimaryAction
    data class OpenTarget(val packageName: String, val label: String) : HomePrimaryAction
    data class EarnForTarget(val packageName: String, val label: String) : HomePrimaryAction
    data class ExerciseOnly(val reason: Int) : HomePrimaryAction
}

internal fun chooseHomePrimaryAction(
    monitoringEnabled: Boolean,
    readiness: MonitorReadinessState,
    targets: List<HomeTargetOption>,
): HomePrimaryAction {
    if (targets.isEmpty()) return HomePrimaryAction.GuidedSetup
    if (!monitoringEnabled) return HomePrimaryAction.EnableMonitoring
    if (readiness != MonitorReadinessState.ACTIVE) return HomePrimaryAction.RecoverMonitoring

    targets.firstOrNull { !it.paused && it.spendable }?.let {
        return HomePrimaryAction.OpenTarget(it.packageName, it.label)
    }
    targets.firstOrNull { !it.paused && it.earnable }?.let {
        return HomePrimaryAction.EarnForTarget(it.packageName, it.label)
    }
    val reason = targets.firstOrNull()?.blockedReason ?: R.string.challenge_unavailable
    return HomePrimaryAction.ExerciseOnly(reason)
}

@Composable
internal fun HomePrimaryAction(
    action: HomePrimaryAction,
    onSetup: () -> Unit,
    onOpenTarget: (String) -> Unit,
    onEarn: (String) -> Unit,
    onExerciseOnly: () -> Unit,
) {
    Card(Modifier.fillMaxWidth().testTag("home_primary_action")) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val label = when (action) {
                HomePrimaryAction.GuidedSetup -> R.string.home_setup_monitoring
                HomePrimaryAction.EnableMonitoring -> R.string.home_enable_monitoring
                HomePrimaryAction.RecoverMonitoring -> R.string.home_recover_monitoring
                is HomePrimaryAction.OpenTarget -> R.string.home_open_target
                is HomePrimaryAction.EarnForTarget -> R.string.home_earn_target
                is HomePrimaryAction.ExerciseOnly -> null
            }
            if (action is HomePrimaryAction.ExerciseOnly) {
                Text(stringResource(action.reason), style = MaterialTheme.typography.bodyMedium)
                Button(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("home_primary_button"),
                    onClick = onExerciseOnly,
                ) { Text(stringResource(R.string.challenge_only)) }
            } else {
                Button(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("home_primary_button"),
                    onClick = {
                        when (action) {
                            HomePrimaryAction.GuidedSetup,
                            HomePrimaryAction.EnableMonitoring,
                            HomePrimaryAction.RecoverMonitoring -> onSetup()
                            is HomePrimaryAction.OpenTarget -> onOpenTarget(action.packageName)
                            is HomePrimaryAction.EarnForTarget -> onEarn(action.packageName)
                            is HomePrimaryAction.ExerciseOnly -> Unit
                        }
                    },
                ) {
                    Text(stringResource(requireNotNull(label), when (action) {
                        is HomePrimaryAction.OpenTarget -> action.label
                        is HomePrimaryAction.EarnForTarget -> action.label
                        else -> ""
                    }))
                }
            }
        }
    }
}

@Composable
internal fun DashboardScreen(onSetup: () -> Unit, onEarn: (String?) -> Unit, onOnly: () -> Unit) {
    val data = rememberProductData()
    val context = LocalContext.current
    var launchError by remember { mutableStateOf(false) }
    val persistence = (context.applicationContext as ScrollFitApplication).persistence
    val schedules by produceState<Map<String, com.example.scrollfit.core.usage.FocusWindow>?>(null, persistence) {
        try { persistence.focusWindows.values.collect { value = it } }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { value = null }
    }
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(Unit) { while (true) { now = Instant.now(); delay(1000) } }
    ProductPage(R.string.dashboard) {
        ProductContent(data) { snapshot ->
            val readiness = rememberMonitorReadiness(snapshot.preferences.monitoringEnabled, data.revision)
            val targets = snapshot.configs.mapNotNull { config ->
                val app = snapshot.apps.firstOrNull { it.packageName == config.packageName } ?: return@mapNotNull null
                val budget = snapshot.budgets[config.packageName] ?: return@mapNotNull null
                val focusActive = snapshot.preferences.monitoringEnabled &&
                    schedules?.get(config.packageName)?.isActive(now, ZoneId.systemDefault()) == true
                val paused = snapshot.sessions[config.packageName]?.promptPending == true || focusActive
                val earnable = budget.blockedBy == BudgetBlock.APP_BUDGET &&
                    budget.awardCapacityMs > 0 && budget.combinedRemainingMs > 0
                val blockedReason = when {
                    focusActive -> R.string.focus_active
                    paused -> R.string.product_session_pending
                    budget.blockedBy == BudgetBlock.COMBINED_CEILING || budget.combinedRemainingMs <= 0 ->
                        R.string.challenge_ceiling
                    budget.awardCapacityMs <= 0 -> R.string.challenge_cap
                    budget.blockedBy == BudgetBlock.APP_BUDGET -> R.string.product_app_exhausted
                    else -> R.string.challenge_unavailable
                }
                HomeTargetOption(
                    packageName = config.packageName,
                    label = app.label,
                    spendable = budget.usableMs > 0 && budget.blockedBy == null,
                    earnable = earnable,
                    paused = paused,
                    blockedReason = blockedReason,
                )
            }
            val primaryAction = if (snapshot.preferences.monitoringEnabled && schedules == null) {
                HomePrimaryAction.RecoverMonitoring
            } else chooseHomePrimaryAction(
                monitoringEnabled = snapshot.preferences.monitoringEnabled,
                readiness = readiness.state,
                targets = targets,
            )
            MonitoringHealthInfo(snapshot.preferences.monitoringEnabled, data.revision, onSetup, showReviewAction = false)
            HomePrimaryAction(
                action = primaryAction,
                onSetup = onSetup,
                onOpenTarget = { packageName ->
                    try {
                        val launch = requireNotNull(context.packageManager.getLaunchIntentForPackage(packageName))
                        context.startActivity(launch)
                    } catch (_: RuntimeException) { launchError = true }
                },
                onEarn = { packageName -> onEarn(packageName) },
                onExerciseOnly = onOnly,
            )
            Text(ProductFormatters.date(context, LocalDate.parse(snapshot.day)))
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.product_combined_summary), style = MaterialTheme.typography.titleLarge)
                    DurationMetric(R.string.product_combined_limit, snapshot.preferences.combinedCeilingMs)
                    DurationMetric(R.string.product_combined_used, snapshot.combined.consumedMs)
                    DurationMetric(R.string.product_combined_left,
                        (snapshot.preferences.combinedCeilingMs - snapshot.combined.consumedMs).coerceAtLeast(0))
                }
            }
            Text(stringResource(R.string.product_recorded_notice))
            if (snapshot.configs.isEmpty()) Text(stringResource(R.string.no_targets))
            snapshot.configs.forEach { config ->
                val budget = snapshot.budgets.getValue(config.packageName)
                val app = snapshot.apps.find { it.packageName == config.packageName }
                var expandedAwards by rememberSaveable(config.packageName) { mutableStateOf(false) }
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(app?.label ?: config.packageName, style = MaterialTheme.typography.titleLarge)
                        val usage = snapshot.usage.getValue(config.packageName)
                        Text(stringResource(R.string.product_usable), style = MaterialTheme.typography.titleMedium)
                        val focusActive = snapshot.preferences.monitoringEnabled &&
                            schedules?.get(config.packageName)?.isActive(now, ZoneId.systemDefault()) == true
                        Text(duration(if (focusActive || schedules == null && snapshot.preferences.monitoringEnabled)
                            0 else budget.usableMs), style = MaterialTheme.typography.headlineMedium)
                        DurationMetric(R.string.product_app_used, usage.baseConsumedMs + usage.earnedConsumedMs)
                        DurationMetric(R.string.product_base_left, budget.baseRemainingMs)
                        DurationMetric(R.string.product_earned_left, budget.earnedRemainingMs)
                        TextButton(onClick = { expandedAwards = !expandedAwards }) {
                            Text(stringResource(if (expandedAwards) R.string.product_hide_awards else R.string.product_show_awards))
                        }
                        if (expandedAwards) {
                            DurationMetric(R.string.product_awarded, budget.awardedMs)
                            DurationMetric(R.string.product_award_limit, config.dailyAwardCapMs)
                            DurationMetric(R.string.product_award_left, budget.awardCapacityMs)
                        }
                        val blockedBy = budget.blockedBy
                        if (blockedBy != null) Text(stringResource(when (blockedBy) {
                            BudgetBlock.COMBINED_CEILING -> R.string.monitor_combined_exhausted
                            BudgetBlock.APP_BUDGET -> R.string.product_app_exhausted
                            BudgetBlock.TARGET_UNAVAILABLE -> R.string.challenge_unavailable
                        }))
                        if (snapshot.sessions[config.packageName]?.promptPending == true) Text(stringResource(R.string.product_session_pending))
                        val canEarn = app != null && budget.awardCapacityMs > 0 && budget.combinedRemainingMs > 0
                        if (!canEarn) Text(stringResource(when {
                            app == null -> R.string.challenge_unavailable
                            budget.combinedRemainingMs <= 0 -> R.string.challenge_ceiling
                            else -> R.string.challenge_cap
                        }))
                        Button(onClick = { onEarn(config.packageName) }, enabled = canEarn) {
                            Text(stringResource(R.string.challenge_advance))
                        }
                        OutlinedButton(enabled = app != null, onClick = {
                            try {
                                val launch = requireNotNull(context.packageManager.getLaunchIntentForPackage(config.packageName))
                                context.startActivity(launch)
                            } catch (_: RuntimeException) { launchError = true }
                        }) { Text(stringResource(R.string.monitor_open_app)) }
                    }
                }
            }
            if (launchError) Text(stringResource(R.string.challenge_return_error), color = MaterialTheme.colorScheme.error)
            OutlinedButton(onClick = data::refresh, enabled = !data.loading) { Text(stringResource(R.string.product_refresh)) }
        }
    }
}

@Composable
internal fun ExerciseCatalog(onExercise: (Exercise) -> Unit, onEarn: () -> Unit) {
    val data = rememberProductData()
    ProductPage(R.string.exercises) {
        ProductContent(data) { snapshot ->
            Text(stringResource(R.string.product_defaults_notice))
            Exercise.entries.forEach { exercise ->
                val rule = snapshot.preferences.rewardRules.getValue(exercise)
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(exercise.label()), style = MaterialTheme.typography.titleLarge)
                        Text(stringResource(R.string.product_rule, number(rule.repetitions),
                            duration(Math.multiplyExact(rule.rewardSeconds, 1_000L))))
                        Text(stringResource(when (exercise) {
                            Exercise.PUSH_UP -> R.string.push_up_guidance
                            Exercise.SQUAT -> R.string.squat_guidance
                            else -> R.string.front_guidance
                        }))
                        Button(onClick = { onExercise(exercise) }) { Text(stringResource(R.string.challenge_only)) }
                    }
                }
            }
            Button(onClick = onEarn) { Text(stringResource(R.string.challenge_advance)) }
        }
    }
}

@Composable
internal fun WelcomeScreen(onSetup: () -> Unit, onEnter: () -> Unit) {
    val context = LocalContext.current
    val persistence = (context.applicationContext as ScrollFitApplication).persistence
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    ProductPage(R.string.welcome) {
        Text(stringResource(R.string.welcome_body), style = MaterialTheme.typography.bodyLarge)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(stringResource(R.string.welcome_how_it_works), style = MaterialTheme.typography.titleLarge)
                WelcomeDetail(R.string.welcome_limits_title, R.string.welcome_limits_body)
                WelcomeDetail(R.string.welcome_privacy_title, R.string.welcome_privacy_body)
                WelcomeDetail(R.string.welcome_monitoring_title, R.string.welcome_monitoring_body)
            }
        }
        Button(onClick = onSetup, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.welcome_setup))
        }
        TextButton(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
            busy = true; failed = false
            scope.launch {
                try { persistence.preferences.update { it.copy(onboardingCompleted = true) }; onEnter() }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { failed = true }
                finally { busy = false }
            }
        }) { Text(stringResource(R.string.enter_dashboard)) }
        if (failed) Text(stringResource(R.string.product_save_error), color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun WelcomeDetail(@StringRes title: Int, @StringRes body: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(body), style = MaterialTheme.typography.bodyMedium)
    }
}
