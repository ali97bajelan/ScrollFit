package com.example.scrollfit.monitoring

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.os.Process
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.example.scrollfit.ScrollFitApplication
import com.example.scrollfit.platform.data.LocalInstallIdentity

object MonitorAccess {
    @Suppress("DEPRECATION")
    fun usage(context: Context): Boolean = requireNotNull(context.getSystemService(AppOpsManager::class.java))
        .checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED

    fun accessibility(context: Context): Boolean {
        val expected = ComponentName(context, MonitoringService::class.java)
        val enabledComponents = requireNotNull(context.getSystemService(AccessibilityManager::class.java))
            .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .map {
                val info = it.resolveInfo.serviceInfo
                ComponentName(info.packageName, info.name)
            }
        return hasProductionServiceComponent(expected, enabledComponents)
    }

    /** Match the production component exactly; a debug-only service is not a monitoring grant. */
    internal fun hasProductionServiceComponent(
        expected: ComponentName,
        enabledComponents: Iterable<ComponentName>,
    ): Boolean = enabledComponents.any { it == expected }

    /** Device-local marker plus boot count survives process restart without colliding after restore. */
    fun bootIdentity(context: Context): String {
        val application = context.applicationContext as? ScrollFitApplication
        val identity = application?.localInstallIdentity ?: LocalInstallIdentity.open(context)
        return identity.bootIdentity(bootCount(context))
    }

    fun bootCount(context: Context): Int {
        val count = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT)
        check(count >= 0)
        return count
    }
}

@Composable
internal fun rememberMonitorReadiness(explicitlyEnabled: Boolean, refreshKey: Any?): MonitorReadinessProjection {
    val context = LocalContext.current
    val serviceConnected by MonitorRuntime.connectionState.collectAsState()
    val initializationState by MonitorRuntime.initializationState.collectAsState()
    val status by MonitorRuntime.status.collectAsState()
    return remember(context, explicitlyEnabled, refreshKey, serviceConnected, initializationState, status) {
        projectMonitorReadiness(
            monitoringEnabled = explicitlyEnabled,
            usageAccessGranted = MonitorAccess.usage(context),
            accessibilityServiceEnabled = MonitorAccess.accessibility(context),
            serviceConnected = serviceConnected,
            initializationState = initializationState,
            status = status,
        )
    }
}
