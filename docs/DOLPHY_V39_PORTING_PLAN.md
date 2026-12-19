# Dolphy Enhanced v3.9 Porting & Compatibility Plan (`OmniShizuku` PR #897)

- **Upstream source:** `https://github.com/cameleonnbss/dolphy-enhanced`
- **Upstream version:** `v3.9-enhanced`
- **Upstream commit:** `0d1ebd6caf9a21042fb037ca51d916a495ec9a3d`
- **License:** GNU GPL-3.0 (identical `LICENSE` SHA-256 `3972dc9744f6499f0f9b2dbf76696f2ae7ad8af9b23dde66d6af86c9dfb36986`)
- **Host repository:** `krishna3163/OmniShizuku` (`fix/dolphy-real-plugin-runtime` → `dev`)

---

## 1. Build-Toolchain & Chaquopy Compatibility Analysis

| Property | OmniShizuku (`dev`) | Dolphy Enhanced (`v3.9-enhanced`) | Notes |
| --- | --- | --- | --- |
| Gradle | `9.8.2` | Gradle 8.x wrapper | No downgrade recommended |
| AGP | `9.5.3` | `8.9.1` | Major AGP gap |
| Kotlin | `2.4.21` | `2.1.0` | Built-in Kotlin in AGP 9.x |
| `compileSdk` / `targetSdk` | `37` (minor `1`) | `36` | OmniShizuku uses API 37 |
| `minSdk` | `26` | `26`+ | Compatible |
| NDK | `29.0.14206865` | Default | Compatible |
| Chaquopy | **Not enabled** | `17.0.0` (Python `3.11`) | Chaquopy `17.2.0` officially documents AGP `9.0`–`9.4` support; third-party projects report testing `17.2.0` on AGP `9.5.x`, so CI validation is mandatory before enabling |
| Mozilla Rhino | **`1.7.15.1` (added in PR #897)** | `1.7.15` (vulnerable) | Fixes `CVE-2025-66453` (`toFixed` DoS); `MPL-2.0` |

### Why AGP / Kotlin Are NOT Downgraded
Downgrading `OmniShizuku` from AGP `9.5.3` / Kotlin `2.4.21` / `compileSdk 37` to match upstream `dolphy-enhanced` (`8.9.1` / `2.1.0`) would break unrelated modules (`common`, `database`, `nightdog`, `server`, `tasker`), R8/bootclasspath transforms, and Compose Material 3 Expressive dependencies.

---

## 2. Isolated Gradle-Module Evaluation (Chaquopy)

| Option | Pros | Cons | Recommendation |
| --- | --- | --- | --- |
| **A. Direct Chaquopy in `:manager`** | Single APK, no extra module wiring | Couples every `:manager` build/split to Chaquopy + AGP `9.5.3` risk; inflates APK size and CI build time for all users | **Defer** until Chaquopy officially supports AGP `9.5+` or passes a dedicated CI spike |
| **B. Isolated `:dolphy-python` library module** | Keeps Python `3.11` assets/packaging out of `:manager` source sets; exposes a clean `DolphyPythonEngine` interface | Still evaluated under the same root AGP `9.5.3` classpath (Chaquopy Gradle plugin must still be compatible with AGP `9.5.3`); adds multi-ABI native libs to final APK unless shipped as a dynamic feature | **Preferred in-repo architecture** once Chaquopy `17.2.0+` is CI-verified on AGP `9.5.3` |
| **C. Standalone Companion APK (`OmniShizuku-Labs` PR #37)** | Complete AGP/Kotlin/Gradle isolation; zero APK bloat in `:manager`; matches upstream `dolphy-enhanced` build stack (`AGP 8.9.1`, `Chaquopy 17.0.0`, `Rhino`) | Requires separate APK installation and IPC bridge for tight OmniShizuku host integration | **Best zero-risk fallback** while `:manager` remains on AGP `9.5.3` |

---

## 3. Concrete Upstream Porting Plan

### Phase A — JavaScript Engine (Mozilla Rhino `1.7.15.1`)
- Dependency added in `manager/build.gradle`: `org.mozilla:rhino:1.7.15.1` (`MPL-2.0`, fixes `CVE-2025-66453`).
- Next step: port upstream `plugin/js/JsUiBuilder.kt` (952 lines) and `plugin/js/JsPluginSession.kt` (2,915 lines) into `moe.shizuku.manager.feature.dolphy.js`, binding device/shell calls strictly through `DolphyDeviceBridge` (never unrestricted `Runtime.exec`), `DolphyPermissionManager`, `DolphySafetyPolicy`, and `DolphyAuditLogStore`.
- Replace the unsupported-runtime branch in `DolphyPluginRuntime.kt` only after unit tests execute real JS plugins under Rhino `1.7.15.1`.

### Phase B — Python Engine (`dolphy_runtime.py` + Chaquopy)
- Create a dedicated `:dolphy-python` module (or verify a Chaquopy `17.2.0` branch on AGP `9.5.3` CI) bundling upstream `app/src/main/python/dolphy_runtime.py` (394 lines) verbatim with GPL-3.0 header.
- Port upstream:
  - `plugin/python/PythonPluginBridge.kt` (398 lines) — route all Android/Shizuku/root/BLE/Wi-Fi/DEX calls through `DolphyDeviceBridge` + `DolphyDexLoader`.
  - `plugin/python/PythonPluginSession.kt` (243 lines) — implement `load`, `render`, `invokeAction`, `refresh`, `stop`, and `unload`.
  - `plugin/python/PythonUiParser.kt` (104 lines) — map upstream UI nodes to OmniShizuku's Material 3 renderer.
- Retire `DolphyPythonInterpreter.kt` (1,994-line subset) once CPython executes all non-blocked official `.dolphyplugin` examples cleanly.

### Phase C — Unified `PluginManager` & Policy Layer
- Port upstream `plugin/PluginManager.kt` (863 lines), `PluginSession.kt` (43 lines), `PluginDownloadPolicy.kt` (77 lines), and `PluginDexRegistry.kt` (207 lines) incrementally behind OmniShizuku's existing facade (`DolphyPluginManager.kt`).
- Keep these PR #897 security controls mandatory in the adapter layer:
  1. `DolphyDexLoader.kt` (SHA-256 verification, read-only `DexClassLoader`, `dex` permission gate, cleanup on `close()`).
  2. `DolphyDeviceBridge.kt` (`IShizukuService.Stub.asInterface(Shizuku.getBinder()).newProcess(...)`, host `Shizuku.checkSelfPermission()`, 10s timeout, 8,192-byte output cap, `DolphyAuditLogStore` logging).
  3. `DolphyPluginManager.isSafeBundledAssetUrl` (blocks path traversal outside `dolphy/examples/*.dolphyplugin`).
  4. `DolphySafetyPolicy` (keeps `ble_asset_pack.dolphyplugin` blocked for `ble_spam`).
  5. Explicit error reporting (no silent swallowing or fake fallback UI cards).
  6. `THIRD_PARTY_NOTICES.md`, `NOTICE`, `LICENSE`, and GPL-3.0 SPDX headers on all adapted files.
