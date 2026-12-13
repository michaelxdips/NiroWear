# NiroWear 0.5.3

`NiroWear 0.5.3` (`versionCode` `29`) closes all remaining audit findings across runtime stability, ART JIT compilation limits, Compose 2026.12 text-state migration (`0` Kotlin compiler warnings across main, unit tests, and instrumentation tests), accessibility semantics/targets, math wrapping insets, API 30–33 UI test guards, third-party legal notices, CI coverage, and documentation parity.

## Artifact identity

- **Package:** `com.nirowear`
- **Version:** `0.5.3` (`versionCode` `29`)
- **Pre-tag release build:** `app-release-unsigned.apk` (`4,948,501` bytes; `assets/dexopt/baseline.prof` `9,075` bytes, `baseline.profm` `1,098` bytes; `mapping.txt` `54,643,443` bytes; `allowBackup=false`, non-debuggable, `RENDER_TORTURE_FIXTURE.md` excluded)

## What changed

### Runtime, Performance, Races & Compose 2026.12 Migration
- **ART JIT headroom (`MainActivity.kt`):** Extracted `ChatComposerScreen` and `ChatReaderContent` out of `ChatReader`'s `AnimatedContent` lambda, eliminating the `16,758`-instruction JIT ceiling overflow so the hottest streaming/scrolling code path compiles under ART JIT.
- **`BasicTextField(TextFieldState)` & `BasicSecureTextField` (`MainActivity.kt`, `HistoryScreen.kt`, `ProviderScreen.kt`):** Migrated all four `BasicTextField` sites (`NewlineGlyphOutputTransformation` replacing `VisualTransformation`, `rememberTextFieldState` for History Search/Rename, `Entry` synced `TextFieldState`, and non-saveable `SecretEntry` `BasicSecureTextField` upholding the credential contract) — clearing **100% of Kotlin compiler deprecation warnings**.
- **Concurrency & UI edge fixes:** Blocked `ChatViewModel.generate()` when `conversationId in deletingIds` and cancelled active `generation` before resetting `ChatState` in `deleteConversation()` (`ChatViewModelDeleteRaceTest`); moved `ProviderScreen` `pairingAcceptJob` assignment to the Main coroutine (`currentCoroutineContext()[Job]`); moved `MathInspectDialog` `lastDrawable` update into `LaunchedEffect`; clamped `NiroBoardDraftReview` cursor bounds against layout text length; bounded `ReaderList.buildReaderOutline` regex scanning to 256 leading chars; removed spurious `12.dp` top padding on empty-chat error rows; surfaced settings failures in `onCycleTextSize`; and added `LiveRegionMode.Polite` to `menu_notice`.

### Math, NiroBoard, Accessibility & Legal Notices
- **Math width insets & Enter edge case (`DocumentBlock.kt`, `MathPalette.kt`):** Adjusted `contentMaxWidthPx` inside `ListEntry`, `Quote`, and `TableRowCard` so nested wide inline formulas wrap cleanly before panning; updated `MathPaletteEditor.insertNewline` at `span.innerStart` (`$|x$`, `\(|x\)`) to keep closed inline spans intact on the new line.
- **Accessibility & unused imports:** Prevented TalkBack double-announcements on History Rename/Clear-search, `composer_sigma`, conditional `composer_send`, Retry, and `MathInspectDialog` Zoom/Close buttons; raised `CompactLinkChips` minimum height to `36.dp` with `Role.Button`; purged ~480 unused imports across `NiroBoard*`, `MainActivity`, `DocumentBlock`, and `ReaderList`.
- **Notices (`THIRD_PARTY_NOTICES.md`, `docs/licenses/verify.py`):** Documented transitive Google Play Services SDK libraries (`play-services-base:17.5.0`, `play-services-basement:18.10.0`, `play-services-tasks:17.2.0`, `play-services-wearable:17.1.0`) shipped via `wear-remote-interactions:1.2.0`, and added `--current` verification support to `docs/licenses/verify.py`.

### Tests, Guards, CI & Docs
- **API 30–33 compatibility & test warnings:** Added or updated `Build.VERSION.SDK_INT >= 34` guards on all `51` `UiAutomation.clearCache()` calls across `28` `androidTest` files, fixed malformed mock SSE JSON in `ComposerImeCommitTest`, migrated `NiroBoardComposeTest` to `v2.createComposeRule` / `v2.createEmptyComposeRule`, cleared all unit/instrumented Kotlin compiler warnings, and added regression coverage across `ChatViewModelDeleteRaceTest`, `MathPaletteTest`, `PairingServerTest`, `NiroBoardComposeTest`, `UnicodeSearchTest`, and dynamic width in `MathPanEndpointTest`.
- **CI, Release & Docs:** Added `ChatDatabaseMigrationTest` and `NativeMathTest` to CI `SMOKE`, hardened pairing JS syntax checks in both `ci.yml` and `release.yml`, and updated `README.md`, `docs/index.html`, `docs/changelog.html`, and `docs/sitemap.xml`.

## Verified for this cut

- **Style, Lint, Warnings & Notices:** `:app:ktlintCheck` (`0` violations); `:app:lintDebug` (`No issues found.`); **0 Kotlin compiler warnings** across `compileDebugKotlin`, `compileReleaseKotlin`, `compileDebugUnitTestKotlin`, and `compileDebugAndroidTestKotlin`; `PairingServer.kt` JS syntax OK (`17,563` chars); `python docs/licenses/verify.py --current` passed (`26` material hashes, `28` legal notice files, PSL asset matched).
- **Locale parity:** EN (`values/`) and Indonesian (`values-in/`) matched at `479 / 479` `<string>` entries plus `renderer_strings.xml` (`15` `<string>` + `4` `<plurals>` each).
- **JVM suite (`:app:testDebugUnitTest --rerun-tasks`):** `452` tests across `63` suites (`451` passed, `0` failed, `0` errors, `1` opt-in skipped `LiveProviderSmokeTest`).
- **Emulator (`nirowear-a`, API 34 `sdk_gwear_x86_64`, `466×466 @ 320 dpi`, SwiftShader):**
  - `NiroBoardMainActivityComposeTest` (`3/3`), `ComposerImeCommitTest` (`1/1`), `InputResultUiTest` (`8/8`), `ComposerSendReachabilityTest` (`2/2`), `HistoryReadFailureTest` (`1/1`), `UnicodeSearchTest` (`3/3`), `ChatDatabaseMigrationTest` (`1/1`), `ProviderSetupUiTest` (`6/6`), `PairingUiTest` (`1/1`) = `26/26`.
  - `NiroBoardComposeTest` (`22/22`) + `ReaderNavigationTest` (`7/7`) + `StoppedStatusUiTest` (`1/1`) + `MenuTargetUiTest` (`1/1`) + all 14 Renderer suites (`20/20`) = `51/51` (`696.53s`), with `0` `ChatReader` ART JIT limit warnings in `logcat`.
  - **Total instrumented:** `77 / 77` passed.
