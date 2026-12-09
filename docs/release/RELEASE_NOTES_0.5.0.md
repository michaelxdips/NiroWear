# NiroWear 0.5.0

Release date: 2026-12-09. NiroBoard Next-Gen smart watch keyboard & STEM workflow upgrade, comprehensive hidden bug & parser hardening, and expanded JVM + JLaTeXMath/Compose verification.

## Artifact identity

- Package `com.nirowear`, `versionCode 26`, `versionName 0.5.0`, non-debuggable, `minSdk 30`, `targetSdk 37`, signed with `CN=NiroWear Release` by [`.github/workflows/release.yml`](https://github.com/michaelxdips/NiroWear/blob/main/.github/workflows/release.yml) (upgrades in place over `0.1.1` through `0.4.2`).
- Pre-tag local unsigned release verification: `app-release-unsigned.apk` (`4,619,665 B`, `assets/dexopt/baseline.prof = 8,565 B`, `assets/dexopt/baseline.profm = 1,043 B`, `mapping.txt = 49,361,488 B`, `RENDER_TORTURE_FIXTURE.md` absent, `allowBackup=false`, `com.google.android.wearable` `required=false`, non-debuggable).

## What changed

- **Smart typing, gestures & touch physics (`MathPaletteScreen`, `NiroBoardController`, `MathPalette`):**
  - Added container-level `AlphabetGridTouchArbiter` across both QWERTY and `?123` 3-row grids with zero horizontal dead gaps, `-2.dp` vertical thumb bias, `12.dp` horizontal edge absorption on outer keys, live slide-to-correct preview popup, `18.dp` vertical swipe-out cancel, and stationary `360 ms` secondary triggers.
  - Upgraded `ScrubbableSpacebarKey` with horizontal caret scrubbing (`BeginDeferredPageSwitch` / `SettleDeferredPageSwitch` hysteresis across `$` boundaries) and `420 ms` long-press `↵` newline insertion.
  - Upgraded `RepeatableUtilityKey` (`⌫`, `←`, `→`) with `20.dp` touch slop, deferred mid-hold page locking, `arrowRepeatStep` word-jump acceleration, and `NiroBoardHaptics` tactile differentiation.
  - Added double-tap Shift → Caps Lock, empty-draft shift reset, `?123` auto-return on Space, smart punctuation space-sliding (`insertSmartPunctuation`), and smart pair auto-close / overtype-skip / paired backspace (`insertSmartPair`, `backspaceSmartPair`) across `()`, `[]`, `{}`, and `""`.
  - Fixed `computeAlphabetBoardMetrics` ultra-compact dial sizing (`minKeyHeight = 22` and compact action spacing for `heightDp <= 185`, fitting `180×180 dp` screens with `0` clipping), unified `KeyPreviewPopupOverlay` compact threshold, `rawFontScale` handling under `KeycapDensity`, and `down.isConsumed` fling-stop guarding.
- **STEM power-user intelligence (`MathPalette`, `ProviderSettings`, `MathPaletteScreen`):**
  - Added `LatexMacroIndex` contextual `\macro` autocomplete strip inside fixed-height Band 2 (`0 dp` vertical growth) plus Hold `$/TeX` (`\` inside math switching directly to Alphabet from the Math page; `$$$$` outside math).
  - Added reversible ASCII-to-LaTeX math shorthands (`->`, `=>`, `<=`, `>=`, `!=`, `+-`, `-+`, `~=`, `<<`, `>>`, `...`) with `MathUndoStack` v2 word-level grouping (`maxDepth = 40`), 2-step shorthand undo, and long-press `↶` → Redo.
  - Added environment-aware `[&]` (`insertEnvCell`) and `[↵]` (`insertEnvRow` / Hold `⇥`) chips when inside `\begin{bmatrix|pmatrix|vmatrix|cases|aligned|...}`, plus automatic inline-to-display `$$...$$` promotion on multi-line environments (`insertNewline`).
  - Persisted MRU math symbol history in `ProviderSettings` (`mathMruIds`, `recordMathMru`) and surfaced a 5-chip MRU row (`MathMruCatalog`) in Row 3 of the Category Picker on standard dials (`visibleGridRows >= 3`).
  - Expanded JLaTeXMath 0.2.0-verified symbols and programming keys: distinct `φ` (`\varphi`) vs `ϕ` (`\phi`), `Ξ`/`υ`/`ϑ`/`ϱ`, `°`/`ℏ`/`⊕`/`⊗`/`⊖`/`†`/`⊥`/`⊤`/`∥`, `≃`/`≅`/`⪯`/`⪰`/`≢`/`∣`, `∋`/`⊃`/`⊇`/`⋃`/`⋂`/`∃!`/`∵`/`⋀`/`⋁`, `⟹`/`⟺`/`↪`/`→{}`/`←{}`/`⇑`/`⇓`, `ⁿ√x`/`‖x‖`/`⟨x⟩`/`⌊x⌋`/`⌈x⌉`/`txt`/`∬`/`ẋ`/`x̃`/`x̲`/`bf`/`bmatrix`/`vmatrix`/`⋮`/`⋱`, `\arcsin`/`\arccos`/`\arctan`/`\log_2`/`\max`/`\min`/`ℂ`/`ℚ`/`𝔼`/`ℙ`/`𝒪`/`det`/`tr`/`gcd`/`mod`, `` ` ``, ```` ``` ````, `↵` newline key, `KEYPAD $ -> \$`, `cases &` slot, `sec_var_i/j/k/q/z`, and `forceMathWrap = true` on `a`/`s` math secondaries.
- **Draft Review, Composer lifecycle & parser hardening (`MainActivity`, `MathSpanScanner`, `MathPaletteEditor`):**
  - Upgraded `DraftReviewOverlay` with a `PREVIEW ↔ SOURCE` segmented toggle, `1:1` `drawWithContent` caret rendering, tap-to-move-caret, double-tap-to-edit, `[⇤]`/`[⇥]` jump buttons, and a `2500 ms` 2-tap `Clear?` guard with `paneTitle` accessibility.
  - Replaced char-count truncation in `DraftPreviewBox` with `TextMeasurer` pixel windowing (CJK/emoji safe) and teal `↵` indicators; added `\n -> ↵` `VisualTransformation` in system-keyboard `BasicTextField` while keeping `singleLine = true` and `ImeAction.Send`.
  - Latched `MainActivity` `ComposerExitSnapshot` / `ComposerSessionTracker` across the `110 ms` `AnimatedContent` close transition to prevent `"Resend"` -> `"Send"` flash or stray duplicate taps, and reset `punctuationLayer` / `deferPageSwitch` on composer entry.
  - Fixed 5 `MathSpanScanner` edge cases (`trailingSpaceOk` vs `validCloseFollower`, editing leading space `$ |$`, `inTableRow` refresh after multiline backticks and `$$...$$`, table-row `$$...$$` / `\[...\]` scan caps & `activeEmpty`, and `>` blockquote stripping before fence matching) plus `MathPaletteEditor` `FENCED_MATH`, `$\$$`/`\\(\\)`/`$$$$`/`\sinz` boundaries, two-stage `⇥` exit across `\sqrt[]{}` & `\right\|`, and `BreakIterator` grapheme/surrogate safety.

## Tested for this cut

- Pre-tag host verification (after final Kotlin & resource edit):
  - `:app:ktlintCheck`: **`0`** violations; `:app:lintDebug`: **`0`** errors / **`0`** source warnings (`GradleDependency:5` notices, `0` `UnusedResources`).
  - `:app:testDebugUnitTest --rerun-tasks`: **`427`** tests across **`61`** suites (**`426`** passed, **`0`** failed, **`0`** errors, **`1`** opt-in skipped `LiveProviderSmokeTest.streamsFromConfiguredEndpoint`).
  - `:app:assembleDebug`, `:app:assembleDebugAndroidTest`, & `:app:assembleRelease`: **passed** (`app-release-unsigned.apk` **`4,619,665 B`**, `versionCode=26`, `versionName=0.5.0`, non-debuggable, `assets/dexopt/baseline.prof = 8,565 B`, `assets/dexopt/baseline.profm = 1,043 B`, `mapping.txt = 49,361,488 B`, `RENDER_TORTURE_FIXTURE.md` absent, EN/`in-ID` string parity `451` / `451`).
- Disposable Wear OS API 34 round emulator (`nirowear-a` / `sdk_gwear_x86_64`, `466×466 @ 320 dpi`, SwiftShader):
  - **Post-final-edit NiroBoard & JLaTeXMath verification (`en-US`):** **`22/22`** passed (`NativeMathTest` `3/3` including all-catalog render sweep, `NiroBoardComposeTest` `15/15`, `NiroBoardMainActivityComposeTest` `3/3`, `MathPaletteUiTest` `1/1`; `50.452s`).
  - **Post-final-edit Indonesian locale parity (`id-ID`):** **`1/1`** passed (`MathPaletteUiTest`; `14.006s`).
  - **Full `androidTest` suite (`HostDrivenGate` excluded, run immediately prior to the final `paneTitle` accessibility attribute):** **`110/110`** passed (`1,334.431s`).
  - **R8 release smoke & visual check (`en-US`):** locally signed smoke APK launched `COLD 797 ms` (`WaitTime 798 ms`), walked Menu, `Math keyboard` toggle, Alphabet, `?123`, `\macro` autocomplete (`\det`/`\deg`), Category Picker MRU Row 3, Matrix `[&]`/`[↵]` Band 2, and `DraftReviewOverlay` `Source` / `Clear?` with **`0`** `AndroidRuntime:E` / `FATAL EXCEPTION`, capturing and inspecting 7 bezel screenshots cleanly. (Physical Xiaomi Watch 2 `192.168.8.18:5555` was unreachable/offline during this session.)
