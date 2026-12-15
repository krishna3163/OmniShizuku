# OmniShizuku Labs Implementation Report

## Overview
This report documents the implementation of the seven native system tools and shared architecture in **OmniShizuku Labs** (`manager/src/main/java/moe/shizuku/manager/labs/`), integrated directly into `DetailHost.kt`, `ActiveFeaturesRegistry.kt`, `LabsScreen.kt`, `QuickTileSettingsScreen.kt`, and `AndroidManifest.xml`.

## 1. Shared Labs Architecture (`labs/common/`)
- **Files**: `LabExecutionMode.kt`, `LabOperationEngine.kt`, `LabSecurityAndUi.kt`
- **Execution Mode Detection**: Detects Standard Android APIs, Shizuku (`ShizukuStateMachine` / binder ping), Root (`Shell.getShell().isRoot`), ADB, and Wireless Debugging (`EnvironmentUtils`).
- **Explicit Permission Statuses**: `AVAILABLE`, `PERMISSION_REQUIRED`, `SHIZUKU_DISCONNECTED`, `ROOT_UNAVAILABLE`, `ADB_AUTH_REQUIRED`, `UNSUPPORTED_ANDROID_VERSION`, and `OEM_RESTRICTED`.
- **Safety & Auditability**: Package-name validation (`validatePackageName`), shell token validation (`isSafeShellToken`), timeout/cancellation-safe privileged execution (`runPrivilegedShell`), `LogRedactor` log masking, confirmation dialogs, and persisted operation history (`LabOperationHistoryStore`).

## 2. App Freezer (`labs/freezer/`)
- **Files**: `FreezerModels.kt`, `FreezerRepository.kt`, `FreezerAutoService.kt`, `FreezerScreen.kt`
- **Implemented**:
  - Installed app discovery (icon, name, package, version, versionCode, installed size, system/user classification, enabled/frozen state, last launch via `UsageStatsManager`).
  - Search, sort (alphabetical, install date, last used), filter (all, user, system, frozen, active), multi-select, select all, open app, App Info, Play Store / installer link.
  - Freeze/defrost individual & batch (`pm disable-user --user 0`, `pm suspend`, or Device Owner `setApplicationHidden`), defrost & launch, freeze & lock screen (`input keyevent 26` when privileged), restore previous state.
  - Foreground automation service (`FreezerAutoService`) for screen-off delayed freezing with charging exclusion and protected categories (alarms, messaging, navigation, critical system packages).
  - Salted SHA-256 PIN + `BiometricPrompt` lock, pinned home-screen shortcuts (`FreezerShortcutActivity`), custom groups/favorites, and Emergency Recovery tab.

## 3. System UI Tuner (`labs/systemuituner/`)
- **Files**: `SystemUiTunerModels.kt`, `SystemUiTunerManager.kt`, `SystemUiTunerScreen.kt`
- **Implemented**:
  - Status bar `icon_blacklist`, `clock_seconds`, `status_bar_show_battery_percent`, and Demo Mode (`sysui_demo_allowed` + `com.android.systemui.demo`).
  - Navigation mode detection (`config_navBarInteractionMode`), immersive `policy_control`, animation scales (`window_animation_scale`, `transition_animation_scale`, `animator_duration_scale`), and `sysui_qs_tiles` inspection/reset.
  - Built-in & custom profiles (Stock, Minimal, Clean Status Bar, Developer, Immersive, Custom) with JSON export/import and pre-change snapshot rollback.
- **Limitations**: Some OEM skins (MIUI/HyperOS, ColorOS, OneUI) ignore AOSP `icon_blacklist` keys or `policy_control` on Android 11+; clearly surfaced in UI.

## 4. EnforceDoze (`labs/enforcedoze/`)
- **Files**: `EnforceDozeModels.kt`, `EnforceDozeManager.kt`, `EnforceDozeService.kt`, `EnforceDozeScreen.kt`
- **Implemented**:
  - Foreground service (`EnforceDozeService`) triggering Doze after configurable screen-off delay, `dumpsys deviceidle` state & maintenance window parsing (`parseDeviceIdleDump`), force/unforce idle, and safe return to normal operation.
  - Doze whitelist manager (search, add/remove, recommended exclusions, original snapshot restore).
  - Motion sensor listing & Doze sensor restriction with confirmation & screen-on restoration, Wi-Fi management, Root-only mobile data management, charging/music/hotspot preservation, Tasker broadcast receiver (`com.krishna.omnishizuku.ACTION_ENFORCE_DOZE`), and Android-reported battery dashboard (no fabricated battery-saving percentages).

## 5. Carrier Tethering Controller (`labs/tethering/` + `tether/TetherScreen.kt`)
- **Files**: `CarrierTetheringModels.kt`, `CarrierTetheringController.kt`, `tether/TetherScreen.kt`
- **Implemented**:
  - Wi-Fi/USB/BT/Ethernet tethering status dashboard, `ip neigh` connected client parsing (`parseIpNeighOutput`), read-only carrier/SIM/provisioning info, official Android tethering settings route, and automation preferences.
  - Strictly device-management oriented; never bypasses carrier entitlement/billing or logs hotspot passwords.

## 6. Mixed Audio & Focus (`labs/audiofocus/`)
- **Files**: `AudioFocusModels.kt`, `MixedAudioFocusManager.kt`, `MixedAudioFocusScreen.kt`
- **Implemented**:
  - `AudioFocusRequest` management, `AudioPlaybackConfiguration` active sessions, `AudioDeviceInfo` output routing, AppOps `TAKE_AUDIO_FOCUS` concurrent playback override, 8 Audio Focus profiles, internal mixer channels, and focus event diagnostics.

## 7. SoundMaster DSP (`labs/soundmaster/`)
- **Files**: `DspModels.kt`, `DspEngine.kt`, `AutoEqRepository.kt`, `SoundMasterScreen.kt`
- **Implemented**:
  - Independent DSP pipeline: 5/10/15/31-band + Parametric EQ (RBJ biquads), 20 real presets, Dynamic Bass Boost, Dynamic Range Compressor, Brickwall Limiter, WAV RIFF Convolver (validated max 2 MB / 65,536 taps), Spatial/Crossfeed/Reverb/Analog Warmth, real-time 32-bin FFT + Peak/RMS visualizer, and interactive Canvas EQ curve.
  - Offline curated 20-headphone AutoEQ database + ParametricEQ text parser + user-triggered GitHub `jaakkopasanen/AutoEq` fetch/cache (MIT attribution).
  - Separate **App Audio Mode** (`AudioTrack` audition thread at `Process.THREAD_PRIORITY_AUDIO`) and **System Audio Mode** (`DynamicsProcessing` / `Equalizer` on session 0, honestly reporting OEM HAL restrictions if blocked).

## 8. Quick Settings Tiles (`labs/quicksettings/` + `quicktiles/QuickTileSettingsScreen.kt`)
- **Files**: `QuickSettingsCatalog.kt`, `LabsTileServices.kt`, `QuickTileSettingsScreen.kt`, `AndroidManifest.xml`
- **Implemented**: 12 native `TileService` components registered in `AndroidManifest.xml` with API 33+ `StatusBarManager.requestAddTileService` pinning and manual setup guidance for API 26–32.

## Verification & Testing Status
- **Static & Python Repository Guardrails (`scripts/test_repo_files_and_features.py`)**: Executed locally (`python3 -m unittest discover -s scripts -p "test_*.py" -v`).
- **JVM Unit Tests (`manager/src/test/java/moe/shizuku/manager/labs/`)**: `LabCommonAndSecurityTest.kt`, `SoundMasterDspTest.kt`, and `LabsSuiteLogicTest.kt` added; compiled & executed via GitHub Actions CI (`./gradlew :manager:testDebugUnitTest :manager:assembleDebug`) because the local sandbox has no Android SDK installed.
- **Physical Device Tests**: Not executed locally; require an Android device/emulator with Shizuku/Root/ADB.
