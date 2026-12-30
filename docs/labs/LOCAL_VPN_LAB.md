# Local VPN Lab — Full Product Specification & Implementation TODO

> **Status:** Planning/specification only. This document does not mean the VPN engine or UI has already been implemented.
> **Product:** One integrated **Local VPN** entry inside OmniShizuku Labs.
> **Primary goal:** Bring DNS control, local ad/tracker/domain filtering, per-app routing and network diagnostics into OmniShizuku without requiring a separate third-party *local filtering VPN app*.

## 1. Product definition

Local VPN is an on-device Android VPN service based on the public `VpnService` API. It creates a local TUN interface and processes traffic according to the user's policies.

**Important distinction:** this replaces the need for a separate local VPN-based ad blocker / DNS filter for the features implemented here. It is not a remote VPN provider. It cannot hide the public IP, provide a remote exit country, or guarantee anonymity. A remote VPN service remains necessary for those functions.

### Core principles

- Privacy-first: process traffic on-device; no telemetry or remote account required for core functionality.
- Honest status: configured, running and verified states must never be conflated.
- Safe by default: fail-open, no automatic kill switch, no hidden routing.
- One VPN owner: all networking features share one service and one policy engine.
- Battery-aware: efficient packet handling, bounded work, no busy loops.
- Reversible: clear Stop / Disable Filtering / Reset Network Settings actions.
- Android-native: system VPN consent and foreground-service requirements are mandatory.
- Modular: DNS, filtering, routing and diagnostics can be enabled independently.

## 2. Feature catalogue

### 2.1 Local VPN dashboard

- [ ] Single Labs card with clear description and current service state.
- [ ] States: Disconnected, Permission Required, Preparing, Connecting, Connected, Reconnecting, Stopping, Error.
- [ ] Connect / Pause Filtering / Resume / Stop controls.
- [ ] Show uptime, active profile, active network, selected DNS mode and real packet/byte counters.
- [ ] Show a clear explanation before replacing another active VPN.
- [ ] Surface service health and actionable error messages.
- [ ] Keep a persistent notification with Stop action while active.
- [ ] Add quick settings tile only if it fits the existing tile architecture and Android lifecycle rules.
- [ ] Provide first-run education and a guided setup flow.

### 2.2 DNS control center

- [ ] Modes: System default, Automatic, Custom DNS, encrypted DNS (DoH/DoT only when truly implemented).
- [ ] Presets: Cloudflare, Google, Quad9, AdGuard DNS and user-defined endpoints; display provider names only as selectable DNS choices, not as VPN branding.
- [ ] Custom hostname / endpoint validation and clear invalid-configuration errors.
- [ ] DNS reachability and latency test with timeout and retry limits.
- [ ] DNS profile selection and per-profile settings.
- [ ] DNS fallback policy and explicit fallback status.
- [ ] IPv4 and IPv6 resolver handling.
- [ ] DNS cache with bounded size, TTL respect and clear-cache action.
- [ ] Optional local DNS query log, disabled by default, with explicit privacy warning, retention limit and one-tap clear.
- [ ] DNS leak test and resolver verification.
- [ ] Do not silently modify Android Private DNS settings.
- [ ] Never label a resolver encrypted unless a real TLS/HTTPS transport is active and certificate validation succeeds.

### 2.3 Ad, tracker and domain protection

- [ ] Domain blocklists and allowlists.
- [ ] User-defined custom rules and wildcard/subdomain matching with documented semantics.
- [ ] Categories: ads, trackers, analytics, malware/phishing (only with a reliable, maintained source).
- [ ] Enable/disable individual categories.
- [ ] Per-domain search, rule source, match reason and last-updated metadata.
- [ ] Temporary allow for 5 minutes / 1 hour / always.
- [ ] Temporary block and permanent rule controls.
- [ ] Import/export rules in a documented format.
- [ ] Blocklist update scheduling, integrity checks and rollback to last known-good list.
- [ ] Show list attribution, licence and source URL in the app's About / Sources view.
- [ ] Avoid downloading executable code or running list content as code.
- [ ] Protection counters must be based on actual policy decisions, never estimated.
- [ ] Explain that DNS/domain blocking cannot block every ad (for example, same-domain ads) and cannot inspect encrypted page content.

### 2.4 Per-app routing and split tunneling

- [ ] Installed-app selector with app icon, label, package name and search.
- [ ] Modes: route selected apps through Local VPN / exclude selected apps from Local VPN.
- [ ] Explain Android's allowed-app and disallowed-app modes are mutually exclusive.
- [ ] App-level bypass / include rules persisted across restarts.
- [ ] Show system apps separately and guard critical components from accidental exclusion where needed.
- [ ] Per-app DNS/filtering bypass policy, only where supported by the engine.
- [ ] Validate package removal / update / reinstall cases.
- [ ] Provide a reset-to-default routing action.
- [ ] Clearly state that Android per-app VPN routing is not the same as a remote VPN connection.

### 2.5 Network profiles and automation

- [ ] Built-in profiles: Balanced, Privacy, Low Data, Minimal Filtering and Custom.
- [ ] Each profile shows an exact diff of settings it will change before applying.
- [ ] Optional profile switching based on Wi-Fi SSID/network type only with required permissions and user consent.
- [ ] Optional mobile-data / Wi-Fi policy toggles.
- [ ] Schedule-based profiles only if reliable background execution is possible.
- [ ] Never switch profiles silently when it could interrupt connectivity.
- [ ] One-tap restore of previous profile.
- [ ] Avoid collecting location or SSID history; keep automation local and opt-in.

### 2.6 Network diagnostics

- [ ] Current network transport (Wi-Fi / cellular / Ethernet / other).
- [ ] Tunnel state, TUN MTU, IPv4/IPv6 status and DNS resolver state.
- [ ] Actual upload/download byte and packet counters.
- [ ] DNS lookup timing and success/failure.
- [ ] Connectivity check and captive portal detection.
- [ ] Network handover / reconnect events.
- [ ] Optional ping/latency test with clear measurement limitations.
- [ ] DNS leak test and IPv6 leak test.
- [ ] Redacted diagnostic report export.
- [ ] Copy diagnostics without packet payloads, DNS history, phone numbers or other sensitive data.
- [ ] No fake speedometer, privacy score or protection percentage.

### 2.7 Security and safety controls

- [ ] Android VPN consent through `VpnService.prepare()`; never attempt to bypass it with Shizuku or root.
- [ ] Foreground service and persistent notification while tunnel is active.
- [ ] Stop action from both UI and notification.
- [ ] Default fail-open behavior: if Local VPN crashes, do not leave the user permanently offline.
- [ ] Optional block-without-VPN / kill-switch-like mode only after explicit warning, verified recovery and platform feasibility review.
- [ ] Boot auto-start is opt-in and must re-check VPN consent and platform restrictions.
- [ ] Reconnect after network changes with bounded retries and backoff.
- [ ] Protect service IPC and exported components; keep components non-exported unless required.
- [ ] No packet payload capture, TLS interception, certificate installation or credential collection.
- [ ] No hidden traffic routing, stealth behavior or bypass of Android user controls.
- [ ] Clear all stored rules / query history / profiles action with confirmation.
- [ ] Emergency recovery guide for a stuck VPN or lost connectivity.

### 2.8 Advanced options (post-MVP)

- [ ] Custom local DNS rewrite rules.
- [ ] DNS cache statistics and per-domain rule insights.
- [ ] Import compatible hosts/domain lists with size and syntax limits.
- [ ] Multiple policy profiles with quick switching.
- [ ] Per-network policy presets.
- [ ] Advanced MTU setting with safe range validation.
- [ ] IPv6 policy controls after full IPv6 support is verified.
- [ ] Export/import encrypted settings backup (only if secrets are ever introduced).
- [ ] Accessibility-friendly packet / DNS diagnostics.
- [ ] Optional local-only event history with retention controls.

## 3. Architecture

Use existing OmniShizuku Labs conventions and shared theme/state infrastructure. Inspect the actual repository before choosing final paths or wiring points; do not create a parallel Labs framework.

Suggested package: `manager/src/main/java/.../labs/localvpn/` (confirm actual source layout first).

| Component | Responsibility |
|---|---|
| `LocalVpnModels.kt` | Tunnel state, profiles, DNS modes, policy rules, diagnostics models |
| `LocalVpnRepository.kt` | DataStore persistence, migrations, profile/rule storage |
| `LocalVpnService.kt` | Foreground `VpnService`, lifecycle, TUN descriptor, network callbacks |
| `LocalVpnEngine.kt` | TUN packet processing abstraction and engine lifecycle |
| `LocalVpnPolicyEngine.kt` | Deterministic app/domain/category policy evaluation |
| `LocalVpnDnsResolver.kt` | DNS transport, validation, cache, fallback, metrics |
| `LocalVpnBlocklistRepository.kt` | List loading, validation, attribution, update and rollback |
| `LocalVpnScreen.kt` | M3 Expressive dashboard and settings UI |
| `LocalVpnAppPicker.kt` | App selection and include/exclude mode |
| `LocalVpnDiagnostics.kt` | Health checks, counters, redacted report |
| `LocalVpnNotification.kt` | Ongoing notification and Stop action |
| `LocalVpnTileService.kt` | Optional Quick Settings integration, if supported by existing architecture |

### Required boundaries

- UI -> ViewModel/state holder -> repository / service controller.
- Service owns TUN descriptor and packet-engine lifecycle.
- Policy engine is pure Kotlin and independently unit-testable.
- Packet engine must be behind an interface and selected only after licence/security/maintenance review.
- Repository stores user preferences and rules, not packet payloads.
- Diagnostics expose redacted structured events only.
- No shell-command-based VPN implementation. Shizuku is not needed for core VPN operation.

### Packet engine decision gate

Before selecting or writing an engine:

- [ ] Inspect existing project dependencies and networking code.
- [ ] Evaluate maintained open-source engines and their licences.
- [ ] Confirm IPv4, IPv6, TCP, UDP, DNS, MTU, fragmentation and network handover support.
- [ ] Review security history, maintenance activity, dependency tree and known CVEs.
- [ ] Confirm Android API compatibility and ABI/native-library requirements.
- [ ] Benchmark memory, CPU, battery and throughput on low-end hardware.
- [ ] Record decision and rejected alternatives in an architecture decision record.
- [ ] Do not write a simplistic TCP/IP stack from scratch as a shortcut.
- [ ] Do not ship a fake tunnel or claim full VPN filtering until real traffic is correctly forwarded.

## 4. Android platform integration

- [ ] Add only necessary manifest declarations.
- [ ] Declare service with `android.permission.BIND_VPN_SERVICE` and `android.net.VpnService` intent filter.
- [ ] Review foreground-service type and notification requirements for supported target SDKs.
- [ ] Call `VpnService.prepare()` and handle both consent-required and already-authorized paths.
- [ ] Configure TUN addresses, routes, DNS servers and MTU safely.
- [ ] Handle `protect()` for engine-owned upstream sockets to prevent routing loops.
- [ ] Handle `onRevoke()`, `onDestroy()`, process death and descriptor cleanup.
- [ ] Handle `onAvailable`, `onLost`, `onCapabilitiesChanged` and network changes.
- [ ] Ensure only one active VPN per Android user/profile; warn that another VPN (including a VPN-based ad blocker) may be disconnected.
- [ ] Validate Android 11+ package visibility / installed-app listing behavior.
- [ ] Review Android 14+ and later foreground-service restrictions against the app's target SDK.
- [ ] Do not request broad permissions without a feature-specific justification.

## 5. UI / UX specification

- [ ] Follow existing OmniShizuku Material 3 Expressive components, typography, semantic colors and motion.
- [ ] Preserve existing theme infrastructure and AMOLED behavior.
- [ ] No new visual design system or unrelated dependency.
- [ ] Main dashboard: large connection status, Connect/Stop, selected profile, DNS status and concise live metrics.
- [ ] Sections: Overview, DNS, Protection, Apps, Profiles, Diagnostics, Advanced.
- [ ] Use clear labels and explanations; avoid technical jargon in primary controls.
- [ ] Advanced packet/network details may live in expandable diagnostics.
- [ ] Use loading, empty, permission-denied, disconnected and error states.
- [ ] All actions must have disabled/loading/success/error states.
- [ ] Support phone, tablet and TV layouts according to existing responsive patterns.
- [ ] Add content descriptions, touch target checks, keyboard/focus navigation and contrast checks.
- [ ] Do not show a green “Protected” state unless the service and selected protection features are actually verified.

## 6. Data, privacy and security

- [ ] Store configuration locally using the project's established persistence layer.
- [ ] Migrate schema safely and preserve user settings across app updates.
- [ ] Do not collect packet payloads or credentials.
- [ ] DNS query logging is off by default.
- [ ] If query history is implemented, keep it local, time-limited and user-deletable.
- [ ] Redact package identifiers and domains from crash logs unless strictly needed and explicitly disclosed.
- [ ] Validate imported lists and reject oversized / malformed inputs.
- [ ] Use HTTPS for list updates and verify response integrity where possible.
- [ ] Never execute downloaded list content.
- [ ] Document every external data source and licence.
- [ ] Add threat model covering malicious blocklists, DNS spoofing, resource exhaustion, service crashes and local IPC.

## 7. Performance and reliability targets

Targets must be measured, not claimed from estimates.

- [ ] No unbounded queues or unbounded DNS cache.
- [ ] Bounded packet buffers and backpressure.
- [ ] Avoid per-packet allocations where practical.
- [ ] No main-thread packet processing or blocking I/O.
- [ ] Cancellation-safe coroutines and deterministic descriptor cleanup.
- [ ] Bounded reconnect retries with exponential backoff.
- [ ] Measure idle and active CPU, RAM, battery drain, throughput and latency.
- [ ] Compare with Local VPN disabled on the same device/network.
- [ ] Test low-memory behavior and thermal throttling.
- [ ] Provide a Low Data / Low Power mode if measurements justify it.

## 8. Implementation TODO — ordered delivery plan

### Phase 0 — repository reconnaissance and design lock
- [ ] Inspect current Labs registry, card model, detail routing and feature module conventions.
- [ ] Inspect existing DNS, network, notification, DataStore and app-list utilities.
- [ ] Identify manifest location, min/target SDK and foreground-service policy.
- [ ] Check dependency/licence constraints and existing tests.
- [ ] Write architecture decision record for packet engine.
- [ ] Confirm no duplicate Local VPN implementation already exists.

**Exit gate:** architecture and integration map reviewed; no implementation assumptions left unresolved.

### Phase 1 — domain models and persistence
- [ ] Define tunnel state machine and valid transitions.
- [ ] Define DNS, profile, domain-rule and per-app policy models.
- [ ] Implement repository and schema migration.
- [ ] Implement deterministic policy precedence and conflict reporting.
- [ ] Add unit tests for models, migrations and policy engine.

**Exit gate:** policy and persistence tests pass without Android service dependency.

### Phase 2 — service lifecycle and consent
- [ ] Implement VPN permission request flow.
- [ ] Implement foreground service and notification.
- [ ] Implement safe connect / stop / revoke / destroy lifecycle.
- [ ] Implement TUN setup and descriptor cleanup.
- [ ] Add service state reporting and recovery.
- [ ] Test conflict with another active VPN.

**Exit gate:** lifecycle is stable, consent is respected and Stop always works. Do not label this full filtering yet.

### Phase 3 — DNS-only MVP
- [ ] Implement DNS forwarding with a reviewed resolver strategy.
- [ ] Add custom resolver validation and health checks.
- [ ] Add IPv4/IPv6 DNS handling supported by the engine.
- [ ] Add bounded cache and fallback behavior.
- [ ] Add DNS leak tests and truthful DNS-only UI.
- [ ] Verify no DNS request loop through the VPN.

**Exit gate:** DNS-only mode works on physical devices and all advertised resolver modes are verified.

### Phase 4 — packet forwarding engine
- [ ] Integrate approved packet engine.
- [ ] Implement upstream socket protection to prevent loops.
- [ ] Verify TCP and UDP forwarding.
- [ ] Verify IPv4 and IPv6 routing.
- [ ] Verify MTU, fragmentation and large packets.
- [ ] Verify connection cleanup and network handover.
- [ ] Add packet-level integration tests.

**Exit gate:** real traffic forwarding works without leaks or stuck connections on the supported device matrix.

### Phase 5 — filtering and app routing
- [ ] Implement domain policy enforcement.
- [ ] Implement list import/update/rollback and attribution.
- [ ] Implement app include/exclude routing.
- [ ] Implement allow/block precedence and temporary overrides.
- [ ] Implement per-category controls.
- [ ] Add tests for same-domain ads limitation and false-positive recovery.

**Exit gate:** policy behavior is deterministic, explainable and validated against real traffic.

### Phase 6 — profiles, diagnostics and UI polish
- [ ] Implement profile presets and settings diff.
- [ ] Implement diagnostics, redacted export and actual counters.
- [ ] Build all dashboard/settings screens with M3 Expressive.
- [ ] Add empty, loading, permission, error and recovery states.
- [ ] Add optional Quick Settings tile if architecture permits.
- [ ] Add responsive layout and accessibility checks.

**Exit gate:** complete user workflow works from first launch through recovery.

### Phase 7 — security, performance and device QA
- [ ] Run unit, instrumentation and integration tests.
- [ ] Run DNS, IPv4 and IPv6 leak tests.
- [ ] Test Wi-Fi to mobile handover, airplane mode and captive portals.
- [ ] Test reboot, force-stop, process death and permission revocation.
- [ ] Test another VPN already active.
- [ ] Run CPU, RAM, battery, throughput and latency benchmarks.
- [ ] Run static analysis, lint and dependency vulnerability review.
- [ ] Test on low-end and current Android devices.
- [ ] Document known limitations and supported Android versions.
- [ ] Update README and user-facing privacy explanation.
- [ ] Produce debug APK for device testing; no release or merge without approval.

**Exit gate:** all critical tests pass, limitations are documented and device QA evidence is attached.

## 9. Test matrix

| Area | Required cases |
|---|---|
| Consent | First consent, deny, revoke in Settings, already-authorized |
| Lifecycle | Start, stop, repeated start, repeated stop, crash, process death |
| Network | Wi-Fi, cellular, Ethernet where available, handover, airplane mode, captive portal |
| Routing | All apps, selected apps, excluded apps, app update/uninstall |
| DNS | Default, custom, invalid endpoint, timeout, fallback, IPv4, IPv6 |
| Filtering | Allow, block, wildcard, subdomain, category, temporary exception |
| Reliability | Another VPN, reboot, low memory, battery saver, thermal throttling |
| Privacy | No payload logs, DNS history off by default, redaction, clear data |
| UI | Permission, loading, empty, connected, reconnecting, error, recovery |
| Performance | Idle/active CPU, RAM, battery, latency, throughput, packet loss |

## 10. Definition of Done

- [ ] One Local VPN Labs entry is registered and navigable.
- [ ] Core VPN lifecycle uses Android's public API and respects user consent.
- [ ] Every visible feature is backed by a working implementation.
- [ ] DNS-only and full-tunnel capabilities are clearly distinguished.
- [ ] TCP/UDP + IPv4/IPv6 support is verified before full protection claims.
- [ ] Per-app routing and domain filtering pass integration tests.
- [ ] Stop/recovery is reliable in every supported state.
- [ ] No sensitive packet payloads or credentials are logged.
- [ ] Performance is measured on real devices.
- [ ] UI follows the existing OmniShizuku M3 Expressive system.
- [ ] Documentation, source attribution, known limitations and test evidence are complete.
- [ ] Debug build and CI checks pass.
- [ ] PR remains unmerged until explicit approval.

## 11. Explicit non-goals

- Remote VPN server infrastructure, subscriptions or exit-country selection.
- Public IP masking, geo-spoofing or anonymity guarantees.
- Bypassing Android VPN consent or silently replacing another VPN.
- TLS interception, certificate injection or reading encrypted app content.
- Capturing/storing full packet payloads.
- Claiming all ads can be blocked through DNS.
- Claiming protection is active when only settings are configured.
