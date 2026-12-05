# NiroWear 0.4.1

Release date: 2026-12-05. NiroBoard dual-page QWERTY + Math composer, shared `MathSpanScanner` + parser/renderer hardening, `"Ask Niro"` composer heading, reader `Stop` button centering, multi-watch chord adaptivity, and expanded automated Compose + JVM test coverage (fixes `#160`–`#165`).

## Artifact identity

- Package `com.nirowear`, `versionCode 24`, `versionName 0.4.1`, non-debuggable, minSdk 30, targetSdk 37, signed with `CN=NiroWear Release` by [`.github/workflows/release.yml`](https://github.com/michaelxdips/NiroWear/blob/main/.github/workflows/release.yml) (upgrades in place over `0.1.1` through `0.4.0`).
- Pre-tag local unsigned release verification: `app-release-unsigned.apk` (`4,418,083 B`, `assets/dexopt/baseline.prof = 8,312 B`, `assets/dexopt/baseline.profm = 998 B`, `RENDER_TORTURE_FIXTURE.md` absent, debug-only `ui-test-manifest` absent).

## What changed

- **NiroBoard dual-page QWERTY + Math composer (`NiroBoardController`, `MathPalette`, `MathPaletteScreen`, `MainActivity`, `ChatViewModel`):**
  - Redesigned the opt-in Math keyboard flow around a Gboard-order QWERTY `Alphabet` home page (`ShiftMode` auto-cap + explicit un-cap `SUPPRESSED` + Caps Lock, long-press secondary digits/punctuation, `Space`, `Undo`, repeatable `←`/`→`/`⌫`, `Σ` Math toggle) paired with the 8-category `Math` page (`KEYPAD` including `x`, `y`, `n`, `k`, `[`, `]`, `{`, `}`, `=`, `<`, `>`, plus `GREEK`, `OPERATORS`, `RELATIONS`, `SETS`, `ARROWS`, `STRUCTURES`, `FUNCTIONS`).
  - Added context-aware auto-switching (`Alphabet` ↔ `Math`, closing bracket rule respecting nested `{}` in `\frac{...}`, manual `ABC` override paused until exiting math), flicker-free scaled Band 2 preview (`renderPreview`), font-scale-aware `DraftPreviewBox`, in-place Band 1 error notices, `BackHandler` category picker dismissal, and complete TalkBack semantics (`stateDescription`, `disabled()`, `onLongClickLabel`).
  - Serialized `ChatViewModel` draft reads/writes/commits with `draftMutex`, added monotonic `ChatState.turnSeq` deterministic edit recovery in `MainActivity`, separated `composerNotice` from reader `notice`, routed composer `Σ` directly to `NiroBoardPage.Math`, and updated the composer heading label to `"Ask Niro"` / `"Tanya Niro"`.
- **Shared math span scanner & parser/renderer hardening (`MathSpanScanner`, `ResponseParser`, `NativeMathRenderer`, `MathPaletteEditor`):**
  - Extracted shared `MathSpanScanner` used by both `ResponseParser` and `MathPaletteEditor`: aligned `MAX_INLINE_MATH_SCAN = 512`, CommonMark matched backtick code spans, fenced (` ``` ` / `~~~`) and 4-space indented code blocks, table rows, adjacent/blank display math, `\r` newlines, and inline `$|$` disambiguation.
  - Updated `ResponseParser.findMidlineDisplay` to use matched backticks, preserved incomplete user display math markers and nested-list indentation under `allowIncompleteDisplayMath = false`, and added `Outcome` (`Hit`, `Failed`, `TimedOut`) + `12 px` fixed-padding headroom for `MIN_SCALE` scaling in `NativeMathRenderer`.
  - Hardened `MathPaletteEditor` with unique `MathKey.id`, selection overlap/whitespace/trailing-backslash/multiline delimiter guards, balanced `isEnvControlBrace` nesting, `\sum_{}^{}` slot jumping, and atomic `\{`/`\}`/`\%`/`\$`/`\\` and `\(\)`/`\[\]` backspace.
- **Reader `Stop` alignment & multi-watch adaptivity (`MainActivity`, `MathPaletteScreen`, `ProviderScreen`, `WatchMetrics`):**
  - Centered the streaming `Stop` pill label horizontally and vertically via a `Box(contentAlignment = Alignment.Center)` pill (`min 72 × 48 dp`).
  - Added `computeMathPaletteMetrics` and `computeAlphabetBoardMetrics` with circular chord insets (`chordWidthDp`) and `sendMaxWidthDp` guarantees so edit-mode `Space` and `Send` stay unclipped across `384–480 px` round and square Wear OS watches (EN & ID), and fell back to 1-column `Add provider` tiles on compact dials when `fontScale >= 1.3f`.
- **Tests & CI (`ci.yml`, `NiroBoardComposeTest`, `MathSpanAgreementTest`, `NiroBoardControllerTest`, `NativeMathRendererTest`):**
  - Added JVM suites (`MathSpanAgreementTest`, `NiroBoardControllerTest`, `NativeMathRendererTest`), `NiroBoardComposeTest` + `NiroBoardMainActivityComposeTest`, and `MathPaletteUiTest` / `StopButtonCenterTest` to `.github/workflows/ci.yml` `SMOKE` gate.

## Tested for this cut

- Pre-tag host verification:
  - EN/`in-ID` localization parity (`StringResourceParityTest`): **`347`** `strings.xml` + **`11`** `renderer_strings.xml` `<string>` + **`3`** `<plurals>` = **`361`** entries (`0` key diff).
  - `:app:ktlintCheck`: **`0`** violations; `:app:lintDebug`: **`0`** errors / **`0`** source warnings (`5` `GradleDependency` notices).
  - `:app:testDebugUnitTest`: **`399`** tests across **`61`** suites (**`398`** passed, **`0`** failed, **`0`** errors, **`1`** skipped `LiveProviderSmokeTest.streamsFromConfiguredEndpoint`).
  - `:app:compileDebugAndroidTestKotlin` & `:app:assembleRelease`: **passed** (`app-release-unsigned.apk` **`4,418,083 B`**, `versionCode=24`, `versionName=0.4.1`, `assets/dexopt/baseline.prof = 8,312 B`, `assets/dexopt/baseline.profm = 998 B`, `RENDER_TORTURE_FIXTURE.md` absent, `ui-test-manifest` absent from `releaseRuntimeClasspath`).
- Disposable Wear OS API 34 round emulator (`nirowear-a`, `466×466 @ 320 dpi`, SwiftShader):
  - **English (`en-US`):** **`11/11`** passed (`NiroBoardComposeTest` `5/5`, `NiroBoardMainActivityComposeTest` `2/2`, `MathPaletteUiTest` `1/1`, `InputControlsUiTest` `1/1`, `StopButtonCenterTest` `1/1`, `NativeMathTest` `1/1`; `31.241s`).
  - **Indonesian (`id-ID`):** **`8/8`** passed (`NiroBoardComposeTest` `5/5`, `NiroBoardMainActivityComposeTest` `2/2`, `MathPaletteUiTest` `1/1`; `23.648s`).
- Physical **Xiaomi Watch 2 (`axolotlaxie`, API 34, `466×466 @ 320 dpi`, `armeabi-v7a`)** isolated `com.nirowear.iconpreview` visual check: captured and verified 466px bezel screenshots across `Alphabet` QWERTY, `Math` `123` keypad, and 2×4 Category Picker.
- Remaining real-hardware check tracked in `#152`: physical off-ADB pairing (BT linked to phone, Wi-Fi on Auto, wrist-down wake cycle).
