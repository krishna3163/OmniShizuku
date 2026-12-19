# Third-Party Notices

This file documents third-party source code, reference architectures, assets, and
runtime dependencies reused or adapted in **OmniShizuku**, in compliance with
the **GNU General Public License v3.0 (GPL-3.0)** and applicable upstream
licenses.

OmniShizuku's primary license is **GNU GPL-3.0** (`LICENSE`, SHA-256:
`3972dc9744f6499f0f9b2dbf76696f2ae7ad8af9b23dde66d6af86c9dfb36986`).
Additional existing third-party notices remain in [`NOTICE`](NOTICE) and
[`licenses/`](licenses/).

---

## 1. Dolphy Enhanced (`v3.9-enhanced`)

- **Project:** Dolphy Enhanced (enhanced fork of Dolphy-App)
- **Upstream repository:** https://github.com/cameleonnbss/dolphy-enhanced
- **Upstream version:** `v3.9-enhanced`
- **Upstream commit:** `0d1ebd6caf9a21042fb037ca51d916a495ec9a3d`
- **Original upstream project:** https://github.com/unvoiddd/Dolphy-App
- **Attribution / Authors:** `camzzz` (`cameleonnbss`, Dolphy Enhanced); `unvoiddd` and the Dolphy-App contributors (original project)
- **License:** GNU General Public License v3.0 (byte-for-byte identical `LICENSE` SHA-256: `3972dc9744f6499f0f9b2dbf76696f2ae7ad8af9b23dde66d6af86c9dfb36986`)
- **Reference integration repository:** https://github.com/krishna3163/OmniShizuku-Labs (Draft PR #37, `feat/dolphy-enhanced-v39-sync`)

### Assets Copied from Dolphy Enhanced

| Target Path in `OmniShizuku` | Origin / Description |
| --- | --- |
| `manager/src/main/assets/dolphy/examples/ble_asset_pack.dolphyplugin` | Official example plugin package (gated by `DolphySafetyPolicy` due to `ble_spam`) |
| `manager/src/main/assets/dolphy/examples/ble_scanner_dex_md3e.dolphyplugin` | Official example plugin package with embedded `BleAnalyzer` DEX (SHA-256 `7d4adbe2adfcdbe52bedbb9dd517d3ff09559a574fe699d4ffa6b8e08603c054`) |
| `manager/src/main/assets/dolphy/examples/integration_hooks.dolphyplugin` | Official example plugin package |
| `manager/src/main/assets/dolphy/examples/radio_lab.dolphyplugin` | Official example plugin package |
| `manager/src/main/assets/dolphy/examples/wifi_scanner_md3e.dolphyplugin` | Official example plugin package |
| `manager/src/main/assets/dolphy/examples/dex-source/` | `BleAnalyzer.java` source for the embedded DEX example |
| `manager/src/main/assets/dolphy/examples/README.md` | Upstream plugin examples documentation |
| `manager/src/main/assets/dolphy/nfc/cards.json` | NFC/RFID card catalog |
| `manager/src/main/assets/dolphy/oui/manufacturers.json` | IEEE OUI vendor database |
| `manager/src/main/assets/dolphy/wordlists/` | Bundled wordlists (`common.txt`, `router_defaults.txt`, `manifest.json`) |

### Kotlin Host & Compatibility Layer (`moe.shizuku.manager.feature.dolphy`)

OmniShizuku adapts Dolphy's plugin contract, manifest schema, safety gating, and
UI model into the existing OmniShizuku host under
`manager/src/main/java/moe/shizuku/manager/feature/dolphy/`:

- **`DolphyDexLoader.kt`** — Added in PR #897 (`5eb5139`). Implements `dex`
  permission enforcement, SHA-256 integrity verification, read-only
  `DexClassLoader` extraction, and cleanup on `close()`.
- **`DolphyDeviceBridge.kt`** — Modified in PR #897 (`5eb5139`, `5859004`). Adds
  BLE/Wi-Fi bridge APIs and wires privileged shell execution directly through
  `IShizukuService.Stub.asInterface(Shizuku.getBinder()).newProcess(...)` with
  `Shizuku.checkSelfPermission()`, 10-second timeout, bounded output capture
  (8,192 bytes), and `DolphyAuditLogStore` audit events (`SHIZUKU_EXEC`,
  `SHIZUKU_EXEC_DENIED`, `ROOT_EXEC`).
- **`DolphyPluginManager.kt`** — Modified in PR #897 (`5859004`). Adds offline
  bundled example discovery (`listBundledExamples`, `loadBundledExampleSource`)
  and strict `asset://dolphy/examples/*.dolphyplugin` path-traversal validation
  (`isSafeBundledAssetUrl`).
- **`DolphyPluginRuntime.kt`** — Modified in PR #897 (`5eb5139`). Removes
  silent error swallowing and fake fallback UI cards; wires refresh listener,
  `unload()` / BLE cleanup on `close()`, and explicit unsupported-runtime error
  reporting for JavaScript plugins.
- **`DolphyPythonInterpreter.kt`** — Modified in PR #897 (`5eb5139`). Custom
  in-process Kotlin Python-subset compatibility interpreter (NOT upstream
  Chaquopy/CPython `dolphy_runtime.py`). Adds `threading.Timer`,
  `time.monotonic()`, `sorted(key=...)`, `on_plugin_load` error reporting,
  `unload()`, and permission-gated shell execution.
- **`DolphyLabSections.kt`** — Modified in PR #897 (`5eb5139`, `5859004`). Wires
  refresh listener, explicit Stop button, and offline bundled examples in the
  plugin store UI.

> **Known Runtime Limitation:** Full upstream runtime parity requires
> integrating Chaquopy (`com.chaquo.python` + `dolphy_runtime.py`) and Mozilla
> Rhino (`org.mozilla:rhino`). Neither runtime is currently enabled in
> `:manager/build.gradle`.

---

## 2. Evaluated Upstream Runtime Dependencies (Not Yet Enabled in `:manager`)

| Dependency | Upstream Version | License | Notes |
| --- | --- | --- | --- |
| Chaquopy (`com.chaquo.python`) | `17.0.0` (upstream) / `17.2.0` (latest checked) | Verify exact license per Chaquopy release | Upstream Dolphy Enhanced targets AGP `8.9.1`. OmniShizuku currently targets **AGP `9.5.3` / Gradle `9.8.2` / Kotlin `2.4.21`**, while Chaquopy `17.2` documents support for AGP `9.0`–`9.4`. Not yet added to avoid breaking the multi-module build. |
| Mozilla Rhino (`org.mozilla:rhino`) | `1.7.15` (upstream) | Mozilla Public License 2.0 (`MPL-2.0`) | `1.7.15` is affected by `CVE-2025-66453` (fixed in `1.7.15.1` / `1.9.x`). Use a patched release (`>= 1.7.15.1`) if integrating Rhino into `:manager`. |

---

## 3. GPL-3.0 Distribution Requirements

When distributing builds that include Dolphy Enhanced code or adapted assets:

1. Preserve this `THIRD_PARTY_NOTICES.md`, `NOTICE`, `LICENSE`, and all
   file-level copyright and modification headers.
2. Provide corresponding source code, Gradle build configuration, and exact
   dependency coordinates under GNU GPL-3.0.
3. Document any future modifications to adapted upstream files clearly.

<!-- DOLPHY_ENHANCED_VENDOR_START -->
## Dolphy Enhanced (Embedded `:dolphy` Library Module)

- **Upstream Repository:** https://github.com/cameleonnbss/dolphy-enhanced
- **Original Upstream Project:** Dolphy by `unvoiddd` — GPL-3.0
- **Version Vendored:** `3.9-enhanced` (versionCode 39)
- **License:** GNU General Public License v3.0 (`licenses/GPL-3.0-dolphy-enhanced.txt`)
- **Modifications for OmniShizuku:**
  - Converted `:dolphy` from `com.android.application` to `com.android.library` aligned with OmniShizuku AGP `9.5.3` / Kotlin `2.4.21` / Compose BOM `2026.12.00` / Rhino `1.7.15.1` (CVE-2025-66453 fix).
  - Removed standalone `LAUNCHER` intent-filter, duplicate `ShizukuProvider`, and conflicting `<application>` attributes from `dolphy/src/main/AndroidManifest.xml` so Dolphy runs exclusively inside OmniShizuku.
  - Added `DolphyHostInit.kt` (called from `com.droid.dolphy.MainActivity.onCreate`) so Dolphy initializes without replacing OmniShizuku's `Application` class.
  - Added compile-safe `ChaquopyCompat.kt` shim so upstream `PythonPluginBridge.kt` and `PythonPluginSession.kt` stay unmodified while Chaquopy catches up to AGP `9.5.3`.
<!-- DOLPHY_ENHANCED_VENDOR_END -->
