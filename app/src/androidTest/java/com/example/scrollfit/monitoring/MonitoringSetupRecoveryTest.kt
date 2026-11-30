package com.example.scrollfit.monitoring

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.scrollfit.core.data.DailyUsage
import com.example.scrollfit.core.data.TargetConfig
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

@RunWith(AndroidJUnit4::class)
class MonitoringSetupRecoveryTest {
    @Test fun setupFailureAfterTargetWritesKeepsDraftAndRetryAppliesOnce() = runBlocking {
        val initialTarget = TargetConfig("fixture.app", baseAllowanceMs = 600_000L)
        val desiredTarget = initialTarget.copy(baseAllowanceMs = 900_000L)
        val targetRows = mutableMapOf(initialTarget.packageName to initialTarget)
        val accounting = mutableMapOf(initialTarget.packageName to DailyUsage(
            packageName = initialTarget.packageName,
            day = "2026-11-30",
            baseConsumedMs = 240_000L,
            earnedConsumedMs = 60_000L,
            awardedMs = 120_000L,
        ))
        val expectedAccounting = accounting.toMap()
        var failPreferenceWrite = true
        var preferenceWrites = 0
        var configurationChanges = 0
        var monitoringEnabled = false

        suspend fun attemptEnable() {
            applyMonitoringSetupEdits(
                removedTargets = emptySet(),
                savedTargets = listOf(desiredTarget),
                removeTarget = { packageName -> targetRows.remove(packageName) },
                saveTarget = { target -> targetRows[target.packageName] = target },
                writePreferences = {
                    if (failPreferenceWrite) {
                        failPreferenceWrite = false
                        throw IOException("Injected preference write failure")
                    }
                    preferenceWrites++
                },
                configurationChanged = { configurationChanges++ },
            )
            monitoringEnabled = true
        }

        var failed = false
        try {
            attemptEnable()
        } catch (_: IOException) {
            failed = true
        }

        assertTrue(failed)
        assertFalse(monitoringEnabled)
        assertEquals(desiredTarget, targetRows.getValue(initialTarget.packageName))
        assertEquals(1, targetRows.size)
        assertEquals(expectedAccounting, accounting)

        attemptEnable()

        assertTrue(monitoringEnabled)
        assertEquals(desiredTarget, targetRows.getValue(initialTarget.packageName))
        assertEquals(1, targetRows.size)
        assertEquals(1, preferenceWrites)
        assertEquals(expectedAccounting, accounting)
        assertEquals(2, configurationChanges)
    }
}
