# NiroWear 0.5.2

`NiroWear 0.5.2` (`versionCode` `28`) delivers NiroBoard Enter/newline polish and Row 3 touch-target accuracy fixes, width-aware math wrapping & reader refinements, Unicode case-insensitive search, History/Provider robustness improvements, UI decomposition, updated Jetpack Compose / Wear Material 3 / Lifecycle dependencies, and tuned ART Baseline Profiles.

## Artifact identity

- **Package:** `com.nirowear`
- **Version:** `0.5.2` (`versionCode` `28`)
- **Pre-tag release build:** `app-release-unsigned.apk` (`4,899,197` bytes; `assets/dexopt/baseline.prof` `7,870` bytes, `baseline.profm` `1,083` bytes; `mapping.txt` `55,438,875` bytes; `allowBackup=false`, non-debuggable, `RENDER_TORTURE_FIXTURE.md` excluded)
- **Toolchain & runtime upgrades:** `compileSdk 37` (minor API level 1), Compose BOM `2026.12.00`, Wear Compose Material 3 `1.7.2`, Lifecycle `2.11.1`.

## What changed

### NiroBoard, Enter / Newline UX & UI Architecture
- Verified three explicit newline entry points: spacebar long-press (`↵` corner hint + teal `↵` preview popup with 18 dp vertical cancel), `?123`/`1/2` Row 3 `p_enter` button with localized `"New line"` content description, and Math page long-press `⇥` (when outside environments) alongside environment-aware `MathPaletteEditor.insertNewline` (`$x+y|$` exit to `$x+y$\n|` and `$a|b$` auto-promotion to `$$a\nb$$`).
- Fixed Row 3 touch stealing in `NiroBoardAlphabet.kt` by applying a grid-scoped `LocalViewConfiguration` (`minimumTouchTargetSize = DpSize.Zero`) so `⌫`, `Shift`, and `ABC` never capture taps targeting adjacent `p_enter`, `m`, `z`, or `p_lparen` keys.
- Normalized all 11 `alpha_math_*` IDs via `MathPalette.canonicalMruId` before persistence in `ProviderSettings`, moved rotary inline-math scrub updates to continuous gesture mode, tightened compact-watch (`<=219 dp`) Band 2 spacing and `minKeyHeight`, replaced linear preview search with `O(log N)` binary fit, and eliminated haptic double-triggers on secondary `combinedClickable` handlers.
- Decomposed large UI files into focused modules: `HistoryScreen.kt`, `ChatMenuItems.kt`, `NiroBoardAlphabet.kt`, `NiroBoardComponents.kt`, `NiroBoardDraftReview.kt`, `NiroBoardMetrics.kt`, and `NiroBoardTextHelpers.kt`.

### Reader, Math, Search & Providers
- Rendered user messages with `preserveSingleNewlines = true` in `ResponseParser.parse` and mapped `\r`/`\n` to `↵` in `NewlineGlyphTransformation` so single line breaks stay visible in both the composer and reader.
- Subtracted horizontal padding (`16.dp`) when computing `renderMaxWidthPx` in `MathContent.kt` so promoted wide inline formulas apply math-aware line breaking before horizontal panning; expanded `NativeMathRenderer` break points (`\not`, Unicode relations/operators, `*`, `/`, `^`, `_`), `isCachedMiss` short-circuits, `MathInspectDialog` 48 dp accessible chips + `systemGestureExclusion()`, table pipe handling inside math, shared `TableRowCard`, and `InlineContent.strikethrough` (with struck inline math).
- Added bounded NFC Unicode case-insensitive search (`SearchQuery` + `ChatDatabase`), fixing Hangul leading Jamo (`0x1100..0x115F`) cluster boundaries, SQLite ASCII pre-filter handling for `i`/`k`/`s` case-folds (`Kelvin`, `ſtreet`), and `OperationCanceledException` propagation.
- Added `ChatState.failedDeleteId`, prevented synthetic `"You: "`/`"Answer: "` prefixes from matching search highlights in `HistoryScreen`, handled `CREDENTIAL_REENTRY` cleanly in `PairingServer`, stopped pairing on `ON_STOP`, and added OpenAI Responses terminal refusal/reasoning summary frame handling in `ProviderHttp`.
- Moved streaming dot and `WatchScrollIndicator` animations to draw/graphicsLayer phases, deferred `jumpToReaderBlock`, loaded debug fixtures off the main thread, cached 64 `CodeSyntaxHighlighter` outputs, and separated startup (`HSPL`) vs post-startup (`HPL`) rules in `baseline-prof.txt`.

## Verified for this cut

- **Style, Lint & Pairing JS:** `:app:ktlintCheck` (`0` violations); `:app:lintDebug` (`No issues found.`); `PairingServer.kt` embedded JS syntax valid via Node (`17,563` chars).
- **Locale parity:** EN (`values/`) and Indonesian (`values-in/`) matched at `479 / 479` `<string>` entries plus `renderer_strings.xml` (`15` `<string>` + `4` `<plurals>` each).
- **JVM suite (`:app:testDebugUnitTest --rerun-tasks`):** `448` tests across `62` suites (`447` passed, `0` failed, `0` errors, `1` opt-in skipped `LiveProviderSmokeTest`).
- **Emulator (`nirowear-a`, API 34 `sdk_gwear_x86_64`, `466×466 @ 320 dpi`, SwiftShader):**
  - **Batch 1 (NiroBoard + Reader Navigation):** `28 / 28` (`NiroBoardComposeTest` `21/21`, `ReaderNavigationTest` `7/7`; `566.576s`).
  - **Batch 2 (Chat, Input, History, Unicode Search, Pairing, Providers):** `22 / 22` (`415.288s`).
  - **Batch 3 (All 14 Renderer & NativeMath suites):** `21 / 21` (`58.046s`).
  - **Total instrumented:** `71 / 71` passed.
