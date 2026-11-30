package com.example.scrollfit.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.example.scrollfit.R
import com.example.scrollfit.monitoring.*
import androidx.compose.ui.platform.LocalContext
import java.text.NumberFormat

@Composable
internal fun ProductPage(
    @StringRes title: Int,
    scrollResetKey: Any? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scrollState = rememberScrollState()
    if (scrollResetKey != null) {
        LaunchedEffect(scrollResetKey) { scrollState.scrollTo(0) }
    }
    Column(Modifier.fillMaxSize().verticalScroll(scrollState).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() })
        content()
    }
}

@Composable
internal fun ProductContent(data: ProductData, content: @Composable (ProductSnapshot) -> Unit) {
    if (data.loading) CircularProgressIndicator()
    if (data.failed) {
        Text(stringResource(R.string.product_read_error), color = MaterialTheme.colorScheme.error)
        Button(onClick = data::refresh, enabled = !data.loading) { Text(stringResource(R.string.camera_retry)) }
    } else {
        val snapshot = data.snapshot
        if (snapshot != null) content(snapshot)
    }
}

@Composable
internal fun number(value: Number): String = NumberFormat.getNumberInstance(LocalConfiguration.current.locales[0]).apply {
    maximumFractionDigits = 2
}.format(value)

@Composable
internal fun DurationMetric(@StringRes label: Int, milliseconds: Long) {
    Text(stringResource(R.string.product_metric, stringResource(label), duration(milliseconds)))
}

@Composable
internal fun duration(milliseconds: Long): String {
    return ProductFormatters.duration(LocalContext.current, milliseconds)
}

@Composable
internal fun NumberSetting(value: String, onChange: (String) -> Unit, @StringRes label: Int,
    valid: Boolean, enabled: Boolean = true, positive: Boolean = true, focusRequester: FocusRequester? = null) {
    val fieldModifier = if (focusRequester == null) Modifier.fillMaxWidth()
        else Modifier.fillMaxWidth().focusRequester(focusRequester)
    OutlinedTextField(value = value, onValueChange = onChange, modifier = fieldModifier,
        label = { Text(stringResource(label)) }, enabled = enabled, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
        isError = !valid, supportingText = {
            if (!valid) Text(stringResource(if (positive) R.string.product_positive_error else R.string.product_nonnegative_error))
        })
}

@Composable
internal fun MonitoringHealthInfo(
    enabled: Boolean,
    refreshKey: Any?,
    onSetup: () -> Unit,
    showReviewAction: Boolean = true,
) {
    val readiness = rememberMonitorReadiness(enabled, refreshKey)
    Text(stringResource(readiness.state.label()), style = MaterialTheme.typography.titleMedium)
    if (readiness.failure != MonitorFailure.NONE) {
        Text(stringResource(readiness.failure.message()), color = MaterialTheme.colorScheme.error)
    }
    val blockerMessage = when (readiness.blocker) {
        MonitorReadinessBlocker.NONE -> null
        MonitorReadinessBlocker.USAGE_ACCESS -> R.string.monitor_enable_blocked_usage
        MonitorReadinessBlocker.ACCESSIBILITY_SERVICE -> R.string.monitor_enable_blocked_accessibility
        MonitorReadinessBlocker.SERVICE_CONNECTION -> R.string.monitor_enable_blocked_service
        MonitorReadinessBlocker.INITIALIZATION -> R.string.monitor_enable_blocked_initialization
        MonitorReadinessBlocker.INITIALIZATION_FAILED -> R.string.monitor_enable_blocked_failure
    }
    blockerMessage?.let { Text(stringResource(it)) }
    if (readiness.status.hasUnmonitoredGap) Text(stringResource(R.string.monitor_gap))
    if (showReviewAction) {
        TextButton(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            onClick = onSetup,
        ) { Text(stringResource(R.string.monitor_review_action)) }
    }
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
