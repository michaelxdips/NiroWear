# NiroWear 0.5.1

`NiroWear 0.5.1` (`versionCode` `27`) expands NiroBoard's math-editing intelligence, adds width-aware math line breaking and tap-to-inspect zoom, finishes linear history/search polish with Room v4 pinning, and hardens provider/pairing reliability on Wear OS.

## Artifact identity

- **Package:** `com.nirowear`
- **Version:** `0.5.1` (`versionCode` `27`)
- **Pre-tag release build:** `app-release-unsigned.apk` (`4,796,405` bytes; `assets/dexopt/baseline.prof` `7,140` bytes, `baseline.profm` `1,088` bytes; `mapping.txt` `53,346,080` bytes; `allowBackup=false`, non-debuggable, `RENDER_TORTURE_FIXTURE.md` excluded)
- **Room schema:** `v4` (`app/schemas/com.nirowear.data.ChatDatabase/4.json`, `MIGRATION_3_4` adding `pinned`)

## What changed

### NiroBoard & Drafting
- Atomic `backspaceSmartPair` on empty LaTeX templates/backticks, expanded math shorthands with auto-upgrades and trailing-space exit, and 2-finger rollover fix.
- `<=219dp` Band 2 compaction, rotary crown autocomplete stepping and Alphabet caret scrubbing, Band 1 `niroboard_voice` entry, `editTruncateCount` warning, Alphabet math preview pill, double-haptic elimination, unique `macro_chip_${entry.id}` tags with `MacroCompleted` staying on Alphabet, `opticalYOffsetDp`, swipe-left `⌫` word delete, matching-delimiter highlight, and `insertCodeFence`.
- `DraftReviewOverlay` SOURCE mode scroll-to-caret, syntax tinting, and live math preview.

### Reader, Math & Rendering
- `MathLineBreaker` with quantized `maxWidthPx` cache, Tap-to-Inspect zoom (`80%` / `100%` / `125%`) with 2D pan, and wrapped raw math fallback.
- Zero-dependency `CodeSyntaxHighlighter`, shared `codeScrollStates`, `0.dp` inter-chunk spacing, and horizontal scroll progress bar.
- Table `\|` / pipe handling, `MAX_INLINE_MATH_SCAN`, bare environments, `Row i/N` indicator, compact links, `~~strikethrough~~`, and task lists (`☐` / `☑`).
- `.collectLatest` `WatchScrollIndicator`, debounced `BindRotaryScrollAccumulator` with safe channel teardown (`receiveCatching`), bounded `anchors` (`24`), Menu `"Jump to…"` (Top / Turns / H1–H3), and single-pass `NativeMathRenderer` macro normalizer with Unicode/guard fixes.

### Chat, Voice, Editing & History
- `VoiceLanguagePref` (`AUTO`, `ENGLISH`, `INDONESIAN`, `SYSTEM`).
- `ChatState.working`, `"Thinking…"` / `"Stopping…"` status states, streaming dot, distinct terminal footers, `Retry` pill, `lastEditAttempt` `composerNotice`, `BackHandler` guarded by `!chatState.unsaved`, last-row `transientErrorShown` check, and `DELETE_FAILED` History error surfacing.
- History title + content search with match highlight, word-boundary snippets, block jump, Room v4 `pinned` support, Rename/Pin actions, and compact conversation rows.

### Providers, Model Selection & Pairing
- OpenAI Responses `response.*.done` / `incomplete` large-frame handling; `OpenAiCompatibleProvider` role alternation, reasoning deltas, `tool_calls`, and HTTP `402` / `408` handling.
- `AnthropicProvider` `listModels()` `max_tokens` pre-cache with `8192` fallback, unknown `stop_reason` handling, and credit-balance `RATE_LIMITED` classification; `GeminiProvider` `UNAVAILABLE` / `INTERNAL` / `DEADLINE_EXCEEDED` mapping.
- `Select model` discovery cache with Retry, LAN permission guard, pinned active model, `recentModelsByProfile` MRU (`6`), inline switcher `selectedModelId`, non-selected profile edit/delete, form model filter, and `CredentialUnavailable` handling across all 3 flows.
- `PairingPreset.hasSavedKey`, blank-key in-place edits, `POST /validate`, `onAcceptPayloadWithError` 422 propagation, `keepScreenOn`, and secondary pairing hint.

## Verified for this cut

- **Style & Lint:** `:app:ktlintCheck` (`0` violations); `:app:lintDebug` (`0` errors, `0` source warnings; `GradleDependency=5`; `0` `UnusedResources`, `0` `PluralsCandidate`).
- **Locale parity:** EN (`values/`) and Indonesian (`values-in/`) matched at `479 / 479` `<string>` entries plus `renderer_strings.xml` (`11` `<string>` + `4` `<plurals>` each).
- **JVM suite (`:app:testDebugUnitTest --rerun-tasks`):** `443` tests across `62` suites (`442` passed, `0` failed, `0` errors, `1` opt-in skipped `LiveProviderSmokeTest`).
- **Emulator (`nirowear-a`, API 34 `sdk_gwear_x86_64`, `466×466 @ 320 dpi`, SwiftShader):** Targeted `v0.5.1` tests (`NativeMathTest` `4/4`, `MathRtlPanTest` `2/2`, `ChatDatabaseMigrationTest` `1/1`, `NiroBoardComposeTest` `21/21`, `MathPaletteUiTest` `1/1`, `ModelSwitcherUiTest` `2/2`), EN regression (`StoppedStatusUiTest` `1/1`, `StreamFinalizationTest` `3/3`, `HistoryReadFailureTest` `1/1`, `ComposerImeCommitTest` `1/1`, `StopButtonCenterTest` `1/1`, `CodeBlockPanCueTest` `1/1`, `LinkActionsTest` `1/1`, `QuoteSemanticsTest` `1/1`, plus `21/21` across `WideInlineMathTest`, `NiroBoardMainActivityComposeTest`, `StreamingUiTest`, `ReaderSemanticsTest`, `ReaderNavigationTest`, `RotaryInputTest`, `ProviderSetupUiTest`, `PairingUiTest`), and `id-ID` locale parity (`MathPaletteUiTest` `1/1`, `RendererLocalizationTest` `3/3`).
- **R8 release smoke:** Cold-launched locally signed release copy (`LaunchState: COLD`, `2699 ms` first start, `1687 ms` / `1807 ms` subsequent cold starts), exercised Home, Menu, NiroBoard Alphabet & Math `123`, and `DraftReviewOverlay` `Source` with `0` `AndroidRuntime:E`, and verified 466 px round-bezel captures.
