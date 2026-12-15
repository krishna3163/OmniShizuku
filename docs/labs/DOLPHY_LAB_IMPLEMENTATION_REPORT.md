# Dolphy Lab Integration Report — OmniShizuku Labs

**Target Repository:** `krishna3163/OmniShizuku` (`feat/omnishizuku-labs-suite`)  
**Reference Feature Source:** `cameleonnbss/dolphy-enhanced` (GPL-3.0)  
**Official Plugin Catalog:** `krishna3163/Dolphy-app-Plugins` (`index.json`, `format: dolphy-plugins-v1`, 45 plugins)  

---

## 1. Architecture & Embedded Experience

Dolphy Enhanced is integrated directly into **OmniShizuku → Labs → Dolphy Lab** (`Detail.DOLPHY`) without requiring a separate companion APK install or duplicating OmniShizuku's existing Shizuku/Root/ADB infrastructure.

### Navigation & Internal Structure (`DolphyScreen.kt` + `DolphyLabSections.kt`)
1. **Dashboard** (`DolphyDashboardSection`): Live installed-plugin counts, NFC card-family count, quick-access navigation chips, hardware/privilege capability matrix (`DolphyDeviceBridge.buildCapabilityMatrix`), Safe Mode banner, and redacted recent audit log.
2. **Tools** (`DolphyToolsTab`):
   - **BLE Scanner & Service Inspector**: Live `BluetoothLeScanner` advertisement inspection, RSSI, MAC address, and GATT service UUID counts with runtime permission handling.
   - **NFC / RFID & HCE Status**: Adapter state, Host Card Emulation feature check, and direct system NFC settings shortcut.
   - **Network & Port Diagnostics**: Local Wi-Fi IP inspection and TCP port probe (`22, 53, 80, 443, 5555, 8080, 9100`).
   - **IR Blaster**: `ConsumerIrManager` hardware detection, built-in quick IR pack, and on-demand Flipper-IRDB `.ir` pack download & transmission.
   - **QR Code Generator**: Offline ZXing QR generation for Wi-Fi credentials, URLs, and arbitrary payloads.
3. **Plugins** (`DolphyUnifiedPluginsHost` → `DolphyPluginStoreAndInstalledSection`):
   - **Plugin Store**: Fetches `https://raw.githubusercontent.com/krishna3163/Dolphy-app-Plugins/HEAD/index.json` via `DolphyPluginsRepository`, shows compatibility badges (`Compatible`, `Partial Bridge`, `Requires Shizuku`, `Requires Root`, `Blocked by Safety Policy`), update detection (`compareVersions`), and source-review consent dialog before installation.
   - **Installed Plugins**: Enable/disable toggle, permission grant manager, crash-quarantine reset, uninstall, and in-process launch (`DolphyPluginHostDialog` → `DolphyPluginSession`).
4. **NFC & Data** (`DolphyNfcAndWordlistsSection`):
   - **NFC/RFID Reference Catalog** (`assets/dolphy/nfc/cards.json`): Searchable database of MIFARE, NTAG, DESFire, EMV, FeliCa, and transit/access card families.
   - **MAC / OUI Vendor Lookup** (`assets/dolphy/oui/manufacturers.json`): Instant prefix lookup (e.g., `00:1A:2B`).
   - **Streaming Wordlists** (`assets/dolphy/wordlists/`): Paginated `BufferedReader` viewer (`common.txt`, `router_defaults.txt`, plus user-generated numeric PIN lists) so large wordlists never load into RAM.
5. **AI & Dev** (`DolphyDeveloperAndAiSection`):
   - **AI Module Generator**: OpenAI-compatible / local Ollama endpoint configuration with `EncryptedSharedPreferences` (`AES256_GCM` / `AES256_SIV`) API key storage, prompt-to-`.dolphyplugin` generation, and direct install into the local plugin store.
   - **Developer & Security Controls**: Safe Mode global kill switch, per-plugin audit log viewer, and local plugin import.

---

## 2. Official Plugin Catalog Audit (`krishna3163/Dolphy-app-Plugins`)

Inspection of `Dolphy-app-Plugins/index.json` revealed **45 single-file Python (`BasePlugin`) `.dolphyplugin` modules** using module-level dunders (`__id__`, `__name__`, `__version__`, `__author__`, `__icon__`, `__description__`, `__permissions__`), with 1 plugin (`ble_scanner_dex_md3e`) embedding `DEX_DATA` + `DEX_SHA256`.

### Safety Policy Enforcement (`DolphySafetyPolicy`)
- **40 Plugins Allowed** (marked `COMPATIBLE`, `PARTIAL_BRIDGE`, `REQUIRES_SHIZUKU`, or `REQUIRES_ROOT` based on manifest inspection): Utilities, hardware/radio diagnostics, Morse/ASCII/Cortex tools, BLE/Wi-Fi/IR helpers, and reference/game modules.
- **5 Plugins Blocked (`BLOCKED_SAFETY_POLICY`)**:
  - `BT PWN Lab v4.3`
  - `Fast WiFi Bruteforce v10.8.1`
  - `iCloud Spoof v1.0.0`
  - `Signal Jammer Root v2 v2.0.0`
  - `WiFi Stresser v4.5.1`

---

## 3. Security, Trust Boundary & Licensing

- **In-Process Interpreter Disclosure**: OmniShizuku intentionally avoids bundling Chaquopy's ~15–20 MB native Python `.so` runtime; `.dolphyplugin` modules execute via `DolphyPluginSession`, an in-process Kotlin `BasePlugin` compatibility interpreter with a 4-second execution timeout (`withTimeoutOrNull`) and 3-crash automatic quarantine (`DolphySafeModeManager`). Because it runs in-process rather than in an OS-isolated sandbox, users must explicitly review plugin source code and grant permissions before installation/execution.
- **Package Boundary**: Zero imports of `com.droid.dolphy` (enforced by `scripts/test_repo_files_and_features.py`).
- **License & Attribution**: GPL-3.0 attributions for `cameleonnbss/dolphy-enhanced` and `krishna3163/Dolphy-app-Plugins` are recorded in `NOTICE`.

---

## 4. Verification Summary

- **Verified Locally**: `python3 -m unittest discover -s scripts -p "test_*.py" -v` (XML well-formedness, JSON asset validity, package declarations, no `com.droid.dolphy` imports, `NOTICE` attribution checks).
- **Pending CI / Device Verification**: Android Gradle build (`./gradlew :manager:compileDebugKotlin :manager:testDebugUnitTest :manager:assembleDebug`) and physical-device hardware checks (BLE, NFC, IR emitter, Shizuku/Root bridges) require an Android SDK / physical device environment.
