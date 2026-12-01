# ADR-001 — No TLS pinning; rely on platform trust

## Status

Accepted

## Context

NiroWear is BYOK: the user configures arbitrary provider endpoints
(OpenAI, Anthropic, Gemini, OpenAI-compatible hosts). Pinning one CA or
leaf would break every custom endpoint and require an out-of-band update
channel the app deliberately does not have (no backend, no update server).

## Decision

No `CertificatePinner`, no custom `TrustManager`/`HostnameVerifier`.
Release builds use platform trust with `usesCleartextTraffic=false`,
`followRedirects=false` + `followSslRedirects=false`, so a key cannot
leak via a 302. Credential-bearing URL query strings are rejected at the
endpoint layer (`Endpoints.normalize`). Debug builds additionally allow
cleartext only to `localhost`/`127.0.0.1`/`10.0.2.2`
(`app/src/debug/res/xml/debug_network_security.xml`), no user-CA trust
added. A self-signed MITM fails closed: `IOException` surfaces as
`NETWORK_UNAVAILABLE` with no certificate detail leaked.

## Consequences

An enterprise proxy with a platform-installed CA can still decrypt by
platform design; the app adds no bypass and no exception for it. If a
provider ever needs pinning, it becomes a per-profile opt-in, not a
global default — revisiting this ADR.

## Amendment

See [ADR-003 — Per-request cleartext guard for opt-in RFC1918 LAN endpoints](0003-lan-http-cleartext-guard.md)
for how explicit `OPENAI_COMPATIBLE` LAN `http://` profiles (such as Ollama and LM Studio) are
enforced via `ProviderHttp`'s fail-closed OkHttp interceptor while blocking all other cleartext.

Local LAN pairing (`PairingServer`) authenticates the ephemeral P-256 ECDH session out-of-band via
an HKDF-SHA256 6-digit Short Authentication String (SAS, `#111`) displayed on both the phone browser
and the watch screen (`Confirm code` required before `/models` or `/pair` is accepted).
