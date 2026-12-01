# ADR-002 — Local Room chat history and non-auth Keystore policy

## Status

Accepted (closes `#128`, `#129`)

## Context

NiroWear stores conversation transcripts locally in Room (`chats.db`, `messages.rawContent`) and
encrypts API keys in `SecretStore` using an Android Keystore AES-256-GCM key:

1. Room chat history is stored inside the app's private internal storage directory without SQLCipher
   database-level encryption (`#128`).
2. `SecretStore` generates its Keystore AES-256-GCM wrapping key without
   `setUserAuthenticationRequired(true)` (`#129`).

Many Wear OS watches are worn without an active wrist lock-screen PIN/pattern, and forcing a
lock-screen biometric/PIN prompt on every background retry or voice/compose send would interrupt or
block chat usage altogether on PIN-less watches. Conversely, adding SQLCipher increases native
binary size significantly (~several MB of `.so` libraries) and adds key-derivation overhead on low-RAM
wearables while still relying on the same unlocked OS sandbox during active app use.

## Decision

1. Keep Room chat history (`chats.db`) unencrypted inside credential-protected app-private storage,
   relying on OS UID sandboxing, `android:allowBackup="false"`, and restricted extraction rules.
2. Keep the Android Keystore AES-256-GCM key usable without `setUserAuthenticationRequired(true)` so
   API key access does not break watches configured without a device lock screen.
3. Explicitly record rooted watches, physical unlocked-device forensics, and OS compromise as out of
   scope in `SECURITY.md` and `docs/release/PRIVACY.md`.

## Consequences

- API keys remain protected off-disk only under Android Keystore hardware/platform guarantees (non-exportable key, AAD bound to `credentialRef`, no plaintext fallback).
- Local conversation transcripts depend on Android's application sandbox and disabled cloud/ADB backups.
- Future opt-in passphrase/lock-screen protection remains possible as an additive hardening setting if needed without breaking existing installs.
