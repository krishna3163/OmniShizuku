# Local VPN Lab — Implementation Specification

## Goal

Build a first-party, on-device VPN lab inside OmniShizuku so users can manage network protection and routing without installing a separate third-party VPN client. This is a **local VPN**, not a commercial remote VPN: it creates an Android `VpnService` tunnel on the device and applies user-selected DNS, filtering, routing, and per-app policies locally. It does not provide a remote exit server or hide the user's public IP.

## Product scope

One Labs entry: **Local VPN** (category: Network & Connectivity). The lab is a unified control center for the following capabilities:

1. **Local tunnel** — start, pause, resume, and stop a foreground `VpnService`; show the actual service/tunnel state and Android's VPN indicator.
2. **DNS manager** — system-default, automatic, and custom DNS-over-TLS/HTTPS profiles where supported by the selected implementation; validate endpoints and show connection/health status. Do not silently overwrite Android Private DNS.
3. **Tracker / domain filtering** — local blocklists with allowlist, denylist, per-domain lookup, list update timestamps, and an emergency disable switch. Ship only legally usable lists and retain attribution/licensing.
4. **Per-app routing** — include/exclude selected packages using `VpnService.Builder.addAllowedApplication` / `addDisallowedApplication`; clearly explain Android's mutually exclusive allow/disallow modes and always preserve a recovery path.
5. **Split tunneling** — explicit app and domain policy with deterministic precedence: user allowlist > user blocklist > selected profile defaults. Show conflicts instead of silently choosing.
6. **Network controls** — Wi-Fi/mobile-data policy awareness, IPv4/IPv6 handling, DNS leak checks, captive portal handling, and network-change recovery.
7. **Profiles** — Balanced, Privacy, Minimal Filtering, Custom; profiles are presets only and must show exactly which rules they change.
8. **Diagnostics** — tunnel state, selected DNS, active network, packet/byte counters, recent redacted errors, and exportable diagnostic report. Never store packet payloads or credentials.
9. **Safety controls** — explicit Android VPN consent, persistent notification, stop button, boot/reconnect preference (opt-in), fail-open default, optional kill switch only after a clear warning and verified recovery flow.

## Architecture proposal

Keep the implementation in the Labs feature tree and use platform APIs before introducing dependencies:

- `labs/localvpn/LocalVpnModels.kt`: immutable UI/domain models, profile definitions, tunnel states, DNS endpoint validation results, policy rules.
- `labs/localvpn/LocalVpnRepository.kt`: DataStore-backed settings and profile persistence; no secrets in logs.
- `labs/localvpn/LocalVpnService.kt`: foreground `VpnService`, notification actions, tunnel lifecycle, descriptor cleanup, network callbacks, cancellation-safe shutdown.
- `labs/localvpn/LocalVpnEngine.kt`: packet/DNS processing boundary. Keep the engine behind an interface so a reviewed, maintained implementation can be selected; do not ship a fake tunnel or claim filtering works until packets are actually processed.
- `labs/localvpn/LocalVpnPolicyEngine.kt`: deterministic per-app/domain policy evaluation and testable rule precedence.
- `labs/localvpn/LocalVpnScreen.kt`: Material 3 Expressive dashboard, status card, primary connect control, DNS/profile cards, app selector, filters, diagnostics and recovery.
- `labs/localvpn/LocalVpnNotification.kt`: ongoing notification and stop action.
- `labs/localvpn/LocalVpnDiagnostics.kt`: redacted health checks and counters.
- Unit tests for policy precedence, profile migration, DNS validation, lifecycle state transitions and recovery.

Wire the single entry through the existing Labs registry, `Detail`, `DetailHost`, Labs card catalog and string resources. Add the service to the manifest with `android.permission.BIND_VPN_SERVICE` and the `android.net.VpnService` intent filter; do not request unrelated permissions.

## Important Android constraints

- Android permits only one active VPN service per user/profile. Starting Local VPN will replace or disconnect another active VPN. Explain this before the first start and detect an existing VPN where platform APIs permit.
- Android requires user approval through `VpnService.prepare()`; Shizuku/root cannot bypass this consent. The user must approve the system dialog.
- A local VPN does not create a remote VPN server, does not change the public egress IP, and does not guarantee anonymity. Never market it as hiding location/IP.
- Do not promise full packet filtering until the packet engine, TCP/UDP handling, IPv4/IPv6, MTU, DNS, and network transitions are implemented and tested. DNS-only mode must be labelled DNS-only.
- Avoid claiming that a DNS-over-HTTPS/TLS endpoint is active unless the implementation has completed a real encrypted connection and verified it.
- Keep a reliable stop/recovery action available even when a profile or kill-switch policy is active. Default to fail-open and make stricter blocking opt-in.
- Respect Android's VPN consent, foreground-service requirements, notification visibility and current platform restrictions. Do not use Shizuku shell commands as a substitute for the public VPN API.

## UX requirements

- Follow the existing OmniShizuku Material 3 Expressive theme and semantic colors; no third-party VPN branding.
- One lab, one clear connection state: Disconnected / Preparing / Connecting / Connected / Reconnecting / Error.
- Show a concise explanation that traffic is processed locally and no remote VPN server is included.
- Provide a one-tap emergency Stop action and a recovery checklist.
- Distinguish configured settings from verified live state. No fake speeds, privacy scores, protection counts or packet totals.
- Explain that enabling the service may conflict with another VPN, including an ad-blocking VPN.

## Delivery phases

- [ ] Phase 0 — inspect existing network/DNS modules and choose a maintained packet engine; document license, Android compatibility, IPv6 and UDP/TCP support.
- [ ] Phase 1 — models, DataStore repository, policy engine and unit tests.
- [ ] Phase 2 — foreground VpnService lifecycle, notification, consent flow and stop/recovery path.
- [ ] Phase 3 — DNS-only mode with real encrypted DNS transport and health verification.
- [ ] Phase 4 — packet engine integration and IPv4/IPv6/UDP/TCP correctness tests.
- [ ] Phase 5 — app-based split tunneling and domain filtering with attribution.
- [ ] Phase 6 — diagnostics, profile UX, network handover and battery/performance testing.
- [ ] Phase 7 — device matrix testing, security review, accessibility, documentation and release gating.

## Verification gates

1. Service starts only after Android consent; denial leaves the app in a truthful disconnected state.
2. Repeated start/stop, process death, network switch, airplane mode and reboot do not leak a VPN descriptor or leave a stuck notification.
3. DNS tests verify actual resolver traffic; IPv4 and IPv6 leak tests pass for the advertised mode.
4. Per-app include/exclude tests prove that only selected packages use the tunnel.
5. Domain allow/block precedence is deterministic and covered by tests.
6. No plaintext packet contents, DNS query history, credentials or sensitive identifiers are written to logs.
7. Stop/recovery works from the app and persistent notification under all supported states.
8. Battery, CPU, memory, latency and throughput are measured on low-end devices; no fabricated performance claims.
9. CI passes unit tests, lint/static checks and debug assembly; physical-device testing is required before marking the feature complete.

## Non-goals

- No remote VPN servers, VPN subscriptions, geo-spoofing or public-IP masking.
- No stealth, traffic interception outside the user-approved VPN interface, or bypass of Android's VPN consent.
- No claim that Shizuku/root is required for the core tunnel; the core should use Android's public `VpnService` API.
