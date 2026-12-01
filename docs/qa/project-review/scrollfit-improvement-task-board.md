# ScrollFit improvement task board

Track implementation and final acceptance for the [ranked proposal](scrollfit-improvement-proposal.md). The [specification](../../superpowers/specs/2026-11-30-scrollfit-improvements.md) defines expected behavior. The [implementation plan](../../superpowers/plans/2026-11-30-scrollfit-improvements.md) contains the steps and emulator scenarios.

**Implementation** 10 of 10 complete

**Emulator QA** In progress — automated gates and the live scheduled-focus boundary pass; QA-02 and QA-A11Y are partial, while manual QA-03 and QA-06 remain open.

## Ready

No tasks currently ready.

## Waiting on dependencies

No tasks currently waiting on dependencies.

## In progress

| ID | Task | Status | Deliverable |
| --- | --- | --- | --- |
| 11 | [Final integrated emulator QA](../../superpowers/plans/2026-11-30-scrollfit-improvements.md#task-11-final-integrated-emulator-qa) | In progress | Core/app JVM suites, builds, lint, and connected suites pass (424 tests total); I12 is resolved. QA-01, QA-04, QA-05, QA-07, QA-08, QA-09 and QA-10 have passing fixture/live evidence. QA-02 is partial: camera denial/retry, rear preview, unavailable-lens messaging, Start gating, interruption recovery and 200% font were checked. Manual production blocker/award (QA-03) and settings write-failure/retry (QA-06) remain; TalkBack focus checks are partial and full speech, localization and theme checks remain. |

## Complete

| ID | Task | Effort | Status | Deliverable |
| --- | --- | --- | --- | --- |
| 1 | [Monitoring readiness and guided setup](../../superpowers/plans/2026-11-30-scrollfit-improvements.md#task-1-monitoring-readiness-and-guided-setup) | M | Complete | One-target setup reflects actual grants and service state, with a clear recovery action. |
| 2 | [Camera recovery and exercise-only copy](../../superpowers/plans/2026-11-30-scrollfit-improvements.md#task-2-camera-recovery-and-exercise-only-copy) | M | Complete | Current-provider lens fallback, distinct camera recovery, current-run frame ownership and exercise-only copy are integrated with source-level fixtures. Full build and device verification remains in Task 11. |
| 3 | [Blocked, awarded and usable result](../../superpowers/plans/2026-11-30-scrollfit-improvements.md#task-3-blocked-awarded-and-usable-result) | M | Complete | Awards remain committed across return/read failures; results show target, saved award and fresh usable time or a retryable unavailable state, with target-return retry and Home. Idempotence, award-cap, restart, ceiling and session-pause fixtures are integrated. |
| 4 | [One primary action on Home](../../superpowers/plans/2026-11-30-scrollfit-improvements.md#task-4-one-primary-action-on-home) | S | Complete | A readiness-driven Home action prioritizes setup, enablement, recovery, spendable targets and eligible earning in that order, with stable displayed-order selection and an exercise-only reason when targets are capped or paused. |
| 5 | [Empty and partial History](../../superpowers/plans/2026-11-30-scrollfit-improvements.md#task-5-empty-and-partial-history) | S | Complete | History distinguishes empty, partial and fully monitored zero; it shows one unavailable-comparison explanation and setup/exercise actions when useful, while preserving coverage-qualified summaries and older dates. Empty/partial/zero fixtures are integrated. |
| 6 | [Settings drafts and save recovery](../../superpowers/plans/2026-11-30-scrollfit-improvements.md#task-6-settings-drafts-and-save-recovery) | M | Complete | Drafts survive failed writes, invalid saves focus the first invalid field, and section statuses are announced. Setup retries converge on the intended edits and enable only after writes; failure, retry and focus fixtures are integrated. |
| 7 | [Seven-completed-day recap](../../superpowers/plans/2026-11-30-scrollfit-improvements.md#task-7-seven-completed-day-recap) | M | Complete | History summarizes usage, awards and exercise reps across the seven completed local dates, with coverage and qualified weekly comparison context. Core fixtures cover hidden data, removed apps, mixed coverage and true zero; the app build completed successfully. |
| 8 | [Preview editable starting presets](../../superpowers/plans/2026-11-30-scrollfit-improvements.md#task-8-preview-editable-starting-presets) | S | Complete | Suggested and Short previews use the selected exercise defaults; the allowance and reward remain editable, cancel restores the prior draft, and explicit save changes only that target and exercise while preserving usage, credit and unrelated settings. |
| 9 | [Per-target scheduled focus](../../superpowers/plans/2026-11-30-scrollfit-improvements.md#task-9-per-target-scheduled-focus) | L | Complete | Atomic per-target windows, monitoring enforcement, recovery UI and typed schedule-read failure are integrated. Core tests cover DST boundaries, interval splitting, stale edits, restart reapplication, session priority and earned credit resuming after focus; emulator lifecycle fixtures cover read-failure retry and queued revision rejection. A live AVD walkthrough verified the foreground blocker, no use counted during the window, and release at the scheduled end. |
| 10 | [History scaling and measurement](../../superpowers/plans/2026-11-30-scrollfit-improvements.md#task-10-prepare-history-scaling-measurement-and-conditional-change) | M | Complete | Emulator baselines (10 post-warm-up samples) show snapshot-to-content p95 of 149.8/149.9/133.6 ms and Room-to-projection p95 of 8.3/103.8/244.9 ms for 7/365/1,095 days; queued callback p95 stays below 6.8 ms. The 1 s trigger was not reached, so full-range reads remain. Zone-change, clear-history and oldest-date reachability instrumentation passes. |

## Updating the board

Move implementation items to **Complete** after their changes and fixtures are integrated and source-reviewed. Task 11 is the only QA task and starts once all ten implementation items meet that condition. If the history measurement triggers bounded loading, reopen item 10 and resume item 11 after the change is integrated. Record emulator outcomes in the final QA report. Physical-device qualification remains open.
