# Changelog

All notable changes to this project will be documented in this file. See [commit-and-tag-version](https://github.com/absolute-version/commit-and-tag-version) for commit guidelines.

## [1.10.0](https://github.com/KalebJS/speakr-recorder/compare/v1.9.0...v1.10.0) (2026-12-02)

### Features

* add optional AI meeting summaries ([74eea9b](https://github.com/KalebJS/speakr-recorder/commit/74eea9ba56081a6e52f58d3e21f1e449ab99bce2))

## [1.9.0](https://github.com/KalebJS/speakr-recorder/compare/v1.8.0...v1.9.0) (2026-12-02)

### Features

* **ui:** add a color-first single-tag picker ([a1a947f](https://github.com/KalebJS/speakr-recorder/commit/a1a947f47fde61471ce79c81e32f0d45b0e447c4))

## [1.8.0](https://github.com/KalebJS/speakr-recorder/compare/v1.7.0...v1.8.0) (2026-12-02)

### Features

* **ui:** add meeting timer that pauses recording at zero ([8f34a2b](https://github.com/KalebJS/speakr-recorder/commit/8f34a2bb303679c9fa5d7056683eb95a062263bb))

## [1.7.0](https://github.com/KalebJS/speakr-recorder/compare/v1.6.5...v1.7.0) (2026-12-01)

### Features

* **ui:** replace discard button with slide-to-confirm ([0708eee](https://github.com/KalebJS/speakr-recorder/commit/0708eeeb109fecba00c6d9ab3cc75b4123fe5ea9))

## [1.6.5](https://github.com/KalebJS/speakr-recorder/compare/v1.6.4...v1.6.5) (2026-12-01)

### Bug Fixes

* **ui:** stop the transcript page from cancelling button taps ([c10d512](https://github.com/KalebJS/speakr-recorder/commit/c10d512879d878e5c6e219f7acdbff1747e00e70))

## [1.6.4](https://github.com/KalebJS/speakr-recorder/compare/v1.6.3...v1.6.4) (2026-12-01)

### Bug Fixes

* **ui:** keep the back button out of the system gesture area ([a501307](https://github.com/KalebJS/speakr-recorder/commit/a5013070d4fede61d750d8fef106e23614cc0587))

## [1.6.3](https://github.com/KalebJS/speakr-recorder/compare/v1.6.2...v1.6.3) (2026-12-01)

### Bug Fixes

* **ui:** make the whole transcript header tappable ([cf2ede2](https://github.com/KalebJS/speakr-recorder/commit/cf2ede206e1cc96792dfd8a049c5d0dcdb322013))

## [1.6.2](https://github.com/KalebJS/speakr-recorder/compare/v1.6.1...v1.6.2) (2026-12-01)

### Bug Fixes

* **ui:** widen the back button tap target ([140bc74](https://github.com/KalebJS/speakr-recorder/commit/140bc7425cf4aa3b2bf3c1e19c8f61e9dfffb76b))

## [1.6.1](https://github.com/KalebJS/speakr-recorder/compare/v1.6.0...v1.6.1) (2026-12-01)

### Bug Fixes

* **ui:** keep caption slot fixed and use Lucide icons ([3d318e6](https://github.com/KalebJS/speakr-recorder/commit/3d318e6523efa410b10ad6096b03a355c46b5d5e))

## [1.6.0](https://github.com/KalebJS/speakr-recorder/compare/v1.5.0...v1.6.0) (2026-12-01)

### Features

* **ui:** add full-screen live transcript page ([15b33cf](https://github.com/KalebJS/speakr-recorder/commit/15b33cfd911c9d5c6e05eef04516913dea07b1db))

### Bug Fixes

* **audio:** preserve live transcript across utterances ([9f6664c](https://github.com/KalebJS/speakr-recorder/commit/9f6664c4c76de33ab9027a6535852ed05d081e40))

## [1.5.0](https://github.com/KalebJS/speakr-recorder/compare/v1.4.0...v1.5.0) (2026-12-01)

### Features

* **ui:** add light/dark/system theme setting ([20a70a1](https://github.com/KalebJS/speakr-recorder/commit/20a70a19793153baf2faa1a2e6cec9b8ceacddbe))

## [1.4.0](https://github.com/KalebJS/speakr-recorder/compare/v1.3.1...v1.4.0) (2026-12-01)

### Features

* **a11y:** replace glyph controls with material icons and roles ([1e95494](https://github.com/KalebJS/speakr-recorder/commit/1e954949d0afff4259f4bd48701b2c48fc8eaa28))
* **net:** support plain http:// with an explicit warning ([ead7f37](https://github.com/KalebJS/speakr-recorder/commit/ead7f3700e5c4c1f38f71ff9a1865a940ea46cf0))

### Bug Fixes

* **app:** initialize process state from Application.onCreate ([6a9d64b](https://github.com/KalebJS/speakr-recorder/commit/6a9d64bf78d6ca0e0758779ed6ef64b0908822f4))
* clear actionable lint findings ([b83c086](https://github.com/KalebJS/speakr-recorder/commit/b83c0866dc98ca51d4ae255c172b9d069b932aad))
* **net:** keep metered state live ([860f662](https://github.com/KalebJS/speakr-recorder/commit/860f6623abe9628c927b037082ac2b26fb134bc6))
* **permissions:** treat notifications as optional and guide mic denial ([4e270fe](https://github.com/KalebJS/speakr-recorder/commit/4e270fe468853bbeab89b5345f4760c88330db69))
* **queue:** make persistence atomic and corruption-safe ([84c17d7](https://github.com/KalebJS/speakr-recorder/commit/84c17d78a6dd9773420783533d7a94b88de0000c))
* **recorder:** avoid filename collisions within the same second ([9d896b3](https://github.com/KalebJS/speakr-recorder/commit/9d896b349b12bbd148cf087441ad2a2ac8807795))
* **recorder:** handle storage failure while reserving the filename ([9e6e30e](https://github.com/KalebJS/speakr-recorder/commit/9e6e30e85fde99abad26180073be368f73ed92c7))
* **security:** disable backups for encrypted credentials ([902fc67](https://github.com/KalebJS/speakr-recorder/commit/902fc67847b55b4cd3164d6c51c911873c4e6de2))
* **service:** never start a phantom recording on system restart ([ab18fcd](https://github.com/KalebJS/speakr-recorder/commit/ab18fcd190b628f6eb35ee8f0ceff481aff62e6b))
* **session:** make SessionPath set and clear atomic ([ef3fb80](https://github.com/KalebJS/speakr-recorder/commit/ef3fb8038ae8b9c198237aebca16ee29b3d34492))
* **ui:** block touches under the upload and update scrims ([57bf5e9](https://github.com/KalebJS/speakr-recorder/commit/57bf5e98da26c3662614bd34a689ea3a465f7b4c))
* **ui:** fill the window behind system bars ([f91ed6d](https://github.com/KalebJS/speakr-recorder/commit/f91ed6dea2ec7f77e71b22a73de357e225c0e9bb))
* **ui:** format elapsed time and queue sizes with Locale.US ([27ee200](https://github.com/KalebJS/speakr-recorder/commit/27ee200552d906579328666a0e6a3e059a51ec8d))
* **ui:** honor system bar insets with edge-to-edge drawing ([dfe5aba](https://github.com/KalebJS/speakr-recorder/commit/dfe5abaf56b1273241fb8549a2f8cc7916572f03))
* **ui:** keep drawer, queue, and setup state across rotation ([466d385](https://github.com/KalebJS/speakr-recorder/commit/466d3854243d4bc8618f7782bf0fa5846009f704))
* **ui:** preserve recording state and layout across rotation ([41dab46](https://github.com/KalebJS/speakr-recorder/commit/41dab46652a908784988e9b5f50a5b50d3fba7c4))
* **ui:** show snackbars above the queue screen ([535b83e](https://github.com/KalebJS/speakr-recorder/commit/535b83e5a4cd0c751be80c882a5433e413aff861))
* **update:** compare versions numerically, not by string equality ([5f982da](https://github.com/KalebJS/speakr-recorder/commit/5f982da21bcbcdeeb64f33ac816b2297a61a7d51))
* **upload:** abandon entries after the retry budget ([0ac9c48](https://github.com/KalebJS/speakr-recorder/commit/0ac9c48b2c49e25a0c3f500f2bddb40a450338b7))
* **upload:** make worker kicks thread-safe and lossless ([93af467](https://github.com/KalebJS/speakr-recorder/commit/93af467ab945d0174bf016694b5dcd620b967e23))

### Performance Improvements

* **audio:** reuse the PCM scratch buffer while transcribing ([017e08d](https://github.com/KalebJS/speakr-recorder/commit/017e08db209418a6699815e6c803ad63eb789348))
* **ui:** isolate waveform updates from screen recomposition ([adc703c](https://github.com/KalebJS/speakr-recorder/commit/adc703c70a4ec41a6794f00af54576bfa54585a8))
* **ui:** move queue JSON reads and writes off the main thread ([2d94043](https://github.com/KalebJS/speakr-recorder/commit/2d9404382b46428ca75ca49e328feeb192f1e36a))
