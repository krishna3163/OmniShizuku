# Current State - OmniShizuku

## Project Identity
- **Name**: OmniShizuku
- **Package**: `com.krishna.omnishizuku` (namespace: `moe.shizuku.manager`)
- **Repository**: `krishna3163/OmniShizuku`
- **Local Toolchain**: Temurin JDK 21 (`C:\Android\jdk21`), Android SDK (`C:\Android\Sdk`, `platforms;android-37.1`, `build-tools;37.0.0`, `ndk;29.0.14206865`, `cmake;3.22.1`)

## Application Architecture
- **UI Framework**: Jetpack Compose with Material Design 3 Expressive (`OmniTokens`)
- **Language**: Kotlin (primary), Java (server/legacy), C++ (JNI via CMake)
- **Min / Target / Compile SDK**: 26 / 37 / 37 (Android 17)
- **Build Tool**: Gradle 9.8.2, AGP `9.5.0-rc01`, Kotlin `2.4.21`

## Completed Improvements (Latest Pass)
1. **Release Signing Configuration** (2026-12-01): The existing APK and manual release workflows now consume `RELEASE_KEYSTORE_BASE64`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`, and `RELEASE_STORE_PASSWORD`; release builds fail closed when signing inputs are absent, while PR/debug builds remain independent. No Jules automation exists in this checkout, so `JULES_API_KEY` is not consumed. Workflow execution and signing with repository secrets have not yet been verified.
1. **Caffeinate Quick Settings Long-Press Routing** (2026-11-29): Added `QS_TILE_PREFERENCES` handling for the quick actions dialog and robust `ComponentName`/legacy extra parsing, so Caffeinate tile long-press no longer falls through to Private DNS actions.
2. **Audio Mixer Module Created** (2026-11-27): New `audio/mixer` package with shared infrastructure for Audio Stream Master, Mixed Audio, and SoundMaster features including routing, volume mixing, gain staging, and AppOps-based focus management.
2. **GitHub Issue #73 Fixed**: `ShizukuConfigManager.java` no longer overwrites stored `FLAG_ALLOWED` entries with `0` on server restart (`shouldMigrateLegacyAllowed`), and flushes immediately on `updateLocked`/`removeLocked`.
2. **GitHub Issue #86 Fixed**: `AgyCliEngine.kt` falls back to `ModuleSettings.getComputApiKey()`, guards `agy fix` on `Shizuku.pingBinder()`, treats empty/`Command completed with no output.` logcat as healthy, and suppresses `Report Bug` in `TerminalScreen.kt` on missing API key notices.
3. **In-App Self-Update & Auto-Restart**:
   - Unified `HomeScreen` and `SettingsScreen` onto `SheveryUpdateChecker` + `SheveryAppUpdateDialog` targeting `krishna3163/OmniShizuku` with rolling `latest` / same-version `publishedAt` detection (`SheveryUpdateChecker`, `UpdateHelper`).
   - Fixed `AppUpdateInstaller` `PackageInstaller` BroadcastReceiver race condition, added `canRequestPackageInstalls()` handling and `AppUpdateSettingsGroup` error fallback when installer intent cannot be launched.
   - Added opt-in **"Restart after an update"** (`AppUpdateRestartReceiver` on `MY_PACKAGE_REPLACED`) ported from Shizuku+.
4. **Crash Reporting Consent & App Safety Check (Shizuku+ parity)**:
   - Disabled auto Crashlytics collection in `AndroidManifest.xml` until user consent (`Send reports` / `Don't send` prompt in `HomeScreen` + toggle in `SettingsScreen`), targeting Firebase project `omnishiziku` (automatic crashes) and `krishna3163/OmniShizuku` (manual bug reports, updated from upstream links in `BugReportDialog.kt`).
   - Added **App Safety Check** (`AppSafetyChecker`, `AppSafetyCheckSection`, `RequestPermissionActivity`, `SettingsScreen`): offline **Source & Signer** SHA-256, **VirusTotal** 70-scanner hash lookup, and **Pithus** malware intel lookup, showing key-required skip notices until configured.
5. **Top Shizuku Fork Fixes**:
   - **Shevery 14.6.1**: Binder dispatch startup guard in `ShizukuService.java` (skips `FLAG_STOPPED` apps on bulk startup, eliminates `forceStopPackageNoThrow` retry storms on non-manager clients) and bounded 2-thread executor in `BinderSender.kt`.
   - **thedjchi / Shizuku-Next**: 10-minute pairing timeout watchdog and clean teardown in `AdbPairingService.kt`.
   - **Manual Add App**: `AddAuthorizedAppDialog.kt` wired into `AppsScreen.kt` top bar.
   - **Legacy `rish` Compatibility**: Verified active (`LegacyRishCompatibilityService` / ID `1458`).
6. **`sameerasw/essentials` Parity & Broken Module Replacements**:
   - Added `EssentialsAccessibilityService`, `EssentialsNotificationListener`, `EssentialsHealth` (`#1895` Accessibility health check + 1-tap Shizuku auto-enable, `#1899` wake-window screen-off tracker), and `EssentialsHealthBanner`.
   - Replaced broken/leaking `PocketModeEngine` (`pocketContext=null` bug), `PocketModeService`, `SmartPixelsEngine`, `EdgeLightingEngine`, `VolumeSkipperEngine`, and the empty 51-line `IslandService` with real lifecycle-safe controllers (`PocketModeController`, `SmartPixelsController`, `EdgeLightingOverlayController`, `ButtonRemapController`, `IslandStateStore`, `IslandOverlayController`).
   - Added 6 Quick Settings tiles (`SmartPixelsTileService`, `EdgeLightingTileService`, `SoundModeTileService`, `StayAwakeTileService`, `LockScreenTileService`, `RefreshRateTileService`) and unhid fixed Essentials features in `EssentialsScreen.kt` and `LabsScreen.kt`.

## Latest Validation (2026-11-30)

- Wired the existing `SHELL_EXECUTION` authentication setting into shell command submission and `MODULE_MANAGEMENT` into module install, update, toggle, script, WebUI, trust, and delete actions. Module installs recheck after the system picker returns.
- Added the installer multi-file queue (up to 50 APK/APKS/XAPK/APKM selections), sequential install progress, and per-file result details while retaining the single-file package preview.
- Added bulk app-op selection and confirmation to Manage. Local compile attempts stop before Kotlin compilation because IntelliJ JBR lacks `bin/jlink.exe`, required for Android 37.1; GitHub Actions completed the manager unit tests and debug APK build successfully.
- Added confirmed multi-select hide/unhide actions to the shared Labs app-toggle list; the existing system/user filters and in-screen package cache remain active.
- Added Essentials status/quick-toggle affordances, permission group counts, and Force Dark bulk changes. Local JBR is still missing `jlink.exe`; push this commit to let GitHub Actions verify the new Kotlin/UI edits.

## Remaining Parity Backlog
- Full list tracked in `docs/project-memory/MASTER_TODO.md` (`FORK-12`..`FORK-14` and `ESS-09`..`ESS-12`).

## Build Status (as of 2026-11-30)

- Local `:manager:compileDebugKotlin` attempts are BLOCKED at Android library Java compile tasks by missing `jlink.exe` in configured IntelliJ JBR.
- GitHub Actions run `46431679621` — PASS: `:manager:testDebugUnitTest` and `:manager:assembleDebug`; debug APK artifact uploaded.
- Physical Shizuku/root/ADB/Dhizuku and OEM validation remain NOT_RUN.

- Labs TODO items 10-12 and 14 are complete: safe-mode reboot card, status-bar quick presets, and audited Display/DNS implementations.
- Local verification with Temurin JDK 21: :manager:testDebugUnitTest and :manager:assembleDebug both passed on 2026-11-30 (12m 43s).
- GitHub Actions Verify Android Changes run 46449863997 for c6dfbb passed tests, debug APK build, and artifact upload.

