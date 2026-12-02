# Speakr Recorder

A minimal Android voice-recorder companion for your self-hosted [Speakr](https://github.com/murtaza-nasir/speakr) instance.

One button. Record. Pick a tag. It lands in your Speakr, transcribed and summarized like any other recording.

## Features

- **One-tap recording** — big record button, live elapsed timer, nothing else
- **Background recording** — a foreground service keeps capture running with the screen off or while you use other apps (persistent notification with a Stop action)
- **Clean capture** — AAC-LC, 48 kHz, 128 kbps mono in MPEG-4: high voice quality, small files, and mono keeps Speakr's speaker diarization accurate
- **Live transcription captions** — while recording, the newest few words appear on-screen as a fading live caption, recognized entirely on-device; tap the caption for a full-screen live transcript that follows along as you speak
- **Optional AI summaries** — connect OpenAI, Anthropic, Grok (xAI), OpenRouter, or a local Ollama server. The live transcript gains an AI tab with a running summary, key points, decisions, action items, a catch-up section, and the current topic at the bottom. It summarizes the first time you open the tab, then only when you tap refresh
- **Meeting timer** — set a countdown while recording and the recorder pauses itself when time runs out; the timer icon opens a dial picker with presets and a fine slider, and the remaining time stays visible on the record screen and the notification
- **Color-first tag picker** — your Speakr tags are grouped by their color: tap a color swatch, pick one tag, and it replaces the swatches until you clear it
- **Offline queue** — recordings are saved locally first. If your server is unreachable, uploads retry automatically with backoff; a "pending" chip shows the queue count
- **Private by default** — your server URL, API token, and any AI provider key are stored in EncryptedSharedPreferences and sent only to the services you configure. AI summaries are off until you set them up
- **Light, dark, or system theme** — pick an appearance on the setup screen; System follows your device's light/dark setting
- **Bring your own server** — set your Speakr URL and API token on first launch (Speakr → Settings → API Tokens)
- **Self-update from GitHub Releases with optional auto-check** — an "Update available" card appears on the record screen when a newer release is published; tapping Update downloads the APK and installs it (the auto-check can be turned off on the setup screen)

## Not supported: phone-call recording

Android 10+ blocks third-party apps from capturing call audio (both sides of a
call are off-limits to normal apps — only the default dialer or system apps can
do it, and Play-policy workarounds are banned). This app records the
microphone, not calls.

## Building

```
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

Requirements: JDK 17+, Android SDK (platform 37.2, build-tools 37.0.0).
The Gradle wrapper pins the build toolchain; set `ANDROID_HOME` to your SDK.

Run the full check suite before pushing:

```
./gradlew ktlintCheck detekt lint test assembleDebug
```

Kotlin style is ktlint's `intellij_idea` profile with 4-space indent and a
120-column limit; Compose wildcard imports are allowed. `./gradlew ktlintFormat`
applies the formatter.

Lint and detekt start from checked-in baselines (`app/lint-baseline.xml`,
`app/detekt-baseline.xml`). Update a baseline explicitly only when you have
reviewed the remaining findings (`:app:updateLintBaseline`, `detektBaseline`)
and keep that diff in its own commit; do not regenerate one to hide new issues.

CI runs the same command and publishes the debug APK as an artifact. Pushing a
`v*` tag creates a GitHub release with `app-debug.apk` attached, which is the
asset the in-app updater looks for.

## Commits and releases

Commit messages follow [Conventional Commits](https://www.conventionalcommits.org/).
Install the Node tooling once:

```
npm install
```

Use `npm run commit` for the Commitizen prompt, or write a conventional message
by hand. The `commit-msg` hook runs commitlint; pull requests are checked in CI
too.

Cut a release with:

```
npm run release:dry   # preview the bump and changelog
npm run release       # bump versionName/versionCode, write CHANGELOG.md, commit, tag
git push --follow-tags
```

`commit-and-tag-version` chooses the version from the commits since the last tag
(`feat` bumps minor, `fix`/`perf` patch, `!`/`BREAKING CHANGE` major). The tag
triggers CI, which builds the APK and attaches it to the GitHub release that the
in-app updater consumes.

## Release signing

Releases are currently debug-signed with the committed `debug.keystore`
(password `android`). That keeps upgrades installable across machines and
matches what the self-updater downloads, but it means anyone with publish
access can ship an APK that installs over existing installs. This is a
deliberate tradeoff for a personal, self-hosted tool; switch to a CI-secret
release key before distributing it more widely.

`androidx.security:security-crypto` is pinned to its final 1.1.0 release.
Jetpack Security is deprecated upstream, so `SettingsRepository` is the place
to migrate to a small Keystore-backed AES-GCM preference store if the library
stops working; the encrypted-file format must be migrated at the same time.

## Using

1. Install the APK and open **Speakr Recorder**
2. Enter your Speakr server URL (e.g. `https://speakr.example.com`) and an API token (Speakr → Settings → API Tokens), then **Test connection**
3. Tap the big button to record; tap again to pause or resume
4. While recording, tap the **timer** icon (top right) to set a meeting timer — the recording pauses automatically when it runs out
5. Pause (or use the notification's Stop action), open **Tags & send**, pick a tag (optional), then **Send to Speakr**

Recordings you send appear in your Speakr web UI like any other upload.

## AI summaries (optional)

AI summaries stay off until you configure a provider in **Settings → AI summaries**:

- **OpenAI, Anthropic, Grok (xAI), OpenRouter** — paste an API key, load the provider's live model list, and pick a model (or type an unlisted model ID).
- **Ollama** — enter your computer's LAN address (for example `http://192.168.1.20:11434`) and a model. No key is needed unless your server requires one.

The key is stored encrypted on the device. The transcript so far is sent directly from the phone to the provider you chose; nothing goes through the Speakr server or the recorder's developers. A summary is requested when you first open the AI tab and whenever you tap refresh — never in the background.

The prompt asks for a JSON answer with a summary, key points, decisions, action items, catch-up notes, and the current topic. If a model ignores the JSON contract (small local models often do), its plain-text reply is shown instead.

## License

MIT — see [LICENSE](LICENSE).