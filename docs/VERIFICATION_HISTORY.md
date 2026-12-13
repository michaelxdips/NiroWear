# Verification History

Historical device, emulator, and benchmark records preserved from earlier releases (moved from
[README.md](../README.md) for `#132`). Live CI gates run per push/PR on [ci.yml](../.github/workflows/ci.yml).

## Release `v0.5.3` signed artifact & CI verification (2026-12-13)

- **Published signed release (`versionCode 29`, `versionName 0.5.3`, `main` commit `ec86863`, PR [`#174`](https://github.com/michaelxdips/NiroWear/pull/174), CI run [`49119580032`](https://github.com/michaelxdips/NiroWear/actions/runs/49119580032), release run [`49120493728`](https://github.com/michaelxdips/NiroWear/actions/runs/49120493728), `2026-12-13T14:23:33Z`)**:
  - `app-release.apk`: **`4,960,781 B`**, SHA-256 `C7465C5538CBEE69E80A3878F370DE0C760590F6A67FD76437BA41A06ABDFFB0`, signed with `CN=NiroWear Release, OU=Android, O=NiroWear, L=Jakarta, C=ID`, non-debuggable (`versionCode=29`, `versionName=0.5.3`).
  - PR [`#174`](https://github.com/michaelxdips/NiroWear/pull/174) CI [`49119580032`](https://github.com/michaelxdips/NiroWear/actions/runs/49119580032): `jvm` (`6m4s`) + `instrumented` Wear OS 5 API 34 `466×466` (`8m9s`, including `ChatDatabaseMigrationTest`, `NativeMathTest`, and `UnicodeSearchTest`).
  - Release [`49120493728`](https://github.com/michaelxdips/NiroWear/actions/runs/49120493728): `build-and-sign` (`5m21s`) + `publish` (`10s`) at [`releases/tag/v0.5.3`](https://github.com/michaelxdips/NiroWear/releases/tag/v0.5.3).
- **Physical Xiaomi Watch 2 (`axolotlaxie`, API 34, `466×466 @ 320 dpi`) in-place `v0.5.2 -> v0.5.3` upgrade**:
  - Preserved real conversations & Keystore-bound API keys; verified `package:com.nirowear` (`versionCode=29`, `versionName=0.5.3`, non-`DEBUGGABLE`, cert `107c07d8`) and clean `466×466` visual render + UI node hierarchy.
  - Cold start: `974`, `793`, `706 ms` (median **`793 ms`**, `WaitTime` `977 / 805 / 712 ms`, median **`805 ms`**); Warm `HOT`: `123`, `89`, `95 ms` (median **`95 ms`**, `WaitTime` `127 / 94 / 101 ms`, median **`101 ms`**).
  - Memory: idle **PSS `29,082 KB`**, **RSS `110,612 KB`**, **SwapPss `324 KB`**; Launch-window `gfxinfo`: `21` frames (`Janky frames: 9 (42.86%)`, `P50 32 ms`, `P90 125 ms`, `P95 400 ms`, `P99 450 ms`); `Thermal Status: 0`; **`0` `AndroidRuntime:E` / `FATAL EXCEPTION` / `SQLiteException` / `ANR` / `ChatReader` ART JIT `exceeds`** across `1,788` `logcat` lines.

## Release `v0.5.3` pre-tag host & API 34 emulator baseline (2026-12-13)

- **Host release gate (`versionCode 29`, `versionName 0.5.3`, `app-release-unsigned.apk` = `4,948,501 B`)**:
  - **0 Kotlin compiler warnings** across `compileDebugKotlin`, `compileReleaseKotlin`, `compileDebugUnitTestKotlin`, and `compileDebugAndroidTestKotlin`.
  - `:app:ktlintCheck`: **0** violations; `:app:lintDebug`: `No issues found.`; Pairing JS syntax OK (`17,563` chars); `python docs/licenses/verify.py --current`: `PASS` (`26` material hashes, `28` legal notice files, PSL asset matched).
  - `:app:testDebugUnitTest --rerun-tasks`: **452** tests across **63** suites (**451** passed, **0** failed, **0** errors, **1** skipped `LiveProviderSmokeTest`); EN/`in-ID` parity **479** / **479** `<string>` + `renderer_strings.xml` (**15** `<string>`, **4** `<plurals>` each).
  - `:app:assembleRelease`: **passed** (`assets/dexopt/baseline.prof = 9,075 B`, `baseline.profm = 1,098 B`, `mapping.txt = 54,643,443 B`, `RENDER_TORTURE_FIXTURE.md` absent).
- **Disposable API 34 (`sdk_gwear_x86_64`, `466×466 @ 320 dpi`, SwiftShader)**:
  - `NiroBoardMainActivityComposeTest` (`3/3`), `ComposerImeCommitTest` (`1/1`), `InputResultUiTest` (`8/8`), `ComposerSendReachabilityTest` (`2/2`), `HistoryReadFailureTest` (`1/1`), `UnicodeSearchTest` (`3/3`), `ChatDatabaseMigrationTest` (`1/1`), `ProviderSetupUiTest` (`6/6`), `PairingUiTest` (`1/1`) = **26/26** passed.
  - `NiroBoardComposeTest` (`22/22`) + `ReaderNavigationTest` (`7/7`) + `StoppedStatusUiTest` (`1/1`) + `MenuTargetUiTest` (`1/1`) + all 14 Renderer suites (`20/20`) = **51/51** passed (`696.53s`), with `0` `ChatReader` ART JIT instruction-limit warnings in `logcat` (total **77/77** instrumented tests passed).

## Release `v0.5.2` signed artifact & Xiaomi Watch 2 upgrade (2026-12-13)

- **Published signed release (`versionCode 28`, `versionName 0.5.2`, PR [`#172`](https://github.com/michaelxdips/NiroWear/pull/172), CI run [`49107854121`](https://github.com/michaelxdips/NiroWear/actions/runs/49107854121), release run [`49108698850`](https://github.com/michaelxdips/NiroWear/actions/runs/49108698850), `2026-12-13T12:26:41Z`)**:
  - `app-release.apk`: **`4,911,481 B`**, SHA-256 `28E1A856DE1DB13D8DBDE8D3BD851F1ECD07E94CD60D81386A299397CD4B7A4D`, signed with `CN=NiroWear Release, OU=Android, O=NiroWear, L=Jakarta, C=ID`, non-debuggable.
  - CI [`49107854121`](https://github.com/michaelxdips/NiroWear/actions/runs/49107854121): `jvm` (`7m5s`) + `instrumented` Wear OS 5 API 34 `466×466` (`7m55s`, including `UnicodeSearchTest`).
- **Physical Xiaomi Watch 2 (`axolotlaxie`, API 34, `466×466 @ 320 dpi`) in-place `v0.4.2 -> v0.5.2` upgrade**:
  - Preserved conversations & Keystore-bound API keys; uninstalled `com.nirowear.iconpreview` leaving only `package:com.nirowear` (`versionCode=28`, `versionName=0.5.2`, non-`DEBUGGABLE`, cert `107c07d8`).
  - Cold start: `1158`, `677`, `738 ms` (median **`738 ms`**, `WaitTime` median **`745 ms`**); Warm `HOT`: `95`, `111`, `89 ms` (median **`95 ms`**, `WaitTime` median **`101 ms`**).
  - Memory: idle **PSS `35,026 KB`**, **RSS `121,876 KB`**, **SwapPss `352 KB`**; Launch-window `gfxinfo`: `23` frames (`P50 25 ms`, `P90 105 ms`, `P95 450 ms`, `P99 500 ms`); `Thermal Status: 0`; **`0` `AndroidRuntime:E` / `FATAL EXCEPTION` / `SQLiteException`**.

## Release `v0.5.2` pre-tag host & API 34 emulator baseline (2026-12-13)

- **Host release gate (`versionCode 28`, `versionName 0.5.2`, `app-release-unsigned.apk` = `4,899,197 B`)**:
  - `:app:ktlintCheck`: **0** violations; `:app:lintDebug`: `No issues found.`; Pairing JS syntax OK (`17,563` chars).
  - `:app:testDebugUnitTest --rerun-tasks`: **448** tests across **62** suites (**447** passed, **0** failed, **0** errors, **1** skipped `LiveProviderSmokeTest`); EN/`in-ID` parity **479** / **479** `<string>` + `renderer_strings.xml` (**15** `<string>`, **4** `<plurals>` each).
  - `:app:assembleRelease`: **passed** (`assets/dexopt/baseline.prof = 7,870 B`, `baseline.profm = 1,083 B`, `mapping.txt = 55,438,875 B`, `RENDER_TORTURE_FIXTURE.md` absent).
- **Disposable API 34 (`sdk_gwear_x86_64`, `466×466 @ 320 dpi`, SwiftShader)**:
  - **Batch 1**: **28/28** passed (`NiroBoardComposeTest` `21/21`, `ReaderNavigationTest` `7/7`; `566.576s`).
  - **Batch 2**: **22/22** passed (`MathPaletteUiTest` `1/1`, `ComposerImeCommitTest` `1/1`, `InputControlsUiTest` `1/1`, `InputResultUiTest` `8/8`, `HistoryReadFailureTest` `1/1`, `MenuTargetUiTest` `1/1`, `UnicodeSearchTest` `2/2`, `PairingUiTest` `1/1`, `ProviderSetupUiTest` `6/6`; `415.288s`).
  - **Batch 3**: **21/21** passed across all 14 Renderer suites including updated `MathPanEndpointTest` (`58.046s`).

## Release `v0.5.1` pre-tag host, API 34 EN/ID emulator, R8 smoke & visual baseline (2026-12-09)

- **Host release gate (`versionCode 27`, `versionName 0.5.1`, `app-release-unsigned.apk` = `4,796,405 B`)**:
  - `:app:ktlintCheck`: **0** violations; `:app:lintDebug`: **0** errors / **0** source warnings (`GradleDependency=5`, `0` `UnusedResources`, `0` `PluralsCandidate`).
  - `:app:testDebugUnitTest --rerun-tasks`: **443** tests across **62** suites (**442** passed, **0** failed, **0** errors, **1** skipped `LiveProviderSmokeTest`); EN/`in-ID` parity **479** / **479** `<string>` + `renderer_strings.xml` (**11** `<string>`, **4** `<plurals>` each).
  - `:app:assembleRelease`: **passed** (`assets/dexopt/baseline.prof = 7,140 B`, `baseline.profm = 1,088 B`, `mapping.txt = 53,346,080 B`, `RENDER_TORTURE_FIXTURE.md` absent, `allowBackup=false`, `com.google.android.wearable` `required=false`, non-debuggable).
- **Disposable API 34 (`sdk_gwear_x86_64`, `466×466 @ 320 dpi`, SwiftShader)**:
  - **Post-final-edit `v0.5.1` verification (`en-US`)**: `NativeMathTest` **4/4**, `MathRtlPanTest` **2/2**, `ChatDatabaseMigrationTest` **1/1**, `NiroBoardComposeTest` **21/21**, `MathPaletteUiTest` **1/1**, `ModelSwitcherUiTest` **2/2** (`33.699s`).
  - **EN regression (`StoppedStatusUiTest` `1/1`, `StreamFinalizationTest` `3/3`, `HistoryReadFailureTest` `1/1`, `ComposerImeCommitTest` `1/1`, `StopButtonCenterTest` `1/1`, `CodeBlockPanCueTest` `1/1`, `LinkActionsTest` `1/1`, `QuoteSemanticsTest` `1/1`) & `id-ID` parity (`MathPaletteUiTest` `1/1`, `RendererLocalizationTest` `3/3`)**: passed (`4/4` `id-ID` in `49.18s`); earlier untouched UI/provider suites (`WideInlineMathTest`, `NiroBoardMainActivityComposeTest`, `StreamingUiTest`, `ReaderSemanticsTest`, `ReaderNavigationTest`, `RotaryInputTest`, `ProviderSetupUiTest`, `PairingUiTest`) passed **21/21**.
- **R8 release smoke & visual baseline (`nirowear-a`)**: Locally debug-signed release copy launched `LaunchState: COLD` (`TotalTime: 2699 ms` / `WaitTime: 2760 ms` first launch; `1687 ms` / `1807 ms` subsequent cold starts), walked Home, Menu, Voice/Math toggles, NiroBoard Alphabet (`niroboard_voice` Band 1 + Band 2 ```` ``` ```` + `?123` + `$`), Math `123` keypad, and `DraftReviewOverlay` `Source` (`$$$$` highlight) with **0** `AndroidRuntime:E` and visually verified 466 px bezel screenshots.

## Release `v0.5.0` pre-tag host, API 34 EN/ID emulator, R8 smoke & visual baseline (2026-12-09)

- **Host release gate (`versionCode 26`, `versionName 0.5.0`, `app-release-unsigned.apk` = `4,619,665 B`)**:
  - `:app:ktlintCheck`: **0** violations; `:app:lintDebug`: **0** errors / **0** source warnings (`GradleDependency:5`, `0` `UnusedResources`).
  - `:app:testDebugUnitTest --rerun-tasks`: **427** tests across **61** suites (**426** passed, **0** failed, **0** errors, **1** skipped `LiveProviderSmokeTest.streamsFromConfiguredEndpoint`); EN/`in-ID` string parity **451** / **451**.
  - `:app:assembleDebug`, `:app:assembleDebugAndroidTest`, & `:app:assembleRelease`: **passed** (`assets/dexopt/baseline.prof = 8,565 B`, `baseline.profm = 1,043 B`, `mapping.txt = 49,361,488 B`, `RENDER_TORTURE_FIXTURE.md` absent, `allowBackup=false`, `com.google.android.wearable` `required=false`, non-debuggable).
- **Disposable API 34 (`sdk_gwear_x86_64`, `466×466 @ 320 dpi`, SwiftShader)**:
  - **Post-final-edit NiroBoard & JLaTeXMath batch (`en-US`)**: **22/22** passed (`NativeMathTest` `3/3` including all-catalog JLaTeXMath sweep, `NiroBoardComposeTest` `15/15`, `NiroBoardMainActivityComposeTest` `3/3`, `MathPaletteUiTest` `1/1`; `50.452s`).
  - **Post-final-edit Indonesian locale (`id-ID`)**: **1/1** passed (`MathPaletteUiTest`; `14.006s`).
  - **Full `androidTest` suite (`HostDrivenGate` excluded, immediately prior to final `DraftReviewOverlay` `paneTitle` tweak)**: **110/110** passed (`1,334.431s`).
  - **R8 release smoke & visual check (`en-US`)**: locally signed smoke APK launched `COLD 797 ms` (`WaitTime 798 ms`), walked Menu, `Math keyboard`, Alphabet, `?123`, `\macro` autocomplete, Category Picker MRU Row 3, Matrix `[&]`/`[↵]` Band 2, and `DraftReviewOverlay` `Source` / `Clear?`, inspecting 7 bezel PNGs with **0** `AndroidRuntime:E` / `FATAL EXCEPTION`. (Physical Xiaomi Watch 2 `192.168.8.18:5555` was unreachable/offline during this session.)

## Release `v0.4.2` pre-tag host, API 34 EN/ID emulator, R8 smoke & Watch 2 preview baseline (2026-12-06)

- **Host release gate (`versionCode 25`, `versionName 0.4.2`, `app-release-unsigned.apk` = `4,484,137 B`)**:
  - `:app:ktlintCheck`: **0** violations; `:app:lintDebug`: **0** errors / **0** source warnings (`5` `GradleDependency` notices, `0` `WearBackNavigation`).
  - `:app:testDebugUnitTest --rerun-tasks`: **411** tests across **61** suites (**410** passed, **0** failed, **0** errors, **1** skipped `LiveProviderSmokeTest.streamsFromConfiguredEndpoint`).
  - `:app:assembleDebug`, `:app:assembleDebugAndroidTest`, & `:app:assembleRelease`: **passed** (`assets/dexopt/baseline.prof = 8,514 B`, `baseline.profm = 1,037 B`, `mapping.txt = 46,843,687 B`, `RENDER_TORTURE_FIXTURE.md` absent, `allowBackup=false`, `com.google.android.wearable` `required=false`).
- **Disposable API 34 (`sdk_gwear_x86_64`, `466×466 @ 320 dpi`, SwiftShader)**:
  - **Math/RTL re-verify (`en-US`)**: **4/4** passed (`MathRtlPanTest`, `NativeMathTest` `2/2`, `WideInlineMathTest`; `5.367s`).
  - **Batch 3 fixes re-verify (`en-US`)**: **25/25** passed after final Kotlin edits (`OpenAiPhaseStorageTest` `3/3`, `CompatibleChatTest` `4/4`, `InputResultUiTest` `8/8`, `ComposerImeCommitTest` `1/1`, `NiroBoardMainActivityComposeTest` `2/2`, `NiroBoardComposeTest` `7/7`; `49.288s`).
  - **Indonesian host-driven (`id-ID`)**: **2/2** passed (`IndonesianHeaderAndInputTest`, `IndonesianReaderNoticesTest`; `34.564s`).
  - **R8 release smoke test (`en-US`)**: signed unsigned release APK locally for emulator smoke, `COLD 1390 ms` (`WaitTime 1447 ms`), traversed Menu, `Math keyboard`, NiroBoard QWERTY -> Math Grid (`Σ`), and `Providers / model` (`R8_PROVIDERS_VISIBLE=True`), **0** `AndroidRuntime:E` crashes.
- **Xiaomi Watch 2 (`axolotlaxie`, API 34, `466×466 @ 320 dpi`) isolated `com.nirowear.iconpreview` torture & visual check**:
  - Verified 466px bezel screenshots across RenderLab `Full fixture` (`∇ × E = − ∂B/∂t`, 3×3 matrix, `FINAL-READER-MARKER.`), `Math` (inline `E = mc²`, normal distribution pan, `align*`), `Unicode`, NiroBoard `Math 123`, `Func`, and Band 2 live JLaTeXMath preview (`√`).
  - Torture pass (`Full fixture` 25+10 swipes, `Math`, `Unicode`, NiroBoard burst + `400`-event `monkey` exit `0`): `2,137` frames rendered, `166` janky (`7.77%`), `P50 13 ms`, `P90 28 ms`, `P95 40 ms`, `0` slow bitmap uploads, `TOTAL PSS 94,276 KB`, **0** crashes / `ANR` / `NativeMathRenderer` errors, then uninstalled `com.nirowear.iconpreview` leaving only `package:com.nirowear`.

## Release `v0.4.1` pre-tag host, API 34 EN/ID emulator & Watch 2 preview baseline (2026-12-05)

- **Host release gate (`versionCode 24`, `versionName 0.4.1`, `app-release-unsigned.apk` = `4,418,083 B`)**:
  - `:app:ktlintCheck`: **0** violations; EN/`in-ID` string parity: **361** entries (`347` + `11` + `3`, diff `0`).
  - `:app:testDebugUnitTest`: **399** tests across **61** suites (**398** passed, **0** failed, **0** errors, **1** skipped `LiveProviderSmokeTest.streamsFromConfiguredEndpoint`).
  - `:app:lintDebug`: **0** errors / **0** source warnings (`5` `GradleDependency` notices); `:app:compileDebugAndroidTestKotlin` & `:app:assembleRelease` **passed** (`assets/dexopt/baseline.prof = 8,312 B`, `baseline.profm = 998 B`, `RENDER_TORTURE_FIXTURE.md` absent, `ui-test-manifest` absent from `releaseRuntimeClasspath`).
- **Disposable API 34 (`sdk_gwear_x86_64`, `466×466 @ 320 dpi`, SwiftShader)**:
  - **English (`en-US`)**: **11/11** passed (`NiroBoardComposeTest` `5/5`, `NiroBoardMainActivityComposeTest` `2/2`, `MathPaletteUiTest` `1/1`, `InputControlsUiTest` `1/1`, `StopButtonCenterTest` `1/1`, `NativeMathTest` `1/1`; `31.241s`).
  - **Indonesian (`id-ID`)**: **8/8** passed (`NiroBoardComposeTest` `5/5`, `NiroBoardMainActivityComposeTest` `2/2`, `MathPaletteUiTest` `1/1`; `23.648s`).
- **Xiaomi Watch 2 (`axolotlaxie`, API 34, `466×466 @ 320 dpi`) isolated `com.nirowear.iconpreview` visual check**:
  - Verified 466px bezel screenshots for `Alphabet` QWERTY home page, `Math 123` keypad, and 2×4 Category Picker.

## Release `v0.4.0` signed artifact, Watch 2 upgrade & multi-API emulator matrix (2026-12-02)

- **Published signed release (`versionCode 23`, `versionName 0.4.0`, [release run `46915743954`](https://github.com/michaelxdips/NiroWear/actions/runs/46915743954), `2026-12-02T15:53:09Z`)**:
  - `app-release.apk`: **`4,342,571 B`**, SHA-256 `292C1FEFF708C150BE182F36A487A79C759569D7CF49AD4C5DD573509582A574`, signed with `CN=NiroWear Release`, non-debuggable.
  - Physical Xiaomi Watch 2 (`axolotlaxie`, API 34, `armeabi-v7a`) in-place upgrade over signed `v0.3.6`: `versionCode 23`, `LaunchState: COLD`, `TotalTime: 1068 ms`, `WaitTime: 1076 ms`, `0 FATAL`, `com.nirowear.iconpreview` uninstalled.
- **Multi-API disposable Wear OS emulator matrix (`466 x 466 px @ 320 dpi`, SwiftShader)**:
  - **API 30 (`sdk_gwear_x86`)**: **12/12** passed (`PairingUiTest`, `ByokPersistenceTest`, `SettingsRecoveryTest`, `NativeMathTest`; `14.149s`).
  - **API 33 (`sdk_gwear_x86_64`)**: **12/12** passed (`PairingUiTest`, `ByokPersistenceTest`, `SettingsRecoveryTest`, `NativeMathTest`; `12.497s`) after guarding `UiAutomation.clearCache()` behind `Build.VERSION.SDK_INT >= 34`.
  - **API 34 (`sdk_gwear_x86_64`)**: **20/20** passed across 7 classes (`MathPaletteUiTest`, `ModelSwitcherUiTest`, `PairingUiTest`, `ByokPersistenceTest`, `SettingsRecoveryTest`, `NativeMathTest`, `ProviderSetupUiTest`; `356.89s`).
  - **API 37 (`sdk_gwear_x86_64`)**: **14/14** passed across 6 classes (`PairingUiTest`, `MathPaletteUiTest`, `ModelSwitcherUiTest`, `ByokPersistenceTest`, `SettingsRecoveryTest`, `NativeMathTest`; `33.445s`); `dumpsys package com.nirowear` confirmed `ACCESS_LOCAL_NETWORK` installs `granted=false, flags=[ USER_SENSITIVE_WHEN_GRANTED|USER_SENSITIVE_WHEN_DENIED]` and transitions cleanly to `granted=true`.

## Release `v0.4.0` pre-tag host & Watch 2 preview baseline (2026-12-02)

- **Host release gate (`versionCode 23`, `versionName 0.4.0`, `app-release-unsigned.apk` = `4,330,291 B`)**:
  - `:app:ktlintCheck`: **0** violations; EN/`in-ID` string parity: **311** entries (`297` + `11` + `3`, diff `0`).
  - `:app:testDebugUnitTest`: **388** tests across **58** suites (**387** passed, **0** failed, **0** errors, **1** skipped `LiveProviderSmokeTest.streamsFromConfiguredEndpoint`).
  - `:app:lintDebug`: **0** errors / **0** source warnings (`4` `GradleDependency` notices); `:app:compileDebugAndroidTestKotlin` & `:app:assembleRelease` **passed** (`assets/dexopt/baseline.prof = 8,174 B`, `baseline.profm = 1,026 B`, `RENDER_TORTURE_FIXTURE.md` absent).
- **Xiaomi Watch 2 (`axolotlaxie`, API 34, `466×466 @ 320 dpi`, `armeabi-v7a`) isolated `com.nirowear.iconpreview` QA (uninstalled afterward)**:
  - Direct 1-step LAN HTTPS pairing on `wlan0` (`192.168.8.18`, `ifb0` excluded, zero SAS code, `Saved securely.`).
  - 466px circular bezel-masked visual inspection passed across `menu`, `composer`, `math-123`, `math-catpicker` (2×4 grid), `math-greek`, `math-tex` (`…{1}{2|}$` cursor visible + unclipped `\frac{1}{2}` inside `30.dp` `MathCanvas`), and `renderlab-math`; `Providers` top `Switch model`/`Edit / replace key` & `Select model` vertical provider switcher verified via XML bounds; `RenderLab · Math` `PSS 91,239 KB` (`RSS 160,404 KB`), `Thermal Status: 0`, `0 FATAL` in `logcat`.

## Release `v0.3.6` baseline (2026-11-28)

- **Watch 2 (`v0.3.6` signed release, `versionCode 22`, `4,181,675 B`, SHA-256 `1b5206448984bb8d85f45f5ad61bd7637b6eeb6923439b22cfae0b1409849f78`)**:
  - In-place upgrade over `v0.3.5`: `0 FATAL`, non-`DEBUGGABLE`, `nfc_has_nirowear=False`.
  - Cold start **564 ms** median (`665, 632, 564, 551, 553 ms`; `WaitTime` **577 ms**); warm `HOT` **78 ms** median (`78, 86, 71, 75, 84 ms`; `WaitTime` **82 ms**).
  - Memory: idle Home **PSS 38,493 KB** (`RSS 120,752 KB`, `SwapPss 375 KB`), post-Providers **PSS 51,852 KB**; `Thermal Status: 0`.
  - Scroll (Providers 18-swipe `gfxinfo`): **494 frames, 2 janky (0.40%, legacy 0.00%)** (`P50 5 ms / P90/P95/P99 14 ms`; GPU `P50 2 ms / P99 10 ms`).
- **AVD probes (`nirowear-b`, API 34, `466 x 466 px @ 320 dpi`, SwiftShader)**:
  - `O4` Room v2 -> v3 migration (200 conversations / 5,000 messages) in **286.48 ms**.
  - `J5` History search across 5,000 messages (50 queries): **0.53 ms** median, **4.15 ms** P95, **2.298 ms** warm max, **31.028 ms** first cold query; History scroll **2.23%** jank (`494` frames).
  - `J2` 18-swipe torture fixture scroll: **6.09%** jank (`460` frames); `J4` 4 KB stream parse **0.463 ms** P50 / **1.080 ms** P95.

## Xiaomi Watch 2 hardware runs (2026-11-16 through 2026-11-28)

Measurements recorded on physical Xiaomi Watch 2 (`axolotlaxie`, API 34, `466 x 466 px @ 320 dpi`, `armeabi-v7a`):

| Date & Build | Cold Start | Scroll / Render | Memory / Thermal | Suite & Defects |
|---|---|---|---|---|
| **2026-11-28 (`v0.3.5` signed release, `4,148,043 B`)** | **593 ms** median (`WaitTime` **599 ms**; warm HOT **65 ms**) | Providers 18-swipe **665 frames, 1 janky (0.15%)** (`P50 13 ms / P99 14 ms`) | **PSS 40,175 KB**, `RSS 125,224 KB`; `Thermal Status: 0` | `v0.3.4 -> v0.3.5` in-place upgrade `0 FATAL`, `versionCode 21`, non-`DEBUGGABLE` |
| **2026-11-28 (`v0.3.4` signed release, `4,076,023 B`)** | **520 ms** median (`WaitTime` **526 ms**; warm HOT **64 ms**) | Providers 18-swipe **216 frames, 0 janky (0.00%)** (`P50 5 ms / P99 8 ms`) | **PSS 26,134 KB**, `RSS 107,016 KB`; `Thermal Status: 0` | `v0.3.3 -> v0.3.4` in-place upgrade `0 FATAL`, `versionCode 20` |
| **2026-11-27 (`v0.3.3` signed release, `4,076,023 B`)** | **516 ms** median (`WaitTime` **550 ms**; warm HOT **79 ms**) | Providers 18-swipe **209 frames, 0 janky (0.00%)** (`P50 5 ms / P99 10 ms`) | **PSS 22,060 KB**, `RSS 107,312 KB`; `Thermal Status: 0` | `v0.3.2 -> v0.3.3` in-place upgrade `0 FATAL`, `versionCode 19` |
| **2026-11-26 (`v0.3.2` signed release, `3,778,806 B`)** | **721 ms** median (`WaitTime` **728 ms**) | — | — | `InputResultUiTest` **8/8**, `CompatibleChatTest` **4/4**, `ReaderNavigationTest` **7/7**, `PairingUiTest` **1/1**; `#62` & `#84` closed |
| **2026-11-26 (`v0.3.1` signed release)** | **694 ms** median (warm HOT **71 ms**) | Idle `54` frames (`15 ms` P50, `25 ms` P95) | **PSS 31,575 KB**, `RSS 119,780 KB`; `Thermal Status: 0` | `20` UI/renderer classes + `measuredAnswers...` PASS |
| **2026-11-17 (`23efc01` debug build)** | **4375.5 ms** median (fixed in `#65`) | Adreno scroll **761 frames, 9 janky (1.18%)** | 20-min stress **PSS 73,642 -> 76,949 KB** | **38/45** per-class sweep (`4` teardown crashes reconciled in `#84`) |
| **2026-11-16 (`v0.2.1` signed release)** | **723 ms** median | — | — | **25/43** per-class (`11` ADB drops) |

## Pre-hardware CI baseline (2026-12-02, PR `#155`, `e8c6d1b`)

- **GitHub Actions `full_suite=true` ([run `46831727500`](https://github.com/michaelxdips/NiroWear/actions/runs/46831727500), Wear OS 5 API 34 `466 x 466` round emulator)**:
  - `jvm`: **passed** (`6m7s`) — local Gradle gate on the same commit ran `383` unit tests (`382` passed, `0` failed, `1` skipped `LiveProviderSmokeTest.streamsFromConfiguredEndpoint`), `ktlintCheck`, `lintDebug`, and `assembleRelease` cleanly.
  - `instrumented (Wear OS 5, API 34, 466x466)`: **passed** (`24m35s`) — `88` tests (`88` passed, `0` failures, `0` errors, `0` skipped).
- Scope covered in PR `#155` (`#111`, `#122`, `#124`, `#125`, `#133`, `#134`, `#152` items 3–4, plus `#127` weekly cron trigger and strict `scripts/instrumentation-xml.py` full-suite fail gate). Physical Watch 2 off-ADB hardware verification remains tracked under `#152`.
