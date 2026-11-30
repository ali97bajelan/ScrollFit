package com.example.scrollfit.monitoring

import com.example.scrollfit.core.usage.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference

enum class MonitorFailure {
    NONE, STARTING, OWNER_BUSY, BOOT_ID, STORAGE, OVERLAY, QUEUE, INTERRUPTED, METADATA, REGISTRATION, NAVIGATION,
}
data class MonitorStatus(val health: MonitoringHealth = MonitoringHealth.SERVICE_STOPPED,
    val decision: MonitorDecision? = null, val failure: MonitorFailure = MonitorFailure.NONE,
    val hasUnmonitoredGap: Boolean = false, val failureDetail: MonitorFailureDetail? = null)

enum class MonitorReadinessState { OFF, ACCESS_REQUIRED, CONNECTING, READY_TO_ENABLE, ACTIVE, FAILED }
enum class MonitorRecoveryAction { NONE, OPEN_USAGE_SETTINGS, OPEN_ACCESSIBILITY_SETTINGS, RETRY_INITIALIZATION }
enum class MonitorReadinessBlocker {
    NONE, USAGE_ACCESS, ACCESSIBILITY_SERVICE, SERVICE_CONNECTION, INITIALIZATION, INITIALIZATION_FAILED,
}

data class MonitorReadinessProjection(
    val monitoringEnabled: Boolean,
    val usageAccessGranted: Boolean,
    val accessibilityServiceEnabled: Boolean,
    val serviceConnected: Boolean,
    val initializationState: MonitorInitState,
    val blocker: MonitorReadinessBlocker,
    val state: MonitorReadinessState,
    val canEnable: Boolean,
    val recoveryAction: MonitorRecoveryAction,
    val failure: MonitorFailure,
    val failureDetail: MonitorFailureDetail?,
    val status: MonitorStatus,
)

internal fun projectMonitorReadiness(
    monitoringEnabled: Boolean,
    usageAccessGranted: Boolean,
    accessibilityServiceEnabled: Boolean,
    serviceConnected: Boolean,
    initializationState: MonitorInitState,
    status: MonitorStatus,
): MonitorReadinessProjection {
    val hasFailure = initializationState == MonitorInitState.FAILED ||
        status.failure != MonitorFailure.NONE && status.failure != MonitorFailure.STARTING
    val blocker = when {
        !usageAccessGranted -> MonitorReadinessBlocker.USAGE_ACCESS
        !accessibilityServiceEnabled -> MonitorReadinessBlocker.ACCESSIBILITY_SERVICE
        !serviceConnected -> MonitorReadinessBlocker.SERVICE_CONNECTION
        hasFailure -> MonitorReadinessBlocker.INITIALIZATION_FAILED
        initializationState != MonitorInitState.READY -> MonitorReadinessBlocker.INITIALIZATION
        else -> MonitorReadinessBlocker.NONE
    }
    val state = when {
        monitoringEnabled && (!usageAccessGranted || !accessibilityServiceEnabled) ->
            MonitorReadinessState.ACCESS_REQUIRED
        hasFailure -> MonitorReadinessState.FAILED
        monitoringEnabled && (blocker != MonitorReadinessBlocker.NONE ||
            status.health != MonitoringHealth.HEALTHY) -> MonitorReadinessState.CONNECTING
        monitoringEnabled -> MonitorReadinessState.ACTIVE
        blocker == MonitorReadinessBlocker.NONE -> MonitorReadinessState.READY_TO_ENABLE
        accessibilityServiceEnabled && (
            blocker == MonitorReadinessBlocker.SERVICE_CONNECTION ||
                blocker == MonitorReadinessBlocker.INITIALIZATION
            ) -> MonitorReadinessState.CONNECTING
        else -> MonitorReadinessState.OFF
    }
    val recoveryAction = when {
        !usageAccessGranted -> MonitorRecoveryAction.OPEN_USAGE_SETTINGS
        !accessibilityServiceEnabled || !serviceConnected ->
            MonitorRecoveryAction.OPEN_ACCESSIBILITY_SETTINGS
        hasFailure -> MonitorRecoveryAction.RETRY_INITIALIZATION
        else -> MonitorRecoveryAction.NONE
    }
    return MonitorReadinessProjection(
        monitoringEnabled = monitoringEnabled,
        usageAccessGranted = usageAccessGranted,
        accessibilityServiceEnabled = accessibilityServiceEnabled,
        serviceConnected = serviceConnected,
        initializationState = initializationState,
        blocker = blocker,
        state = state,
        canEnable = !monitoringEnabled && blocker == MonitorReadinessBlocker.NONE,
        recoveryAction = recoveryAction,
        failure = status.failure.takeIf { it != MonitorFailure.NONE && it != MonitorFailure.STARTING }
            ?: if (initializationState == MonitorInitState.FAILED) MonitorFailure.STORAGE else MonitorFailure.NONE,
        failureDetail = status.failureDetail,
        status = status,
    )
}

/** Same-process UI bridge; the system owns service lifetime. */
object MonitorRuntime {
    val ownership = MonitorOwnership()
    private val monitorDiagnostics = MonitorDiagnostics()
    private var reference = WeakReference<MonitoringService>(null)
    val service get() = reference.get()
    private val mutableStatus = MutableStateFlow(MonitorStatus())
    val status: StateFlow<MonitorStatus> = mutableStatus
    private val mutableConnectionState = MutableStateFlow(false)
    val connectionState: StateFlow<Boolean> = mutableConnectionState.asStateFlow()
    fun diagnosticsSnapshot(nowElapsedRealtimeMs: Long): MonitorDiagnosticSnapshot =
        monitorDiagnostics.snapshot(nowElapsedRealtimeMs)
    internal fun recordFailure(nowElapsedRealtimeMs: Long, detail: MonitorFailureDetail) =
        monitorDiagnostics.recordFailure(nowElapsedRealtimeMs, detail)
    internal fun retryStarted(nowElapsedRealtimeMs: Long): Int = monitorDiagnostics.retryStarted(nowElapsedRealtimeMs)
    internal fun retryFinished(nowElapsedRealtimeMs: Long, attempt: Int, succeeded: Boolean) =
        monitorDiagnostics.retryFinished(nowElapsedRealtimeMs, attempt, succeeded)
    internal fun processedObservation(elapsedRealtimeMs: Long) = monitorDiagnostics.processedObservation(elapsedRealtimeMs)
    internal fun successfulReconciliation(elapsedRealtimeMs: Long) =
        monitorDiagnostics.successfulReconciliation(elapsedRealtimeMs)
    internal fun queueDepth(depth: Int) = monitorDiagnostics.queueDepth(depth)
    internal fun commandDropped() = monitorDiagnostics.commandDropped()
    internal fun processingLatency(durationMs: Long) = monitorDiagnostics.processingLatency(durationMs)
    private val mutableInitializationState = MutableStateFlow(MonitorInitState.STOPPED)
    val initializationState: StateFlow<MonitorInitState> = mutableInitializationState.asStateFlow()
    var ownUiVisible = false
        private set
    fun connected(value: MonitoringService) {
        reference = WeakReference(value)
        mutableConnectionState.value = true
        publishInitializationState(MonitorInitState.STOPPED)
    }
    fun disconnected(value: MonitoringService) {
        if (service === value) {
            reference.clear()
            mutableConnectionState.value = false
            publishInitializationState(MonitorInitState.STOPPED)
            publish(MonitorStatus(hasUnmonitoredGap = true))
        }
    }
    fun publish(value: MonitorStatus) {
        mutableStatus.value = value.copy(hasUnmonitoredGap = value.hasUnmonitoredGap || mutableStatus.value.hasUnmonitoredGap)
    }
    internal fun publishInitializationState(value: MonitorInitState) { mutableInitializationState.value = value }
    fun retryMonitoring() { service?.retryInitialization() }
    fun activityResumed() { ownUiVisible = true; service?.ownActivityResumed() }
    fun activityPaused() { ownUiVisible = false; service?.requestReconciliation() }
    fun configurationChanged() { service?.reloadConfiguration() }
    fun historyCleared() { service?.historyCleared() }
}
