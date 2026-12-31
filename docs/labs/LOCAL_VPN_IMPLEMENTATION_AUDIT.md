# Local VPN Lab — Implementation Audit & Architecture Decision Record

> **Branch:** `feat/local-vpn-lab`  
> **Base:** `main` (`6f3a41348cdfd511deff937d842c8b0abc41d7e8`)  
> **Specification:** `docs/labs/LOCAL_VPN_LAB.md`  
> **Open PR:** Draft PR #1616 (`docs(labs): define complete Local VPN Lab and implementation roadmap`)  
> **Date:** 2026-12-31

## 1. Executive Summary

This audit maps OmniShizuku's existing codebase before implementing the unified **Local VPN Lab** (`moe.shizuku.manager.labs.localvpn`). The app already contains modern Material 3 Expressive components, DataStore Preferences, OkHttp 5.5.1, `kotlinx-serialization-json`, DNS presets, hostname validation, and a clean Labs registry (`Detail`, `FeatureRegistry`, `DetailHost`, `LabsScreen`). No existing `VpnService` implementation exists inside OmniShizuku, so Local VPN Lab fills a genuine gap without duplication.

## 2. Existing Reusable Components

| Component | Path | Reuse Strategy |
|---|---|---|
| Labs navigation enum | `manager/src/main/java/moe/shizuku/manager/ui/Detail.kt` | Add `Detail.LOCAL_VPN` entry |
| Central feature registry | `manager/src/main/java/moe/shizuku/manager/feature/registry/FeatureRegistry.kt` | Register `Detail.LOCAL_VPN` with `FeatureProvider.ANDROID_API` (no Shizuku/Root required) |
| Detail router | `manager/src/main/java/moe/shizuku/manager/home/DetailHost.kt` | Route `Detail.LOCAL_VPN` to `LocalVpnScreen` |
| Labs hub UI & search | `manager/src/main/java/moe/shizuku/manager/ui/screen/LabsScreen.kt` & `LabsRegistry.kt` | Register single card under `LabCategory.NETWORK_CONNECTIVITY` and add search synonyms |
| DNS presets catalog | `manager/src/main/java/moe/shizuku/manager/dns/DnsPresetCatalog.kt` | Reuse provider hostnames (Cloudflare, AdGuard, Quad9, Google, Mullvad, Control D, LibreDNS, etc.) as selectable DNS endpoints, not VPN branding |
| DNS hostname validator | `manager/src/main/java/moe/shizuku/manager/utils/DnsHostnameValidator.kt` | Reuse `DnsHostnameValidator.normalize()` for custom DNS / DoT endpoint validation |
| M3 Expressive theme | `manager/src/main/java/moe/shizuku/manager/ui/theme/Theme.kt` & `OmniTokens.kt` | Preserve `ShizukuTheme`, `ThemeStore`, `ThemeState`, `OmniTokens`, `LocalAmoledTheme`, `LocalTelevision` |
| Labs scaffold & banners | `manager/src/main/java/moe/shizuku/manager/ui/component/LabToolScaffold.kt` | Reuse top bar, back navigation, and `LabToolStatusBanner` |
| Quick Settings tile pattern | `manager/src/main/java/moe/shizuku/manager/tile/SettingsVpnTileService.kt` | Follow `TileService` lifecycle convention for optional `LocalVpnTileService` |
| Execution mode registry | `manager/src/main/java/moe/shizuku/manager/labs/common/LabExecutionMode.kt` | Add `LabToolId.LOCAL_VPN` |

### Existing `VpnService` references checked
- `manager/src/main/AndroidManifest.xml:31` — `<queries>` intent filter for `android.net.VpnService` (package visibility).
- `manager/src/main/java/moe/shizuku/manager/manage/Hiding.kt:948` — queries apps declaring `VpnService` for VPN hiding.
- `manager/src/main/java/moe/shizuku/manager/ui/screen/LabsToggleScreen.kt:663` — comment noting multiple VPN apps on device.
- **Result:** No existing `VpnService` subclass or packet tunnel implementation exists in the repo. Zero duplication.

## 3. Dependency & Compatibility Analysis

| Property / Dependency | Version in Repo | Notes |
|---|---|---|
| `compileSdk` / `targetSdk` | `37` (`37.1` minor) | Requires `foregroundServiceType="specialUse"` with `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` for foreground VPN service on API 34+ |
| `minSdk` | `26` (Android 8.0) | `VpnService`, `ConnectivityManager.NetworkCallback`, `NotificationChannel` all supported natively |
| Kotlin / Compose BOM | `2.4.21` / `2026.12.00` | Material 3 `1.5.0` with `ExperimentalMaterial3ExpressiveApi` enabled |
| `kotlinx-coroutines-android` | `1.11.0` | Used for cancellation-safe tunnel I/O on `Dispatchers.IO` |
| `kotlinx-serialization-json` | `1.11.0` | Used for typed config, rules, profiles, and JSON export |
| `androidx.datastore:datastore-preferences` | `1.1.4` | Existing persistence stack for `LocalVpnRepository` |
| `com.squareup.okhttp3:okhttp` | `5.5.1` | Used for real DNS-over-HTTPS (RFC 8484 wire format) with TLS certificate verification |
| `junit` / `kotlinx-coroutines-test` / `org.json` | `4.13.2` / `1.11.0` / `20260814` | Used for JVM unit tests |
| New dependencies added | **None** | Zero unnecessary third-party dependencies added |

## 4. Architecture Decision Record (ADR): Packet Engine Selection

### Decision
Implement a **clean `LocalVpnEngine` interface** and ship Phase 1–3 with a **DNS-Only Local TUN Engine (`DnsTunnelPacketEngine`)** that routes only the virtual DNS resolver IP (`10.254.254.2/32`, optional IPv6 `fd00:4f6d:6e69::2/128`) into the TUN interface, performs real IPv4/IPv6 UDP DNS packet parsing, policy evaluation, encrypted DoH/DoT forwarding, and valid packet checksum construction—while **explicitly reporting `PacketEngineCapability.DNS_INTERCEPTION_ONLY`**.

### Alternatives Evaluated

| Option | Licence | TCP/UDP + IPv4/IPv6 | Footprint / Maintenance | Verdict |
|---|---|---|---|---|
| **Custom minimal userspace TCP/IP stack in Kotlin** | GPL-3.0 | Fragile; high risk of broken retransmits, window scaling, congestion control | High bug & CVE surface | **Rejected** — spec explicitly forbids writing an incomplete TCP/IP stack |
| **`hev-socks5-tunnel` (native C + lwIP)** | MIT (GPL-3.0 compatible) | Full IPv4/IPv6 TCP/UDP | Lightweight native `.so`, active, requires NDK build + SOCKS5 upstream proxy | **Deferred to Phase 4+** — best candidate for future full-tunnel mode |
| **`tun2socks` / `gvisor` netstack (Go)** | GPL-3.0 / Apache-2.0 | Full IPv4/IPv6 TCP/UDP | Heavy Go runtime (~15–30 MB binary size & higher idle RAM) | **Rejected** for low-end Android targets |
| **`DNS-Only Local TUN Engine` (`DnsTunnelPacketEngine`)** | GPL-3.0 (in-repo) | Full IPv4 + IPv6 UDP DNS interception; non-DNS traffic stays natively routed by Android OS | Zero extra native binaries, <5 MB RAM, zero broken TCP streams, honest scope | **Selected for MVP (Phases 1–3, 5–6)** |

## 5. Risks, Security Threat Model & Limitations

| Risk | Mitigation |
|---|---|
| Routing loop on upstream DNS | Every upstream socket uses `VpnService.protect()` before connecting/sending |
| Malicious or oversized blocklist | Strict 5 MB download cap, 200,000-line cap, domain-only parser, HTTPS only, never executes downloaded content |
| Fake "Encrypted DNS" indicator | `isEncryptedVerified` becomes `true` only after real TLS handshake + certificate validation succeeds |
| Stuck offline state on crash | Fail-open default; only virtual DNS IP is routed into TUN; OS cleanly tears down TUN on process death |
| Competing active VPN | Detects `NetworkCapabilities.TRANSPORT_VPN` and warns user before replacing another VPN |
| Privacy leak in logs | Query logging is **OFF by default**, capped at 100 entries, never captures packet payloads, redacted diagnostic export strips domains & package IDs |
| Build environment limitation | This execution sandbox has no Android SDK (`ANDROID_HOME` unset); Gradle compilation, lint, and APK assembly must be verified by GitHub Actions CI or a local Android SDK machine |
| Full TCP/UDP tunneling | Not claimed in MVP; deferred to Phase 4 integration of a reviewed native engine (e.g., `hev-socks5-tunnel`) |
