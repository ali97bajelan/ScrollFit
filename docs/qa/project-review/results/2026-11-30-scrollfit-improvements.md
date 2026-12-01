# ScrollFit improvement integrated emulator QA

**Run date:** 2026-12-01 (Asia/Tehran)  
**Status:** IN PROGRESS — build and automated suites pass; full manual matrix remains open.

## Build and source identity

- Git HEAD: `0c955b51e2d942b73a4762287fa4bcf0610668da`.
- The build used the current, modified working tree. Tracked changes included the monitoring service/queue/lifecycle tests, history instrumentation, focus controller tests, `ChallengeFlow.kt`, and the implementation plan/task board. The pre-existing `.idea/deviceHardwareInput.xml` modification and untracked release APK/mapping and position-guide evidence were left untouched.
- Debug APK: `app/build/outputs/apk/debug/app-debug.apk`
- Debug APK SHA-256: `995b7f5ab719181cdc94faae209e4ff04950aadcdbe73d0f47ceefbede00eab9`
- Host: Linux x86_64, kernel `7.0.0-44-generic`; Gradle 9.6.0, launcher JVM 17.0.21, daemon JVM 21.
- Emulator: `Medium_Phone_API_36.1`, serial `emulator-5554`, Android 16 / API 36, x86_64, 1080×2400. The emulator was treated as disposable.

## Automated results

| Suite / gate | Result | Evidence |
| --- | --- | --- |
| Core JVM tests | **PASS** — 322 tests, 0 failures, 0 skipped | `core/build/test-results/test/` |
| App JVM tests | **PASS** — 5 tests, 0 failures, 0 skipped | `app/build/test-results/testDebugUnitTest/TEST-com.example.scrollfit.monitoring.MonitorDiagnosticsTest.xml` |
| Debug/release builds, debug lint, app/platform instrumentation APK assembly | **PASS** | `./gradlew --no-configuration-cache :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease :app:lintDebug :app:assembleDebugAndroidTest :platform:assembleDebugAndroidTest --console=plain` |
| App connected instrumentation | **PASS** — 58 tests, 0 failures/errors/skips | `app/build/outputs/androidTest-results/connected/debug/TEST-Medium_Phone_API_36.1(AVD) - 16.xml` |
| Platform connected instrumentation | **PASS** — 39 tests, 0 failures/errors/skips | `platform/build/outputs/androidTest-results/connected/debug/TEST-Medium_Phone_API_36.1(AVD) - 16.xml` |
| Debug app install and launch | **PASS** | Installed with `adb install -r`; first launch reached ScrollFit Welcome. |

The connected app suite covers camera availability/recovery and run ownership, monitoring readiness and lifecycle recovery, award durability, Home action selection, history empty/partial/zero handling, lazy history/refresh races, and history performance. Platform coverage includes focus codec, persistence, budget, and history-range tests.

### Run history

An earlier app instrumentation attempt reported one failure in `HistoryLazyListTest.emptyPartialAndCompleteZeroAreDistinct` with no assertion text. The focused class then passed, and the final app suite passed 58/58. A subsequent combined app/platform Gradle invocation failed before tests because ADB reported the emulator offline while uninstalling the prior app. After restarting and stabilizing the AVD, the app and platform suites passed separately. The cause of the first failure was not established; the final XML reports are the passing reruns.

## Manual emulator observations

- First launch displayed the Welcome disclosure and both primary actions without status-bar or navigation-bar overlap.
- Setup initially showed Usage Access, Accessibility, service connection, and initialization as separate unmet states. After granting Usage Access and enabling the production ScrollFit Accessibility service in Android settings, all four states became **Ready**, and Enable monitoring changed to Stop monitoring after activation.
- Selected the emulator's Folio target and saved a Tuesday 09:00–17:00 focus window on 2026-12-01 at approximately 12:33 local time. Home displayed “Scheduled focus is active for this app,” offered “Exercise only, without time rewards,” and reported Folio “Usable now: 0 min.”
- In a second run, the Tuesday window was shortened to end at 12:54. With `com.example.folio` foregrounded at 12:53, the production AccessibilityService showed “Scheduled focus is active for this app” and the 12:54 end time. Home during the window showed 0 minutes counted and 0 usable. At 12:54 the overlay disappeared and Folio returned to the foreground; after release Home offered “Open Folio” and showed 29 minutes usable with less than one minute recorded. This verifies live scheduled blocking, no counted use during the window, and release at the end boundary. DST and earned-credit resumption are verified by the passing core fixtures; no earned credit was created during this live walkthrough.
- Exercise rewards for Folio/Push-ups showed the Suggested preview (30-minute allowance, 2 reps, 2-minute reward) and Short preview (15-minute allowance with the same exercise defaults). “Cancel preset” discarded the Short draft. Saving a customized 31-minute allowance showed “Settings saved; previous usage is preserved”; Home reflected 30 minutes usable with the same less-than-one-minute usage. The original 30-minute allowance was restored and Home returned to 29 minutes usable.
- Usage Access was revoked after less than one minute of target usage. Home changed to “Required access is missing; limits cannot be enforced” with a recovery action; Setup showed Usage Access “Action needed” while Accessibility, service connection, and initialization stayed Ready. Regrant restored all Ready states, and Home retained less than one minute recorded and 29 minutes usable. The fresh denial/back path is covered by lifecycle fixtures but was not repeated manually.
- Live History showed the partial-coverage state, “Comparable coverage: 0 of 7 days,” “Not enough comparable monitoring data yet,” and the separate current-day partial usage entry. Empty, partial, complete-zero, and recap aggregation variants passed their deterministic fixtures.
- Camera/exercise walkthrough (QA-02 partial): Denying camera access showed the recovery message and both Allow camera access and Camera permission settings actions; granting “While using the app” opened the rear preview. The front camera was unavailable, the rear remained selected, and Start workout stayed disabled while tracking was paused because the required body parts were not in frame. Backgrounding and reopening abandoned the incomplete setup and returned to Exercises. At 200% font, exercise-only setup, guide, positioning and Help remained scrollable with key actions reachable and without blocking text clipping. The AVD had no usable alternate lens or full-body pose, so no workout or repetition count was completed.
- TalkBack check (QA-A11Y partial): With TalkBack enabled, keyboard focus moved through exercise choices, Review exercise guide, the available rear camera, Help and Close. Guide and Help copy appeared in the accessibility hierarchy; Start workout remained disabled while tracking was paused. This verifies focus reachability with TalkBack active, not a complete spoken traversal. The emulator was restored to font scale 1.0, the original MonitoringService-only accessibility service state, and touch exploration off.

## History I12 baseline

The 7-, 365-, and 1,095-day × 20-package measurement fixtures passed. The recorded AVD p95 values were:

| History range | Room-to-projection | UI snapshot-to-content |
| --- | ---: | ---: |
| 7 days | 8.3 ms | 149.8 ms |
| 365 days | 103.8 ms | 149.9 ms |
| 1,095 days | 244.9 ms | 133.6 ms |

Queued callback p95 remained at or below 6.8 ms. The 1,000 ms initial-content trigger was not reached; keep the full-range history path. Zone-change, clear-history, and oldest-date reachability instrumentation passed.

## Manual matrix

Statuses apply to the complete manual scenario. Deterministic fixture evidence is called out separately.

| Case | Status | Evidence / remaining work |
| --- | --- | --- |
| QA-01 | **PASS** | Live setup reached Ready and enabled monitoring; revoking Usage Access after recorded use changed Home/Setup to a recovery state, regrant restored Ready, and the sub-minute usage/29-minute balance remained. Lifecycle fixtures cover denial/back and startup failures. |
| QA-02 | **PARTIAL** | Camera denial/retry, rear preview, unavailable-front messaging, Start gating, background/reopen recovery, and the 200% text pass were checked live. No full-body pose or alternate lens was available, so lens switching, tracking-loss recovery, repetition counts and the complete exercise/award path remain. Deterministic camera fixtures passed. |
| QA-03 | **NOT RUN** | Production award, restart, retry, ceilings, and accessibility fixtures passed. Manual exhausted-target, blocker, exercise, return, spend, and reblock journey remains. |
| QA-04 | **PASS** | Home action fixture passed across no-target, disabled, disconnected, spendable, exhausted and capped states. Live Home changed to the exercise-only action/0 usable during focus, then to “Open Folio”/29 minutes usable after the boundary. |
| QA-05 | **PASS** | Live History rendered partial coverage and the single no-comparison explanation; fixtures cover empty, partial, complete-zero, true zero and oldest-date reachability. |
| QA-06 | **NOT RUN** | Settings failure/retry and invalid-field focus fixtures passed. Manual write-failure and persisted-value walkthrough remains. |
| QA-07 | **PASS** | Weekly aggregation fixtures cover hidden entries, removed apps, mixed coverage and exact totals; live History rendered the seven-day recap with comparison withheld at 0/7 comparable days. |
| QA-08 | **PASS** | Live Suggested/Short previews matched the Push-ups defaults; Cancel preset discarded the draft. Saving 31 minutes preserved recorded usage; the original 30-minute allowance was restored. The preset fixture covers saved-credit preservation. |
| QA-09 | **PASS** | Live emulator walkthrough verified the foreground blocker, 0 counted/usable time inside the window, and Folio release at 12:54; Home showed the normal spendable state afterward. Core fixtures cover DST policy and earned-credit resumption at window end. |
| QA-10 | **PASS** | Measurement suite passed; p95 remained below the 1,000 ms trigger and stale/clear/zone/oldest-date cases passed. |
| QA-A11Y | **PARTIAL** | At 200% font, exercise setup, guide, positioning and Help stayed navigable. With TalkBack enabled, keyboard focus reached exercise choices, guide action, rear camera, Help and Close; guide/Help copy was present in the accessibility hierarchy. Full spoken TalkBack traversal in Setup/Home/blocker/save errors, plus Persian RTL, French and light/dark checks, remain. Automated accessibility and layout fixtures passed in covered screens. |

## Acceptance and follow-up

Automated QA and the history decision pass. Task 11 remains **In progress** because QA-02 is partial, QA-03 production blocker/award and QA-06 settings-write-failure paths remain unverified manually, and QA-A11Y is partial. Physical-device qualification, including camera lifecycle/thermal behavior and OEM permission behavior, remains open as specified in the plan.
