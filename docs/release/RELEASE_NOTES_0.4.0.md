# NiroWear 0.4.0

Release date: 2026-12-02. Hybrid Math Keyboard upgrade, unified single-control Model Switcher & Key Editor, direct 1-step LAN HTTPS pairing with improved Wi-Fi address selection, adapter/renderer hardening, and round-bezel Xiaomi Watch 2 visual polish (`0` new dependencies).

## Artifact identity

- Package `com.nirowear`, `versionCode 23`, `versionName 0.4.0`, non-debuggable, minSdk 30, targetSdk 37.
- Signed release APK (`app-release.apk`): **`4,342,571 B`**, SHA-256 `292C1FEFF708C150BE182F36A487A79C759569D7CF49AD4C5DD573509582A574`, published `2026-12-02T15:53:09Z` and signed with `CN=NiroWear Release` by [`.github/workflows/release.yml`](https://github.com/michaelxdips/NiroWear/actions/runs/46915743954) (matching `0.1.1` through `0.3.6`, so upgrades install in place).
- Pre-tag local unsigned release verification: `app-release-unsigned.apk` (`4,330,291 B`, `assets/dexopt/baseline.prof` `8,174 B`, `assets/dexopt/baseline.profm` `1,026 B`, `RENDER_TORTURE_FIXTURE.md` absent).

## What changed

- **Hybrid Math Keyboard & round-bezel UX (`MathPalette`, `MathPaletteScreen`, `MainActivity`):**
  - Context-aware hybrid insertion in `MathPaletteEditor`: outside math blocks (`$...$`), Greek letters, operators, relations, logic/set symbols, arrows, and sets (`ℝ`, `ℤ`, `ℕ`) insert native Unicode (`α`, `π`, `≤`, `∞`, `∈`, `→`, `ℝ`) and functions insert natural call syntax (`sin(`, `ln(`); inside math blocks, buttons insert JLaTeXMath-safe LaTeX (`\alpha`, `\leq`, `\mathbb{R}`, `\sin`) with smart spacing between trailing-letter commands and letters/commands.
  - Structure buttons (`a/b`, `√x`, `xⁿ`, `xₙ`, `|x|`, `∑`, `∫`, `lim`, `vec`, `pmatrix`, `cases`, `aligned`) stay single-line, auto-wrap in `$ ... $` outside math, support selection wrapping into the first slot, place initial carets cleanly inside `\left|\right|` and `\begin{...}` cells, and advance across `{}`, `&`, `\\`, `\right|`, and `$` via `jumpNextSlot`. Fixed empty `$$` caret scanning when toggling empty math delimiters.
  - Redesigned `MathPaletteScreen` for the 466×466 round watch bezel: centered top `[Sym/TeX]` delimiter toggle pill + ellipsis-budgeted sliding-window draft preview (`maxChars = 9` so the `|` cursor always remains visible), clipped `30.dp` live `MathCanvas` preview (`10.5.sp`), chord-safe `‹ [category ▾] ›` stepper with a 2×4 full-category picker grid (eliminating edge clipping and half-sliced symbol rows), pinned soft-pill utility bar (`←`, `→`, `⇥`, `⌫`, reactive `↶`), centered `ABC`/`Send` pills, and a circular `Σ` trigger beside `Send` in `MainActivity`.
- **Unified Model Switcher & Providers UX (`ProviderScreen`, `MainActivity`):**
  - Consolidated switching into one `Switch model` button in `Menu` and at the top of `Providers` (`Edit / replace key` right beside it, active profile sorted first, compact 2×2 `Add provider` grid with centered labels).
  - Replaced edge-clipped horizontal provider chips in `Select model` (`Switch model` picker) with an inline vertical pill switcher (`<Provider> · Change`) plus auto-discovery, manual model filter/override, and softened `14.dp` filter input.
- **Direct 1-step LAN pairing & Wear Wi-Fi selection (`LanAddress`, `PairingWifiSession`, `PairingServer`, `ProviderScreen`):**
  - Removed the blocking 6-digit SAS confirmation code step while preserving ECDH P-256 + HKDF-SHA256 (`nirowear-pairing-v1`) + AES-256-GCM encryption bound to the capability token, `FLAG_KEEP_SCREEN_ON`, and updated `"Tap Advanced → Proceed in browser"` guidance.
  - Excluded `ifb*` (`COMPANION_PROXY`), `sit*`, `gre*`, `veth*`, and `/32` host-only prefixes (`isLanPrefixLength`) in `LanAddress` / `PairingWifiSession`, switched `boundNetwork` checks from `===` to `==` for Binder-unparceled `Network` handles, added atomic `isLost` teardown guards, and cleared stale job races across `Validate`, `Fetch`, `Save`, and `Delete`.
- **Provider, Streaming, & Renderer hardening (`ProviderHttp`, `OpenAi*`, `GeminiProvider`, `AnthropicProvider`, `NativeMathRenderer`, `ResponseParser`, `ChatViewModel`):**
  - Parameterized `ProviderHttp.fetch(..., maxBytes)` using `8 MiB` for `/models` discovery (supporting OpenRouter-sized catalogs), added top-level `JsonArray` and `models` discovery shapes in `OpenAiCompatibleProvider`, tolerated `choices: null` / empty `function_call: {}` / whitespace around `[DONE]` while preserving strict malformed-payload rejection, and emitted `Working` on non-`text_delta` chunks (such as `citations_delta`) in active Anthropic text blocks.
  - Made `NativeMathRenderer.layoutBounded()` non-blocking with executor replacement on timeout, extended `findMidlineDisplay()` + `lastStableCut()` for mid-line `\[...\]` display math, fixed streaming `Stop` button full-width alignment, and guarded `editAttemptSawGenerating`, `userScrolled`, `loadedConversationId`, and `withFrameNanos` scroll tracking.

## Tested for this cut

- Pre-tag host verification:
  - EN/`in-ID` localization parity: **`297`** `strings.xml` + **`11`** `renderer_strings.xml` `<string>` + **`3`** `<plurals>` = **`311`** entries (`0` key diff).
  - `:app:ktlintCheck`: **`0`** violations.
  - `:app:testDebugUnitTest`: **`388`** tests across **`58`** suites (**`387`** passed, **`0`** failed, **`0`** errors, **`1`** skipped `LiveProviderSmokeTest.streamsFromConfiguredEndpoint`).
  - `:app:lintDebug`: **`0`** errors / **`0`** source warnings (`4` `GradleDependency` notices).
  - `:app:compileDebugAndroidTestKotlin` & `:app:assembleRelease`: **passed** (`app-release-unsigned.apk` **`4,330,291 B`**, `versionCode=23`, `versionName=0.4.0`, `assets/dexopt/baseline.prof = 8,174 B`, `assets/dexopt/baseline.profm = 1,026 B`, `RENDER_TORTURE_FIXTURE.md` absent).
- Physical **Xiaomi Watch 2 (`axolotlaxie`, API 34, `armeabi-v7a`, `466×466 @ 320 dpi`)** verification:
  - Isolated `com.nirowear.iconpreview` QA (uninstalled afterward): direct 1-step LAN HTTPS pairing (`wlan0` `192.168.8.18`, zero SAS code, `Saved securely.`), visually inspected 466px circular bezel-masked screenshots across Menu, Composer (`Σ` + `Send`), Math `123`, Math 2×4 Category Picker, Math `Greek` (`α|` Unicode), and Math `TeX` (`…{1}{2|}$` cursor + unclipped `\frac{1}{2}` inside `30.dp` `MathCanvas`), plus `Providers` (`Switch model` & `Edit / replace key` at top), `Select model` vertical provider switcher (`OpenAI · Change`), and `RenderLab · Math` (`PSS 91,239 KB`, `RSS 160,404 KB`, `Thermal Status: 0`, `0 FATAL` in `logcat`).
  - Post-cut signed `v0.4.0` upgrade in-place over signed `v0.3.6` (`versionCode=23`, `LaunchState: COLD`, `TotalTime: 1068 ms`, `WaitTime: 1076 ms`, `0 FATAL`).
- Multi-API disposable Wear OS emulator verification (`466×466 @ 320 dpi`, SwiftShader):
  - API 30 (`sdk_gwear_x86`): `12/12` passed (`PairingUiTest`, `ByokPersistenceTest`, `SettingsRecoveryTest`, `NativeMathTest`).
  - API 33 (`sdk_gwear_x86_64`): `12/12` passed (`PairingUiTest`, `ByokPersistenceTest`, `SettingsRecoveryTest`, `NativeMathTest`) after guarding `UiAutomation.clearCache()` behind `SDK_INT >= 34`.
  - API 34 (`sdk_gwear_x86_64`): `20/20` passed across 7 classes (`MathPaletteUiTest`, `ModelSwitcherUiTest`, `PairingUiTest`, `ByokPersistenceTest`, `SettingsRecoveryTest`, `NativeMathTest`, `ProviderSetupUiTest`).
  - API 37 (`sdk_gwear_x86_64`): `14/14` passed across 6 classes (`PairingUiTest`, `MathPaletteUiTest`, `ModelSwitcherUiTest`, `ByokPersistenceTest`, `SettingsRecoveryTest`, `NativeMathTest`), confirming `ACCESS_LOCAL_NETWORK` installs `granted=false` (`USER_SENSITIVE`) and transitions cleanly to `granted=true` (`ProviderScreen.kt` checks/requests runtime permission when `SDK_INT >= 37`).
- Remaining real-hardware check tracked in `#152`: physical off-ADB pairing (BT linked to phone, Wi-Fi on Auto).
