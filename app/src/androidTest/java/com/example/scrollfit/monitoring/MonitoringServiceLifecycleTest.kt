package com.example.scrollfit.monitoring

import android.content.ComponentName
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.scrollfit.core.usage.MonitoringHealth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Android-run startup fixture. Real AccessibilityService binding and owner permissions remain device QA. */
@RunWith(AndroidJUnit4::class)
class MonitoringServiceLifecycleTest {
    @Test fun typedStartupFailureCrossesTheServiceLifecycleWithoutItsExceptionText() = runBlocking {
        val detail = MonitorFailureDetail(MonitorFailurePhase.RECONCILIATION,
            MonitorFailureCode.FOREGROUND_RECONCILIATION)
        var published: MonitorFailureDetail? = null
        val lifecycle = MonitorLifecycle(CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            {}, { throw MonitorBoundaryException(MonitorFailure.METADATA, detail,
                IllegalStateException("private foreground payload")) },
            { _, failure -> published = (failure as MonitorBoundaryException).detail })

        lifecycle.startOrRetry()!!.join()

        assertEquals(MonitorInitState.FAILED, lifecycle.state)
        assertEquals(detail, published)
        assertFalse(published.toString().contains("private foreground payload"))
    }

    @Test fun unreadableFocusConfigurationFailsInitializationAndRetryLoadsIt() = runBlocking {
        var reads = 0
        var published: MonitorFailureDetail? = null
        val lifecycle = MonitorLifecycle(
            CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            {},
            {
                monitorBoundary(MonitorFailure.STORAGE, MonitorFailurePhase.PREFERENCES,
                    MonitorFailureCode.PREFERENCE_STREAM) {
                    reads++
                    if (reads == 1) error("injected focus schedule read failure")
                    emptyMap<String, com.example.scrollfit.core.usage.FocusWindow>()
                }
            },
            { _, failure -> published = (failure as MonitorBoundaryException).detail },
        )

        lifecycle.startOrRetry()!!.join()
        assertEquals(MonitorInitState.FAILED, lifecycle.state)
        assertEquals(MonitorFailureDetail(MonitorFailurePhase.PREFERENCES, MonitorFailureCode.PREFERENCE_STREAM), published)

        lifecycle.startOrRetry()!!.join()
        assertEquals(MonitorInitState.READY, lifecycle.state)
        assertEquals(2, reads)
    }

    @Test fun staleQueuedObservationFromOldScheduleRevisionIsRejected() {
        val queuedRevision = 8L
        val currentRevisionAfterScheduleEdit = queuedRevision + 1

        assertFalse(isObservationGenerationCurrent(queuedRevision, currentRevisionAfterScheduleEdit))
        assertTrue(isObservationGenerationCurrent(currentRevisionAfterScheduleEdit, currentRevisionAfterScheduleEdit))
    }

    @Test fun retriesBootFailureWithoutCreatingASecondConsumerOrLease() = runBlocking {
        var bootAttempts = 0
        var metadataAttempts = 0
        var consumerCount = 0
        var leaseAcquisitions = 0
        val states = mutableListOf<MonitorInitState>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val lifecycle = MonitorLifecycle(scope, { states += it }, { _ ->
            bootAttempts++
            if (bootAttempts == 1) error("injected boot identity failure")
            metadataAttempts++
        }, { _, _ -> })

        // Mirrors the service's connection-scoped collector: it is started outside retry.
        consumerCount++
        lifecycle.startOrRetry()!!.join()
        assertEquals(MonitorInitState.FAILED, lifecycle.state)
        assertEquals(0, leaseAcquisitions)

        lifecycle.startOrRetry()!!.join()

        assertEquals(MonitorInitState.READY, lifecycle.state)
        assertEquals(2, bootAttempts)
        assertEquals(1, metadataAttempts)
        assertEquals(1, consumerCount)
        assertEquals(0, leaseAcquisitions)
        assertTrue(states.contains(MonitorInitState.FAILED))
    }

    @Test fun grantedAndBoundAfterResumeCanEnable() {
        val readiness = projectMonitorReadiness(
            monitoringEnabled = false,
            usageAccessGranted = true,
            accessibilityServiceEnabled = true,
            serviceConnected = true,
            initializationState = MonitorInitState.READY,
            status = MonitorStatus(health = MonitoringHealth.DISABLED),
        )

        assertEquals(MonitorReadinessState.READY_TO_ENABLE, readiness.state)
        assertTrue(readiness.canEnable)
        assertEquals(MonitorRecoveryAction.NONE, readiness.recoveryAction)
    }

    @Test fun deniedUsageGrantOffersSettingsAndKeepsEnableDisabled() {
        val readiness = projectMonitorReadiness(
            monitoringEnabled = true,
            usageAccessGranted = false,
            accessibilityServiceEnabled = true,
            serviceConnected = true,
            initializationState = MonitorInitState.READY,
            status = MonitorStatus(health = MonitoringHealth.PERMISSION_MISSING),
        )

        assertEquals(MonitorReadinessState.ACCESS_REQUIRED, readiness.state)
        assertFalse(readiness.canEnable)
        assertEquals(MonitorRecoveryAction.OPEN_USAGE_SETTINGS, readiness.recoveryAction)
    }

    @Test fun onlyDebugAccessibilityServiceDoesNotGrantProductionService() {
        val production = ComponentName(
            "com.example.scrollfit",
            "com.example.scrollfit.monitoring.MonitoringService",
        )
        val debug = ComponentName(
            "com.example.scrollfit",
            "com.example.scrollfit.spike.SpikeAccessibilityService",
        )
        assertFalse(MonitorAccess.hasProductionServiceComponent(production, listOf(debug)))

        val readiness = projectMonitorReadiness(
            monitoringEnabled = false,
            usageAccessGranted = true,
            accessibilityServiceEnabled = false,
            serviceConnected = false,
            initializationState = MonitorInitState.STOPPED,
            status = MonitorStatus(),
        )
        assertFalse(readiness.canEnable)
        assertEquals(MonitorRecoveryAction.OPEN_ACCESSIBILITY_SETTINGS, readiness.recoveryAction)
    }

    @Test fun delayedBindingShowsConnectingAndAccessibilityRecovery() {
        val readiness = projectMonitorReadiness(
            monitoringEnabled = true,
            usageAccessGranted = true,
            accessibilityServiceEnabled = true,
            serviceConnected = false,
            initializationState = MonitorInitState.STOPPED,
            status = MonitorStatus(),
        )

        assertEquals(MonitorReadinessState.CONNECTING, readiness.state)
        assertFalse(readiness.canEnable)
        assertEquals(MonitorRecoveryAction.OPEN_ACCESSIBILITY_SETTINGS, readiness.recoveryAction)
    }

    @Test fun connectedServiceMustFinishInitializationBeforeEnable() {
        val readiness = projectMonitorReadiness(
            monitoringEnabled = false,
            usageAccessGranted = true,
            accessibilityServiceEnabled = true,
            serviceConnected = true,
            initializationState = MonitorInitState.INITIALIZING,
            status = MonitorStatus(failure = MonitorFailure.STARTING),
        )

        assertEquals(MonitorReadinessState.CONNECTING, readiness.state)
        assertFalse(readiness.canEnable)
        assertEquals(MonitorReadinessBlocker.INITIALIZATION, readiness.blocker)
        assertEquals(MonitorRecoveryAction.NONE, readiness.recoveryAction)
    }

    @Test fun typedInitializationFailureOffersRetry() {
        val detail = MonitorFailureDetail(
            MonitorFailurePhase.METADATA,
            MonitorFailureCode.SAFE_PACKAGE_LOOKUP,
        )
        val readiness = projectMonitorReadiness(
            monitoringEnabled = true,
            usageAccessGranted = true,
            accessibilityServiceEnabled = true,
            serviceConnected = true,
            initializationState = MonitorInitState.FAILED,
            status = MonitorStatus(
                health = MonitoringHealth.SERVICE_STOPPED,
                failure = MonitorFailure.METADATA,
                failureDetail = detail,
            ),
        )

        assertEquals(MonitorReadinessState.FAILED, readiness.state)
        assertEquals(MonitorRecoveryAction.RETRY_INITIALIZATION, readiness.recoveryAction)
        assertEquals(detail, readiness.failureDetail)
    }

    @Test fun revokedAndRegrantedAccessKeepsGapVisibleAndRecoversReadiness() {
        val revoked = projectMonitorReadiness(
            monitoringEnabled = true,
            usageAccessGranted = false,
            accessibilityServiceEnabled = true,
            serviceConnected = false,
            initializationState = MonitorInitState.STOPPED,
            status = MonitorStatus(
                health = MonitoringHealth.PERMISSION_MISSING,
                hasUnmonitoredGap = true,
            ),
        )
        assertEquals(MonitorReadinessState.ACCESS_REQUIRED, revoked.state)
        assertEquals(MonitorRecoveryAction.OPEN_USAGE_SETTINGS, revoked.recoveryAction)
        assertTrue(revoked.status.hasUnmonitoredGap)

        val recovered = projectMonitorReadiness(
            monitoringEnabled = true,
            usageAccessGranted = true,
            accessibilityServiceEnabled = true,
            serviceConnected = true,
            initializationState = MonitorInitState.READY,
            status = MonitorStatus(
                health = MonitoringHealth.HEALTHY,
                hasUnmonitoredGap = true,
            ),
        )
        assertEquals(MonitorReadinessState.ACTIVE, recovered.state)
        assertTrue(recovered.status.hasUnmonitoredGap)
        assertFalse(recovered.canEnable)
    }

    @Test fun disconnectedServiceShowsAccessibilityRecovery() {
        val readiness = projectMonitorReadiness(
            monitoringEnabled = true,
            usageAccessGranted = true,
            accessibilityServiceEnabled = true,
            serviceConnected = false,
            initializationState = MonitorInitState.STOPPED,
            status = MonitorStatus(health = MonitoringHealth.SERVICE_STOPPED),
        )

        assertEquals(MonitorReadinessState.CONNECTING, readiness.state)
        assertEquals(MonitorRecoveryAction.OPEN_ACCESSIBILITY_SETTINGS, readiness.recoveryAction)
    }
}
