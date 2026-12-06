# NiroWear 0.4.2

Release date: 2026-12-06. Math rendering pipeline overhaul, live JLaTeXMath hardening, NiroBoard & composer reliability fixes, Wear OS swipe-to-dismiss alignment, updated third-party notices & baseline profiles, and expanded automated + R8 release verification.

## Artifact identity

- Package `com.nirowear`, `versionCode 25`, `versionName 0.4.2`, non-debuggable, minSdk 30, targetSdk 37, signed with `CN=NiroWear Release` by [`.github/workflows/release.yml`](https://github.com/michaelxdips/NiroWear/blob/main/.github/workflows/release.yml) (upgrades in place over `0.1.1` through `0.4.1`).
- Pre-tag local unsigned release verification: `app-release-unsigned.apk` (`4,484,137 B`, `assets/dexopt/baseline.prof = 8,514 B`, `assets/dexopt/baseline.profm = 1,037 B`, `mapping.txt = 46,843,687 B`, `RENDER_TORTURE_FIXTURE.md` absent, `allowBackup=false`, `com.google.android.wearable` `required=false`, non-debuggable).

## What changed

- **Math rendering pipeline overhaul (`NativeMathRenderer`, `NativeMathGuard`, `MathSpanScanner`, `ResponseParser`, `DocumentBlock`, `MathContent`):**
  - Promoted ```` ```math ```` and ```` ```katex ```` code fences as well as qualified pure-math ```` ```latex ```` / ```` ```tex ```` fences (`extractPromotableFenceMath`, `<= 4096` chars, rejecting document preambles, comments, nested math delimiters, and prose fences), and added bare `\begin{env}...\end{env}` display math environment detection (`BARE_MATH_ENVS`) synced between `ResponseParser` and `MathSpanScanner`.
  - Fixed `$...$` inline currency vs math disambiguation (`isCurrencyOpenSpan`, keeping `$n$th`, `$0$s`, `$q_0$nya`, and `$0^-$` intact), ignored `|` inside backticks/math delimiters in `isTableRow`, fixed `stripQuoteContinuation`, list-item mid-line math depth/dedent, quoted list markers, and `$$$` parity.
  - Protected `NativeMathRenderer.layoutToFitLocked` with `withContext(NonCancellable)` inside `mutex` so coroutine cancellation can no longer orphan JLaTeXMath work or corrupt shared static maps; added `Outcome.TransientError` (so `OutOfMemoryError`/`RejectedExecutionException` never poison the miss cache), 1 retry after `150 ms` on `TimedOut`, raised limits (`CACHE_ENTRIES = 256`, `PREVIEW_CACHE_ENTRIES = 24`, `MAX_HEIGHT = 4096`, `MAX_PIXELS = 12_000_000L`, `6_000 ms` cold / `3_000 ms` warm timeout), exact horizontal inset math + 2-step shrink retry, and `\DeclareMathOperator` guard in `NativeMathGuard`.
  - Expanded `normalizeLatexForJLatexMath`: unconditional Unicode pre-pass (`′`, `″`, `⪯`/`≦`/`≧`, `≫`, `∋`, `•`, `∗`, `∆`, `Ω`, `⅔`, ZWSP, Unicode sub/superscripts), empty-line stripping, `ENV_STAR_MAP`, `rcases`/`drcases`, `alignat`/`alignedat`, `{p,b,B,v,V}smallmatrix`, optional `[tbcrl]` alignment, `array`/`tabular` `[pmb]{...}` colspecs, Greek/ASCII `% & @ $` sanitization inside `\text{...}`, stray `@ -> \@`, `\\[4pt]` strip, `\operatorname*`, `\cancel`/`\cancelto`, `\color`/`\textcolor` unwrap, balanced `\tag`, and missing delimiters/relations/operators/arrows.
  - Batched paragraph inline math resolution via `rememberMathList(content)` in `DocumentBlock` (eliminating per-span cancellation storms and O(N^2) reflows), passed `preResolvedDrawable`, forwarded `semanticsHeading` / `textColor`, added `end = 6.dp` padding to `MathCanvas` inside horizontal scroll boxes, and preserved scoped `.systemGestureExclusion()` when scrollable.
- **Composer, History, lifecycle & Watch UX reliability (`MainActivity`, `ChatViewModel`, `ChatDatabase`):**
  - Preserved standard Wear OS swipe-to-dismiss (`Theme.DeviceDefault.NoActionBar`) with zero `WearBackNavigation` lint warning while extending `FLAG_KEEP_SCREEN_ON` across active composing as well as response streaming.
  - Guarded `ON_PAUSE` dirty-draft persistence (`lastPersistedDraft` dedup + `activity?.isFinishing != true`) so backgrounding/ambient transitions keep unsaved edits without launching orphan Room writes across Activity teardown; added `Voice` failure notices, bounded SQLite `searchMessages` snippet queries with `CancellationSignal`, transactional `editAndAdmit`/`retryAndAdmit`, History `deletingIds` busy guard, and kept `@Insert` `ABORT` rollback integrity on `insertOpenAiPhases`.
  - Polished NiroBoard visual geometry on 466px dials: optically centered `←`/`→`/`⇥` arrow glyphs (`opticalYOffsetDp`), uniform `12.sp` lowercase `FUNCTIONS` labels (`sin`/`cos`/`tan`/`log`/`ln`/`exp`), corner-radius-scaled secondary hint insets (`4.5.dp`/`1.5.dp`), and `?123` layer toggle across EN/ID.
- **Legal notices, baseline profile & R8 readiness (`THIRD_PARTY_NOTICES.md`, `ANDROIDX-NATIVE-NOTICES.txt`, `baseline-prof.txt`):**
  - Synced dependency notice versions (`autolink-java 0.12.0`, `Kotlin standard library 2.4.10`, `AndroidX DataStore 1.3.0`) and expanded `baseline-prof.txt` preloads across NiroBoard, `MathPalette`, `ChatDatabase`, `DocumentBlock`, `MathSpanScanner`, and `NativeMathRenderer`.

## Tested for this cut

- Pre-tag host verification:
  - `:app:ktlintCheck`: **`0`** violations; `:app:lintDebug`: **`0`** errors / **`0`** source warnings (`5` `GradleDependency` notices, `0` `WearBackNavigation`).
  - `:app:testDebugUnitTest --rerun-tasks`: **`411`** tests across **`61`** suites (**`410`** passed, **`0`** failed, **`0`** errors, **`1`** skipped `LiveProviderSmokeTest.streamsFromConfiguredEndpoint`).
  - `:app:assembleDebug`, `:app:assembleDebugAndroidTest`, & `:app:assembleRelease`: **passed** (`app-release-unsigned.apk` **`4,484,137 B`**, `versionCode=25`, `versionName=0.4.2`, non-debuggable, `assets/dexopt/baseline.prof = 8,514 B`, `assets/dexopt/baseline.profm = 1,037 B`, `mapping.txt = 46,843,687 B`, `RENDER_TORTURE_FIXTURE.md` absent).
- Disposable Wear OS API 34 round emulator (`nirowear-a`, `466×466 @ 320 dpi`, SwiftShader):
  - **Batch 3 fixes re-verify (`en-US`, after final Kotlin edits):** **`25/25`** passed (`OpenAiPhaseStorageTest` `3/3`, `CompatibleChatTest` `4/4`, `InputResultUiTest` `8/8`, `ComposerImeCommitTest` `1/1`, `NiroBoardMainActivityComposeTest` `2/2`, `NiroBoardComposeTest` `7/7`; `49.288s`).
  - **Math/RTL re-verify (`en-US`):** **`4/4`** passed (`MathRtlPanTest`, `NativeMathTest` `2/2`, `WideInlineMathTest`; `5.367s`).
  - **Indonesian host-driven (`id-ID`):** **`2/2`** passed (`IndonesianHeaderAndInputTest`, `IndonesianReaderNoticesTest`; `34.564s`).
  - **R8 release smoke test (`en-US`):** `COLD 1390 ms` launch (`WaitTime 1447 ms`), traversed Menu, `Math keyboard`, NiroBoard QWERTY -> Math Grid (`Σ`), and `Providers / model` (`R8_PROVIDERS_VISIBLE=True`) with **`0`** `AndroidRuntime:E` / `FATAL EXCEPTION`.
- Physical **Xiaomi Watch 2 (`axolotlaxie`, API 34, `466×466 @ 320 dpi`, `armeabi-v7a`)** isolated `com.nirowear.iconpreview` visual check: captured and verified 466px bezel screenshots across RenderLab `Math` long fraction, NiroBoard `Math 123` grid, and Band 2 live JLaTeXMath preview (`√`), then uninstalled `com.nirowear.iconpreview` (`package:com.nirowear` only).
