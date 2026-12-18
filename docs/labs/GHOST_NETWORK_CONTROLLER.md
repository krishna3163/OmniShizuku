# Ghost Network Controller — OmniShizuku Labs

Clean-room cellular availability, SIM inspection, OEM preset, scheduling validation, and diagnostics module integrated into **OmniShizuku → Labs**.

> **Clean-room notice:** `Foxlape/GhostMode` (Apache-2.0) was consulted strictly as a feature-level reference. All code, names, models, UI, and tests in this repository are independently implemented under `GPL-3.0-only`.

## Navigation

`OmniShizuku → Labs → Ghost Network Controller`

Registration points:
- `LabToolId.GHOST_NETWORK_CONTROLLER` (`manager/src/main/java/moe/shizuku/manager/labs/common/LabExecutionMode.kt`)
- `Detail.GHOST_NETWORK_CONTROLLER` (`manager/src/main/java/moe/shizuku/manager/ui/Detail.kt`)
- `DetailHost` routing (`manager/src/main/java/moe/shizuku/manager/home/DetailHost.kt`)
- `FeatureRegistry` (`manager/src/main/java/moe/shizuku/manager/feature/registry/FeatureRegistry.kt`) — requires Shizuku (server running) or Root
- `LabsScreen.kt` card & `suiteItems` entry (committed in `ac65f1a`)
- `strings.xml` `tab_ghost_network_controller` (committed in `ac65f1a`)

## Architecture

Package: `moe.shizuku.manager.labs.ghostnetwork`

| File | Responsibility |
| --- | --- |
| `GhostNetworkModels.kt` | `@Serializable` state, preset, SIM slot, SHA-256 snapshot, log, session, schedule, and dashboard models |
| `GhostNetworkPresetCatalog.kt` | 7 built-in OEM profiles (`universal-android`, `stock-pixel`, `samsung-one-ui`, `xiaomi-hyperos`, `oneplus-oxygenos`, `vivo-iqoo`, `legacy-android`), allowlist validator, untrusted JSON rejection guard |
| `GhostNetworkManager.kt` | Reuses `LabCapabilityDetector` (no duplicate Shizuku manager) and `LogRedactor`; OEM classification, Shizuku-with-permission/Root provider policy, execution lock, SHA-256 snapshot verification, overnight schedule evaluation, sensitive ID redaction |
| `GhostNetworkViewModel.kt` | State holder for all 8 tabs, live capability refresh via `LabCapabilityDetector.snapshot`, live re-verification at confirmation (fail-closed), `LabOperationHistoryStore` logging, consent gating bound to the confirmed preset ID, session-only SHA-256 preflight metadata capture/clear, overnight-aware schedule conflict counter, retention-window history filter |
| `GhostNetworkScreen.kt` | Material 3 Compose UI using `LabToolScaffold`, `LabCapabilityBanner`, `LabOperationHistoryDialog`, emergency-calling warning banner, accessible switches, time-invalidated retention view, targeted Clear based on stored Ghost entries, and 8 tabbed views |

### Compose UI Tabs

1. **Overview** — Current profile, detected OEM, provider status, validation window summary, last status message, unsupported-device warnings.
2. **Network Presets** — 7 built-in OEM presets, preview, compatibility notes, and explicit confirmation dialog (re-verifies provider readiness and captures **session-only preflight metadata only**; live carrier radio mutation is pending host telephony adapter validation).
3. **OEM Compatibility** — Device/OEM classification, Android version support, Shizuku/Root readiness, limitations without unverified claims.
4. **Scheduling & Automation (Validation Only)** — Provides a fixed sample overnight window and in-memory toggles with overlap conflict counting (including across midnight). Custom schedule rules, next-execution display, and background scheduled execution are **pending**; do not rely on this tab to automate network changes.
5. **Diagnostics** — Sanitized diagnostic snapshot and SIM identifier privacy policy.
6. **Session History** — Local-only Ghost Network entries filtered by the selected display window via `LabOperationHistoryStore` (shared store is capped at 200 entries; Clear stays enabled whenever any stored Ghost Network entry exists).
7. **Backup & Recovery (Session Metadata Only)** — Displays the session-only SHA-256 preflight metadata snapshot captured during confirmation and allows clearing it. No live carrier backup or restore operation exists yet.
8. **Settings** — In-memory automation validation toggle, displayed history window selector (7d/14d/30d), and privacy information.

## Safety & Privacy Guarantees

- **Emergency calling guard:** Operations flagged as touching emergency calling paths are blocked by default.
- **No false claims:** Android telephony behavior varies across OEMs, Android versions, modems, carriers, and IMS implementations; the UI does not promise incoming-call suppression while LTE/5G data stays active on all devices.
- **Allowlist & JSON validation:** Untrusted/injected JSON presets are rejected before reaching execution paths.
- **Snapshot integrity & binding:** Pre-change metadata snapshots are verified with SHA-256 hashes and bound to the confirmed preset ID.
- **Redaction:** Sensitive telephony identifiers (IMSI, ICCID, IMEI, phone numbers) are redacted via `LogRedactor` before display or history storage.
- **Provider policy consistency:** `GhostNetworkManager.selectBestExecutionMode` accepts Shizuku only when permission is granted, and accepts Root otherwise. `FeatureRegistry` treats Shizuku as available when the server is running, so its readiness can be broader than the controller's. Unauthenticated ADB ports or wireless debugging flags do not pass readiness in either layer.

## Verification Commands

Run locally or in CI (Android SDK / Gradle not present in authoring sandbox):

```bash
./gradlew :manager:testDebugUnitTest --tests "*GhostNetworkControllerTest*"
./gradlew :manager:compileDebugKotlin
```

## Pending Follow-Ups

- Real-device OEM telephony adapter validation across Pixel, Samsung, Xiaomi, OnePlus, and vivo/iQOO.
- Live carrier backup/restore, custom schedule rules, next-execution display, and background scheduled execution.
- Quick Settings tile, Home Screen widget, and persistent active-state notification.
- Companion library PR: https://github.com/krishna3163/OmniShizuku-Labs/pull/36
