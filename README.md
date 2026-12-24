<div align="center">

<img src="docs/branding/nirowear-icon.png" width="112" height="112" alt="NiroWear Thread icon" />

# NiroWear

**Bring-your-own-key AI chat client for Wear OS (384-480 px round &amp; square watches).**

[![CI](https://github.com/michaelxdips/NiroWear/actions/workflows/ci.yml/badge.svg)](https://github.com/michaelxdips/NiroWear/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/michaelxdips/NiroWear?label=release&color=0E5A4F)](https://github.com/michaelxdips/NiroWear/releases/latest)
[![License: MIT](https://img.shields.io/badge/license-MIT-0E5A4F.svg)](LICENSE)
![Platform](https://img.shields.io/badge/platform-Wear%20OS%20%C2%B7%20API%2030%2B-3DDC84)

[Install](#install) · [Capabilities](#capabilities) · [Providers](#provider-setup) · [Architecture](#architecture) · [Build](#build-from-source) · [Evidence](#testing-and-evidence) · [Limitations](#known-limitations)

[michaelxdips.github.io/NiroWear](https://michaelxdips.github.io/NiroWear/) · [Release 0.5.3 notes](docs/release/RELEASE_NOTES_0.5.3.md)

</div>

---

NiroWear connects directly from a Wear OS watch to your chosen AI provider endpoint using your own API key. Keys are encrypted on-device with Android Keystore and transmitted only to the base URL configured in your profile.

Assistant answers render as a scrollable document adaptive across circular (`384-480 px`, `466 x 466 px` Xiaomi Watch 2 class) and square Wear OS displays (`WatchMetrics`). `ResponseParser` splits stored raw Markdown into discrete heading, paragraph, list, quote, code, math, table, and divider blocks, JLaTeXMath typesets formulas natively, multi-column tables unwrap into labelled vertical records, and wide code or math blocks pan horizontally.

> NiroWear is an independent MIT-licensed project by Stephen Michael and is not affiliated with OpenAI, Google, or Anthropic. "Wear OS" and "Android" are trademarks of Google LLC.

<table>
<tr>
<td align="center"><img src="docs/screenshots/chat-home.png" width="214" height="214" alt="New chat screen with keyboard and voice controls" /><br /><sub><b>New chat</b></sub></td>
<td align="center"><img src="docs/screenshots/code-reader.png" width="214" height="214" alt="Kotlin code block panning horizontally in the reader" /><br /><sub><b>Horizontal code pan</b></sub></td>
<td align="center"><img src="docs/screenshots/table-record.png" width="214" height="214" alt="Markdown table rendered as labelled vertical records" /><br /><sub><b>Tables as records</b></sub></td>
</tr>
<tr>
<td align="center"><img src="docs/screenshots/real-response.png" width="214" height="214" alt="Long mixed-markdown answer rendered on watch" /><br /><sub><b>Mixed Markdown</b></sub></td>
<td align="center"><img src="docs/screenshots/streaming-stop.png" width="214" height="214" alt="Streaming answer with the Stop control" /><br /><sub><b>Streaming and Stop</b></sub></td>
<td align="center"><img src="docs/screenshots/history.png" width="214" height="214" alt="Conversation history screen with search" /><br /><sub><b>History and search</b></sub></td>
</tr>
</table>

## Install

> [!IMPORTANT]
> **`v0.1.0` upgrade notice (`#146`):** Early `v0.1.0` builds were signed with an Android debug key (`CN=Android Debug`), whereas `v0.1.1` and later use the `CN=NiroWear Release` certificate. Android blocks in-place upgrades across different signing keys — if upgrading from `v0.1.0`, save any needed prompts/keys off-device and uninstall `v0.1.0` before installing a newer APK.

1. Download `app-release.apk` from the [latest release](https://github.com/michaelxdips/NiroWear/releases/latest).
2. Install on your watch over ADB: `adb install -r app-release.apk`.

Needs Wear OS 3+ (minSdk 30), 32- or 64-bit ARM, and a provider key you own, typed on the watch or sent from a phone on the same Wi-Fi. No account, no relay, no server of ours.

Latest signed release `0.5.3` (`versionCode 29`, `4,960,781 B`, SHA-256 `C7465C5538CBEE69E80A3878F370DE0C760590F6A67FD76437BA41A06ABDFFB0`, published `2026-12-13T14:23:33Z` via [`.github/workflows/release.yml`](https://github.com/michaelxdips/NiroWear/actions/runs/49120493728)):

```bash
aapt2 dump badging app-release.apk | head -3    # versionCode=29, versionName=0.5.3 (signed by CN=NiroWear Release)
```

## Capabilities

### Watch-native document reader

Room stores raw assistant Markdown so future parser updates apply to saved threads without schema changes. At render time, the reader produces:

- Native LaTeX via JLaTeXMath across both debug and release builds, covering Greek symbols, operators, integrals, sums, limits, fractions, roots, `bmatrix`, `cases`, and aligned equations. Wide formulas render once (capped at half scale before falling back to readable source) and scroll horizontally.
- Multi-column Markdown tables emitted as one lazy item per row with repeated column headers (verified to 120 rows).
- Fenced code blocks split into 24-line lazy chunks (verified to 200 lines) with a conditional fade and slate edge pan cue.
- Bounded per-paragraph inline link actions grouped into a single semantics target for TalkBack (`Menu -> Reader/Menu -> Footer` traversal).

### Streaming, editing, and history

- Incoming SSE deltas coalesce at a 16 ms frame budget via `StreamParse` and single-flight `parseDispatcher` with safe top-level prefix caching. When you scroll up during output, auto-follow pauses and a `Latest` action appears to jump back to the end.
- Tapping `Stop` cancels the active OkHttp call and keeps received partial text under `STOPPED` status. The next prompt sends a fresh request and never replays prior partial output.
- Editing an earlier user message replaces that row, deletes subsequent messages in one Room transaction, and generates a single linear continuation.
- History supports multi-term case-insensitive search (`SearchHit`) across all stored conversations, using SQLite `LIKE` for pure-ASCII queries and bounded NFC Unicode matching for accented, Greek, and Cyrillic queries.

### Input, pairing, security, and localization

- Reasoning effort is selectable per profile/model from Providers or the Reader Menu only after the model's supported levels are verified (models.dev catalog matched by base URL, OpenAI documented model capabilities, Anthropic/Gemini model metadata, compatible `/models` metadata, an explicit 400/422 probe, or a saved manual override); non-reasoning or unknown models show no control, and "Default" omits the provider field.
- Voice recognition opens the platform speech recognizer and returns editable draft text; keyboard input consumes Android 15+ IME window insets under `adjustResize` (`targetSdk 37`) and saves Back-exit drafts atomically in Room (`composer_draft`, schema v4). An optional **Math keyboard** toggle in Menu enables a watch-adapted LaTeX symbol palette (`Σ`) alongside Send.
- `Set up from phone` requests `TRANSPORT_WIFI` (`PairingWifiSession`) and opens a 5-minute single-use `https://` listener (366-day self-signed cert) reachable via 1-tap `Open on phone`, bezel-safe QR, or URL. Payloads use ECDH P-256 + HKDF-SHA256 + AES-256-GCM; `OpenAI-compatible` profiles support explicit opt-in RFC1918 LAN `http://` (Ollama / LM Studio) while non-LAN cleartext fails closed in `ProviderHttp` (`ADR-003`).
- `SecretStore` encrypts API keys using Android Keystore AES-256-GCM (`ADR-002`) with fail-closed decryption and `FLAG_SECURE`; `allowBackup` is disabled.
- English and Indonesian (`values/` + `values-in/`) maintain automated 1:1 `<string>` and `<plurals>` parity (`StringResourceParityTest`).

## Provider setup

Adapter selection determines the wire protocol explicitly; NiroWear never guesses an endpoint from a model name string.

| Adapter | Endpoint | System instruction mapping | Terminal event | Model discovery |
|---|---|---|---|---|
| **OpenAI** | `POST {base}/responses` | `instructions` | `response.completed` | `GET /models` |
| **OpenAI-compatible** | `POST {base}/chat/completions` | leading `system` role | `finish_reason: "stop"` | Optional; manual ID always works |
| **Gemini** | `POST {base}/models/{model}:streamGenerateContent?alt=sse` | `systemInstruction` | `finishReason: "STOP"` | Filtered by generation capability |
| **Anthropic** | `POST {base}/messages` | top-level `system` | `message_stop` | `GET /models` |

Add a provider under **Menu -> Providers / model -> Add...**. Profiles save offline or behind captive portals; invalid keys report errors on the first send, and missing model discovery endpoints accept any manually entered model ID.

## Architecture

Single `:app` module in Kotlin using Jetpack Compose for Wear OS Material 3, Room, DataStore, OkHttp, `kotlinx.serialization`, CommonMark, ZXing, and JLaTeXMath.

```text
com.nirowear
├── chat/       ChatViewModel (turn lifecycle, streaming, linear edit/retry/stop)
│   ├── StreamParse.kt     16 ms coalescer and bounded 3-conversation parse cache
│   └── ReaderAnchor.kt    saved-state scroll restoration
├── data/       Room schema v4 (conversations, messages, openai_phases, composer_draft) + DataStore settings
├── provider/   OpenAI Responses, OpenAI-compatible, Gemini, and Anthropic SSE adapters
├── renderer/   ResponseParser -> ContentBlock -> RenderUnit -> Compose
│   ├── RenderUnit.kt      lazy units: 1 item per table row, 24 lines per code chunk
│   └── NativeMathRenderer JLaTeXMath bounded bitmap + readable fallback
├── security/   SecretStore (Keystore AES-256-GCM, fail-closed on decryption error)
└── settings/   Provider forms, FLAG_SECURE credential entry, LAN pairing server & Open on phone
```

Further documentation: [`ARCHITECTURE.md`](docs/memory/ARCHITECTURE.md) · [`PROVIDERS.md`](docs/memory/PROVIDERS.md) · [`RENDERER.md`](docs/memory/RENDERER.md) · [`SCOPE.md`](docs/memory/SCOPE.md) · [`docs/adr/`](docs/adr/)

## Build from source

Requirements: JDK 25, Android SDK 37 (minor API level 1, `minSdk 30`), and Gradle dependencies. On Windows, run `gradlew.bat` with `JAVA_HOME` set.

```bash
git clone https://github.com/michaelxdips/NiroWear.git
cd NiroWear

# Full CI JVM, lint, style, and assembly gate
./gradlew :app:testDebugUnitTest :app:lintDebug :app:ktlintCheck \
          :app:assembleDebug :app:assembleRelease
```

Instrumented tests clear app state between classes (`pm clear com.nirowear`) and require an emulator or dedicated test device (`adb shell wm size 466x466 && adb shell wm density 320` on non-466 AVDs):

```bash
./gradlew :app:connectedDebugAndroidTest
```

Release signing keys come solely from environment variables (`NIROWEAR_KEYSTORE`, `NIROWEAR_KEYSTORE_PASSWORD`, `NIROWEAR_KEY_ALIAS`, `NIROWEAR_KEY_PASSWORD`). Local builds without those variables emit `app-release-unsigned.apk`.

## Testing and evidence

Every commit runs `./gradlew :app:testDebugUnitTest :app:lintDebug :app:ktlintCheck :app:assembleDebug :app:assembleRelease` alongside a Wear OS 5 API 34 (`466 x 466 px @ 320 dpi`) emulator instrumented smoke gate in [`.github/workflows/ci.yml`](.github/workflows/ci.yml).

- Historical device baselines, AVD benchmarks, and per-release metrics live in [`docs/VERIFICATION_HISTORY.md`](docs/VERIFICATION_HISTORY.md).
- Real-device Wi-Fi pairing test cases off wireless ADB are tracked in [`docs/testing/PAIRING_TEST_MATRIX.md`](docs/testing/PAIRING_TEST_MATRIX.md).

## Known limitations

On the shipping release APK, `allowBackup="false"` and `debuggable=false` block injecting pre-populated databases onto disk without root. `NativeMathRenderer` caps time, recursion/brace depth, and bitmap bounds, falling back to readable LaTeX source when exceeded. Real-device off-ADB Wi-Fi pairing verification across diverse watch OEMs remains tracked in [GitHub Issues](https://github.com/michaelxdips/NiroWear/issues) (`#152`).

## Security and license

Threat model and data-handling rules are documented in [SECURITY.md](SECURITY.md), [docs/release/PRIVACY.md](docs/release/PRIVACY.md), and [`docs/adr/`](docs/adr/).

Application source is **MIT** licensed ([LICENSE](LICENSE)). Third-party notices and license texts (including JLaTeXMath GPL-2.0 with its linking exception confirmed against the shipped APK in `assets/legal/JLATEXMATH-GPL.txt`, MPL-2.0 Public Suffix List, and Apache-2.0 AndroidX components) live under `assets/legal/`, [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md), and [docs/licenses/](docs/licenses/).
