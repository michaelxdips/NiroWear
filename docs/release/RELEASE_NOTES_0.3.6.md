# NiroWear 0.3.6

Release date: 2026-11-28. Final `0.3.x` polish, animation, performance recovery, and two-step delete UX release on top of `0.3.5` with zero new dependencies.

## Artifact identity

- Package `com.nirowear`, `versionCode 22`, `versionName 0.3.6`, non-debuggable, minSdk 30, targetSdk 37.
- Signed with the NiroWear release key (`CN=NiroWear Release`), matching `0.1.1` through `0.3.5`, so upgrades install in place.
- Built and signed by `.github/workflows/release.yml` from the `v0.3.6` tag (`ktlintCheck`, `testDebugUnitTest`, `lintDebug`, and `RELEASE_NOTES_0.3.6.md` preflight all gate signing).

## What changed

- **Idle memory & draw-phase performance recovery (`WatchMetrics`, `MainActivity`, `ProviderScreen`, `baseline-prof.txt`):**
  - Replace Wear Material 3 `ScrollIndicator` allocations across Reader, History, and Providers with a draw-phase `WatchScrollIndicator` (`computeScrollThumb`) that fades in only while scrolling (`750 ms` idle fade-out, round bezel arc and rectangular edge bar, zero idle frames or offscreen layers).
  - Hoist the reader top and bottom gradient fade scrim `Brush` instances into module-level constants so scrolling avoids per-recomposition `Brush.verticalGradient` array allocations.
  - Eliminate the redundant turn-heading cast warning in `MainActivity` (`0` Kotlin compiler warnings across `app/src`) and expand `baseline-prof.txt` to pre-compile `WatchMetrics`, `ProviderScreen`, `ReaderTextSize`, and `ChatViewModel` hot paths (`assets/dexopt/baseline.prof = 8,022 B`).
- **Fluid Wear-native animations & micro-interactions (`MainActivity`, `DocumentBlock`):**
  - Add smooth `AnimatedContent` screen transitions (`fadeIn`/`scaleIn` `150 ms`, `fadeOut`/`scaleOut` `110 ms`) between Reader, Providers, History, and Composer/Edit screens.
  - Animate the `Latest` jump-to-bottom button (`AnimatedVisibility` scale + fade) and morph inline copy labels cleanly (`Copy answer` / `Copy` -> `Copied ✓` in teal for `1800 ms`) across answer footers and fenced code headers.
  - Show a compact live local-clock caption on the empty Home start state for instant glanceability.
- **Repaired & realigned two-step Delete buttons (`MainActivity`, `ProviderScreen`):**
  - Redesign `HistoryScreen` conversation deletion around `40.dp`-minimum rounded centered pills inside `AnimatedContent` + `FlowRow`: centered `Delete` pill when idle, transitioning to centered error-tinted `Tap again to delete` + `Cancel` pills with `5s` auto-disarm so narrow `384×384` round screens wrap cleanly without zero-width truncation.
  - Center `Validate`, `Save`, and `Delete` button labels in `ProviderScreen`, style `Delete` with a dark crimson container and error foreground, and enforce `5s` auto-disarm when armed.
  - Verified clean EN/`in-ID` parity (`160` `strings.xml` + `8` `renderer_strings.xml` `<string>` + `3` `<plurals>` = `171` entries) and visual layouts on disposable emulator across `384×384`, `466×466`, and `360×402`.

## Tested for this cut

- Pre-tag host verification: EN/`in-ID` localization parity (`160` `strings.xml` + `8` `renderer_strings.xml` `<string>` + `3` `<plurals>`), `:app:ktlintCheck` `0` violations, `:app:testDebugUnitTest` **`353` tests across `53` suites (`352` passed, `1` skipped `LiveProviderSmokeTest`, `0` failures)**, `:app:lintDebug` **`0` errors / `0` source warnings** (`7` dependency advisories), PR `#108` CI `jvm` (`6m23s`) + `instrumented` (`5m8s`, `28/28` smoke tests) green, and release APK (`versionCode 22`) contains `assets/dexopt/baseline.prof` (`8,022 B`) and excludes `RENDER_TORTURE_FIXTURE.md` (`fixture_in_release=False`).
- Multi-size emulator visual & UI-dump QA (`nirowear-b` at `384×384`, `466×466`, and `360×402`): confirmed `History` centered `Delete` pill and `Tap again to delete` + `Cancel` `FlowRow` alignment without truncation (`TapAgain=True Cancel=True` across all three viewports), plus `Providers` centered button bounds under `FLAG_SECURE`.
- Signed artifact (`v0.3.6`, published `2026-11-28T14:10:43Z`): `app-release.apk` **`4,181,675 B`**, SHA-256 **`1b5206448984bb8d85f45f5ad61bd7637b6eeb6923439b22cfae0b1409849f78`**, `CN=NiroWear Release`.
- Physical Xiaomi Watch 2 (`axolotlaxie`, API 34, `armeabi-v7a`) post-cut verification: in-place `v0.3.5 -> v0.3.6` upgrade **`0 FATAL`**, `versionCode=22`, `versionName=0.3.6`, non-`DEBUGGABLE`, `dumpsys nfc` clean (`nfc_has_nirowear=False`), Menu dump confirms `Providers / model`, `History`, `New chat`, `Text size` (and zero RenderLab items), cold start median **`564 ms`** (`665, 632, 564, 551, 553 ms`; `WaitTime` median **`577 ms`**), warm `HOT` median **`78 ms`** (`78, 86, 71, 75, 84 ms`; `WaitTime` median **`82 ms`**), idle Home **`TOTAL PSS 38,493 KB`** (`RSS 120,752 KB`, `SwapPss 375 KB`), post-Providers **`TOTAL PSS 51,852 KB`** (`RSS 138,760 KB`, `SwapPss 181 KB`), Providers 18-swipe `gfxinfo` **`494` frames, `2` janky (`0.40%`, legacy `0` / `0.00%`)** (`P50 5 ms, P90 14 ms, P95 14 ms, P99 14 ms`; GPU `P50 2 ms, P90 9 ms, P95 9 ms, P99 10 ms`), `Thermal Status: 0`, battery `level 60`, `temperature 325`. `0` open issues.
