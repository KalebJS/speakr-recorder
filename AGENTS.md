# AGENTS.md

Android voice-recorder client for a self-hosted Speakr server. Kotlin + Jetpack Compose, one `app` module; there is no backend code here.

## Environment and commands

On this Mac, `ANDROID_HOME` is unset, `adb` is not on `PATH`, and the default JDK is 27, which breaks detekt (`IllegalArgumentException: 27.0.1.1`). Use JDK 17 and the Android SDK explicitly:

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 17)
export ANDROID_HOME="$HOME/Android/Sdk"
export PATH="$ANDROID_HOME/platform-tools:$PATH"
```

- Full gate (same as CI): `./gradlew ktlintCheck detekt lint test assembleDebug`
- Format first when needed: `./gradlew ktlintFormat`
- Run one test class: `./gradlew testDebugUnitTest --tests "dev.kalebjs.speakr.recorder.audio.MeetingTimerTest"`
- APK: `app/build/outputs/apk/debug/app-debug.apk`; install with `adb install -r app/build/outputs/apk/debug/app-debug.apk`
- Tests are plain JVM JUnit under `app/src/test`; there is no `androidTest` suite.
- SDK requirement: platform `37.2`, build-tools `37.0.0` (what CI installs).

## Architecture

- `MainActivity.kt` contains the Compose root and `MainViewModel` (setup, submit/upload, queue actions). `SpeakrRecorderApp` calls `App.init()` once before any activity, service, or worker.
- `App.kt` is the process-wide singleton wiring: settings, upload queue, tags cache, `RecorderController`, and `SendArbiter`. Do not construct these per screen.
- `audio/RecorderService.kt` owns capture (`AudioRecord → MediaCodec AAC-LC → MediaMuxer`). Recording lifecycle changes must go through its intent actions: `START`, `PAUSE`, `RESUME`, `STOP`, `ABORT`, `SET_TIMER`, `CLEAR_TIMER`.
- `audio/RecorderController.kt` exposes `StateFlow<RecordingState>` as the UI source of truth. `RecordingState.pendingPath` mirrors the authoritative `SessionPath`; use path-guarded clears so a late send cannot clear a newer session.
- Compose performance convention: fast-changing values (`elapsedSeconds`, `level`, `transcript`, timer countdown) are mapped and collected in leaf composables. `RecordScreen.ScreenState` intentionally holds only structural flags; do not lift per-second state into the screen.
- Elapsed time is sample-counted, not wall clock. The meeting timer is the opposite: `MeetingTimer` uses `SystemClock.elapsedRealtime()`, is checked in the capture loop, and auto-pauses at zero. Keep timer ownership in the service so it works screen-off.
- Uploads are local-first: files land in `recordings/`, then go through `UploadQueueRepository` + `UploadWorker` (backoff, Wi-Fi-only, review holds). `UploadWorker` is not AndroidX WorkManager; it is a kicked coroutine singleton. `SendArbiter` guarantees one sender per path.
- Settings use `EncryptedSharedPreferences` (`androidx.security:security-crypto` pinned at 1.1.0). Changing storage requires the encrypted-file migration noted in the README.
- `ai/` is the optional AI layer. `AiClient` calls OpenAI-compatible providers (OpenAI, Grok, OpenRouter, Ollama) and Anthropic directly from the phone — there is no proxy or backend. `MeetingSummary` owns the prompt, JSON parsing, and transcript trimming; `AiSummaryController` holds one summary state in `App.ai`, keyed by session path. Provider keys live in the same EncryptedSharedPreferences as the Speakr token.
- The AI tab is greyed out unless `Settings.aiConfigured`. The first visit to the tab summarizes once; after that only an explicit refresh sends the transcript. Do not add background or recurring AI calls without an explicit user action: transcripts only leave the device when AI is configured and the user opens the tab.

## Conventions and gotchas

- Kotlin style: ktlint `intellij_idea`, 4-space indent, 120 columns; Compose wildcard imports are allowed. Run `ktlintFormat` before finishing.
- `lint` and `detekt` use checked-in baselines. Do not regenerate them to hide findings; review changes and commit baseline updates separately (`chore(detekt): ...`). Baseline tasks: `./gradlew :app:updateLintBaseline detektBaseline`.
- Detekt does not understand Compose defaults: new UI files produce `FunctionNaming`, `WildcardImport`, and preview `UnusedPrivateMember` findings; these are expected to be baselined.
- Commits are Conventional Commits. Run `npm install` once, then use `npm run commit` (Commitizen) or write a conventional message; the `commit-msg` hook enforces commitlint.
- Do not bump `versionCode`/`versionName` by hand. `npm run release` updates `app/build.gradle.kts`, `package.json`, `package-lock.json`, and `CHANGELOG.md`, then commits and tags; `npm run release:dry` previews it.
- Builds are deliberately signed with the committed `debug.keystore` (password `android`) so in-app updates install over older versions. Never regenerate it.
- Publish with `git push --follow-tags`. A `v*` tag runs CI and creates a GitHub release with `app-debug.apk` attached.
