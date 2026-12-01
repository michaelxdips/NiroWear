# NiroWear privacy facts

Technical disclosure summary (see [docs/adr/0002-local-storage-and-keystore-policy.md](../adr/0002-local-storage-and-keystore-policy.md) and [SECURITY.md](../../SECURITY.md)), not an approved legal privacy policy or Play Data Safety declaration. Publisher/controller identity, public policy URL, jurisdiction/contact and channel approval remain external prerequisites.

## On device

Room stores conversation titles, USER/ASSISTANT raw content, statuses, timestamps and assistant provider/model provenance. OpenAI phase metadata stores visible message boundaries and original adapter scope. DataStore stores provider settings and selected profile/model, including credential references. These are local application data; conversation content is not claimed encrypted by this implementation.

API keys are encrypted using Android Keystore-backed AES-GCM with versioned ciphertext/nonce and credential-reference authentication. Failed encryption/decryption requires re-entry, without plaintext fallback. Saved key values are not loaded into editing fields. Provider settings use `FLAG_SECURE`. Security properties reduce risk, not absolute guarantees.

Backup is disabled. Uninstall or clear data removes application history/settings and can lose access to keys. No cloud conversation recovery is configured. Device-bound ciphertext cannot be treated as portable credential backup.

## Network

At user request, credentials and recent conversation context (bounded by the 120k-char turn budget) are sent directly to the selected provider endpoint for discovery, validation or generation. Release enforces HTTPS with platform certificate trust everywhere via `ProviderHttp`, except when a user explicitly enables RFC1918 LAN `http://` (`allowLanHttp`) on an `OpenAI-compatible` profile for local gateways (e.g. Ollama / LM Studio; [ADR-003](../adr/0003-lan-http-cleartext-guard.md)). No separate NiroWear relay/backend or analytics SDK is configured. The manifest also declares `ACCESS_NETWORK_STATE`, `CHANGE_NETWORK_STATE`, and `ACCESS_LOCAL_NETWORK` solely so `Set up from phone` can wake and bind `TRANSPORT_WIFI` while pairing is open. Provider operators may process, retain or bill requests according to their own terms; third-party endpoint labels do not establish official upstream identity.

OpenAI generation sets `store=false` (and Gemini `store=false`); that does not establish universal zero-retention guarantees. Stop cancels the local underlying HTTP call and preserves partial content. It does not guarantee remote computation/billing stops. No automatic HTTP request replay is configured.

## Voice and links

Voice input delegates to the installed system recognition activity. Its microphone use, remote processing and privacy policy depend on the system recognizer; NiroWear has no direct microphone permission in the shipping manifest. Review recognizer-produced text before Send.

External links delegate to Android/Wear handlers; inline Markdown links show a destination-host confirmation prompt before launching an external handler. Destination operators receive whatever the handler/navigation sends; NiroWear has no in-app browser.

## Release requirements

Before Play submission, supply owner-approved in-app/public privacy policy, accurate data disclosures, retention/deletion/support contact, provider/recognizer processing disclosure and AI-content reporting/safeguard policy. Current technical draft does not satisfy those publication gates by itself.
