# ScrollFit improvement task board

Track implementation and final acceptance for the [ranked proposal](scrollfit-improvement-proposal.md). The [specification](../../superpowers/specs/2026-11-30-scrollfit-improvements.md) defines expected behavior. The [implementation plan](../../superpowers/plans/2026-11-30-scrollfit-improvements.md) contains the steps and emulator scenarios.

**Implementation** 3 of 10 complete

**Emulator QA** Waiting for all implementation items

## Ready

| ID | Task | Effort | Status | Deliverable |
| --- | --- | --- | --- | --- |
| 8 | [Preview editable starting presets](../../superpowers/plans/2026-11-30-scrollfit-improvements.md#task-8-preview-editable-starting-presets) | S | Ready | Preview editable settings and apply them only on explicit save. |

## Waiting on dependencies

| ID | Task | Effort | Depends on | Deliverable |
| --- | --- | --- | --- | --- |
| 4 | [One primary action on Home](../../superpowers/plans/2026-11-30-scrollfit-improvements.md#task-4-one-primary-action-on-home) | S | 1, 3 | Put the appropriate next action above budget details. |
| 7 | [Seven-completed-day recap](../../superpowers/plans/2026-11-30-scrollfit-improvements.md#task-7-seven-completed-day-recap) | M | 5 | Show coverage-qualified weekly usage, earned time and exercise totals. |
| 9 | [Per-target scheduled focus](../../superpowers/plans/2026-11-30-scrollfit-improvements.md#task-9-per-target-scheduled-focus) | L | 1, 3 | Enforce local focus windows and preserve valid credit for use after the window ends. |
| 10 | [History scaling and measurement](../../superpowers/plans/2026-11-30-scrollfit-improvements.md#task-10-prepare-history-scaling-measurement-and-conditional-change) | M | 5 for visibility and coverage semantics | Prepare the baseline harness and equivalence fixtures. Implement bounded loading if the final measurement triggers it. |
| 11 | [Final integrated emulator QA](../../superpowers/plans/2026-11-30-scrollfit-improvements.md#task-11-final-integrated-emulator-qa) | | 1–10 integrated | Run the build, regression suites, emulator journeys, accessibility checks and history measurements. Record one consolidated result. |

## In progress

| ID | Task | Effort | Status | Deliverable |
| --- | --- | --- | --- | --- |
| 3 | [Blocked, awarded and usable result](../../superpowers/plans/2026-11-30-scrollfit-improvements.md#task-3-blocked-awarded-and-usable-result) | M | In progress | Show block reason, saved award, usable time and a safe return action. |
| 5 | [Empty and partial History](../../superpowers/plans/2026-11-30-scrollfit-improvements.md#task-5-empty-and-partial-history) | S | In progress | Distinguish empty, partial and fully recorded zero, with a contextual action. |


## Complete

| ID | Task | Effort | Status | Deliverable |
| --- | --- | --- | --- | --- |
| 1 | [Monitoring readiness and guided setup](../../superpowers/plans/2026-11-30-scrollfit-improvements.md#task-1-monitoring-readiness-and-guided-setup) | M | Complete | One-target setup reflects actual grants and service state, with a clear recovery action. |
| 2 | [Camera recovery and exercise-only copy](../../superpowers/plans/2026-11-30-scrollfit-improvements.md#task-2-camera-recovery-and-exercise-only-copy) | M | Complete | Current-provider lens fallback, distinct camera recovery, current-run frame ownership and exercise-only copy are integrated with source-level fixtures. Full build and device verification remains in Task 11. |
| 6 | [Settings drafts and save recovery](../../superpowers/plans/2026-11-30-scrollfit-improvements.md#task-6-settings-drafts-and-save-recovery) | M | Complete | Drafts survive failed writes, invalid saves focus the first invalid field, and section statuses are announced. Setup retries converge on the intended edits and enable only after writes; failure, retry and focus fixtures are integrated. |

## Updating the board

Move implementation items to **Complete** after their changes and fixtures are integrated and source-reviewed. Task 11 is the only QA task and starts once all ten implementation items meet that condition. If the history measurement triggers bounded loading, reopen item 10 and resume item 11 after the change is integrated. Record emulator outcomes in the final QA report. Physical-device qualification remains open.
