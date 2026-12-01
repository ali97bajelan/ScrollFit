package com.example.scrollfit.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.scrollfit.R
import com.example.scrollfit.core.data.*
import com.example.scrollfit.core.exercise.Exercise
import com.example.scrollfit.core.outcomes.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class HistoryLazyListTest {
    @get:Rule val compose = createComposeRule()

    @Test fun emptyPartialAndCompleteZeroAreDistinct() {
        val today = LocalDate.parse("2026-10-17")
        val yesterday = today.minusDays(1)
        val zone = java.time.ZoneId.of("UTC")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dayStart = yesterday.atStartOfDay(zone).toInstant().toEpochMilli()
        fun interval(id: String, coveredMs: Long) = CoverageInterval(
            id = id,
            recordingSessionId = id,
            timelineId = "boot",
            day = yesterday.toString(),
            zoneId = zone.id,
            startElapsedMs = 0,
            endElapsedMs = coveredMs,
            startEpochMs = dayStart,
            endEpochMs = dayStart + coveredMs,
            selectedPackages = setOf("app"),
        )
        fun presentation(history: VisibleHistory, hasRecordedData: Boolean) = HistoryPresentation(
            summary = OutcomeAggregator.summarize(history, today, zone),
            activityDays = emptySet(),
            appNames = emptyMap(),
            hasRecordedData = hasRecordedData,
        )

        var setupCalls = 0
        var exerciseCalls = 0
        val displayed = mutableStateOf(presentation(VisibleHistory(emptyList(), emptyList(), emptyList()), false))
        compose.setContent {
            ScrollFitTheme {
                Box(Modifier.fillMaxSize().requiredSize(360.dp, 640.dp)) {
                    HistoryContent(displayed.value, loading = false, onRefresh = {},
                        onSetup = { setupCalls++ }, onExercise = { exerciseCalls++ })
                }
            }
        }
        assertTrue(compose.onAllNodesWithTag("history_empty_state").fetchSemanticsNodes().isNotEmpty())
        assertEquals(1, compose.onAllNodesWithTag("history_no_comparison").fetchSemanticsNodes().size)
        compose.onNodeWithTag("history_empty_setup").assertHeightIsAtLeast(48.dp)
            .performSemanticsAction(SemanticsActions.OnClick) { it() }
        compose.onNodeWithTag("history_empty_exercise").assertHeightIsAtLeast(48.dp)
            .performSemanticsAction(SemanticsActions.OnClick) { it() }
        compose.runOnIdle {
            assertEquals(1, setupCalls)
            assertEquals(1, exerciseCalls)
        }

        val partial = presentation(VisibleHistory(emptyList(), emptyList(), emptyList(),
            coverage = listOf(interval("partial", 43_200_000L))), true)
        assertEquals(CoverageStatus.PARTIAL,
            partial.summary.recentDays.first { it.day == yesterday }.coverage.status)
        assertEquals(null, partial.summary.recentDays.first { it.day == yesterday }.combinedUsageMs)
        compose.runOnIdle { displayed.value = partial }
        compose.waitForIdle()
        assertTrue(compose.onAllNodesWithTag("history_empty_state").fetchSemanticsNodes().isEmpty())
        assertEquals(1, compose.onAllNodesWithTag("history_no_comparison").fetchSemanticsNodes().size)
        assertTrue(compose.onAllNodesWithTag("history_comparison_values").fetchSemanticsNodes().isEmpty())
        compose.onNodeWithText(context.getString(R.string.outcome_not_recorded)).assertExists()

        val completeZero = presentation(VisibleHistory(emptyList(), emptyList(), emptyList(),
            coverage = listOf(interval("complete-zero", 86_400_000L))), true)
        val zeroDay = completeZero.summary.recentDays.first { it.day == yesterday }
        assertEquals(CoverageStatus.COMPLETE, zeroDay.coverage.status)
        assertEquals(0L, zeroDay.combinedUsageMs)
        assertEquals(0L, completeZero.summary.recordedUsageMs)
        compose.runOnIdle { displayed.value = completeZero }
        compose.waitForIdle()
        assertTrue(compose.onAllNodesWithTag("history_empty_state").fetchSemanticsNodes().isEmpty())
        compose.onNodeWithTag("history_list")
            .performSemanticsAction(SemanticsActions.ScrollToIndex) { it(6) }
        compose.waitForIdle()
        val expectedZero = context.getString(R.string.outcome_combined_usage,
            ProductFormatters.duration(context, 0L))
        val renderedZero = compose.onNodeWithTag("history_usage_${yesterday}")
            .fetchSemanticsNode().config[SemanticsProperties.Text].map { it.text }
        assertEquals(listOf(expectedZero), renderedZero)
    }

    @Test fun thousandsOfDaysComposeLazilyAndOldestDayRemainsReachable() {
        val presentation = historyWithDays(1_095)
        val oldest = presentation.summary.olderDays.last().day.toString()
        compose.setContent {
            ScrollFitTheme {
                Box(Modifier.fillMaxSize().requiredSize(360.dp, 640.dp).testTag("history_root")) {
                    HistoryContent(presentation, loading = false, onRefresh = {})
                }
            }
        }

        compose.onNodeWithTag("history_list").assertExists()
        compose.onAllNodesWithTag("history_day").fetchSemanticsNodes().let { initiallyComposed ->
            assertTrue("only visible day cards should be composed, got ${initiallyComposed.size}",
                initiallyComposed.size < 30)
        }
        compose.onNodeWithTag("history_card_$oldest").assertDoesNotExist()
        val oldestIndex = 6 + presentation.summary.recentDays.size + presentation.summary.olderDays.lastIndex
        compose.onNodeWithTag("history_list")
            .performSemanticsAction(SemanticsActions.ScrollToIndex) { it(oldestIndex) }
        compose.onNodeWithTag("history_card_$oldest").assertExists()
    }

    @Test fun zoneChangedSnapshotCannotReceiveTheBlockedOldProjection() {
        val day = LocalDate.parse("2026-10-17")
        val data = ProductData().apply {
            loading = false
            snapshot = productSnapshot(day, "UTC")
        }
        val oldPrepareStarted = CountDownLatch(1)
        val releaseOldPrepare = CountDownLatch(1)
        val oldPrepareFinished = CountDownLatch(1)
        compose.setContent {
            ScrollFitTheme {
                Box(Modifier.fillMaxSize()) {
                    HistoryHost(data, prepare = { source ->
                        if (source.zoneId == "UTC") {
                            oldPrepareStarted.countDown()
                            try { releaseOldPrepare.await(5, TimeUnit.SECONDS) }
                            finally { oldPrepareFinished.countDown() }
                            presentation(listOf(day))
                        } else {
                            presentation(listOf(day, day.minusDays(1)))
                        }
                    })
                }
            }
        }

        assertTrue("old projection did not start", oldPrepareStarted.await(5, TimeUnit.SECONDS))
        compose.runOnIdle {
            data.loading = true
            data.revision++
        }
        compose.runOnIdle {
            data.snapshot = productSnapshot(day, "Asia/Tehran")
            data.loading = false
        }
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("history_list").fetchSemanticsNodes().any { node ->
                node.config[SemanticsProperties.CollectionInfo].rowCount == 8
            }
        }
        releaseOldPrepare.countDown()
        assertTrue("canceled old projection did not return", oldPrepareFinished.await(5, TimeUnit.SECONDS))
        compose.waitForIdle()
        assertEquals("Asia/Tehran", data.snapshot?.zoneId)
        val list = compose.onNodeWithTag("history_list").fetchSemanticsNode().config
        assertEquals(8, list[SemanticsProperties.CollectionInfo].rowCount)
    }

    @Test fun clearedHistoryCannotBeOverwrittenByBlockedOldProjection() {
        val day = LocalDate.parse("2026-10-17")
        val beforeClear = VisibleHistory(
            usage = listOf(DailyUsage("app", day.toString(), baseConsumedMs = 1_000)),
            combined = listOf(CombinedUsage(day.toString(), 1_000)),
            activities = emptyList(),
        )
        val data = ProductData().apply {
            loading = false
            snapshot = productSnapshot(day, history = beforeClear)
        }
        val oldPrepareStarted = CountDownLatch(1)
        val releaseOldPrepare = CountDownLatch(1)
        val oldPrepareFinished = CountDownLatch(1)
        compose.setContent {
            ScrollFitTheme {
                Box(Modifier.fillMaxSize()) {
                    HistoryHost(data, prepare = { source ->
                        if (source.history?.usage?.isNotEmpty() == true) {
                            oldPrepareStarted.countDown()
                            try { releaseOldPrepare.await(5, TimeUnit.SECONDS) }
                            finally { oldPrepareFinished.countDown() }
                        }
                        prepareHistory(source)
                    })
                }
            }
        }

        assertTrue("pre-clear projection did not start", oldPrepareStarted.await(5, TimeUnit.SECONDS))
        compose.runOnIdle {
            data.loading = true
            data.revision++
        }
        compose.runOnIdle {
            data.snapshot = productSnapshot(day)
            data.loading = false
        }
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("history_empty_state").fetchSemanticsNodes().isNotEmpty()
        }
        releaseOldPrepare.countDown()
        assertTrue("canceled pre-clear projection did not return", oldPrepareFinished.await(5, TimeUnit.SECONDS))
        compose.waitForIdle()
        assertTrue(compose.onAllNodesWithTag("history_empty_state").fetchSemanticsNodes().isNotEmpty())
    }

    private fun historyWithDays(dayCount: Int): HistoryPresentation {

        val today = LocalDate.parse("2026-10-17")
        fun day(offset: Long) = DayOutcome(today.minusDays(offset), null, emptyMap(), null,
            Exercise.entries.associateWith { ExerciseOutcome(0, 0, 0, 0) },
            DayCoverage(CoverageStatus.UNKNOWN, 0, 86_400_000, null, emptySet(), false),
            inProgress = offset == 0L, accountingConsistent = true)
        val recent = (0L..6L).map(::day)
        val older = (7L until dayCount.toLong()).map(::day)
        val activity = Exercise.entries.associateWith { ExerciseOutcome(0, 0, 0, 0) }
        val summary = OutcomeSummary(recent, older, null, null, activity,
            UsageComparison(null, null, null, ComparisonBlock.INSUFFICIENT_COVERAGE),
            UsageComparison(null, null, null, ComparisonBlock.INSUFFICIENT_COVERAGE))
        return HistoryPresentation(summary, emptySet(), emptyMap())
    }

    private fun productSnapshot(
        day: LocalDate,
        zoneId: String = "UTC",
        history: VisibleHistory = VisibleHistory(emptyList(), emptyList(), emptyList()),
    ) = ProductSnapshot(day.toString(), zoneId, AppPreferences(),
        emptyList(), emptyList(), emptyMap(), CombinedUsage(day.toString()), emptyMap(), emptyMap(), history)

    private fun presentation(days: List<LocalDate>): HistoryPresentation {
        fun outcome(day: LocalDate) = DayOutcome(day, null, emptyMap(), null,
            Exercise.entries.associateWith { ExerciseOutcome(0, 0, 0, 0) },
            DayCoverage(CoverageStatus.UNKNOWN, 0, 86_400_000, null, emptySet(), false),
            inProgress = false, accountingConsistent = true)
        return HistoryPresentation(OutcomeSummary(days.map(::outcome), emptyList(), null, null,
            Exercise.entries.associateWith { ExerciseOutcome(0, 0, 0, 0) },
            UsageComparison(null, null, null, ComparisonBlock.INSUFFICIENT_COVERAGE),
            UsageComparison(null, null, null, ComparisonBlock.INSUFFICIENT_COVERAGE)), emptySet(), emptyMap())
    }
}
