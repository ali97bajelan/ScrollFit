# ScrollFit improvement specification

**Date** 2026-11-30 (Asia/Tehran)  
**Status** Proposed implementation contract  
**Source** [Accepted improvement proposal](../../qa/project-review/scrollfit-improvement-proposal.md)  
**Companion** [Implementation plan](../plans/2026-11-30-scrollfit-improvements.md)

## Goal and delivery

Help users set a limit, recover from interrupted setup or exercise, earn usable time, and understand their recorded progress. Deliver all ten ranked items through incremental changes to the existing app. Guided setup and contextual recovery reuse the services, repository and counters already in place. The prior review's device scenarios remain evidence and fixture references. This package uses one consolidated emulator QA task after implementation, with no per-item QA handoffs. [Prior QA scenarios](../../qa/project-review/2026-10-26-scenarios.md)

- Retain the current SDK/build configuration and pinned dependencies. Keep `core` Android-free.
- Keep camera frames and pose processing local. Keep monitoring scoped to foreground app identity. Keep system navigation and protected surfaces available.
- Preserve Room/DataStore data, accounting cursors, current-day usage, session state, immutable challenge terms and the unique award ledger. Unknown coverage remains unknown.
- Localize new labels in English, French and Persian. Check RTL, light/dark, 48 dp touch targets, 200% font and TalkBack for changed critical actions.
- Implementation tasks write regression fixtures and perform source review. Run builds, tests, emulator journeys and measurements in the single final QA task. Record emulator results and carry physical-phone recognition, OEM behavior and thermal/lifecycle qualification as open evidence.

## Requirements

### 1. Monitoring setup activation and recovery

Guide a new user through selecting one eligible app, granting Usage Access and Android Accessibility, and explicitly enabling monitoring. Show the exact production service label before opening Settings. Give the current blocking prerequisite beside Enable, and keep an exit available. Store the draft across Settings round trips and activity recreation. Advanced budget controls remain reachable outside the guided path.

Read permission state on resume and model the service connection as observable state. Derive the same status for Setup and Home from explicit enablement, actual grants, binding/initialization and typed failure. Visibly distinguish off, missing access, connecting, active and failed. A bound service needs successful initialization before the app reports active monitoring. Retry initialization for a granted, bound service that failed. After access loss, stop charging and clear enforcement UI where safe, mark a gap and resume after recovery without resetting usage.

### 2. Camera and exercise recovery

Identify available lenses when CameraX is ready and select the preferred lens if available, otherwise use the available lens. If CameraX enumeration itself fails, show a retryable startup error. Disable unavailable lens choices with an explanation. Distinguish missing permission, no camera, startup failure and lost tracking. Camera denial offers a system action and an exit, with an in-app retry when Android can prompt. Present one actionable pose cue at a time. Use existing optional offline speech with gated announcements and retain visible text.

Keep Start disabled until positioning qualifies. Camera changes, backgrounding and rotation follow the existing cancellation contract for active attempts. Ignore late callbacks. Show reps and exercise cues in exercise-only mode without an award field. Use deterministic motion/pose input for emulator count assertions. Keep live human recognition and physical lens/lifecycle qualification open.

### 3. Blocked → earned → usable

Show the target, the current reason for the block and the available action. Differentiate app allowance, combined cap, session pause and scheduled focus. Completion distinguishes committed award amount from immediately usable earned time, applying the current eligibility, shared ceiling and focus state. Compute usable time from a fresh budget/policy read after commit. On read failure, show the saved award and mark usable time unavailable with a read retry. Retrying the read or return action never submits completion again.

When the target cannot launch, retain the saved result, explain the failure, and offer return to ScrollFit Home. A result dismissed or lost on process restart remains reflected in Home and history through existing durable records. Preserve exactly-once writes, safe navigation and reblocking after exhaustion.

### 4. Home primary action

Put one primary action above budget details. Priority is guided setup if no eligible target is configured, enable/setup if intentionally off, recovery if unavailable, open a spendable target, then earn for an eligible exhausted target. If all targets are capped or paused, show the reason and offer exercise-only. Choose deterministically among multiple eligible targets in displayed order. Keep per-target actions on their cards and coverage with the affected figures.

### 5. Empty and partial History

Distinguish empty, partial and fully monitored zero. Use one explanation for unavailable comparisons, with a setup/recovery or exercise action where useful. Preserve separate usage, award and exercise summaries, coverage qualification and hidden/deleted history semantics. An unrecorded interval never becomes a measured zero or a numeric reduction.

### 6. Settings drafts and save recovery

Preserve draft text, selection and values across a save failure, including when the user follows a permission or recovery action. Route the first invalid field to focus after an attempted save, and announce the failing section and corrective action. Use existing validation and persistence APIs. Multi-store setup writes must be safe to retry with the same draft after any committed prefix. Report incomplete saves, avoid clearing unsaved values, and enable monitoring only after all configuration writes succeed. Keep destructive history confirmation independent of settings retries.

### 7. Local weekly recap

Add a compact card to History covering the last seven completed local dates. Show recorded target usage, earned minutes and reps by exercise, with coverage adjacent. Use the existing aggregation and history scope rules, including dates hidden by deletion and removed apps with retained historical rows. Use the existing qualified weekly comparison for a numeric change, with a reason when it is unavailable. Empty values have recorded/unrecorded semantics consistent with item 5.

### 8. Editable starting presets

Offer two optional presets for one selected target and one selected exercise. **Suggested** previews the default 30-minute target allowance and the existing default reward rule for that exercise. **Short allowance** previews a 15-minute target allowance and the same exercise default. Preview both repetitions and reward duration, retain editable fields, and apply the selected draft only on explicit save. Leave the shared limit, award cap, session duration, other targets and other exercises outside the preset. Existing challenge snapshots survive a change. Cancel returns the prior draft.

### 9. Scheduled focus windows

Use a local per-target quiet window with weekdays, a start minute and end minute. Support one repeating window per target for this pilot. Reject empty weekdays and equal start/end. A saved window for an unselected target is inactive. Require an explicit save/enable action for a window. Offer **Go Home** on the blocker and an explicit disable control in ScrollFit Settings. Keep scheduled policy distinct from the earlier proposal for varying shared limits and session lengths. [Earlier schedules design](2026-10-17-feature-schedules-design.md)

- Start is inclusive and end is exclusive. Overnight time belongs to the selected start day. Resolve the current device zone on each decision. At DST jumps, use actual local wall minutes. Missing minutes are skipped and repeated minutes each apply the same rule. Calculate the next state change from real instants, including offset changes.
- When monitoring is active and a window applies, it has priority over spendable credit and session/earning actions for that target. The blocker shows why and when the block ends. Any already committed award remains in the ledger; at window end, valid credit returns to ordinary spending rules. Midnight still uses existing expiry rules. Active workout completion follows its existing immutable terms and award contract, while target access follows the current window.
- Use the production observation path and a service-scoped wake for the next relevant boundary during active monitoring. Reconcile on clock, zone, configuration and lifecycle changes. Split confidently observed usage at focus boundaries and charge only eligible portions through the existing cursor. Report uncertainty as a gap. Persist window configuration atomically and expose typed read/write failure. A failed schedule read must surface a recovery state before claiming active enforcement.

### 10. Conditional history scaling

Prepare the I12 synthetic fixture sizes of 7, 365 and 1,095 days × 20 packages. Preserve the full-range path as the baseline. Under the final emulator QA task, use ten post-warm-up samples per fixture and capture p95 initial History time, Room selects, peak sampled memory and interaction stalls. The trigger is p95 initial History over 1 second on either large fixture or a repeatable stall that blocks a queued interaction until initial History work finishes. Note the AVD load and collect matched traces for either claim. The emulator threshold applies to this effort only.

If triggered, bound the initial projection while retaining the 14 completed days needed for comparisons, plus today, and page older dates to the oldest visible day. Batch coverage target reads. Use the same visibility, coverage, removed-app and stale snapshot semantics as the baseline. Require initial seven-day content within 1 second p95 under the matched fixture, complete reachability of older records, and equivalent output for every queried date. The conditional change uses the normal implementation return path and a rerun of the same final QA task. If the trigger stays below threshold, record the measurements and keep the baseline. [I12 handoff](../../qa/project-review/implementation-handoff-I12.md)

## Acceptance

One final emulator QA task owns the build, regression suite, manual walkthrough, measurement trigger and acceptance record. Stable fixtures exercise real storage, policy, lifecycle handling and UI, with injected pose/camera faults where the emulator cannot produce live input. Record actual manual runs separately from fixture-backed results. The plan defines the scenario matrix and how to handle failures without opening a second QA task. Physical Android 14 checks from the proposal remain future evidence.
