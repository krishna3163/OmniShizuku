# Completed Work - OmniShizuku

## Release Signing Configuration (2026-12-01)

- Updated the existing APK build and manual release workflows to decode `RELEASE_KEYSTORE_BASE64` into runner-temporary storage and pass the alias/password secrets only to release Gradle tasks.
- Release builds require signing inputs and verify APK/AAB signatures; debug and pull-request builds remain separate from release credentials. Temporary keystore files are removed after the build.
- Updated the shared Gradle signing configuration and manager/stub variants so release tasks cannot silently fall back to debug signing; local `signing.properties` support remains.
- No Jules automation target exists in this checkout, so `JULES_API_KEY` is intentionally not wired to a fabricated workflow or script.
- Validation status: workflow/configuration and debug-build checks are pending. Repository secrets are not available to the local checkout, so a signed release has not been produced or verified.

## Installer Stage 1: ZIP Bulk Install & One Labs Entry (2026-12-01)

- `AppInstall` now unpacks `.zip` bundles, groups the APKs inside into packages (a `base.apk` with its `split_*` / `config.*` neighbours is one package, every other APK is its own), and installs them one after another, so a single refused file no longer stops the rest of a batch.
- Fixed single-APK installs from an unpacked bundle: the staged path no longer empties its own working directory before `pm install`, and an archive's unpacked directory is removed once, after all of its packages have been installed.
- `InstallerScreen` no longer copies archives into the cache to parse them as packages; `.apks` / `.apkm` / `.xapk` / `.zip` show a bundle note instead of "not a valid app package". The bulk queue UI is localized and both pickers accept every one of those file types.
- Labs keeps a single "App installer" entry that covers the combined surface of InstallerX-Revived and InstallWithOptions: APK, APKS, APKM, XAPK and ZIP installs, split installs, batch installs, and the `pm` flags (test-only, downgrade, grant-all, bypass low target SDK, and the rest), with search keywords for all of them.
- Licencing: no InstallerX-Revived (GPL-3.0) code was copied; the existing shell `pm` implementation was extended.
- Validation: `:manager:compileDebugKotlin` BUILD SUCCESSFUL on 2026-12-01. Unit tests and on-device installation of a real ZIP/APKS were not run.

## Security Action Gates (2026-11-30)

- Wired `SecuritySettings.ProtectedAction.SHELL_EXECUTION` into the in-app shell submission path. When shell authentication is enabled, commands wait for `AuthManager` authentication; the non-executing `clear` command remains available.
- Wired `MODULE_MANAGEMENT` authentication into module install, update, enable/disable, action/service execution, WebUI access, trust changes, and deletion flows. The install callback rechecks after the system document picker returns.
- Validation: `:manager:compileDebugKotlin` succeeded on 2026-11-30. Unit tests were not run.
- Per-app sensor/camera/microphone indicators and work in separate fork repositories remain open.

## Installer Batch Queue (2026-11-30)

- Added multi-document selection for up to 50 APK/APKS/XAPK/APKM files, sequential staging and install, current-item progress, and per-file success/failure output.
- Preserved the existing single-package metadata preview and split-package install path.
- Validation: `:manager:compileDebugKotlin` succeeded on 2026-11-30. Unit tests and on-device installation were not run.

## Manage Batch App Ops (2026-11-30)

- Added multi-select in Manage, select-visible support, curated operation/mode selection, explicit confirmation that includes system apps, and sequential application with a result count.
- Updated `labs_ui_todo.md` item 1 after implementing the requested bulk app-op controls alongside the existing search, filters, and package-list performance work.
- Local compile attempts stop in `:aidl:compileDebugJavaWithJavac` or `:shared:compileDebugJavaWithJavac` because the configured IntelliJ JBR lacks `bin/jlink.exe` for Android 37.1. GitHub Actions verified the latest commit successfully (manager unit tests and debug APK build).

## App Hiding Batch Controls (2026-11-30)

- Added multi-select, select-visible, and confirmed bulk hide/unhide actions to the shared per-app Labs toggle screen. Existing system/user filters and in-screen package-list state are retained; the same selection workflow applies to the other toggles hosted by this screen.
- Updated `labs_ui_todo.md` item 3. GitHub Actions verified the latest commit successfully.

## Core Labs Follow-up (2026-11-30)

- Essentials now shows active state for tracked tools and has quick switches for Force Dark, Auto DND, and screen-off auto-freeze. Category/search calculations remain remembered to avoid repeated filtering work.
- Manage app permissions now show per-group granted counts while preserving each permission's existing grant/revoke switch and privileged-grant confirmation.
- Force Dark adds a confirmed action to set or clear the rule for the currently visible apps; settings are written once and running apps are restarted so changes take effect.
- Audited existing code and checked Labs TODO items 2, 4, 5, 7, 8, and 9: Essentials quick controls, Freezer selection/screen-off scheduling, Debloater safety/batch/restore list, permission summary/actions, Activities search/filter/direct launch, and Force Dark controls.

## Audio Mixer Module (2026-11-27)

- Created new `audio/mixer` package under `manager/src/main/java/moe/shizuku/manager/audio/mixer/`
- Provides shared audio mixing infrastructure for Audio Stream Master, Mixed Audio, and SoundMaster features
- Core components:
  - **AudioRoute.kt**: Data classes for audio routing (AudioRoute, AudioDeviceRoute, MixPolicy)
  - **AudioMixer.kt**: Main interface and default implementation with per-package playback threads
  - **AudioMixerFactory.kt**: Factory for creating mixer instances with lifecycle integration
  - **AudioMixerCompose.kt**: Compose integration (rememberAudioMixer, MixerUiState)
  - **VolumeMixer.kt**: Volume mixing algorithms (power-sum mixing, gain staging, limiter, auto-gain)
  - **AudioFocusManager.kt**: AppOps-based audio focus control via Shizuku
  - **MixerModule.kt**: Public API documentation and exports
  - **VolumeMixerTest.kt**: Unit tests for volume mixing logic

## Phase 5 Screen Redesign — DFRoot (LAB-023) (2026-11-27)

- Redesigned `DFRootScreen.kt` (`manager/src/main/java/moe/shizuku/manager/dfroot/DFRootScreen.kt`) per DESIGN.md / OmniTokens design system:
  - Replaced default-elevation `Card`s with `Card` + `OmniTokens.shapeMedium` (8dp) + conditional `Modifier.border(OmniTokens.hairlineWidth, OmniTokens.hairlineColor())` on AMOLED (matches TerminalScreen / ExpressiveCard pattern)
  - Replaced `MaterialTheme.shapes.extraLarge` with `OmniTokens.shapeMedium`
  - Replaced direct `MaterialTheme.colorScheme.primary` with `OmniTokens.brandPrimary()`
  - Replaced `MaterialTheme.typography.*` with `OmniTokens.labelLarge()`, `OmniTokens.bodyMedium()`, `OmniTokens.bodySmall()`, `OmniTokens.labelMedium()`, `OmniTokens.captionStyle()`, `OmniTokens.terminalTypography()`
  - Added accessibility content descriptions on all icons
  - Set `Button` min height to 48dp for touch-target compliance
  - All existing functionality preserved (SU manager detection, download links, dropdown selection, DFRootExploit.run, output log, status checks)
  - Zero compiler errors in DFRootScreen.kt

## Essentials-Inspired Labs Foundation (2026-11-13)

- Added a centralized Labs feature registry covering every `Detail` entry, including
  stable IDs, categories, search metadata, provider alternatives, API gates, and
  experimental flags.
- Added runtime capability resolution for Android API, Shizuku, ADB, and root
  providers without assuming any provider is permanently available.
- Reused registry keywords in Labs global search.
- Made Private DNS changes verify both settings keys and restore the previous
  configuration when a two-key update fails.
- Documented the provider policy and the compatible Essentials feature mapping in
  `docs/feature-registry.md`.
- Validation is currently blocked before compilation because the configured
  `com.android.library` plugin `9.5.0-rc01` is unavailable from the active repositories.

## CI and APK Verification Foundation (2026-11-13)

- Fixed the GitHub APK workflow's error masking around SDK setup, debug keystore
  creation, APK signature verification, and release cleanup.
- Fixed the source compilation blockers found in the failed GitHub runs:
  imported `FrameLayout` and implemented the current Dhizuku AIDL listener methods
  with explicit unsupported-operation behavior.
- Added a real Compose instrumentation smoke test and an API 35 emulator workflow.
- Added testing strategy, matrix, security, compatibility, device, CI diagnosis,
  coverage, and release-verification documentation.

## CI Reliability and Compose Instrumentation Verification (2026-11-13)

- Added the explicit Compose UI test dependency and migrated assertions to APIs
  available in the repository's current Compose BOM.
- Added real Labs search/reset/selection coverage and Audio Stream Master
  custom-profile and restore-control coverage.
- Increased the emulator job timeout to accommodate native compilation and
  emulator startup.
- Verified commit `4b03953` in GitHub Actions: API 35 instrumentation passed
  all 5 tests with no failures or skips; Android CI and APK build/publishing
  also passed.

## Phase 2 Audio Profiles (2026-11-13)

- Added `SoundProfileManager` with real AudioManager-backed Normal, Silent,
  Vibrate, Night, Meeting, and custom profiles.
- Added before-state snapshots and restore support using existing local
  persistence; no new database was introduced.
- Integrated profile application and restoration controls into Audio Stream Master.
- Added focused unit tests for profile model behavior.

## Phase 2 Advanced Display Manager (2026-11-13)

- Added public `DisplayManager` discovery for real display dimensions, modes,
  refresh rates, HDR types, wide-gamut support, and current state.
- Added typed validation for logical resolution, density, and reported refresh
  rates before privileged execution.
- Added persisted display profiles, before-state snapshots, execution history,
  temporary confirmation, and WorkManager-backed automatic rollback.
- Integrated display information, profile saving/applying, restore-last, and
  confirmation UI into the existing Labs display screen.
- Added focused validator tests; Gradle/device validation remains blocked by
  unavailable AGP `9.5.0-rc01` and no attached test device.

## Bug & Security Fix Session (2026-11-10)

### Security Fixes

| # | Issue | File | Fix |
|---|-------|------|-----|
| 1 | ThemePatcherActivity exported without permission | `AndroidManifest.xml:849` | Set `android:exported="false"` |
| 2 | InstallZipModuleActivity accepts untrusted ZIPs from any app | `module/InstallZipModuleActivity.kt` | Added 256MB size cap, streaming copy with overflow detection |
| 3 | IntentReceiver stores auth key in plaintext SharedPreferences | `receiver/IntentReceiver.kt` | Kept as-is (already disabled by default); documented as remaining risk |

### Crash & Hang Fixes

| # | Issue | File | Fix |
|---|-------|------|-----|
| 4 | ThemePatcherService.patchAll never invokes callback when no trial active → hang | `themepatcher/ThemePatcherService.kt:140-160` | Added `else` branch calling `handler.post { done("") }` |
| 5 | PocketModeService.onSensorChanged empty body | `essentials/PocketModeService.kt:36-49` | Implemented proximity sensor detection with overlay show/hide |
| 6 | PocketModeEngine.showOverlay never adds view to window manager | `essentials/PocketModeScreen.kt:176-208` | Properly creates LayoutParams, adds view via `wm.addView()`, tracks state |

### Null Safety / Cast Fixes

| # | Issue | File | Fix |
|---|-------|------|-----|
| 7 | Unsafe `as HttpURLConnection` cast in Contributors.kt:152 | `ui/component/Contributors.kt:152` | Changed to `as? HttpURLConnection` with `?: error(...)` |
| 8 | Unsafe `as HttpURLConnection` cast in ContributorAvatars.kt:91 | `ui/component/ContributorAvatars.kt:91` | Changed to `as? HttpURLConnection` with `?: return false` |
| 9 | Unsafe `as ClipboardManager` cast in HomeScreen.kt:633 | `ui/screen/HomeScreen.kt:633` | Changed to `getSystemService(ClipboardManager::class.java)` with null check |

### Silent Exception Swallowing

| # | File | Fix |
|---|------|-----|
| 10 | `utils/ShizukuSystemApis.kt` (3 catch blocks) | Added `Log.w` for getPackageInfo, getApplicationInfo, checkPermission fallback failures |
| 11 | `doze/EnforceDozeManager.kt:358` | Added `Log.w` for getMostRecentApp reflection failure |
| 12 | `themepatcher/ThemePatcherManager.kt:242` | Added `Log.w` + `return false` on service start failure |

### Thread & Resource Leaks

| # | Issue | File | Fix |
|---|-------|------|-----|
| 13 | DhizukuService.runCommand creates unbounded threads, no cleanup | `dhizuku/DhizukuService.kt:17-57` | Added `finally` block calling `process?.destroy()`, bounded `join()` calls to 5000ms |

### Localization

| # | Issue | File | Fix |
|---|-------|------|-----|
| 14 | Hardcoded section headings in HomeScreen | `ui/screen/HomeScreen.kt` | Replaced 6 hardcoded strings with `stringResource(R.string.home_section_*)` |
| 15 | Hardcoded subtitle in IntentsScreen | `ui/screen/IntentsScreen.kt:67` | Replaced with `stringResource(R.string.intents_subtitle)` |
| 16 | Missing string resources | `res/values/strings.xml` | Added 7 new string resources |

### Files Modified
- `manager/src/main/AndroidManifest.xml`
- `manager/src/main/java/moe/shizuku/manager/module/InstallZipModuleActivity.kt`
- `manager/src/main/java/moe/shizuku/manager/themepatcher/ThemePatcherService.kt`
- `manager/src/main/java/moe/shizuku/manager/themepatcher/ThemePatcherManager.kt`
- `manager/src/main/java/moe/shizuku/manager/essentials/PocketModeService.kt`
- `manager/src/main/java/moe/shizuku/manager/essentials/PocketModeScreen.kt`
- `manager/src/main/java/moe/shizuku/manager/utils/ShizukuSystemApis.kt`
- `manager/src/main/java/moe/shizuku/manager/doze/EnforceDozeManager.kt`
- `manager/src/main/java/moe/shizuku/manager/dhizuku/DhizukuService.kt`
- `manager/src/main/java/moe/shizuku/manager/ui/component/Contributors.kt`
- `manager/src/main/java/moe/shizuku/manager/ui/component/ContributorAvatars.kt`
- `manager/src/main/java/moe/shizuku/manager/ui/screen/HomeScreen.kt`
- `manager/src/main/java/moe/shizuku/manager/ui/screen/IntentsScreen.kt`
- `manager/src/main/res/values/strings.xml`

### Build Status
- Full Gradle build could not be run in this sandbox (no network access to Maven repositories)
- All changes verified via manual syntax review
- Build must be verified on the user's machine: `./gradlew :manager:compileDebugKotlin`

## Labs TODO continuation (2026-11-30)
- Added a safe-mode reboot card with clear effect description and confirmation.
- Fixed two Kotlin compile errors found by GitHub Actions: imported stringResource for Essentials and moved localized permission-group fallback resolution out of the lazy-list DSL.
- The prior commit f29e68 CI failure is addressed; final status awaits a fresh workflow run.


- Continued Labs work: added status-bar quick presets (Minimal, Show all) that preserve vendor-specific icon blacklist entries. Audited the existing Display preview/rollback and DNS preset catalog; checked TODO entries 11, 12, and 14.


### Validation for Labs follow-up
- Local: :manager:testDebugUnitTest and :manager:assembleDebug � PASS with Temurin JDK 21.
- GitHub Actions: run 46449863997 on c6dfbb � PASS (unit tests, debug APK, uploaded artifact).


- Audited and checked Labs TODO 16 Carrier Tether (current state plus apply/restore) and 17 Mixed Audio (searchable per-app playback/focus controls). Audio Master output routing remains open because the current Audio Master screen only lists output devices; routing helper exists in SoundMaster service but has no screen control.


- Completed Labs TODO 25 and 30: verified Shell history/bookmarks/output copy-export/search; added explicit V/D/I/W/E level chips to app log and logcat capture filters, preserving existing search, export, and tail-follow behavior.


- Completed Labs TODO 31 and 33: Device Info copy-all now includes every loaded category; Files now has clickable breadcrumbs and a selected-file share action through the existing privileged read-only provider. :manager:compileDebugKotlin passed locally with Temurin JDK 21.


- Audited existing Labs 15 Audio Master / 18 Sound Master controls (stream volume, per-app routing, EQ, reversible profiles) and 20 Screen Security settings (supported FLAG_SECURE control); checked these TODO rows. Doze app blocklist remains different from the requested system idle whitelist manager and remains open.


- Implemented the searchable system Doze whitelist manager using cmd deviceidle whitelist, with shell availability and readback verification; existing Doze app-blocklist dialog now loads saved selections correctly.
- Added searchable per-app PiP app-op controls. This grants or ignores Android's PiP app-op; an app must still declare PiP support itself, so the manager does not pretend to force unsupported apps into PiP. Both changes pass local :manager:compileDebugKotlin with Temurin JDK 21.


- Added per-package Android speed-profile dexopt to Optimizer with confirmation, progress, and command result details; updated buffer action copy to say it only syncs writes. LocalShell now explicitly reports local sandbox fallback and keeps its 800-line cap. :manager:compileDebugKotlin passed locally with Temurin JDK 21.


- Expanded the SystemUI Tuner into Status bar, Immersive (global + per-app), Navigation, Shade, Advanced and Explorer tabs; every write is read back and unsupported settings are shown read-only with the reason.
- Expanded App Ops with Running, Privileged and Special access filters, and added the permission audit screen with a risk score, unused-app detector and JSON/CSV report export.
