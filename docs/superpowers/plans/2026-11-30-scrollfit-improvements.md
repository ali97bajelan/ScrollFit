# ScrollFit Improvements Implementation Plan

> **For agentic workers:** Use superpowers:executing-plans when implementation is requested. Complete Tasks 1–10, including their fixtures and source review, before starting Task 11. Task 11 is the only QA task. Checkboxes track future work.

**Goal** Deliver all ten items in the accepted backlog and assess the result in a single end-of-implementation emulator QA task.  
**Architecture** Preserve the existing `app`, `platform`, and Android-free `core` boundaries. Reuse the monitoring service, transaction-backed accounting, Compose screens and outcome aggregation. Keep focus-window policy pure in core and enforce it at the production decision boundary.  
**Tech stack** Kotlin, Compose, CameraX, MediaPipe, Room, DataStore, JUnit and Android instrumentation.  
**Spec** [ScrollFit improvement specification](../specs/2026-11-30-scrollfit-improvements.md)  
**Source** [Ranked proposal](../../qa/project-review/scrollfit-improvement-proposal.md#ranked-backlog)

## Global constraints

- Retain the current SDK/build configuration and pinned dependencies. Keep `core` Android-free.
- Keep camera frames and pose processing local. Keep monitoring scoped to foreground app identity. Keep system navigation and protected surfaces available.
- Preserve Room/DataStore data, accounting cursors, current-day usage, session state, immutable challenge terms and the unique award ledger. Unknown coverage remains unknown.
- Localize new labels in English, French and Persian. Check RTL, light/dark, 48 dp touch targets, 200% font and TalkBack for changed critical actions.
- Write fixtures during implementation and review their assertions and source integration. Run all builds, tests and device checks in Task 11. Record the execution baseline and preserve existing workspace changes before implementation.
- A failure returns to the owning implementation task. Once corrections are integrated, resume Task 11 and retain the initial and rerun evidence.

The task numbers map directly to proposal rank. Tasks 2 and 6 can be prepared independently of Task 1. Task 3 consumes the results of 1 and 2. Task 4 uses the common readiness and block reasons. Tasks 7 and 8 build on 5 and 6 respectively. Task 9 integrates after 1 and 3. Task 10 prepares the baseline and optional bounded-loading change described below.

## Review focus

- A granted, bound service may be starting or failed after setup resumes. The permission state and service state must be independently visible (Task 1).
- A prior camera session may deliver frames after a lens switch or background. Only the current run can update the UI or count reps (Task 2).
- A reward may commit before target launch or a budget refresh fails. The award survives and the UI recovery never writes it a second time (Task 3).
- A multi-store save may fail after target rows commit. The draft survives and retry preserves usage and applies the same intended configuration (Task 6).
- A window may begin inside an observed interval or inside a DST overlap, or a schedule edit may race queued data. The policy split uses the correct revision and cursor (Task 9).
- History may be cleared while an older-date page is in flight. Reject that page and retain accurate comparison coverage (Task 10).

## Implementation

### Task 1. Monitoring readiness and guided setup

**Files** `app/src/main/java/com/example/scrollfit/monitoring/{MonitorAccess,MonitorRuntime,MonitoringSetup,MonitoringService}.kt`, `ui/{ProductScreens,ScrollFitApp}.kt` under the same app package, and localized resources. Extend `MonitoringServiceLifecycleTest.kt` in the app monitoring instrumentation package.

- [x] Add fixture `grantedAndBoundAfterResumeCanEnable` for Usage Access + production Accessibility + active binding, and cases for denied grant, only debug service granted, delayed bind, typed initialization failure, revoke/regrant and disconnect. Assert state and action, plus unchanged balances after recovery.
- [x] Expose observable connection and initialization state from `MonitorRuntime`. Introduce a common readiness projection consumed by Setup and Home. Sample OS grants on resume, distinguish connection from successful initialization, and retain component identity checks when evaluating Android's enabled service list.
- [x] Make guided setup choose one target, explain and request each special access, then call existing save/enable after prerequisites pass. Retain drafts and show the exact service label, retry for failed initialization, and an explicit cause on the disabled Enable state.

### Task 2. Camera recovery and exercise-only copy

**Files** `app/src/main/java/com/example/scrollfit/{camera/CameraScreen,challenge/ChallengeScreen,challenge/GuideJourney,challenge/WorkoutContent}.kt`, localized resources and `app/src/androidTest/java/com/example/scrollfit/{camera/CameraRunOwnershipTest,challenge/WorkoutAccessibilityTest}.kt`.

- [ ] Add fixture cases named `singleLensStartsAvailableCamera`, `denialAndNoLensExposeDifferentRecovery`, and `oldFramesAfterLensChangeAreIgnored`. Assert selection, actionable fallback, Start gating, stale-frame rejection and absence of an award label in exercise-only.
- [ ] Enumerate available lenses from the current CameraX provider. Resolve persisted preference against availability at each new run. Show a disabled unavailable choice and route no-camera, denied, provider failure and lost-pose states to distinct copy and actions.
- [ ] Reuse position readiness, run ownership, interruption handling and offline speech gating. Keep one current correction in the UI and speech path.

### Task 3. Blocked, awarded and usable result

**Files** `app/src/main/java/com/example/scrollfit/{monitoring/BudgetOverlay,challenge/ChallengeFlow,challenge/ChallengeScreen,ui/ProductScreens}.kt`, localized resources and `app/src/androidTest/java/com/example/scrollfit/monitoring/ProductionLoopTest.kt`.

- [ ] Add `committedAwardSurvivesFailedReturnAndRestart` and capped-award fixtures. Assert one award row and one activity, preserved balances after recreation, and different saved/usable amounts when current policy clips access.
- [ ] Present the target and reason from the existing budget/session decisions in the blocker. Define a result projection carrying the committed award, current usable earned milliseconds or an unavailable state, and the return action. Read current budget independently after completion. Reuse this projection when Task 9 adds focus.
- [ ] Keep the result on launch failure, with retry launch or Home. Keep award completion outside target-launch and balance-read retries. Verify source paths for both advance and just-in-time earning and exercise-only.

### Task 4. One primary action on Home

**Files** `app/src/main/java/com/example/scrollfit/ui/{ProductScreens,ScrollFitApp}.kt`, localized resources and `app/src/androidTest/java/com/example/scrollfit/ui/ProductAccessibilityTest.kt`.

- [x] Add `homeChoosesOneActionBeforeBudgetDetails` across no target, disabled, disconnected, spendable, exhausted eligible and capped fixtures. Include two targets to pin stable selection order.
- [x] Select the action from readiness and target decisions in spec order. Place it above details, keep each card's actions, and label the primary action with its target when relevant. Reuse Task 1 recovery navigation.

### Task 5. Empty and partial History

**Files** `app/src/main/java/com/example/scrollfit/ui/{HistoryScreen,ScrollFitApp}.kt`, `core/src/test/kotlin/com/example/scrollfit/core/outcomes/OutcomeAggregatorTest.kt`, and `app/src/androidTest/java/com/example/scrollfit/ui/HistoryLazyListTest.kt`.

- [ ] Add `emptyPartialAndCompleteZeroAreDistinct`. Assert one no-comparison explanation, an actionable empty state, preserved true zero and no numeric comparison on partial coverage.
- [ ] Use current `DayOutcome` and `UsageComparison` data to render one contextual explanation. Pass setup/recovery and exercise navigation callbacks from the existing navigation host. Keep delete visibility and older dates intact.

### Task 6. Settings drafts and save recovery

**Files** `app/src/main/java/com/example/scrollfit/{ui/SettingsScreen,ui/DurationSetting,monitoring/MonitoringSetup}.kt`, localized resources, `app/src/androidTest/java/com/example/scrollfit/ui/ProductAccessibilityTest.kt` and `platform/src/androidTest/kotlin/com/example/scrollfit/platform/data/PreferencesTest.kt`.

- [ ] Add `settingsWriteFailureKeepsDraftAndRetryAppliesOnce` for editable sections and a setup failure after target writes. Assert retained edits, preserved accounting, no premature enablement, accessible error status, and correct retry. Add an invalid-field fixture that asserts focus goes to the first offending field.
- [ ] Keep recoverable draft state separate from saved preference state. On save attempt, validate in visual order and bring the first invalid input into view. Expose section-specific status using live-region semantics.
- [ ] Make setup retry reapply the same desired configuration idempotently, and defer enablement until all writes complete. Keep history deletion and its failure state separate.

### Task 7. Seven-completed-day recap

**Files** `core/src/main/kotlin/com/example/scrollfit/core/outcomes/{OutcomeAggregator,OutcomeModels}.kt`, corresponding aggregator JVM tests, `app/src/main/java/com/example/scrollfit/ui/HistoryScreen.kt` and localized resources.

- [ ] Add `weeklyRecapUsesSevenCompletedVisibleDays` with today, hidden data, a removed app, complete and mixed coverage. Assert precise usage/award/rep totals and comparison eligibility.
- [ ] Expose the recap from the current outcome projection. Summarize the seven completed dates, using the same visibility and usage comparison rules as Task 5. Render a compact recap with coverage directly beside the totals. Keep today as an independent day row.

### Task 8. Preview editable starting presets

**Files** `core/src/main/kotlin/com/example/scrollfit/core/settings/StartingPresets.kt` and its JVM test, `app/src/main/java/com/example/scrollfit/{monitoring/MonitoringSetup,ui/SettingsScreen}.kt`, localized resources and settings semantics fixtures.

- [x] Pin Suggested at a 30-minute allowance and Short allowance at 15 minutes. Both use the selected exercise's existing default rep/reward rule. Add tests that verify preview values, cancel, overrides, preserved accrued usage/credit and preservation of unrelated preferences.
- [x] Add a pure preset preview mapping that accepts the preset and selected `Exercise`, and returns the target allowance in milliseconds and `RewardRule`. Bind its output to the existing editable drafts and Task 6 save path. Require explicit save and use the existing validation and error behavior.

### Task 9. Per-target scheduled focus

**Files** Create `core/src/main/kotlin/com/example/scrollfit/core/usage/FocusWindow.kt` and `FocusWindowTest.kt` in the corresponding core test package. Add a versioned focus-window codec and repository under `platform/src/main/kotlin/com/example/scrollfit/platform/data/`, using the existing DataStore infrastructure. Modify app `monitoring/{MonitoringService,MonitorCommandQueue,BudgetOverlay,MonitoringSetup}.kt`, `challenge/ChallengeFlow.kt` and `ui/{ProductScreens,SettingsScreen}.kt`.

- [ ] Add pure-rule cases for normal/overnight windows, exact boundaries, DST gaps and repeated minutes, zone change and invalid settings. Add production fixtures for active credit, pending session, scheduled start splitting a usage interval, schedule edit with a stale queued observation, process restart, and unreadable config.
- [ ] Model `FocusWindow(startDays: Set<DayOfWeek>, startMinute: Int, endMinute: Int)`. Expose pure `isActive(instant: Instant, zone: ZoneId): Boolean` and `nextTransition(instant: Instant, zone: ZoneId): Instant?`. Use minute-of-day matching and consider offset-transition instants as potential state changes.
- [ ] Persist one window per target atomically. Keep legacy installs unscheduled by default. Read immutable schedule revisions off foreground callbacks, and reconcile at observation, clock/zone/config updates and the next relevant service boundary. Reject stale revisions and use the existing coverage-gap path for untrusted mappings.
- [ ] Insert the scheduled block reason before allowance, session and earn actions, while retaining protected-surface handling. Split eligible spending at boundaries without resetting counters or sessions. Surface focus end and Home action in the blocker, disable in Settings, and zero usable time in result/Home during a window.

### Task 10. Prepare history scaling measurement and conditional change

**Files** `platform/src/androidTest/kotlin/com/example/scrollfit/platform/data/{HistoryScaleSeed,HistoryRangeTest}.kt`, `app/src/androidTest/java/com/example/scrollfit/ui/{HistoryPerformanceTest,HistoryLazyListTest}.kt`. Conditional production files are `platform/src/main/kotlin/com/example/scrollfit/platform/data/{ExerciseGateDao,RoomStore}.kt`, `core/src/main/kotlin/com/example/scrollfit/core/data/{DataRepository,DurableRepository}.kt`, and app `ui/{ProductData,HistoryScreen}.kt`.

- [ ] Make the existing 7-, 365- and 1,095-day × 20-package fixtures report the same start/end timing for time to first seven-day content, ten post-warm-up runs per size, Room SELECT counts, sampled memory and queued interaction delay. Include hidden/mixed-coverage fixtures, zone change and a clear-history race.
- [ ] Prepare the bounded-path equivalence assertions and an oldest-date reachability check. Keep current production reads before QA measurements.
- [ ] If Task 11 records the trigger, return here. Add transactional date-range reads and batched coverage targets, retain today and 14 completed comparison dates on the first load, and append older days using an exclusive oldest-date cursor. Discard pending work after scope, zone or visibility identity changes. Resume Task 11 against the resulting revision with the same seed and controls.

## Task 11. Final integrated emulator QA

**Entry** Tasks 1–10 implementation and fixtures integrated. For Task 10 the measurement harness is the initial deliverable. Run this single task with a disposable emulator state and a known eligible test target. Use `Medium_Phone_API_36.1` if available. Record the actual image/API, ABI, host and emulator conditions, build revision, local source identity if applicable, and debug APK SHA-256. Keep physical-device checks open.

- [ ] Build with the compatible JDK and SDK described by the project. Capture failures with command output. Run the core and app JVM suites, assemble debug and release, lint debug, and assemble app/platform instrumentation:

      ./gradlew -p verification/core :core:test --console=plain
      ./gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease :app:lintDebug :app:assembleDebugAndroidTest :platform:assembleDebugAndroidTest --console=plain

- [ ] With the selected emulator connected, run the full instrumentation suites:

      ./gradlew :app:connectedDebugAndroidTest :platform:connectedDebugAndroidTest --console=plain

- [ ] Install the debug artifact and execute the matrix below. Report each case as PASS, FAIL, BLOCKED or NOT RUN, and distinguish manual checks from deterministic fixtures. Preserve logs and XML with totals, failed assertions, crashes, skipped cases and artifact identifiers.
- [ ] Record I12 baseline and trigger decision. If triggered, preserve raw baseline evidence, return to Task 10 for the conditional implementation, then resume this same QA task and compare against the baseline. Rerun the regression suites against the final integrated revision.
- [ ] Record one consolidated result in `docs/qa/project-review/results/2026-11-30-scrollfit-improvements.md`. The emulator gate passes when required cases have passing evidence and the history decision is resolved. Give explicit reasons for evidence gaps.

| Case | Emulator action or fixture | Expected evidence |
| --- | --- | --- |
| QA-01 | Clean first launch → pick one target → deny/back out and then grant both accesses → enable → revoke and regrant after recorded use. Exercise delayed bind and typed startup failure with fixtures. | One next action per state, no incorrect “active,” successful enable after grant, unchanged prior balance. |
| QA-02 | Deny/request camera again, open positioning, switch lenses and background/reopen. Exercise absent/unavailable lens, tracking loss and the four counts with deterministic inputs. | Correct recovery cues, active run ownership, valid start gates, expected counts, no exercise-only award copy. |
| QA-03 | Exhaust a short allowance in an eligible fixture target, see the production overlay, complete using deterministic motion, return, spend and reblock. Exercise launch failure, clipped reward, process restart and retry with saved state. | Exactly one durable award, expected saved and usable amounts, no spending while blocked, safe Home/system navigation. |
| QA-04 | Run Home for no-target, disabled, disconnected, spendable, exhausted and capped states. | One primary action above details for each state, stable target selection. |
| QA-05 | Open empty, partial and complete-zero history states. | Correct empty action, coverage and distinct zero handling. |
| QA-06 | Inject settings write failures and invalid values, retry after return and verify the resulting persisted settings. | Draft retained, first invalid field focused, announced status, exact final values and accounting preserved. |
| QA-07 | Seed complete/mixed weeks with hidden entries and a removed app. | Exact recap totals for seven completed visible dates and comparison only when qualified. |
| QA-08 | Preview both presets, cancel one and customize/save the other. | Exact preview values, cancel preserves state, saved changes apply without resetting credit or other settings. |
| QA-09 | Use wall-clock fixtures and one live policy transition while the eligible target is foregrounded. | Correct overnight/DST boundary and active reason, no charges inside the window, valid credit available at window end. |
| QA-10 | Run I12 sizes and clear/zone/stale cases. If triggered, rerun with bounded reads. | Baseline evidence and explicit trigger decision, or matched post-change p95 ≤1 second, equivalent output and oldest visible date reachable. |
| QA-A11Y | Run TalkBack action traversal across Setup, Home, positioning, blocker and save error. Check changed screens at 200% font, in Persian RTL and French, and in light/dark. | Actions reachable and announced, no blocking clipping, and essential cues available with audio off. |

An emulator fixture can prove app behavior under controlled inputs. Keep actual human recognition across all four exercises, physical camera lifecycle/thermals and OEM permission behavior on the intended Android 14 phone open in the result.
