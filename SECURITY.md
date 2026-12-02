# Security policy

## Reporting a vulnerability

Report privately through GitHub's **Security → Report a vulnerability** on this repository. Do not
open a public issue for a suspected vulnerability.

Please include: the affected version (`versionName` from the APK's `package:` line, e.g.
`aapt2 dump badging <apk>`, or just the APK filename), a description of the impact, and the smallest
reproduction you can manage. The app has no About screen to read it from.

This is a single-maintainer project with no paid on-call. Expect an initial reply within about a
week. If a fix ships, it will be credited in the release notes unless you ask otherwise.

## What is in scope

The app stores a third-party API key on a watch and sends it only to the endpoint you configure.
Anything that breaks one of these is in scope:

- Reading a stored key without the Android Keystore, or recovering it from a backup, a log, a crash
  report, a filename, or a URL.
- Causing the pairing page to hand a key to a party other than the phone that opened the capability
  URL.
- Making the app send a key, or a message body, to a host other than the configured endpoint —
  including via a redirect, a retry, or a downgraded connection.
- Rendering untrusted Markdown in a way that executes script, follows a `javascript:` or `intent:`
  URL, or escapes the watch UI.

## What is not in scope

- **The model's output.** The app displays what the provider returns. A provider producing wrong or
  unsafe text is a provider issue.
- **The signing identity.** Every published release is signed with the dedicated NiroWear release key
  (`CN=NiroWear Release`, the identity 0.1.1 and later share), built by
  `.github/workflows/release.yml` from a `v*` tag. A build you make from source is unsigned unless you
  set the `NIROWEAR_KEYSTORE` variables yourself, so a self-built APK is not the published artifact. A
  signing mismatch is a release-process question, not a vulnerability.
- **The pairing TLS certificate.** The pairing page is served over HTTPS on the local network with a
  certificate the watch mints for that one session (`settings/SelfSignedCert.kt`, bounded to 366 days),
  so the phone shows the usual self-signed warning, and nothing pins or trusts that certificate
  (`docs/adr/0001-no-tls-pinning.md`). `PairingWifiSession` requests `TRANSPORT_WIFI` (`ACCESS_NETWORK_STATE`,
  `CHANGE_NETWORK_STATE`, `ACCESS_LOCAL_NETWORK`) solely during active pairing setup so the listener wakes
  Wi-Fi without touching cellular/Bluetooth-PAN/P2P/tunnel interfaces, then unbinds on close or disconnect.
  The certificate is not what authorises a payload: the key is encrypted with ephemeral ECDH P-256 + HKDF-SHA256
  + AES-256-GCM, gated by a 128-bit canonical capability token shown only on the watch screen, and requires
  confirming a matching 6-digit Short Authentication String (SAS) on both the watch and phone browser (`#111`)
  before credentials or model discovery requests are accepted. On Android 17+ (`targetSdk 37`), `ProviderScreen`
  additionally checks and requests `ACCESS_LOCAL_NETWORK` at runtime before opening the local pairing socket
  or contacting an opt-in RFC1918 LAN gateway (`#152`). The certificate itself has no trusted CA, so anyone
  who reads the watch screen and confirms the code on the watch is outside the threat model — report any bypass
  that obtains or injects a key without watch confirmation.
- **Opt-in RFC1918 LAN HTTP (`allowLanHttp`).** For local gateways (e.g., Ollama / LM Studio), `OPENAI_COMPATIBLE`
  profiles can explicitly opt into plain `http://` restricted strictly to literal RFC1918 IPv4 hosts (`10/8`,
  `172.16/12`, `192.168/16`), enforced fail-closed per request in `ProviderHttp` (`docs/adr/0003-lan-http-cleartext-guard.md`).
  Credentials and prompts sent over opt-in LAN HTTP are unencrypted on that local Wi-Fi segment by user choice.
- **Local storage and lock-screen trade-offs.** Room conversation history stays unencrypted inside credential-protected
  app storage with `allowBackup=false`, and Keystore keys omit `setUserAuthenticationRequired` so PIN-less watches remain
  usable (`docs/adr/0002-local-storage-and-keystore-policy.md`). A rooted watch or compromised OS is out of scope.

## Supported versions

Only the newest published release is supported. Published APKs are signed with the NiroWear release
key by the tag workflow (`.github/workflows/release.yml`) and disclose their identity in the release
notes; a local `assembleRelease` without the `NIROWEAR_*` signing environment produces an unsigned APK.
