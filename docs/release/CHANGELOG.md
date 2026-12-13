# Changelog

Notable changes to NiroWear. Versions follow the published APK releases at
[NiroWear releases](https://github.com/michaelxdips/NiroWear/releases).

## 0.5.3 — 2026-12-13

- Signed release artifact (`app-release.apk`, `versionCode 29`, `4,960,781 B`, SHA-256 `C7465C5538CBEE69E80A3878F370DE0C760590F6A67FD76437BA41A06ABDFFB0`, `CN=NiroWear Release`, `2026-12-13T14:23:33Z`, [release run `49120493728`](https://github.com/michaelxdips/NiroWear/actions/runs/49120493728), [v0.5.3 release](https://github.com/michaelxdips/NiroWear/releases/tag/v0.5.3), [RELEASE_NOTES_0.5.3.md](RELEASE_NOTES_0.5.3.md); PR [`#174`](https://github.com/michaelxdips/NiroWear/pull/174) CI run [`49119580032`](https://github.com/michaelxdips/NiroWear/actions/runs/49119580032)). Verified on physical Xiaomi Watch 2 (`axolotlaxie`, API 34, `466×466 @ 320 dpi`): in-place `v0.5.2 -> v0.5.3` upgrade preserved conversations & Keystore-bound API keys, **`0 FATAL` / `0 SQLiteException` / `0 ANR` / `0 ChatReader` JIT `exceeds`**, `versionCode 29`, non-`DEBUGGABLE`, cert `107c07d8`, cold starts `974 / 793 / 706 ms` (median **`793 ms`**, `WaitTime` median **`805 ms`**), warm `HOT` median **`95 ms`** (`123 / 89 / 95 ms`), idle **PSS `29,082 KB`** (`RSS 110,612 KB`, `SwapPss 324 KB`), launch-window `gfxinfo` `21` frames (`P50 32 ms`, `P90 125 ms`, `P95 400 ms`, `P99 450 ms`), `Thermal Status: 0`.
- **Runtime, Compose 2026.12 migration & JIT headroom (`MainActivity`, `HistoryScreen`, `ProviderScreen`, `ChatViewModel`):** Extracted `ChatComposerScreen` & `ChatReaderContent` out of `ChatReader` (clearing the `16,758`-instruction ART JIT limit), migrated all 4 `BasicTextField` sites to `BasicTextField(TextFieldState)` / `OutputTransformation` (`NewlineGlyphOutputTransformation`) & non-saveable `BasicSecureTextField` (**0** Kotlin compiler warnings across main/test/androidTest), guarded `ChatViewModel.generate()` against deleting conversations and cancelled active `generation` in `deleteConversation()` (`ChatViewModelDeleteRaceTest`), moved `pairingAcceptJob` assignment to Main, and fixed empty-chat padding, `onCycleTextSize` notice, `menu_notice` liveRegion, and `ReaderList.buildReaderOutline` prefix bound.
- **Math insets, NiroBoard edge cases, TalkBack, API 34+ test guards & notices (`DocumentBlock`, `MathPalette`, `MathContent`, `NiroBoardDraftReview`, `THIRD_PARTY_NOTICES`, `ci.yml`, `release.yml`):** Subtracted nested container insets in `DocumentBlock` (`ListEntry`, `Quote`, `TableRowCard`), raised `CompactLinkChips` height (`>= 36.dp`) + `Role.Button`, moved `\n` before `span.outerStart` at `MathPaletteEditor.insertNewline` `span.innerStart`, fixed TalkBack duplicate announcements, purged ~480 unused `NiroBoard*` imports, fixed all 51 `UiAutomation.clearCache()` guards (`SDK_INT >= 34`), fixed `ComposerImeCommitTest` SSE JSON, documented Play Services transitive SDKs, updated `docs/licenses/verify.py`, added `ChatDatabaseMigrationTest` & `NativeMathTest` to CI `SMOKE`, and synced docs (`452` JVM tests / `63` suites; `77/77` API 34 emulator tests).

## 0.5.2 — 2026-12-13

- Signed release artifact (`app-release.apk`, `versionCode 28`, `4,911,481 B`, SHA-256 `28E1A856DE1DB13D8DBDE8D3BD851F1ECD07E94CD60D81386A299397CD4B7A4D`, `CN=NiroWear Release`, `2026-12-13T12:26:41Z`, [release run `49108698850`](https://github.com/michaelxdips/NiroWear/actions/runs/49108698850), [RELEASE_NOTES_0.5.2.md](RELEASE_NOTES_0.5.2.md)). Verified post-cut on physical Xiaomi Watch 2 (`axolotlaxie`, API 34, `466×466 @ 320 dpi`): in-place `v0.4.2 -> v0.5.2` upgrade **`0 FATAL` / `0 SQLiteException`**, `versionCode 28`, non-`DEBUGGABLE`, same signing cert `107c07d8`, removed isolated `com.nirowear.iconpreview`, cold starts `1158 / 677 / 738 ms` (median **`738 ms`**, `WaitTime` median **`745 ms`**), warm `HOT` median **`95 ms`** (`95 / 111 / 89 ms`), idle **PSS `35,026 KB`** (`RSS 121,876 KB`, `SwapPss 352 KB`), launch-window `gfxinfo` `23` frames (`P50 25 ms`, `P90 105 ms`), `Thermal Status: 0`. Also added `preserveSingleNewlines = true` in `DraftReviewOverlay` (`#172`).
- **NiroBoard Enter UX, touch precision & UI decomposition (`NiroBoardAlphabet`, `NiroBoardComponents`, `MathPalette`, `HistoryScreen`, `ChatMenuItems`):** Fixed Row 3 `minimumTouchTargetSize = 48.dp` hit-stealing in `NiroBoardAlphabet` (`gridViewConfig` with `DpSize.Zero`) so `⌫` / `Shift` / `ABC` no longer intercept taps on `p_enter`, `m`, `z`, or `p_lparen`; verified Enter/newline across Spacebar long-press, `?123` `p_enter`, and Math `⇥` + `MathPaletteEditor.insertNewline`; canonicalized `alpha_math_*` MRU IDs; split `MainActivity` & `MathPaletteScreen` into focused modules and upgraded Compose BOM `2026.12.00` / Wear Material 3 `1.7.2` / Lifecycle `2.11.1` / `compileSdk 37.1`.
- **Reader, math wrapping, search & performance (`MathContent`, `NativeMathRenderer`, `ResponseParser`, `DocumentBlock`, `SearchQuery`, `MainActivity`, `baseline-prof.txt`):** Rendered single user-message newlines (`preserveSingleNewlines`), subtracted `16.dp` horizontal padding in `MathContentInner` so promoted wide inline formulas apply math-aware line breaking before horizontal pan, fixed Hangul Jamo & `i`/`k`/`s` Unicode case-fold SQLite pre-filtering (`UnicodeSearchTest`), moved streaming indicators/scrollbars to draw/graphicsLayer phases, cached 64 syntax highlights, and added `UnicodeSearchTest` to CI `SMOKE`.

## 0.5.1 — 2026-12-09

- **NiroBoard & drafting:** Atomic `backspaceSmartPair`, expanded LaTeX shorthands + trailing-space exit, 2-finger rollover fix, `<=219dp` Band 2 compaction, rotary crown autocomplete & Alphabet caret scrub, Band 1 `niroboard_voice`, Alphabet math preview pill, `editTruncateCount` warning, unique `macro_chip_${entry.id}` tags, `opticalYOffsetDp`, swipe-left `⌫` word delete, matching-delimiter highlight, `insertCodeFence`, and `DraftReviewOverlay` SOURCE scroll-to-caret / syntax tinting / live preview.
- **Reader & math:** `MathLineBreaker` + quantized `maxWidthPx` cache, Tap-to-Inspect zoom (`80%`/`100%`/`125%`) + 2D pan, zero-dependency `CodeSyntaxHighlighter`, shared `codeScrollStates` + `0.dp` inter-chunk spacing + horizontal scroll indicator, table `\|`/pipe/`MAX_INLINE_MATH_SCAN`/`Row i/N`, `~~strikethrough~~` & task lists, safe rotary channel teardown (`receiveCatching`), Menu `"Jump to…"` (Top / Turns / H1–H3), and `NativeMathRenderer` macro normalizer & Unicode/guard fixes.
- **Chat, Voice & History:** `VoiceLanguagePref` (`AUTO`/`ENGLISH`/`INDONESIAN`/`SYSTEM`), working/stopping/retry footer refinements, guarded `BackHandler` (`!chatState.unsaved`), Room v4 `pinned` + `MIGRATION_3_4`, Rename/Pin conversation actions, title+content search highlighting + snippets + block jump, and `DELETE_FAILED` surfacing.
- **Providers & pairing:** OpenAI Responses `response.*.done`/`incomplete` large-frame support, `OpenAiCompatibleProvider` role alternation / reasoning / `tool_calls` / `402`/`408`, `AnthropicProvider` `max_tokens` cache + `8192` fallback, `GeminiProvider` transient error mapping, model discovery cache + MRU (`6`) + form filter, `PairingPreset.hasSavedKey`, `POST /validate`, `keepScreenOn`, and release `versionCode 27`.

## 0.5.0 — 2026-12-09

- **Smart typing, touch physics & dial adaptability (`MathPaletteScreen`, `NiroBoardController`, `MathPalette`):**
  - Added container-level `AlphabetGridTouchArbiter` across QWERTY & `?123` grids (zero dead gaps, `-2.dp` vertical thumb bias, `12.dp` horizontal edge absorption, slide-to-correct preview popup, `18.dp` vertical cancel, `360 ms` stationary secondary trigger), `ScrubbableSpacebarKey` horizontal caret scrubbing + `420 ms` newline hold `↵`, `RepeatableUtilityKey` `20.dp` slop + deferred mid-hold page lock + `arrowRepeatStep` word-jump acceleration, and `NiroBoardHaptics`.
  - Added double-tap Shift → Caps Lock, empty-draft shift reset, `?123` Space auto-return, `insertSmartPunctuation` space-sliding, `insertSmartPair` / `backspaceSmartPair` for `()[]{}""`, `180×180 dp` ultra-compact metrics (`minKeyHeight = 22`), unified `KeyPreviewPopupOverlay` compact threshold, `rawFontScale` handling under `KeycapDensity`, and `down.isConsumed` fling-stop guarding.
- **STEM workflows, MRU & complete JLaTeXMath 0.2.0 catalog (`MathPalette`, `ProviderSettings`, `MathPaletteScreen`):**
  - Added `LatexMacroIndex` Band 2 `\macro` autocomplete strip (`0 dp` extra height), Hold `$/TeX` (`\` inside math switching straight to Alphabet from Math, `$$$$` outside), reversible ASCII-to-LaTeX math shorthands (`->`, `=>`, `<=`, `>=`, `!=`, `+-`, `-+`, `~=`, `<<`, `>>`, `...`) with `MathUndoStack` v2 word grouping (`maxDepth = 40`), 2-step shorthand undo, and long-press `↶` → Redo.
  - Added `[&]` / `[↵]` (and Hold `⇥`) Band 2 matrix/cases/aligned chips, automatic inline-to-display `$$...$$` newline promotion in environments, persisted `mathMruIds` (`ProviderSettings`) + Row 3 Category Picker MRU 5-chip strip (`MathMruCatalog`), and new JLaTeXMath-verified Greek, operator, relation, set/logic, arrow, delimiter/matrix (`bmatrix`, `vmatrix`, `‖x‖`, `⟨x⟩`, `⌊x⌋`, `⌈x⌉`, `\sqrt[]{}`, `\text{}`), CS/linear-algebra (`ℂ`, `ℚ`, `𝔼`, `ℙ`, `𝒪`, `det`, `tr`, `gcd`, `mod`), inverse trig secondaries, `` ` ``, ```` ``` ````, `↵`, `KEYPAD $ -> \$`, `cases &`, and `sec_var_i/j/k/q/z`.
- **Draft Review, Composer lifecycle & parser hardening (`MainActivity`, `MathSpanScanner`, `MathPaletteEditor`):**
  - Added `DraftReviewOverlay` `PREVIEW ↔ SOURCE` toggle, `1:1` `drawWithContent` caret, tap-to-move-caret, double-tap-to-edit, `[⇤]`/`[⇥]` navigation, `2500 ms` 2-tap `Clear?` confirmation, `TextMeasurer` pixel-windowed `DraftPreviewBox` (CJK/emoji safe + teal `↵`), `\n -> ↵` `VisualTransformation` (`singleLine = true` preserved), and `110 ms` `AnimatedContent` exit latching (`ComposerExitSnapshot` / `ComposerSessionTracker`).
  - Fixed 5 `MathSpanScanner` bugs (single-`$` `trailingSpaceOk` vs `validCloseFollower`, editing leading space `$ |$`, `inTableRow` refresh after multiline backticks/math, table-row `$$...$$` / `\[...\]` scan caps & `activeEmpty`, blockquote `>` fence stripping) plus `FENCED_MATH`, `$\$$`/`\\(\\)`/`$$$$`/`\sinz`, two-stage `⇥` exit across `\sqrt[]{}` & `\right\|`, and `BreakIterator` grapheme/surrogate safety.
- **Notices, baseline profile & verification (`versionCode 26` / `versionName 0.5.0`):**
  - Expanded `baseline-prof.txt` (`MathPalette`, `MathUndoStack`, `LatexMacroIndex`, `MathMruCatalog`).
  - Host: `:app:ktlintCheck` `0`, `:app:lintDebug` `0` errors / `0` source warnings (`GradleDependency:5`), EN/`in-ID` parity `451` / `451`, `:app:testDebugUnitTest --rerun-tasks` `427` tests / `61` suites (`426` passed, `1` skipped `LiveProviderSmokeTest.streamsFromConfiguredEndpoint`, `0` failures), `app-release-unsigned.apk` `4,619,665 B` (`baseline.prof = 8,565 B`, `baseline.profm = 1,043 B`, `mapping.txt = 49,361,488 B`, `RENDER_TORTURE_FIXTURE.md` absent).
  - Disposable API 34 `466×466` Wear OS emulator (`nirowear-a`): post-final-edit NiroBoard/JLaTeXMath `22/22` (`en-US`, `50.452s`) + `id-ID` `MathPaletteUiTest` `1/1` (`14.006s`), full `androidTest` suite (`HostDrivenGate` excluded, immediately prior to final `paneTitle` tweak) `110/110` (`1,334.431s`), R8 smoke `COLD 797 ms` + 7-screen bezel visual verification with `0` `AndroidRuntime:E`.

## 0.4.2 — 2026-12-06

- **Math rendering pipeline overhaul (`NativeMathRenderer`, `NativeMathGuard`, `MathSpanScanner`, `ResponseParser`, `DocumentBlock`, `MathContent`):**
  - Promoted ```` ```math ```` / ```` ```katex ```` and qualified pure-math ```` ```latex ```` / ```` ```tex ```` fences (`extractPromotableFenceMath`) and added bare `\begin{env}...\end{env}` display math support synced between `ResponseParser` and `MathSpanScanner`.
  - Fixed `$...$` vs currency disambiguation (`isCurrencyOpenSpan`), `isTableRow` delimiter awareness, `stripQuoteContinuation`, list/quote math carry, and `$$$` parity.
  - Hardened `NativeMathRenderer`: `withContext(NonCancellable)` mutex lock, `Outcome.TransientError` + 1 timeout retry, raised cache/bitmap/timeout budgets, inset-aware 2-step shrink retry, `\DeclareMathOperator` guard, and expanded JLaTeXMath Unicode/environment/`\text{...}` normalization.
  - Batched paragraph inline math via `rememberMathList` in `DocumentBlock` and added `end = 6.dp` horizontal `MathCanvas` padding + RTL pan stability.
- **Composer, History, & Watch UX reliability (`MainActivity`, `ChatViewModel`, `ChatDatabase`):**
  - Restored standard Wear OS swipe-to-dismiss (`Theme.DeviceDefault.NoActionBar`), extended `FLAG_KEEP_SCREEN_ON` across active composing, guarded `ON_PAUSE` dirty-draft saves against unmodified drafts and `isFinishing`, added `Voice` failure notices, bounded SQLite `searchMessages` queries with `CancellationSignal`, added `deletingIds` + transactional `editAndAdmit`/`retryAndAdmit`, preserved `@Insert` `ABORT` rollback on `insertOpenAiPhases`, and polished NiroBoard key centering (`←`/`→`/`⇥`), uniform `12.sp` `FUNCTIONS` sizing, badge insets, and `?123` label across EN/ID.
- **Notices, baseline profile & verification (`versionCode 25` / `versionName 0.4.2`):**
  - Updated `THIRD_PARTY_NOTICES.md` (`autolink-java 0.12.0`, `Kotlin 2.4.10`) and `ANDROIDX-NATIVE-NOTICES.txt` (`AndroidX DataStore 1.3.0`); expanded `baseline-prof.txt` preloads for NiroBoard, Room DAO, and JLaTeXMath math classes.
  - Host: `:app:ktlintCheck` `0`, `:app:testDebugUnitTest --rerun-tasks` `411` tests / `61` suites (`410` passed, `1` skipped `LiveProviderSmokeTest.streamsFromConfiguredEndpoint`, `0` failures), `:app:lintDebug` `0` errors / `0` source warnings (`5` `GradleDependency`), `app-release-unsigned.apk` `4,484,137 B` (`baseline.prof = 8,514 B`, `baseline.profm = 1,037 B`, `mapping.txt = 46,843,687 B`, `RENDER_TORTURE_FIXTURE.md` absent).
  - Disposable API 34 `466×466` Wear OS emulator: Batch 3 fixes re-verify `25/25` (`49.288s`), Math/RTL re-verify `4/4` (`5.367s`), Indonesian host-driven `2/2` (`34.564s`), and R8 release smoke test `COLD 1390 ms` with `0` `AndroidRuntime:E` crashes; isolated physical Xiaomi Watch 2 (`axolotlaxie`) `com.nirowear.iconpreview` torture pass (`Full fixture` 25+10 swipes, `Math`, `Unicode`, NiroBoard burst + `400`-event `monkey` exit `0`, `2,137` frames, `7.77%` jank, `P50 13 ms`, `P90 28 ms`, `0` slow bitmap uploads, `TOTAL PSS 94,276 KB`, `0 FATAL`) + NiroBoard polish check (`Math 123` & `Func`).

## 0.4.1 — 2026-12-05

- **NiroBoard dual-page QWERTY + Math composer (`NiroBoardController`, `MathPalette`, `MathPaletteScreen`, `MainActivity`, `ChatViewModel`):**
  - Redesigned the opt-in composer input into a 2-page watch keyboard with a Gboard-order QWERTY home page (context auto-cap, explicit Shift override, Caps Lock, long-press secondary numbers/punctuation, Space, Undo, `←`/`→`/`⌫`, `Σ` Math toggle) and the 8-category Math keyboard (`KEYPAD` including `x`/`y`/`n`/`k`/`[`/`]`/`{`/`}`/`=`/`<`/`>`, `GREEK`, `OPERATORS`, `RELATIONS`, `SETS`, `ARROWS`, `STRUCTURES`, `FUNCTIONS`), automatic smart page switching with manual `ABC` pause, flicker-free scaled Band 2 preview, dynamic font-scale-aware windowed draft preview, in-place Band 1 error notices, `BackHandler` category picker, atomic escaped-symbol backspacing, synchronized `ChatViewModel` `draftMutex` + `turnSeq` edit failure recovery, and updated `"Ask Niro"` / `"Tanya Niro"` composer heading.
- **Shared math span scanner & parser/renderer hardening (`MathSpanScanner`, `ResponseParser`, `NativeMathRenderer`):**
  - Extracted shared `MathSpanScanner` (`ResponseParser` + `MathPalette`) handling `MAX_INLINE_MATH_SCAN`, matched CommonMark backtick spans, fenced/4-space code blocks, table rows, adjacent/blank display math, CRLF line endings, and literal `!allowIncompleteDisplayMath` unclosed display replay without dropping markers or creating indented code blocks.
  - Separated `NativeMathRenderer.Outcome` (`Hit`, `Failed`, `TimedOut`) so transient timeouts are not cached as permanent misses and added `12 px` fixed-padding headroom for `MIN_SCALE` scaling alongside a dedicated preview cache.
- **Reader `Stop` button alignment (`MainActivity`, `StopButtonCenterTest`, `ci.yml`):**
  - Centered the streaming `Stop` pill label horizontally and vertically via a `Box(contentAlignment = Alignment.Center)` pill with `min 72 × 48 dp` (fixing Wear Material 3 `Button`'s start-aligned `RowScope` offset introduced when removing `fillMaxWidth`), guarded `StopButtonCenterTest` `clearCache()` behind `SDK_INT >= 34`, and added `StopButtonCenterTest` to the CI `SMOKE` gate.
- **Multi-watch screen & font-scale adaptivity (`MathPaletteScreen`, `ProviderScreen`, `WatchMetricsTest`):**
  - Added `computeMathPaletteMetrics` and `computeAlphabetBoardMetrics` so `MathPaletteScreen` dynamically computes circular chord insets (`chordWidthDp`), compact band/key heights, and chord-constrained action rows (preserving the edit-mode spacebar in EN/ID) across `384–480 px` round and square Wear OS watches.
  - Updated `ProviderScreen` `Add provider` grid to fall back to 1 column on compact dials (`compactChrome`) when accessibility `fontScale >= 1.3f`.
- **Test, CI & verification (`versionCode 24` / `versionName 0.4.1`):**
  - Added JVM suites (`MathSpanAgreementTest`, `NiroBoardControllerTest`, `NativeMathRendererTest`), `NiroBoardComposeTest` + `NiroBoardMainActivityComposeTest` (added to `.github/workflows/ci.yml` `SMOKE` gate), and `MathPaletteUiTest` / `ModelSwitcherUiTest` coverage.
  - Host: `:app:ktlintCheck` `0`, `:app:testDebugUnitTest` `399` tests / `61` suites (`398` passed, `1` skipped `LiveProviderSmokeTest`, `0` failures), `:app:lintDebug` `0` errors / `0` source warnings (`5` `GradleDependency`), EN/`in-ID` parity `347` + `11` + `3` = `361` entries, `app-release-unsigned.apk` `4,418,083 B` (`baseline.prof = 8,312 B`, `baseline.profm = 998 B`, `RENDER_TORTURE_FIXTURE.md` absent, `ui-test-manifest` absent).
  - Disposable API 34 `466×466` Wear OS emulator: English `11/11` (`31.241s`), Indonesian `8/8` (`23.648s`). Isolated physical Xiaomi Watch 2 (`axolotlaxie`) `com.nirowear.iconpreview` visual check verified 466px bezel screenshots (`Alphabet`, `Math 123`, 2×4 Category Picker).

## 0.4.0 — 2026-12-02

- **Hybrid Math Keyboard & 466×466 round-bezel UX (`MathPalette`, `MathPaletteScreen`, `MainActivity`):**
  - Context-aware hybrid insertion: inserts Unicode outside `$...$` (`α`, `π`, `≤`, `∞`, `∈`, `→`, `ℝ`, `sin(`) and JLaTeXMath LaTeX inside math with trailing-command smart spacing, selection wrapping, single-line structure templates, `\left|\right|` / matrix / `cases` / `aligned` caret & `⇥` slot navigation (`{}`, `&`, `\\`, `\right|`, `$`), and fixed empty `$$` caret scanning.
  - Redesigned `MathPaletteScreen` for the round watch dial: `[Sym/TeX]` delimiter pill, ellipsis-budgeted windowed draft preview (`maxChars = 9`) keeping `|` visible, clipped `30.dp` `MathCanvas` live preview, chord-safe `‹ [category ▾] ›` stepper + 2×4 category picker grid (zero bezel cut-off or half-sliced rows), pill utility bar (`←`, `→`, `⇥`, `⌫`, reactive `↶`), centered `ABC`/`Send`, and circular `Σ` trigger in Composer.
- **Unified Model Switcher & Providers UI (`ProviderScreen`, `MainActivity`):**
  - Consolidated model switching into one `Switch model` action in Menu and at the top of `Providers` (`Edit / replace key` right below it, active profile sorted first, compact 2×2 `Add provider` grid); replaced edge-clipped horizontal chips in `Select model` with an inline vertical provider switcher (`<Provider> · Change`), auto-discovery, manual override, and `14.dp` filter input.
- **Direct 1-step LAN pairing & Wear Wi-Fi selection (`LanAddress`, `PairingWifiSession`, `PairingServer`, `ProviderScreen`):**
  - Excluded `ifb*`, `sit*`, `gre*`, `veth*`, and `/32` host-only prefixes; fixed `Network` equality (`==` vs `===`) and `isLost` teardown guards; removed the blocking 6-digit SAS code gate while preserving ECDH P-256 + HKDF-SHA256 + AES-256-GCM + capability AAD, `FLAG_KEEP_SCREEN_ON`, and updated `"Tap Advanced → Proceed in browser"` guidance; fixed `Validate`/`Fetch`/`Save`/`Delete` job races.
- **Provider, Streaming & Renderer hardening (`ProviderHttp`, `OpenAi*`, `GeminiProvider`, `AnthropicProvider`, `NativeMathRenderer`, `ResponseParser`, `ChatViewModel`):**
  - Raised model-list cap to `8 MiB` (`OpenRouter` catalogs), added `JsonArray`/`models` shapes, tolerated `choices: null` / empty `function_call: {}` / trimmed `[DONE]`, emitted `Working` on non-`text_delta` chunks in Anthropic active text blocks, made `NativeMathRenderer.layoutBounded()` non-blocking, added mid-line `\[...\]` display math support, and hardened streaming `Stop`/scroll/edit state guards.
- **Verification & Watch 2 QA (`versionCode 23` / `versionName 0.4.0`):**
  - Host: `:app:ktlintCheck` `0`, `:app:testDebugUnitTest` `388` tests / `58` suites (`387` passed, `1` skipped `LiveProviderSmokeTest`, `0` failures), `:app:lintDebug` `0` errors / `0` source warnings (`4` `GradleDependency`), EN/`in-ID` parity `297` + `11` + `3` = `311` entries, `app-release-unsigned.apk` `4,330,291 B` (`baseline.prof = 8,174 B`, `RENDER_TORTURE_FIXTURE.md` absent).
  - Watch 2 (`axolotlaxie`, API 34): isolated `com.nirowear.iconpreview` QA (then uninstalled) verified direct 1-step LAN HTTPS pairing (`wlan0` `192.168.8.18`), 466px bezel-masked visual QA (`menu`, `composer`, `math-123`, `math-catpicker`, `math-greek`, `math-tex`, `renderlab-math`), `Providers`/`Select model` bounds checks, `RenderLab Math` `PSS 91,239 KB`, `Thermal Status: 0`, `0 FATAL` in `logcat`. Signed APK cut via `.github/workflows/release.yml` (`app-release.apk` **`4,342,571 B`**, SHA-256 `292C1FEFF708C150BE182F36A487A79C759569D7CF49AD4C5DD573509582A574`, `2026-12-02T15:53:09Z`), then installed in place over signed `v0.3.6` on Watch 2 (`versionCode 23`, `LaunchState: COLD`, `TotalTime: 1068 ms`, `WaitTime: 1076 ms`, `0 FATAL`).

## 0.3.6 — 2026-11-28

- **Idle memory & draw-phase scroll performance (`WatchMetrics`, `MainActivity`, `ProviderScreen`, `baseline-prof.txt`):**
  - Replaced Wear Material 3 `ScrollIndicator` allocations across Reader, History, and Providers with a draw-phase `WatchScrollIndicator` (`computeScrollThumb`) that fades in only while scrolling (`750 ms` idle fade-out, round bezel arc and rectangular edge bar, zero idle frames or offscreen layers).
  - Hoisted `TopScrimBrush` / `BottomScrimBrush` in `MainActivity`, removed the redundant turn-heading cast warning (`0` Kotlin compiler warnings across `app/src`), and expanded `baseline-prof.txt` (`assets/dexopt/baseline.prof = 8,022 B`).
- **Wear-native animations & micro-interactions (`MainActivity`, `DocumentBlock`):**
  - Added smooth `AnimatedContent` screen transitions (`fadeIn`/`scaleIn` `150 ms`, `fadeOut`/`scaleOut` `110 ms`) across Reader, Providers, History, and Composer/Edit screens, `AnimatedVisibility` on `Latest`, inline `Copy answer` / `Copy` -> `Copied ✓` morphing (`1800 ms`), and a compact live local-clock caption on empty Home.
- **Repaired & realigned two-step Delete buttons (`MainActivity`, `ProviderScreen`):**
  - Rebuilt `HistoryScreen` deletion with centered `40.dp`-minimum rounded pills inside `AnimatedContent` + `FlowRow` (`Delete` -> `Tap again to delete` + `Cancel`, `5s` auto-disarm) wrapping cleanly at `384×384`, and centered + error-tinted `Delete` with `5s` auto-disarm in `ProviderScreen`.
  - Bumped `versionCode` to `22` / `versionName` to `0.3.6`; EN/`in-ID` parity at `160` + `11` = `171` entries.
- **Verification & physical Xiaomi Watch 2 telemetry (`v0.3.6`, `4,181,675 B`, SHA-256 `1b5206448984bb8d85f45f5ad61bd7637b6eeb6923439b22cfae0b1409849f78`):**
  - Host: `:app:ktlintCheck` `0`, `:app:testDebugUnitTest` `353` tests / `53` suites (`352` passed, `1` skipped `LiveProviderSmokeTest`, `0` failures), `:app:lintDebug` `0` errors / `0` source warnings (`7` dependency advisories); PR `#108` CI `jvm` (`6m23s`) + `instrumented` (`5m8s`) green; multi-size `384×384` / `466×466` / `360×402` emulator QA passed.
  - Watch 2 in-place upgrade over signed `v0.3.5`: `0 FATAL`, `versionCode 22`, non-`DEBUGGABLE`, `nfc_has_nirowear=False`; cold start median `564 ms` (`WaitTime` `577 ms`), warm `HOT` median `78 ms` (`WaitTime` `82 ms`); idle Home `PSS 38,493 KB` (`RSS 120,752 KB`, `SwapPss 375 KB`), post-Providers `PSS 51,852 KB`; Providers 18-swipe `gfxinfo` `494` frames, `2` janky (`0.40%`, legacy `0.00%`, `P50 5 ms`, `P90/P95/P99 14 ms`); `Thermal Status: 0`.

## 0.3.5 — 2026-11-28

- Signed release artifact (`app-release.apk`, `versionCode 21`, `4,148,043 B`, SHA-256 `c5ea10db79208050fa0694f25eb2ed6ea42900877c8c63aeab1f4ca007d6c254`, `CN=NiroWear Release`, `2026-11-28T10:07:31Z`, [RELEASE_NOTES_0.3.5.md](RELEASE_NOTES_0.3.5.md)). Verified post-cut on physical Xiaomi Watch 2 (`axolotlaxie`, API 34, `armeabi-v7a`): in-place `v0.3.4 -> v0.3.5` upgrade **`0 FATAL`**, `versionCode 21`, non-`DEBUGGABLE`, `dumpsys nfc` clean (`nfc_has_nirowear=False`), Menu dump confirms `Providers / model`, `History`, `New chat`, `Text size`, zero RenderLab items, cold start median **593 ms** (`598, 522, 535, 593, 606 ms`, `WaitTime` median **599 ms**), warm `HOT` median **65 ms** (`77, 79, 61, 63, 65 ms`, `WaitTime` median **71 ms**), **PSS 40,175 KB** (`RSS 125,224 KB`, `SwapPss 337 KB`), Providers 18-swipe `gfxinfo` **665 frames, 1 janky (0.15%)** (`P50 13 ms`, `P90 14 ms`, `P95 14 ms`, `P99 14 ms`), `Thermal Status: 0`, battery `level 71`, `temperature 319`. Closes `#27` and `#28`.
- **Full-dial multi-watch adaptive layout (`WatchMetrics`, `MainActivity`, `ProviderScreen`):** Add circular chord math (`384–480 px` round dials) and non-round square Wear OS fallbacks, full-bleed `LazyColumn` with soft top/bottom black fade scrims over always-visible compact controls, gentle `roundEdgeTaper` on short edge rows, exact 2- vs 3-icon footer chord clearances, and curved Wear Material 3 `ScrollIndicator` on Reader, History, and Providers.
- **Redesigned phone pairing web app (`PairingServer.PAIRING_PAGE`):** Upgrade `PAIRING_PAGE` to a self-contained dark teal card UI with inline SVG Thread emblem, live `"Local Wi-Fi · ECDH P-256"` status pill, 4 provider quick-select chips synced with `#type`, API key Show/Hide + 1-tap clipboard Paste, collapsible Security & self-signed certificate disclosure preserving every notice, animated `Fetch models` spinner, and color-coded status banners (verified end-to-end with Node v26 WebCrypto ECDH/AES-GCM simulation).
- **High-MVP wrist usability & visual polish (`MainActivity`, `DocumentBlock`, `ProviderSettings`, `ChatViewModel`):** Keep screen awake (`FLAG_KEEP_SCREEN_ON`) while generating; add persisted **Text size** (`Compact` `0.88x` / `Standard` `1.0x` / `Large` `1.15x`) and Quick Provider Switcher chips in Menu; add two-tap `HistoryScreen` deletion (`deleteConversation`) + empty state + relative timestamps + active badge; add `Copy answer` beside `Retry` and `Copy` buttons on fenced code block headers; apply NiroWear OLED teal palette, turn dividers, pulsing `"Thinking…"`, rounded Composer card, thumb-first Watch Pairing order, subtle haptic feedback, and 1:1 EN/`in-ID` parity (`158` + `11` entries). (`352` JVM tests across `53` suites: `351` passed, `1` skipped `LiveProviderSmokeTest`, `0` failures; `ktlintCheck` `0`; `lintDebug` `0` errors / `0` source warnings; PR `#106` CI `jvm` + `instrumented` `10/10` green.)

## 0.3.4 — 2026-11-28

- Signed release artifact (`app-release.apk`, `versionCode 20`, `4,076,023 B`, SHA-256 `e1611d40b3972629b4c514855ba1e6b0bf1bf1ff5c7239e546da4b2e6d881d9c`, `CN=NiroWear Release`, [RELEASE_NOTES_0.3.4.md](RELEASE_NOTES_0.3.4.md)). Verified post-cut on physical Xiaomi Watch 2 (`axolotlaxie`, API 34, `armeabi-v7a`): in-place `v0.3.3 -> v0.3.4` upgrade **`0 FATAL`**, `versionCode 20`, non-`DEBUGGABLE`, `dumpsys nfc` clean (`nfc_has_nirowear=False`), 3-item Menu verified, cold start median **520 ms** (`554, 520, 492, 505, 611 ms`, `WaitTime` median **526 ms**), warm `HOT` median **64 ms** (`64, 82, 62, 63, 86 ms`, `WaitTime` median **68 ms**), **PSS 26,134 KB** (`RSS 107,016 KB`, `SwapPss 375 KB`), Providers 18-swipe `gfxinfo` **216 frames, 0 janky (0.00%)** (`P50 5 ms`, `P90 5 ms`, `P95 6 ms`, `P99 8 ms`), `Thermal Status: 0`, battery `level 82`, `temperature 326`.
- **Streaming Markdown / LaTeX parser parity (`ResponseParser`):** Keep `listContentIndent`/`listIndent` frozen inside code fences in `parse()` and `scanTableOverflow()` so nested lists inside YAML/code fences never swallow display math; align `findSafePrefixCut()` with `parse()` across table `$$`, indented code `$$`, depth-2 list `\[...\]`, mid-line `$$...$$` before fences/Type 1–5 HTML blocks (`INCREMENTAL_HTML_BLOCK`), blank lines inside lists before indented fences, and multi-line link definitions (`containsReferenceDef`).
- **Chat streaming, edit/retry & storage reliability (`ChatViewModel`, `ChatDatabase`, `ProviderSettings`, `SecretStore`):** Add `advanceLiveContent()`, scope `isLivePersisted()` by `conversationId`, prevent finalized overlays from resurrecting deleted rows, and eliminate `retrySaving()` stale `STREAMING` flashes; add indexed `firstUserMessageId` / `lastUserMessageId` / `tryEdit` queries; reuse `store.edit` output in `ProviderSettings.delete()`; delegate `SecretStore.read()` directly to `AtomicFile.readFully()` for `.bak` recovery.
- **Pairing, certificate, HTTP & provider adapters:** Call `stopPairing()` on profile deletion while pairing (`ProviderScreen`), track `sent` in `PAIRING_PAGE` JS, enforce `stringOrNull()` + `Long` `Content-Length` checks (`PairingServer`), use `AtomicReference<Job?>` in `ProviderHttp`, guard non-primitive JSON across adapters (`OpenAiProvider`, `GeminiProvider`, `AnthropicProvider`, `OpenAiCompatibleProvider`), ensure positive X.509 serials and zero keystore passwords in `SelfSignedCert`.
- **UI, guards, optimizations & test reliability:** Cache `drawWithCache` paths for QR rendering and `ReaderAction`, retain `rememberMath` drawables across LRU eviction, guard `submitEditor()` / anchors (`MainActivity`), bound optional `[raise]` in `\rule[raise]{w}{h}` (`NativeMathGuard`), fix `extractSearchSnippetPlain()` overflow & trailing spaces (`SearchQuery`), replace regex checks with direct scans (`LanAddress`, `RenderUnit.hasMoreLinesThan`), fix `ProviderValidationRaceTest` scroll positioning, add **22** JVM tests (incl. 200-trial parser fuzz), and deflake `PairingHostileTest#closeIsFastIdempotentAndShutsThePort`. (`343` JVM tests across `50` suites: `342` passed, `1` skipped, `0` failures; `ktlintCheck` `0`; `lintDebug` `0` errors / `0` source warnings; PR `#104` CI `jvm` + `instrumented` `10/10` green.)

## 0.3.3 — 2026-11-27

- Signed release artifact (`app-release.apk`, `versionCode 19`, `4,076,023 B`, SHA-256 `93fbbb70bac8c136181978569e2dd58fa9ef38e8954526b6e8809abc995d4c44`, `CN=NiroWear Release`, [RELEASE_NOTES_0.3.3.md](RELEASE_NOTES_0.3.3.md)). Verified post-cut on physical Xiaomi Watch 2 (`axolotlaxie`, API 34, `armeabi-v7a`): in-place `v0.3.2 -> v0.3.3` upgrade **`0 FATAL`**, `versionCode 19`, non-`DEBUGGABLE`, `dumpsys nfc` clean (`nfc_has_nirowear=False`), 3-item Menu verified, cold start median **516 ms** (`598, 600, 516, 513, 511 ms`, `WaitTime` median **550 ms**, vs `721 ms` on signed `v0.3.2`), warm `HOT` median **79 ms** (`87, 74, 79, 76, 81 ms`), **PSS 22,060 KB** (`RSS 107,312 KB`, `SwapPss 363 KB`), Providers 18-swipe `gfxinfo` **209 frames, 0 janky (0.00%)** (`P50 5 ms`, `P95 6 ms`, `P99 10 ms`), `Thermal Status: 0`, battery `level 100`, `temperature 346`.
- **Direct, accurate watch prompt & adapter reliability:** Sharpen `SYSTEM_INSTRUCTION` in `ProviderContract` for direct, accurate, non-lecturing answers (`WatchFirstPolicyTest`); handle Anthropic `refusal` stops and deterministic 404 metadata caching (`AnthropicProvider`); guard `JsonNull` objects/arrays in `GeminiProvider` and `OpenAiProvider`; handle empty `content` + `refusal` and `reasoning_content` / `reasoning` status in `OpenAiCompatibleProvider`.
- **Replace NFC HCE with Open on phone + phone-page model fetcher:** Remove broken `NfcPairingService`, `NdefTag`, `apduservice.xml`, and `NFC`/`nfc.hce` manifest entries; add `PhoneLauncher` (`androidx.wear:wear-remote-interactions:1.2.0` `RemoteActivityHelper` 1-tap launch), full-screen pairing flow with `FLAG_KEEP_SCREEN_ON` + expiration countdown + bezel-safe QR + Gboard tip, encrypted non-consuming `POST /<CAP>/models` route with `Fetch models` button + filterable `#models` dropdown in `PAIRING_PAGE`, `id-kp-serverAuth` EKU certificate hardening (`SelfSignedCert`), two-tap delete confirmation, and EN/`in-ID` validation error parity.
- **Startup, streaming, reader & rotary optimizations:** Keep `Room` DAO and `SecretStore` credential-dir lookup lazy off Main startup while preserving test reflection contracts; parallelize `ProviderSettings.recover()`, Room recovery, and `latestConversation()` (`LIMIT 1`); scope `conversations` collection to `historyScreen`; add `extractSearchSnippet()` + `EXISTS`-indexed search; decouple `50 ms` UI streaming flushes from `1000 ms` SQLite checkpoints; merge single-pass reader parsing with per-message caching; fix `rememberMath` cache hits + `Box(drawBehind)` blockquotes + shared `Modifier.horizontalPanCues`; fix rotary-crown polarity/scaling (`-AXIS_SCROLL * scaledVerticalScrollFactor`) and bind rotary scrolling to History & Providers; ship `app/src/main/baseline-prof.txt` (`assets/dexopt/baseline.prof` `7,854 B`). (`321` JVM tests across `50` suites: `320` passed, `1` skipped, `0` failures; `ktlintCheck` `0`; `lintDebug` `0` errors / `0` source warnings; PR `#102` CI `jvm` + `instrumented` `10/10` green.)

## 0.3.2 — 2026-11-26

- Signed release artifact (`app-release.apk`, `versionCode 18`, `3,778,806 B`, SHA-256 `0f0a46124b8470f3b45350f5d68289c818fc22bc63fb7c83cb515c1200ac29eb`, `CN=NiroWear Release`, published `2026-11-27T05:49:59Z`). Closes `#62`, `#84`, and Dependabot PR `#98`; signed `v0.3.2` on-watch installation awaits Watch 2 reconnection (`#27` & `#28` stay open).
- **State & concurrency hardening:** Wrap `openEditor` via `rememberUpdatedState` in `MainActivity.kt` so repeated long-press edits load the latest stored prompt; fix `(created as? PairingServer)?.close()`, dispose cancellation leak, and `busy` contention in `ProviderScreen` (`startPairing`); synchronize post-`close()` rejection in `PairingServer.dispatch` (`PairingCloseTest#concurrentCloseDoesNotLeaveAcceptedClientsUnclosed`); map `CompatibleStreamDecoder` JSON errors through `openAiError` while ignoring explicit `"error": null` (`DecoderRobustnessTest#compatibleDecoderIgnoresExplicitJsonNullErrorAndMapsRateLimit`); fix inline-math trailing-backslash newline bleed in `ResponseParser` (`ResponseParserTest#trailingBackslashDoesNotCrossNewlineIntoInlineMath`); guard non-positive intrinsic math bounds, double-check cache inside `NativeMathRenderer` `mutex`, and skip `render()` work in `rememberMath` when cached or `!complete`.
- **Reader notice visibility & Watch 2 test hardening:** Reveal `MainActivity` reader `notice` banners (`Draft not saved. Try again.`, clipboard confirmation, voice errors) at index `0` via `LaunchedEffect(notice)` with polite `LiveRegionMode.Polite` semantics without pulling long chats back to the bottom; accept `SocketException`/`SSLHandshakeException`/`EOFException` on post-close pairing replay in `PairingUiTest`; settle Wear OS launch transition `800 ms` in `InputResultUiTest.launch()`.
- **Compose & streaming optimizations:** Move `historyKeysFor`, `renderUnitsFor`, and `unitRangeByBlock` onto `parseDispatcher` off the Main thread; hoist shared `TextMeasurer` in `ChatReader`, `Quote`, and `Table`; add `contentType` and `LazyColumn` item keys (`MainActivity`, `ProviderScreen`); hoist base URL normalization and remove per-chunk/per-span allocations in `OpenAiProvider`, `OpenAiCompatibleProvider`, and `DocumentBlock`.
- **Dead-code & comment hygiene:** Remove unused `ReaderAnchor.index`, redundant `renderedHistory` alias, `5` unused `kotlinx.coroutines.flow.*` imports in `provider/`, `3` unused test imports, and obsolete task/divider comments across `MainActivity`, `ReaderList`, `RenderUnit`, `StreamParse`, `Endpoints`, `DocumentBlock`, and `DecoderRobustnessTest`. (`320` JVM tests across `51` suites: `319` passed, `1` skipped, `0` failures; `ktlintCheck` `0`; `lintDebug` `0` errors / `0` source warnings; physical Xiaomi Watch 2 `InputResultUiTest` `8/8`, `IndonesianReaderNoticesTest` `1/1`, `CompatibleChatTest` `4/4`, `ComposerSendReachabilityTest` `2/2`, `PairingUiTest` `1/1`, `ComposerImeCommitTest` `1/1`, `ComposerSendButtonTest` `1/1`, `InputControlsUiTest` `1/1`, `TalkBackTraversalOrderTest` `1/1`, `ReaderSemanticsTest` `1/1`, `QuoteSemanticsTest` `1/1`, plus `ReaderNavigationTest` `7/7` pre-`LaunchedEffect(notice)`.)

## 0.3.1 — 2026-11-26

- Signed release artifact (`app-release.apk`, `versionCode 17`, `3,778,802 B`, SHA-256 `f623a168eb1696f8c5378c72a478b6d0616c9a447505b2e4ed82d92122fc2127`, `CN=NiroWear Release`). Verified post-cut on physical Xiaomi Watch 2 (`axolotlaxie`, API 34, `armeabi-v7a`): cold start median **694 ms** (`683-818 ms`, 5 runs), warm `HOT` median **71 ms** (`64-81 ms`), **PSS 31,575 KB** (`RSS 119,780 KB`), `Thermal Status: 0`, `D5` rotary absent (`slate-spi` `KEYBOARD`), `D4` HCE `NfcPairingService` registered, `D3` speech/TalkBack installed; debug `c092887d` passed `20` non-MockWebServer UI/renderer classes + `measuredAnswers...` while `PairingUiTest` replay `SSLHandshakeException`, `MockWebServer` / `InputResultUiTest` (`6/8`) & wireless ADB drops remain open.

- `ChatViewModel` fixes and cleanup: clear `liveAnswer` after `retrySaving()` commits (`CompatibleChatTest#retrySavingClearsStaleLiveAnswerError`), propagate `CancellationException` cleanly in `init`, guard `SavedStateHandle` as nullable (`lintDebug` `VisibleForTests` resolved to 0 code warnings), thread-confine `streamPrefixCache` to `parseDispatcher` across locale changes (`StreamParseTest#confinedPrefixCacheSurvivesRepeatedLocaleClearWithoutConcurrentModification`), lock `ProviderScreen` `Delete` button with `busy`, and remove unused constants and imports across `MainActivity`, `ProviderScreen`, `NdefTag`, `AnthropicProvider`, `GeminiProvider`, `OpenAiProvider`, `DocumentBlock`, `MathContent`, and `ResponseParser`.
- Land `compileSdk 37.0`-compatible dependency patch updates (`androidx.room` `2.8.5`, `kotlinx-serialization-json` `1.13.0`, `com.google.zxing:core` `3.5.4`, `androidx.test:runner` / `core` `1.7.0`, `androidx.test.ext:junit` `1.3.0`) alongside GitHub Actions pins. (`androidx.compose:compose-bom:2026.11.01` stays held until `compileSdk` moves to `37.1`.)
- Tighten GitHub Pages UI (`docs/index.html`) without pre-entry splash animation and sync cross-file references (`docs/changelog.html`, `README.md`, `BUILD_AND_RECOVERY.md`).

## 0.3.0 — 2026-11-26

- Atomic composer draft persistence (`I4`, #83): exit-saved drafts live in Room (`ChatDatabase` v3) across process death, and `Send` commits the `USER` row and clears the draft in one transaction (`InputResultUiTest`).
- Localize the unsaved-answer banner behind `FailureToken.ANSWER_NOT_SAVED` (`failure_answer_not_saved`) so English/Indonesian resource parity matches at **127 keys per locale** (`IndonesianReaderNoticesTest`; combining #83 `chat_draft_not_saved` and `N4`).
- Enforce top-to-bottom TalkBack traversal order (`Menu -> Reader -> Footer`) with labelled interactive controls across Reader, Menu, History, and Providers (`M6`, `TalkBackTraversalOrderTest`), and add conditional horizontal pan fade + slate edge cue to code blocks (`M4`, `CodeBlockPanCueTest`).
- Strengthen `ComposerSendButtonTest` to prove like-for-like cancel zero-shift (`index=2->2, offset=102->102`, `Rect(48, 122 - 418, 166)`) plus settled Turn 2 follow on `nirowear-b`.
- Optimize streaming Markdown parsing (`ResponseParser.needsPreScan`, `ResponseParser.parseIncremental` prefix caching, single-flight `parseDispatcher`), cutting debug-AVD 4 KB parse P95 from `90.948 ms` to `11.735 ms` (pipe-free) and `48.184 ms` to `12.077 ms` (mixed), and same-process coalesced mixed burst total parse CPU from `79.503 ms` to `21.880 ms` (`P95 1.080 ms`).
- Harden History Flow retry handling (`P1`), SSE monotonic idle timing (`P2`), parse memo eviction (`P3`), release workflow test/lint/notes preflight (`P4`, `P5`), CI test-source enforcement (`P12`), website accessibility/layout (`A1..A8`, `P6`, `P7`), and documentation sync (`B1..B4`, `K4` reconciling closed `#50` under `#84`).
- Release notes: `docs/release/RELEASE_NOTES_0.3.0.md` (`versionCode 16`, signed APK **3,779,197 B**, SHA-256 `d94a5af3755b1c3d86257525cd643042db4cf64d7f755cbcdcab5ea23e040ca2`; **316 unit tests / 51 suites**, `0` failures, `1` skipped; `lintDebug` `0` errors / `1` warning; `ktlintCheck` `0` violations).
- Startup rule: never add animation or delay to mask a slow launch. Measure startup using a release build. (#82)
- CI instrumented smoke runner passes the 10-class filter directly to `AndroidJUnitRunner` and isolates status bundles in `scripts/instrumentation-xml.py` (#80, #81).

## 0.2.2 — 2026-11-17

Fixed from measurements on the physical watch, with the numbers kept next to each claim:

- **`Stop` label centered.** Measured `Rect(189,344,243,380)` inside `Rect(161,314,305,410)` — 17 px
  left of centre, from the icon-aware default content padding. Now a full-width, centre-aligned label:
  `dx = 0, dy = 0` (`StopButtonCenterTest`).
- **Composer holds a full `TextFieldValue`** (text + selection + composition) for the draft and the
  edit body; the editor was measured handing the app `composition=(0,2)` while only the text was kept.
  The lost-word symptom in #62 did not reproduce through real typing and stays open with that evidence.
- **Provider screen fully localized (#66):** `Tambah compatible` → `Tambah kompatibel`; the key-shape
  advisory and the remote-typing tip are resources now. 125 keys per locale, zero missing.
- **`RendererLocalizationTest`** no longer expects Arabic-Indic digits inside the English fallback
  sentence, matching the #49 decision.
- Release notes: `docs/release/RELEASE_NOTES_0.2.2.md`.

### Tests actually run in CI

`app/src/test` and `app/src/androidTest` were ignored by the repository's allowlist until 2026-11-16,
so `testDebugUnitTest` was NO-SOURCE on every CI run: a green badge proved only that the app compiled.
Both suites are published now (97 files), and a new `instrumented` job boots a Wear OS 5 (API 34) AVD
patched to 466x466 @ 320 dpi on every pull request. The `jvm` job still refuses a run that produced no
result XML, so this cannot silently regress.

### Every stored failure resolves at display time

Eleven hardcoded English sentences became `FailureToken` values resolved by the same resolver as
`ProviderError`: three history-read variants, encrypted-key cleanup, the truncation note, two turn
refusals, send failure, save-still-failing, and two provider-settings failures. English and Indonesian
strings exist for each; rows written before the tokens still render their original sentence.
`TRUNCATION_NOTE` was removed from `ProviderContract`.

### Arabic-Indic digits no longer leak into an English sentence

`getQuantityString` formats with the reader's locale, so an Arabic watch rendered "٢ more cells were
dropped" inside an English sentence. The hidden-cell note formats its count with `Locale.ENGLISH`, and
`RendererArPluralTest` now calls that helper — it used to call the platform formatter and could never
see the UI. Verified on the physical watch: `OK (1 test)`.

### The empty state adapts to smaller dials

A 384x384 `wm size` override cut the empty-state sentence mid-line: a 48 dp menu strip, 48 dp input
targets and their padding left 62 dp for the reader. Chrome now shrinks below 220 dp of screen height,
touch targets stay 48 dp, and the sentence is "Add provider from menu." because the icons already say
keyboard and voice. Verified with screenshots at 384x384 and node bounds at 466x466.

### Physical watch, first run

v0.2.1 on a Xiaomi Watch 2 (API 34, 466x466, armeabi-v7a): versionCode 14, signer verified, cold start
**median 723 ms** over five runs (range 720–1,105 ms; the first observed launch was 1,174 ms). Per-class instrumented run: 25/43 classes passed first pass; eleven failures were
`adb: device offline`, not results. Filed from that run: #47 rotary crown does not move the reader,
#48 table rows absent from the semantics tree on API 34, #49 Arabic-Indic digits inside an English
plural sentence, #50 two classes that do not finish on hardware.

## 0.2.1 — 2026-11-15

### Dependencies

`androidx.datastore:datastore-preferences` **1.2.1 → 1.3.0**. Lint's `GradleDependency` detector flagged
it during a forced re-analysis on 2026-11-15 — which also means the "0 warnings" figure published for
0.2.0 had quietly expired on its own: that check compares against what Maven publishes, not against
this tree, so a clean tree can stop being clean with no commit. Nothing this app uses changed
(`preferencesDataStore`, `DataStore.data`, `edit`, `stringPreferencesKey`); the full gate passes on
1.3.0, and 1.3.0 was already in the local dependency cache, so the bump added no new download.

### Pairing no longer queues the real browser behind every hostile connection

The listener accepted one connection, served it, and only then accepted the next. Over TLS the first
`read()` is where the handshake happens, so a peer that connected and sent nothing occupied the whole
session for one `soTimeout` (2 s) — serially, once per connection. Measured with a raw-socket probe on
this tree: **4** idle preconnects delayed the real browser by **8,015 ms**, and **8** delayed it by
**16,018 ms**. Linear in the attacker's connection count, against a 120 s session: a burst of about
sixty pushed the phone's first request past the deadline, and the user saw a page that never loaded with
nothing on the watch explaining it.

Requests are dispatched to their own handler threads now, bounded at eight in flight, so a peer costs
its own thread instead of the session. The same probe on the fixed tree: **7 ms** with 4 idle peers and
**2,033 ms** with an 8-socket burst (one `soTimeout`, waiting for a free slot). Single use moved to a
compare-and-set for the same reason — "check `consumed`, then set it" would have let two concurrent
requests both save —, and `close()` now closes every live client, not just the newest.

The accept queue was also too small for the burst it was meant to survive. With backlog 8, an 8-socket
preconnect burst plus the real browser made the browser's connect fail outright (`ConnectException`):
Windows answers a full accept queue with RST, so the phone got a connection reset. The queue is 32 now.
It is not what bounds the session — the in-flight cap is — so it can be generous.

### Failure text is chosen when it is read, not when it is stored

The English cause used to be the payload of `ProviderError` and was written straight into
`messages.error`, so a stored failure could never be shown in another language: the sentence was decided
before the row existed. A failure is now stored as a **token** — `NETWORK_UNAVAILABLE`, or
`TIMEOUT|partial` when the turn kept text — and resolved through resources at display time, in the
reader's language. Fourteen `provider_error_*` strings, the `%1$s Partial answer kept.` suffix and the
`Check URL, model and API key.` fallback exist in English and Indonesian.

No migration was needed and that is deliberate: the column already held a string, so old rows keep their
prose and render it unchanged. `ProviderError.parse` returns null for anything that is not one of its
own names, which is exactly the pre-token rows — nothing renders blank, nothing is guessed, and a row
written in English before this change is still readable after it. `LocalResources`/`LocalConfiguration`
drive the render, not `LocalContext`, so a language switch re-renders existing rows instead of keeping
the old one until the chat is reopened.

`validationMessage(Throwable)` became `validationCause(Throwable)`: the classifier returns the cause and
the screen resolves the sentence, which also makes it testable on the JVM. Credential-entry hints and
provider causes are covered; storage-level messages ("History cannot be read…") and the truncation note
are still English-only.

### A trailing Retry row can no longer sit below the fold

The reader shows a `Retry response` action as the last item of the list. When an answer is taller than
the viewport, the follow-scroll aligned the answer's last unit to the bottom edge, which left that row
entirely below it: measured `No safe touch target: Retry response`, with the reader node ending at
`y=302` and the row at `268..364` — more than half of a 96 px target unreachable. Two trailing-row flags
(`retryRowShown`, `streamingRowShown`) were also missing from the follow-effect's keys, so a row that
appeared after the last scroll never re-ran the decision.

The scroll now leaves exactly the trailing row's height below the answer, so the answer's tail *and* the
action stay on screen. Scrolling to the tail alone was tried first and pushed the partial answer out of
view (`Partial content retained 1.3` in `StoppedStatusUiTest`), which is why the fix reserves room
instead of jumping.

### The six host-driven gates have now executed, and they pass

Tracked as #29 since the suite was first measured. All six ran on a Wear OS 37 AVD with a real
`am force-stop` between phases: three `WearAcceptanceSeedTest` methods (13 documents verified across a
process death), `CombinedLifecycleTest#combinedReleaseGate` (seed-kill → continue → verify),
`NativeProviderSwitchTest#activeHttpProcessDeathProbe` (killed mid-HTTP, partial persisted as `STOPPED`
with its profile and model, follow-up settled with no replay) and
`CredentialPromotionCrashTest#promotionRestartProbe` at all six promotion points.

Two of them could never have passed as written, which is what "never executed" was hiding:
`save()` deliberately does not retarget the selection, so both gates have to call `select()` explicitly.
That is a test-side bug in a gate nobody had run — no product behaviour changed for it. The runner
scripts now take `-Serial` and `-ExpectedAvd` and refuse unless `adb emu avd name` reports exactly that
AVD, so none of them can be pointed at a watch holding real credentials.

Measured on this tree: JVM **283 / 283** across 44 suites, ktlint 0, Android Lint 0 issues,
`assembleDebug` + `assembleRelease` pass, and the instrumented suite is **66 tests, 2 failures,
0 errors** — `PairingUiTest#keyArrivesFromPhoneWithoutTypingOnWatch` (needs a real phone browser) and
`RendererTapAndPanTest#wideCodeHasAccessibleHorizontalScrollInLtrAndRtl` (fails in suite order, passes in
isolation on the same build). `RotaryInputTest` passed on this run and has failed on others; an emulator
has no bezel source, so it is not evidence either way.

## 0.2.0 — 2026-11-08

`versionCode 13`, `versionName 0.2.0`. The renderer stops withholding content, eight product bugs are
fixed, the whole UI is localised, and the pairing listener no longer refuses the real browser.

### A long answer is never truncated by a row cap

A table was one `LazyColumn` item capped at 40 rows with a "… N more rows" line for the rest; a code
fence was a single `Text` of the whole fence. Both were the ANR shape the cap existed to prevent, and a
contradiction of "never shorten an answer for the screen". Each table row and each 24-line code chunk is
its own item, so the cap is gone rather than raised. Measured on the AVD: a 120-row table reaches row
119 and a 200-line fence keeps every line.

### Eight product bugs

- **Stop downgraded a finished answer.** The cancellation path wrote `STOPPED` unconditionally; it only
  writes it when the turn had not already reached a terminal state.
- **Retry with no user row blamed the provider.** It now refuses with "Nothing to retry in this chat."
- **A `finish_reason`-only terminal chunk failed a complete answer.** Compatible providers may send the
  last chunk without a `delta`; the adapter treated that as malformed. The `delta` is optional now.
- **A bare Gemini host produced 404s.** No version segment now resolves to `/v1beta`; explicit paths are
  preserved exactly.
- **Pairing delivered a payload after Cancel.** The server checks its close flag before replying.
- **Accepted-socket leak.** If `Thread.start()` threw, the accepted socket was never closed; it is closed
  in the loop's `finally`.
- **One transient DataStore error stranded the provider screen.** The flow completes, with a bounded
  retry of 3 attempts at 1/2/4 s.
- **The dropped-cells notice was unreachable.** It lived on the non-lazy table path that no longer
  renders; it now rides the last rendered row.

### The pairing listener accepts the browser behind a hostile peer

`serve()` joins each request with a hard time bound, which deliberately blocks the accept loop; the
listen backlog was **1**, so a peer that had already filled the single queue slot made the real
connection fail with `ECONNREFUSED`. Measured as `ConnectException` in
`PairingServerTest.aDribblingClientCannotHoldTheSession` during a full-suite run. The backlog is 8.

### Accessibility: four measured dead stops

The "Links" group announced a count and carried no action, so TalkBack stopped on something it could
not activate — it opens the first link now, with a localised plural label. The composer field relied on
a heading as its label, which is a separate node; it has its own. A credential entry announced its label
twice; the label node is decorative. The provider header was a fixed `130 dp` box at `maxLines = 1` and
clipped to "Add prov…" at a 2.0x font scale; it grows to two lines.

### Localization: the whole UI

89 user-visible strings moved out of `MainActivity`, `ProviderScreen` and `ReaderList` into
`values/strings.xml`, with a complete Indonesian set in `values-in/strings.xml`. Technical terms (API
key, model, provider, token) stay English. Every English value is byte-identical to the literal it
replaced.

### Freezes and bounded work

`startPairing()` ran `SecureRandom`, a P-256 `KeyPairGenerator`, a self-signed certificate and a
`ServerSocket` bind inside `onClick`, and `PairingServer.close()` joined its worker on the caller for up
to five seconds; both are off the UI thread. Discovery gained a 30 s whole-operation budget. Math layout
is bounded at 16384 × 1024 px and 3,000,000 px area (a 4096 px width was tried and reverted: it broke
horizontal panning), list depth at 4, one `TextMeasurer` per item, memoised `AnnotatedString` and inline
map, single-pass mid-line `$$`, hoisted regexes.

### Footprint and build

1.20 MB of dead Markdown artifacts (69 files plus `AUDIT.md`) and 5 stale tracked files removed;
documentation went from 1.4 MB to 285 KB across 33 files, and `README.md` was rewritten around measured
evidence. `jvmTarget` pinned to 17, the Gradle cache key hashes every toolchain input, ten actions are
pinned by commit SHA, and the release workflow is split into a read-only build job and a write-token
`publish` job.

Disclosed, not fixed here: the 6 `@HostDrivenGate` methods have still never executed (#29); two
instrumented methods need a physical watch and a real phone browser (#27, #28); the instrumented suite
measures **66 tests, 3 failures, 0 errors** on this cut — the third,
`ReaderNavigationTest#editAndRetryInvalidateRemovedContinuationThroughRealTouch`, fails on `main` at
`118c552` and in isolation too, so the previously published "66 / 2" did not hold on re-measurement
(#34); CI cannot compile the private instrumented sources (#30); provider and network error text remains
English-only (#31).

## 0.1.0 — stable cut, 2026-11-03

Stable cut from green tree `1b389a4` (versionCode 10). Signed with the beta
lineage identity (cert SHA-256
`7D:4E:6E:99:82:1D:90:4F:23:90:0B:D4:E0:CA:D5:B6:4B:1A:27:33:A2:82:43:DC:C8:AB:9D:6E:27:68:AB:E3`).

Measured on the stable tree: JVM suite green, release assemble clean, connected
suite 48/48 green on emulator (same tree as beta.8 verdict, versionCode bump
only).

Honest remaining gates (disclosed, not blocking): live provider smoke skipped
per owner order (no owner-typed key on emulator; route to `kenari.id` proven
reachable via TLS at smoke time); owner BETA7 sheet hardware steps pending;
TalkBack pass open; native-math licence review open (JLaTeXMath exception
ships in `assets/legal/`).

## 0.1.0-beta.8 — 2026-11-02

- **Renderer keeps content the parser silently dropped.** Display math inside a quote or list
  now emits a Math block with delimiters preserved; container stripping skips fenced lines;
  flattening preserves document order and keeps code/math nodes; over-wide rows get an
  explicit "… N more" marker; mid-line `$$` is literal unless line-start or post-whitespace.
- **Security hardening.** Keystore-entry deletion on rotation failure (fail-closed, recreate
  cleanly); pairing screen states the real threat model (same-Wi-Fi, ECDH+AES-GCM payload,
  unauthenticated handshake, manual entry avoids the network).
- **Bounded reads and memory.** Pairing body read rejects short streams and enforces the
  deadline inside the loop; per-conversation parse memo is LRU-capped at 3 conversations.
- **Site demo is a watch.** `docs/index.html` wraps the replay in a 466×466 round frame with
  STOPPED copy, Retry, model switch, and a measured follow/scroll readout — zero console
  errors in Edge.
- Measured: JVM 176/176, ktlint 0 errors, connected suite 48/48 on emulator
  (XML ts=2026-11-02T06:58:50, per Task 2 report; not re-run after Tasks 3-5).

## 0.1.2 — 2026-11-07

`versionCode 12`, `versionName 0.1.2`. One behaviour change, plus the instrumentation truth.

### Validate is advisory; Save is not gated on a live call

Save used to be `enabled = !busy && (!needsValidation || validated)`, so a profile could not be saved
until a real API call succeeded. That contradicts the same screen's own message — "Models unavailable.
Enter model manually; chat still allowed" — and it makes the app unusable exactly where a watch client
matters: offline, behind a captive portal, or while a provider is briefly down. Measured on a Wear OS 37
AVD, the four setup tests could never reach Save at all: the button was `clickable=true enabled=false`
with every field filled.

Save now requires the data a profile needs (name, base URL, model, and a key or an existing profile).
An unvalidated save is announced on screen ("Not validated. Saving is allowed; the first send reports
any problem."), and a wrong key surfaces at the first send as an error row on the conversation — which
is visible and recoverable, unlike being unable to save. Validate and Discover keep their behaviour.

Evidence: `ProviderSetupUiTest` 6/6 on the AVD (previously 4 failing), JVM gate green.

### Instrumentation: first execution, and the numbers corrected

The published "48 connected tests, 48/48" was never reproducible — the suite on disk is **66 methods**
and had never run on this branch. It ran on a Wear OS 37 AVD: **66 tests, 18 failing, 0 errors** at the
start of the audit and **18 failing** after this change. An earlier revision of this file said "14
failing": that number was inferred from a partial run (18 minus four setup tests re-run in isolation),
not measured, and was wrong — the suite shares one app process, so a class that passes alone can fail
in suite order. The README now itemises every remaining failure with its measured reason instead of
quoting a number nobody had executed.

The test-side pass that followed (fixture cleanup, stale MockWebServer queues, geometry assertions that
could never pass, mojibake in two literals, and a History list offset the composable discarded on every
close) brought the measured figure to **66 tests, 2 failing, 0 errors**. Two of those were product
fixes: the History list now keeps its scroll position when it is reopened, and the IME is handled on
both typing screens.

### Renderer: tables and code fences are lazy items

A table was one `LazyColumn` item capped at 40 rows, with a "… N more rows" line for the rest; a code
fence had no cap at all and was a single `Text` of the whole fence. Both were the ANR shape the cap
existed to prevent, and the cap contradicted the rule that an answer is never shortened for the screen.
Each table row and each 24-line code chunk is now its own item, which is the upgrade path the cap's own
comment named: nothing is withheld. Measured on the AVD: a 120-row table reaches row 119, and a
200-line fence keeps every line (`RenderUnitTest`, 5 JVM tests).

### The IME is handled

`adjustResize` plus `imePadding()` on the composer and the provider form. `targetSdk 37` is
edge-to-edge on Android 15+, where the IME no longer shrinks the window, so the keyboard covered the
field and the Save button on a 466 px dial. The provider form's name, base URL and model also survive
Activity recreation now; the API key deliberately does not, because a saved-instance bundle is
plaintext on disk.

### Accessibility: the four measured dead stops

- The "Links" group node carried a `contentDescription` and **no action**, so TalkBack stopped on
  something it could not activate. It now announces the link count and opens the first link, with a
  localized plural action label.
- The composer field relied on the visible "Prompt" heading as its label. A heading is a separate
  node; it does not describe the field below it, so TalkBack reached an unlabelled edit box. The field
  now carries its own label.
- A credential entry announced its label twice — once for the decorative `Text` above the field, once
  for the field's own `contentDescription`. The label node is decorative now.
- The provider header was a fixed `130 dp` box with `maxLines = 1`, which clipped to "Add prov…" at a
  2.0x font scale. It grows to two lines inside the dial's safe band.

### Localization: the whole UI, not just the renderer

89 user-visible strings moved out of `MainActivity`, `ProviderScreen` and `ReaderList` into
`values/strings.xml`, with a complete Indonesian set in `values-in/strings.xml`; the renderer already
had its own. Technical terms users expect in English (API key, model, provider, token) stay in
English. Every English value is byte-identical to the literal it replaced, so nothing that matched on
text — including the instrumented tests — changed behaviour.

### Pairing and discovery off the UI thread

`startPairing()` ran `SecureRandom`, a P-256 `KeyPairGenerator`, a self-signed certificate and a
`ServerSocket` bind inside `onClick`, and `PairingServer.close()` joined its worker for up to five
seconds on the caller. Both now run off the UI thread, so the Pairing button responds immediately and
leaving the screen cannot freeze the dial. Model discovery gained a 30 s whole-operation budget: its
pages were bounded only per-socket, so a slow endpoint could hold the screen in "Discovering…" for
minutes.

### History search measured at volume

With 5,000 messages across 200 conversations seeded on the AVD, the worst query took **7 ms** and a
common word 0–1 ms, against a 250 ms debounce. No index: it would cost a migration and buy nothing a
user could feel.

## 0.1.1 — 2026-11-06

`versionCode 11`, `versionName 0.1.1`. Everything below landed since the 0.1.0 stable cut.

**Signing identity changed.** 0.1.1 is signed with a dedicated NiroWear release key
(`SHA-256 0D:C5:0F:C0:19:1B:36:F3:74:33:07:4F:C7:89:8B:4D:16:52:98:CA:73:65:4F:41:6F:8F:50:F0:51:86:54:3E`,
valid to 2056), not the `CN=Android Debug` lineage of 0.1.0. Android will therefore refuse an in-place
update over 0.1.0: uninstall first. That removes local chats and saved keys — credentials are
device-bound by design, so re-enter them after installing.

### credential safety, turn recovery, adapter reasons

- **A transient Keystore failure no longer destroys every saved key.** `save()` treated ANY exception
  while obtaining the key — a Keystore IPC error, a daemon restart, the first access after boot — as
  proof that the shared entry was unusable, and deleted it. Since there is no plaintext fallback, every
  other profile's ciphertext became permanently undecryptable to save one new provider. Obtaining the
  key is now its own failure domain (drop the cached handle, keep the entry), and only
  `InvalidKeyException` — a key that genuinely cannot encrypt — replaces it.
- **A failed turn leaves the conversation and the composer in the right state.** A `wrote` flag now
  separates "nothing changed" from "the edit/truncate/admit already landed": an edit or retry stopped in
  the gap after `truncate` writes the STOPPED/ERROR row instead of deleting the previous answer and
  leaving no row, no status line and no Retry, while a turn refused before writing still records
  nothing. An edit whose turn is refused re-opens the editor with the text the user typed, instead of
  closing the composer over an unchanged message.
- **A Stop inside a new chat's first insert keeps the prompt.** The terminal write falls back to the id
  minted for the turn and creates the conversation row if the cancelled insert never committed
  (`INSERT OR IGNORE`), so the question is recorded rather than vanishing with a phantom History entry.
- **Editing a chat's first message renames it in History.** `retitleIfUnnamed` only matched the literal
  `'New chat'`, which a new chat never has — it is created already titled with its prompt, so the guard
  could not fire. An edit of the first message now renames unconditionally.
- **Each adapter reports the reason the provider actually gave.** Anthropic, OpenAI-native and the
  compatible adapter read the non-2xx body (`authentication_error`, `invalid_api_key`,
  `insufficient_quota`, …) instead of blaming the user's configuration for a rejected key.
- **Anthropic's model metadata is fetched once per endpoint and model**, not on every turn: it sat on
  the critical path of every send, so a watch paid a radio wakeup per turn. Only a positive answer is
  cached, so a transport failure is retried next turn.
- **A prose line with backticks is not a fence.** ` ```npm i``` runs it.` opened a fence that never
  closed, suppressing display-math extraction for the rest of the chunk.
- **A mid-line display is top-level**: it no longer inherits the previous display's list level and
  dedent. **Spacing commands** (`\hspace`, `\vspace`, `\hskip`, `\vskip`, `\kern`, `\rule`) are admitted
  by the math guard instead of silently degrading a real formula to monospace source.
- **The Stop button grows with the font scale** (minimums instead of a fixed 72×48 box that clipped at
  2.0×).
- Measured on this tree: JVM 264/264 in 42 suites, ktlint 0, Android Lint 1 (GradleDependency), release
  APK 3,606,893 B. The parser and adapter fixes are pinned by tests built from the measured input and
  mutation-checked; the Keystore split, the turn-recovery paths and the Compose changes are
  Android-only and have no JVM test here — the instrumentation suite still needs a device.

### stream liveness, honest status lines, table scan identity

- **A reasoning model is no longer killed as a dead socket.** The idle deadline advances only on a frame
  that DECODES to an event, which is what stops a keepalive from holding the watch radio — but the
  adapters returned an EMPTY list for reasoning and thinking frames, which is exactly what a model
  streams while it thinks. A turn that thought past the deadline was failed as "Provider timed out" with
  nothing on screen. Adapters now emit `StreamEvent.Working` for those frames: proof of life, no content.
  Pinned end-to-end over the wire with the real Anthropic decoder and an injectable 400 ms bound, and the
  inverse is pinned too (an Anthropic keepalive must still time out).
- **An answer cut by `pause_turn` or `tool_use` is disclosed.** Both were counted as Completed, so a
  server-paused turn (this client never resends) and a turn that stopped to call a tool this product
  neither renders nor executes were stored SUCCESS with no status line — the undisclosed cut `Truncated`
  exists to remove, and Gemini's CONTINUATION was already reported that way.
- **"Partial answer kept." is promised only when text survived.** The three causes that can leave text
  appended it unconditionally, so a failed connection test read "Provider timed out. Partial answer
  kept." over an empty screen. `ProviderError.userMessage(hasText)` now decides, from the turn's own
  accumulated text.
- **A captive portal is not an interrupted stream.** A 200 whose body is a web page read "Stream
  interrupted or unsupported."; it now reports that the provider was not reached, while a 200 that is
  JSON but not SSE stays a protocol problem.
- **A list table indented deeper than its marker reports its clamped cells.** The overflow scan compared
  masked prefixes, so `1. | a | b |` over rows indented four never matched: the library clamped the third
  cell and the reader dropped it with no notice. Container identity is now structural — quote depth plus
  the enclosing list's content column.
- **`$$` inside a table row no longer shreds the table** (it produced a blank one-cell row, the formula,
  and a stray `| y |` paragraph). **An HTML block queues no phantom dropped-cell count** that the next
  clean table then claimed as its own.
- **History A→B→A no longer disables the STOPPED/error prune**: the answer row is found by id instead of
  trusting the parse memo's insertion order.
- Measured on this tree: JVM 257/257 in 42 suites, ktlint 0, Android Lint 1 (GradleDependency), release
  APK 3,606,893 B. Every parser/protocol fix is pinned by a test built from the measured input and each
  was mutation-checked (production line reverted → red → restored). The answer-row lookup is
  Compose-only and has no test here.

### math rendering: cache, modest scaling, list indent

- **A formula no longer flashes its raw LaTeX on every re-appearance.** Typesetting now has an
  in-memory cache (8 entries, keyed by source and size) and the composable seeds its initial state
  from it, so scrolling a formula out and back shows the typeset result immediately instead of
  re-typesetting and showing `\frac{a}{b}` for a frame.
- **A formula too wide for the bitmap bound is panned, not refused.** The math contract's order is
  pan, then MODEST scaling, and only then give up; the renderer refused outright, so a wide alignment
  became monospace source text. It now typesets once more at a reduced size (never below half of the
  requested size) and only falls back to source if that still exceeds the bound.
- **A display inside a list item keeps the item's indentation.** The formula is extracted before the
  list is parsed, so the bullet is gone; without a level it sat flush against the screen edge inside
  an indented item. `ContentBlock.Math` carries the level (0 at top level), pinned by test.
- **`recoverInterrupted` no longer leaves orphan continuation records.** It marked killed rows STOPPED
  without deleting their `openai_phases` rows, breaking the "non-SUCCESS carries no phases" invariant
  that the terminal save maintains. Both statements now run in one transaction.
- Test hygiene: the oversized-pairing-body test asserted a clean 400 for a server that rejects on the
  declared length before reading the body — the close can win the race and the client reports an
  aborted upload. Both outcomes now pass, and the assertion that matters (no payload arrived) is
  unchanged.
- Measured: JVM 243/243, 41 suites, ktlint 0, Android Lint 1 (GradleDependency), release APK
  3,606,893 B. The cache and the scaling retry are Android-only (they build a bitmap) and have no
  JVM test; the list indent is pinned and mutation-verified.

### math and list repair, honest HTTP blame

- **Display math inside a nested list was never typeset.** A depth-four bullet sits at six columns; the
  marker scan stopped at three, so `listContentIndent` stayed at the depth-two value, `$$x^2$$`
  measured as four-column-indented code, and the reader showed the literal `$x^2$` runs. Markers are
  now measurable at any depth once inside a list, and only the first (top-level) one keeps the
  three-column limit.
- **Prose after display math inside a list rendered as monospace code.** The math flush ends the
  document chunk, so the following indented line was parsed in a fresh document where four columns mean
  an indented code block. The item's own indent is stripped for as long as that list context is
  current; a block four columns deeper still reads as code.
- **An empty display block was invisible.** `$$\n$$`, `\[\]` and a stream stopped right after `$$`
  produced a `Math` block with no source: nothing on screen, no hint, one dead scroll. Empty formulas
  are no longer emitted.
- **The math guard no longer refuses a macro for its prefix.** `\def` also matched `\definecolor`, so a
  legitimate formula silently degraded to source text; the refusal list now requires a command-name
  boundary. Its ceilings (4096 characters, 128 groups, unbalanced braces) and every refused command
  are pinned by `NativeMathGuardTest`.
- **A 3xx no longer blames your configuration.** Redirects are disabled, so a 3xx is a captive portal
  or a gateway — reported as "Cannot reach provider. Check connection." instead of "Provider rejected
  request."
- **A wrong Gemini key now reads as the key.** Gemini answers HTTP 400 with `API_KEY_INVALID` in the
  body; the status used to throw before the body was read. Non-2xx bodies can now be mapped
  (`ProviderHttp.stream(decodeError = ...)`), and the mapping stays narrow: a 400 about a bad field
  still reads as a request problem.
- **The idle deadline counts events, not bytes.** `{"type":"ping"}` data frames reset the 120 s bound
  the way `: ping` comments once did, so a keepalive-only stream held the socket and the radio for
  ever. The clock now moves only when a frame decodes to at least one event.
- Stated, not fixed: there is no math cache, so a formula re-typesets and shows its raw LaTeX for one
  frame after each scroll-out/scroll-in; a formula that lays out wider than 8192px falls back to source
  text instead of panning; `- $$\frac ab$$` loses its bullet because the formula is extracted before
  the list is parsed.
- Measured: JVM 242/242, 41 suites, ktlint 0, Android Lint 1 (GradleDependency), release APK
  3,606,893 B. Every fix above has a test that was verified red by mutating the production line.

### pairing hardening, memo retention, a11y/i18n passes

- **A slow TLS client can no longer take the pairing session.** Over TLS the first `read()` is where
  JSSE runs the handshake, so the request wall clock could not run inside it and `soTimeout` bounds
  one read rather than a handshake: a peer dribbling a partial ClientHello held the single worker and
  the phone's real request was never accepted (page never loads, nothing said on the watch). Each
  request now runs on its own thread joined with a hard bound; pinned by
  `aDribblingClientCannotHoldTheSession`, verified red without the bound.
- **Certificate validity is fixed, not clock-derived.** A watch can boot with no real-time clock;
  `now - 7 days` landed in 1969, which UTCTime reads back as 2069 — an inverted window and
  `ERR_CERT_DATE_INVALID` on the phone. The window is now 2020..2049, inside UTCTime's range, and the
  certificate asserts nothing by date (it is self-signed and unknown to every client).
- **`close()` no longer self-joins** when the worker ends the session itself (five wasted seconds of a
  daemon thread), and the dead no-op tamper in `PairingServerTest` is gone.
- **The parse memo actually retains conversations.** The reader effect stored `rows` — the open
  conversation's messages — so the retention bound could never keep another one and History A -> B -> A
  re-parsed all of A. It merges now (`mergeParsed`), pinned by test and mutation-verified.
- **Deleting a provider no longer destroys a selection this build cannot decode.** The comparison used
  the decoded list only, so an id present solely in the stored document was treated as gone and
  overwritten with the first survivor.
- **Accessibility/localization:** the live status row ("Streaming…" / "Stopped · partial answer kept")
  now comes from resources instead of hardcoded English, and carries a polite live region so a screen
  reader learns when streaming starts or stops; link buttons no longer announce their URL twice or
  register a duplicate action; the "Ask anything" empty state waits for the conversation's parse so
  opening a long chat no longer flashes it.
- Honest scope: Compose behaviour in this list (live region, empty-state gating, link semantics) has no
  unit test in this repo and was not exercised on a device — only compiled and lint-checked.
- Measured: JVM 227/227, 38 suites, ktlint 0, Android Lint 1 (GradleDependency), release APK
  3,590,509 B.

### LAN pairing served over TLS

- **Pairing works in a browser again.** The page needed a secure context for `crypto.subtle` and was
  served over plain HTTP from a LAN IP, where it was measured absent (`isSecureContext === false`,
  `typeof crypto.subtle === "undefined"`), so the ECDH handshake could never run. The listener now
  mints a self-signed certificate per session and serves https; the phone shows its usual
  "not private" warning and the user accepts it. The certificate is written as DER in
  `settings/SelfSignedCert.kt` (~70 lines, no dependency, no BouncyCastle) and proven by parsing,
  verifying its own signature and completing a real TLS handshake in `SelfSignedCertTest`.
- Honest scope: the certificate is not trusted by anyone and the handshake stays unauthenticated —
  the capability token in the URL is still the authorisation. The phone-side click-through has not
  been exercised on a physical watch (no device available); the TLS handshake and the https page are
  measured on the JVM.

### output-cap and policy cuts are disclosed

- **A cut answer no longer looks finished.** The compatible adapter reported `finish_reason:
  "length"` as a clean completion (the only adapter that never disclosed a cut), Gemini reported a
  policy finish after visible text, and any unknown `finishReason`, as finished too; Anthropic failed
  a whole delivered answer when `stop_reason` was absent and saved a blank SUCCESS row when nothing
  arrived. Each now reports `Truncated` (SUCCESS + visible note) or fails.
- **The idle deadline is live again.** A blank SSE line with no data field behind it reset the 120 s
  bound, so `: ping` keepalives kept a stalled answer alive forever.
- **Renderer content loss, measured on the parser.** A top-level fence whose body mixed one plain
  line with marked ones had its list markers stripped (`- build` → `build`); a fence indented inside
  a nested list was invisible, so its `$$…$$` body was torn out as display math; tables built inside
  list items were dropped from the overflow scan, so a clamped table reported no hidden cells and the
  next table claimed its count. All four are pinned in `RendererFenceAndOverflowTest`.
- Reader: a drag no longer detaches follow on a conversation that fits the screen; History's rows,
  New chat and search hits are disabled while an answer is unsaved instead of closing History on a
  refused tap; a refused edit target reports the real reason; a Stop on retry/edit before its
  truncate ran no longer appends an empty STOPPED row over the finished answer.
- Measured: JVM 227/227, 38 suites, ktlint 0, Android Lint 1 (GradleDependency), release APK
  3,590,509 B.

### streaming re-parse coalesced (B3-03)

- **Streaming no longer re-parses the whole answer once per token.** The parse effect restarts on
  every emission, but a delta arrives far faster than a frame and the parse is non-cooperative once
  started, so each superseded run still parsed the entire accumulated prefix before discarding its
  result. A 12k-character answer reprocessed 4.27 million characters across 365 full re-parses. A
  one-frame throttle before the work lets the restart cancel the pending run first, collapsing a
  burst of deltas into a single parse.
- The throttle remembers when the last parse happened, so it is a throttle and not a debounce: a
  continuous stream still renders progressively instead of waiting for the provider to pause.
- Nothing is dropped: the final state is always parsed, and partial content still becomes visible
  within a frame of arriving. Completed conversations skip the wait entirely, because every row hits
  the memo.
- Scope, stated honestly: realistic answers already met the 250 ms budget before this change
  (realistic-long measured 230.1 ms). What was wrong is the wasted work — it was quadratic in delta
  count — and the synthetic stress cases (1-char deltas 781.8 ms, 64k answer 7620.7 ms) are where
  that quadratic cost was visible.
- Why not change the memo key: the same run reports a stable key parsing the identical 365 times, so
  the key was never the lever.
- Regression: `StreamingParseCoalescingTest` and `StreamingParseStarvationTest`, the former verified
  failing against the pre-fix loop and the latter pinning the debounce starvation at 0 parses.

### native math in release builds

- **LaTeX is typeset natively in release builds.** Previously the release variant rendered math as
  monospace source text and only debug typeset it. `jlatexmath-android` is now a runtime
  dependency; the release stub that returned `null` is gone.
- Licensing resolved: JLaTeXMath is GPL v2-or-later **with an independent-module linking
  exception**, which explicitly permits linking it from MIT code. The GPL text, the exception and
  a corresponding-source offer ship in `assets/legal/`.
- Safety behaviour unchanged: file-inclusion macros, macro definitions and unbalanced braces are
  still refused before the parser, and rendered output is bounds-checked.

### source published under MIT

- Application source released publicly under the **MIT license**.
- **Credential transport:** new LAN pairing page. The watch serves a one-time URL; you paste the key
  into a normal form on a phone or laptop. The payload is encrypted with ephemeral ECDH P-256 and
  AES-GCM, single-use, 120 s TTL, 16 KiB cap, foreground-only. Manual entry remains available.
- **Precise validation errors:** `Validate · uses API` now reports the actual cause — a rejected key
  reads "API key rejected", a missing model reads "Model unavailable" — instead of one message
  blaming three fields at once.
- Key normalization at the input boundary strips non-printable characters, so a pasted trailing
  newline no longer becomes an invisible unsavable character.
- Provider-prefix hint warns when a key's shape contradicts the selected provider. Advisory only;
  never blocks a save, and silent for compatible endpoints.

## 0.1.0-beta.4 — 2026-10-21

- Launcher mark replaced with **Thread**.
- Menu and reader bezel geometry tightened (worst ink radius 230.7 → 225.6 and 231.3 → 217.0 px).
- `Add Openai` → `Add OpenAI` label fix.

## 0.1.0-beta.2 — 2026-10-11

- First publicly distributed beta.

## 0.1.0 — validation candidate, 2026-10-10

Initial feature-complete candidate: four provider adapters (OpenAI Responses, Anthropic Messages,
Gemini GenerateContent, OpenAI-compatible Chat Completions), secure BYOK, dynamic model selection,
streaming with Stop, linear Retry/Edit, conversation history, keyboard and system voice intent,
structured reader with Markdown, tables, code, Unicode and horizontal pan, and the `Latest` control.

Native math typesetting remains debug-only; release builds use the source-fallback renderer.
