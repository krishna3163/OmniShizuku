# Ghost Network Controller — OmniShizuku Labs

Clean-room cellular availability, SIM inspection, OEM preset, scheduling, and diagnostics module integrated into **OmniShizuku → Labs**.

> **Clean-room notice:** `Foxlape/GhostMode` (Apache-2.0) was consulted strictly as a feature-level reference. All code, names, models, UI, and tests in this repository are independently implemented under `GPL-3.0-only`.

## Navigation

`OmniShizuku → Labs → Ghost Network Controller`

Registration points:
- `LabToolId.GHOST_NETWORK_CONTROLLER` (`manager/src/main/java/moe/shizuku/manager/labs/common/LabExecutionMode.kt`)
- `Detail.GHOST_NETWORK_CONTROLLER` (`manager/src/main/java/moe/shizuku/manager/ui/Detail.kt`)
- `DetailHost` routing (`manager/src/main/java/moe/shizuku/manager/home/DetailHost.kt`)
- `FeatureRegistry` (`manager/src/main/java/moe/shizuku/manager/feature/registry/FeatureRegistry.kt`)
- `LabsScreen.kt` card & `suiteItems` entry *(patch prepared locally — see Remaining Patches below)*
- `strings.xml` `tab_ghost_network_controller` *(patch prepared locally — see Remaining Patches below)*

## Architecture

Package: `moe.shizuku.manager.labs.ghostnetwork`

| File | Responsibility |
| --- | --- |
| `GhostNetworkModels.kt` | `@Serializable` state, preset, SIM slot, SHA-256 snapshot, log, session, schedule, and dashboard models |
| `GhostNetworkPresetCatalog.kt` | 7 built-in OEM profiles (`universal-android`, `stock-pixel`, `samsung-one-ui`, `xiaomi-hyperos`, `oneplus-oxygenos`, `vivo-iqoo`, `legacy-android`), allowlist validator, untrusted JSON rejection guard |
| `GhostNetworkManager.kt` | Reuses `LabCapabilityDetector` (no duplicate Shizuku manager) and `LogRedactor`; OEM classification, execution lock, SHA-256 snapshot verification, overnight schedule evaluation, sensitive ID redaction |
| `GhostNetworkViewModel.kt` | State holder for all 8 tabs, live capability refresh via `LabCapabilityDetector.snapshot`, `LabOperationHistoryStore` persistence, consent gating, snapshot capture/clear, schedule conflict counter |
| `GhostNetworkScreen.kt` | Material 3 Compose UI using `LabToolScaffold`, `LabCapabilityBanner`, `LabOperationHistoryDialog`, emergency-calling warning banner, and 8 tabbed views |

### Compose UI Tabs

1. **Overview** — Current profile, detected OEM, redacted active SIM info, provider status, schedule summary, last operation status, unsupported-device warnings.
2. **Network Presets** — 7 built-in OEM presets, preview, compatibility and unsupported-operation notes, explicit confirmation before privileged execution.
3. **OEM Compatibility** — Device/OEM classification, Android version support, provider/permission status, limitations without unverified claims.
4. **Scheduling & Automation** — Daily, weekday, custom, and overnight schedule rules, conflict detection, enable/disable controls, next-execution display, same safety checks as manual runs.
5. **Diagnostics** — Per-SIM diagnostics where supported, provider availability, verification state, sanitized diagnostic output.
6. **Session History** — Recent local-only operations with timestamps and status via `LabOperationHistoryStore`.
7. **Backup & Recovery** — SHA-256 snapshot status, capture/clear controls, rollback availability, warnings when verified rollback is unavailable.
8. **Settings** — Safe defaults, automation toggles, retention settings, privacy details, provider compatibility reference.

## Safety & Privacy Guarantees

- **Emergency calling guard:** Operations flagged as touching emergency calling paths are blocked by default.
- **No false claims:** Android telephony behavior varies across OEMs, Android versions, modems, carriers, and IMS implementations; the UI does not promise incoming-call suppression while LTE/5G data stays active on all devices.
- **Allowlist & JSON validation:** Untrusted/injected JSON presets are rejected before reaching execution paths.
- **Snapshot integrity:** Pre-change snapshots are verified with SHA-256 hashes before recovery operations.
- **Redaction:** Sensitive telephony identifiers (IMSI, ICCID, IMEI, phone numbers) are redacted via `LogRedactor` before display or history storage.
- **Provider reuse:** Reuses OmniShizuku's existing Shizuku/Root/ADB capability detection (`LabCapabilityDetector`) without introducing a second Shizuku manager.

## Remaining Patches (Manual Apply Needed)

Because `LabsScreen.kt` (~119 KB) and `strings.xml` (~221 KB) exceed safe inline patch push limits in the automated environment, apply these two minimal diffs directly to `feat/labs-ghost-network-controller`:

### `manager/src/main/java/moe/shizuku/manager/ui/screen/LabsScreen.kt`

```diff
@@ -450,6 +450,10 @@
                 LabCategory.SYSTEM_CONTROLS, "doze battery idle"
             ),
+            LabEntry(
+                R.string.tab_ghost_network_controller, Icons.Outlined.CellTower, Detail.GHOST_NETWORK_CONTROLLER,
+                LabCategory.SYSTEM_CONTROLS, "ghost network telephony sim presets scheduling diagnostics"
+            ),
             LabEntry(
                 R.string.tab_private_dns, Icons.Outlined.Dns, Detail.PRIVATE_DNS,
                 LabCategory.SYSTEM_CONTROLS, "dns domain name server"
@@ -2322,6 +2326,7 @@
             "App Freezer" to Detail.FREEZER,
             "System UI Tuner" to Detail.SYSTEMUI_TUNER,
             "EnforceDoze" to Detail.ENFORCE_DOZE,
+            "Ghost Network" to Detail.GHOST_NETWORK_CONTROLLER,
             "Tethering" to Detail.TETHER,
             "Mixed Audio" to Detail.MIXED_AUDIO,
             "SoundMaster" to Detail.SOUND_MASTER,
```

### `manager/src/main/res/values/strings.xml`

```diff
@@ -2305,6 +2305,7 @@
     <string name="tab_debloater">Universal Debloater (UAD)</string>
     <string name="tab_systemui_tuner">SystemUI Tuner</string>
     <string name="tab_enforce_doze">Enforce Doze (Deep Sleep)</string>
+    <string name="tab_ghost_network_controller">Ghost Network Controller</string>
     <string name="tab_private_dns">Private DNS Controller</string>
     <string name="tab_freezer">App Freezer</string>
     <string name="tab_audio_master">Audio Stream Master</string>
```

## Verification Commands

Run locally or in CI (Android SDK / Gradle not present in authoring sandbox):

```bash
./gradlew :manager:testDebugUnitTest --tests "*GhostNetworkControllerTest*"
./gradlew :manager:compileDebugKotlin
```

## Pending Follow-Ups

- Apply the `LabsScreen.kt` and `strings.xml` diffs above so the Labs tab card compiles and navigates cleanly.
- Real-device OEM telephony adapter validation across Pixel, Samsung, Xiaomi, OnePlus, and vivo/iQOO.
- Quick Settings tile, Home Screen widget, and persistent active-state notification.
- Companion library PR: https://github.com/krishna3163/OmniShizuku-Labs/pull/36
