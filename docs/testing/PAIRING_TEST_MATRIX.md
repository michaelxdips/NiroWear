# Pairing Real-Device Test Matrix

Reference matrix for phone-to-watch pairing verification across hardware targets (`#151`, `#152`).
Do **not** mark a configuration verified until executed **off wireless ADB** (Bluetooth linked to a
phone, watch Wi-Fi on Auto, no USB/Wi-Fi debug session keeping the radio awake).

## Scenarios to Verify per Hardware Target

1. **Cold pairing off wireless ADB (Auto Wi-Fi wake-up)**
   - Bluetooth connected to phone, watch Wi-Fi set to Auto (idle/sleeping).
   - Tap **Set up from phone**.
   - Expect `PairingWifiSession` (`TRANSPORT_WIFI`) to wake Wi-Fi, bind an `https://<lan-ip>:<port>/<token>/` listener on a `wlan*` IPv4 (never `bt-pan`, `p2p*`, `swlan*`, `ap*`, `v4-*`, or `rmnet*`), and show `Wi-Fi settings` only if Wi-Fi acquisition fails.
2. **Watch -> Phone handoff (`Open on phone` & QR)**
   - Tap `Open on phone` (`PhoneLauncher`) and separately scan QR with phone camera.
   - Verify trailing slash redirect (`GET /<token>` -> `302 /<token>/`) works when hand-typed.
   - Confirm watch updates status when phone loads the page and shows troubleshooting hint after 15 s if phone has not connected yet.
3. **Self-signed certificate interstitial & HKDF payload encryption**
   - Verify certificate validity stays within 366 days (`SelfSignedCert`) across Chrome (Android) and Safari (iOS), including a watch booted before NTP sync (`2026-06-01..2027-06-01` fallback).
   - Verify **Fetch models** populates the dropdown and **Send to watch** delivers credentials only after synchronous watch save (`200 {"ok":true}` vs `503 WATCH_SAVE_FAILED`).
4. **Opt-in RFC1918 LAN HTTP (Ollama / LM Studio)**
   - Select `OpenAI-compatible`, enter `http://192.168.x.x:11434/v1` (or `10.x` / `172.16-31.x`), enable LAN HTTP checkbox, and confirm validation/chat works in **release** APK while public `http://` remains blocked.
5. **Lifecycle & teardown**
   - Drop Wi-Fi mid-pairing -> watch stops listener with localized notice and unbinds `Process` network.
   - Navigate Back / background screen -> `FLAG_KEEP_SCREEN_ON` and `FLAG_SECURE` clear, socket closes immediately, normal phone chat over Bluetooth proxy resumes.

## Coverage Status

| Device / OS | Browser / Phone | Off-ADB Auto-Wi-Fi | Open on phone | QR + LAN HTTP | Status |
|---|---|---|---|---|---|
| Xiaomi Watch 2 (Wear OS 4 / API 34, 466×466) | Chrome / Android | Pending (`#152`) | Prior wireless ADB verified (`v0.3.2`) | Pending (`v0.3.7`) | Needs off-ADB run |
| Wear OS 3 (API 30–32, Galaxy Watch 4/5) | Chrome / Android | Untested | Untested | Untested | Community/device needed |
| Wear OS 5+ / Pixel Watch (API 34–36+) | Chrome / Safari | Untested | Untested | Untested | Community/device needed |
