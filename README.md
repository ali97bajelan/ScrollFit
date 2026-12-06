# ScrollFit

ScrollFit is an Android self-control app for setting limits on selected apps and earning more usable time by completing camera-tracked exercise challenges.

## Features

- Monitor selected apps, enforce per-app daily allowances and a combined daily ceiling, and show a blocker when a limit is reached.
- Configure scheduled focus windows and short usage-session prompts.
- Earn app-specific time through push-ups, squats, jumping jacks, or alternating knee raises. Exercise-only challenges are also available without a time reward.
- Track usage, earned time, exercise activity, and coverage-aware daily and weekly summaries.
- Use camera-based pose tracking with a bundled MediaPipe model; the model does not need to be downloaded at runtime.
- Use the interface in Persian (RTL), English, or French.

Usage, awards, exercise activity, and settings are stored locally.

## Requirements

- Android Studio with Android SDK Platform 37
- JDK 21 for Gradle (the wrapper uses Gradle 9.6.0)
- Android 9.0 (API 28) or newer to run the app

## Build and run

Build the debug app:

```bash
./gradlew :app:assembleDebug
```

With an Android device or emulator connected, install it with:

```bash
./gradlew :app:installDebug
```

You can also open the project in Android Studio and run the `app` configuration. For app monitoring, grant ScrollFit **Usage Access** and enable its **Accessibility** service in Android settings. Camera-based workouts require camera permission.

## Tests

Run the JVM test suites:

```bash
./gradlew :core:test :app:testDebugUnitTest
```

Run Android instrumented tests on a connected device or emulator:

```bash
./gradlew :app:connectedDebugAndroidTest :platform:connectedDebugAndroidTest
```

## Modules

| Module | Responsibility |
| --- | --- |
| `:app` | Compose screens, app monitoring and blocker, exercise challenges, settings, and history |
| `:core` | Android-free budget, session, exercise-counting, challenge, and outcome logic |
| `:platform` | Room and DataStore persistence, CameraX sessions, and MediaPipe pose inference |

Monitoring depends on Android special access and can be bypassed if access is revoked or the app is force-stopped or uninstalled.

Further reading: [product brief](exercise_gate_codex_brief.md), [challenge behavior](docs/T11_CHALLENGES.md), [exercise position-guide notes](docs/EXERCISE_POSITION_GUIDE_TASKS.md), and [implementation and verification history](TASK_STATUS.md).
