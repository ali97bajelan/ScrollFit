# ScrollFit improvement task board

Track implementation and final acceptance for the [ranked proposal](scrollfit-improvement-proposal.md). The [specification](../../superpowers/specs/2026-11-30-scrollfit-improvements.md) defines expected behavior. The [implementation plan](../../superpowers/plans/2026-11-30-scrollfit-improvements.md) contains the steps and emulator scenarios.

**Implementation** 7 of 10 complete

**Emulator QA** Waiting for all implementation items

## Ready

No implementation items currently ready.

## Waiting on dependencies

| ID | Task | Effort | Depends on | Deliverable |
| --- | --- | --- | --- | --- |
| 11 | [Final integrated emulator QA](../../superpowers/plans/2026-11-30-scrollfit-improvements.md#task-11-final-integrated-emulator-qa) | | 1–10 integrated | Run the build, regression suites, emulator journeys, accessibility checks and history measurements. Record one consolidated result. |

## In progress

| ID | Task | Effort | Status | Deliverable |
| --- | --- | --- | --- | --- |
| 9 | [Per-target scheduled focus](../../superpowers/plans/2026-11-30-scrollfit-improvements.md#task-9-per-target-scheduled-focus) | L | In progress | Window rules, schedule store, monitoring, Settings, blocker and Home/result paths are integrated; core tests and debug build pass. Production race, failure, restart and credit/session fixtures and emulator verification remain. |
| 7 | [Seven-completed-day recap](../../superpowers/plans/2026-11-30-scrollfit-improvements.md#task-7-seven-completed-day-recap) | M | In progress | Recap and core fixture integrated; the full core suite passes after correcting the preset fixture. Android build verification remains outstanding. |
| 10 | [History scaling and measurement](../../superpowers/plans/2026-11-30-scrollfit-improvements.md#task-10-prepare-history-scaling-measurement-and-conditional-change) | M | In progress | UI harness now samples snapshot-to-content and queued-callback timing after warm-up; Room-to-content timing, clear/zone races and bounded-path equivalence remain. Instrumentation build is blocked by the Kotlin dependency download TLS failure. |


## Complete

| ID | Task | Effort | Status | Deliverable |
| --- | --- | --- | --- | --- |
| 1 | [Monitoring readiness and guided setup](../../superpowers/plans/2026-11-30-scrollfit-improvements.md#task-1-monitoring-readiness-and-guided-setup) | M | Complete | One-target setup reflects actual grants and service state, with a clear recovery action. |
| 2 | [Camera recovery and exercise-only copy](../../superpowers/plans/2026-11-30-scrollfit-improvements.md#task-2-camera-recovery-and-exercise-only-copy) | M | Complete | Current-provider lens fallback, distinct camera recovery, current-run frame ownership and exercise-only copy are integrated with source-level fixtures. Full build and device verification remains in Task 11. |
| 3 | [Blocked, awarded and usable result](../../superpowers/plans/2026-11-30-scrollfit-improvements.md#task-3-blocked-awarded-and-usable-result) | M | Complete | Awards remain committed across return/read failures; results show target, saved award and fresh usable time or a retryable unavailable state, with target-return retry and Home. Idempotence, award-cap, restart, ceiling and session-pause fixtures are integrated. |
| 4 | [One primary action on Home](../../superpowers/plans/2026-11-30-scrollfit-improvements.md#task-4-one-primary-action-on-home) | S | Complete | A readiness-driven Home action prioritizes setup, enablement, recovery, spendable targets and eligible earning in that order, with stable displayed-order selection and an exercise-only reason when targets are capped or paused. |
| 5 | [Empty and partial History](../../superpowers/plans/2026-11-30-scrollfit-improvements.md#task-5-empty-and-partial-history) | S | Complete | History distinguishes empty, partial and fully monitored zero; it shows one unavailable-comparison explanation and setup/exercise actions when useful, while preserving coverage-qualified summaries and older dates. Empty/partial/zero fixtures are integrated. |
| 6 | [Settings drafts and save recovery](../../superpowers/plans/2026-11-30-scrollfit-improvements.md#task-6-settings-drafts-and-save-recovery) | M | Complete | Drafts survive failed writes, invalid saves focus the first invalid field, and section statuses are announced. Setup retries converge on the intended edits and enable only after writes; failure, retry and focus fixtures are integrated. |
| 8 | [Preview editable starting presets](../../superpowers/plans/2026-11-30-scrollfit-improvements.md#task-8-preview-editable-starting-presets) | S | Complete | Suggested and Short previews use the selected exercise defaults; the allowance and reward remain editable, cancel restores the prior draft, and explicit save changes only that target and exercise while preserving usage, credit and unrelated settings. |

## Updating the board

Move implementation items to **Complete** after their changes and fixtures are integrated and source-reviewed. Task 11 is the only QA task and starts once all ten implementation items meet that condition. If the history measurement triggers bounded loading, reopen item 10 and resume item 11 after the change is integrated. Record emulator outcomes in the final QA report. Physical-device qualification remains open.
