# ADR-003 — Per-request cleartext guard for opt-in RFC1918 LAN endpoints

## Status

Accepted (amends `ADR-001`, addresses `#149` / `#152`)

## Context

Users connecting NiroWear to local self-hosted inference gateways on the same LAN (such as Ollama
or LM Studio) typically serve OpenAI-compatible Chat Completions over plain `http://<rfc1918-ip>:<port>/v1`.
With `android:usesCleartextTraffic="false"` in `AndroidManifest.xml`, Android's platform network
stack blocked those connections in release builds regardless of profile configuration.

Android's declarative `network_security_config.xml` supports static hostnames (`localhost`,
`127.0.0.1`, `10.0.2.2`), **not** arbitrary RFC1918 CIDR ranges (`10.0.0.0/8`, `172.16.0.0/12`,
`192.168.0.0/16`) configured dynamically at runtime.

## Decision

1. Configure `app/src/main/res/xml/network_security_config.xml` with `cleartextTrafficPermitted="true"`
   (and annotated with `tools:ignore="InsecureBaseConfiguration"` for Android Lint), removing the
   separate debug override.
2. Enforce strict **fail-closed** cleartext blocking inside the shared `OkHttpClient`
   (`ProviderHttp.kt` -> `providerHttpClient()`) for **every** non-HTTPS request:
   - Requests without a `CleartextAllowance` tag fail immediately with `IOException`.
   - `allowLocalHttp` permits only `localhost`, `127.0.0.1`, and `10.0.2.2` (enabled only in
     debug builds and unit tests).
   - `allowLanHttp` is gated strictly to `ProviderType.OPENAI_COMPATIBLE` profiles (both in UI,
     pairing validation, `ProviderSettings` persistence, and native adapters), permits **only**
     literal RFC1918 IPv4 hosts (`10/8`, `172.16/12`, `192.168/16`), and still fails closed for
     public IPs, `.local` mDNS hostnames, CGNAT (`100.64/10`), and link-local (`169.254/16`).
   - Redirects stay disabled (`followRedirects=false`, `followSslRedirects=false`) across both HTTP
     and HTTPS.

## Consequences

- Self-hosted LAN gateways work in release builds only when the user explicitly opts in per
  `OPENAI_COMPATIBLE` profile.
- Every other cleartext request — including native OpenAI, Gemini, Anthropic adapters, accidental
  `http://` public URLs, and untagged callers — fails closed in application code before any byte
  leaves the watch.
- This assumes all outbound app network traffic routes through `providerHttpClient()`; no other
  outbound HTTP client exists in the app.
