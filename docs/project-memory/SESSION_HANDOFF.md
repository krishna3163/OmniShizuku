# Session Handoff - OmniShizuku

## Installer Stage 1: ZIP Bulk + One Labs Entry (2026-12-01)
- `AppInstall.install` treats `.zip` as a bundle: unpack, group APKs (base + splits per directory, everything else standalone), install each package in turn, aggregate refusals into one outcome.
- Fixed the staged single-APK script deleting its own directory, and moved archive cleanup to a single `finally` so multi-package zips keep their unpacked files until the end.
- `InstallerScreen`: archives skip the package-details read (no cache copy) and show a bundle note; bulk queue labels are string resources; pickers already accept `*/*`.
- Labs `Detail.INSTALL` entry unchanged in shape, keywords extended (apks/apkm/xapk/split/bulk/zip).
- Build: `:manager:compileDebugKotlin` BUILD SUCCESSFUL in 17m 43s on 2026-12-01 (`/tmp/omni_compile7.log`). Not done: device test with a real multi-app ZIP / APKS; `labs_ui_todo.md` "Installer Trust List & Batch Queue" stays open (no signature+UID trust list, no 200-entry history).

## Top Forks, Security, Auto-Update & Essentials Parity Pass (2026-11-26)
- Verified Temurin JDK 21 (`C:\Android\jdk21`) + Android SDK 37.1 (`C:\Android\Sdk`) local build/test environment.
- Fixed Issue #73 (`ShizukuConfigManager.java`), Issue #86 (`AgyCliEngine.kt` + `TerminalScreen.kt`), self-update / rolling `latest` detection & `AppUpdateInstaller` race condition, Crashlytics opt-in consent & repo links (`BugReportDialog.kt`, `HomeScreen.kt`, `SettingsScreen.kt`), Shizuku+ App Safety Check (`AppSafetyChecker.kt`, `AppSafetyCheckSection.kt`, `RequestPermissionActivity.kt`), Auto-Restart after update (`AppUpdateRestartReceiver.kt`), Manual Add App (`AddAuthorizedAppDialog.kt`, `AppsScreen.kt`), Shevery 14.6.1 binder startup guard (`ShizukuService.java`, `BinderSender.kt`), and `AdbPairingService.kt` timeout watchdog.
- Analyzed `sameerasw/essentials` (all 112 releases & 200 issues) and replaced OmniShizuku's broken Essentials stubs (`PocketModeService`/`PocketModeEngine`, `SmartPixelsEngine`, `EdgeLightingEngine`, `VolumeSkipperEngine`, `IslandService`/`IslandEngine`) with real `EssentialsAccessibilityService` + `EssentialsNotificationListener` + `EssentialsHealth` (`#1895`, `#1899`) + `PocketModeController` + `SmartPixelsController` + `EdgeLightingOverlayController` + `ButtonRemapController` + `IslandStateStore`/`IslandOverlayController` + 6 Quick Settings tiles (`EssentialsTiles.kt`), unhiding fixed items in `EssentialsScreen.kt` and `LabsScreen.kt`.
- Added unit tests across `:server` and `:manager` (`ShizukuConfigManagerTest`, `AgyCliEngineTest`, `UpdateRollingReleaseTest`, `AppSafetyCheckerAndRestartTest`, `EssentialsServiceLogicTest`).

## Essentials-inspired Labs expansion (2026-11-13)

- Added the centralized feature registry under `manager/.../feature/registry/`.
- Registry coverage is tested against every `Detail` enum entry.
- Labs search now includes registry keywords.
- Private DNS writes now verify state and roll back both settings keys on failure.
- Added `docs/feature-registry.md` with the reference-area mapping and technical
  limitations.
- Added `docs/phase2-feature-tracker.md` with evidence-based statuses for the
  requested Advanced Labs features.
- Added reversible Audio Stream Master sound profiles and snapshots using
  `AudioManager` plus local persistence.
- Added the initial Advanced Display Manager backend and integration:
  public display capability/mode discovery, typed validation, display profiles,
  persisted snapshots/history, temporary confirmation, and WorkManager rollback.
- Gradle validation is blocked in this environment because AGP `9.5.0-rc01`
  cannot be resolved from configured repositories.

## Previous Agent Actions (Session 2026-11-06)

### Phase 1: Design Repository Study
- Cloned VoltAgent/awesome-design-md to /tmp/awesome-design-md
- Inspected 84 DESIGN.md files from real brand design systems
- Identified 5 most relevant systems: Raycast, Warp, NVIDIA, Linear, Ollama
- Extracted 9 key design principles for OmniShizuku
- Created `docs/uiux/PHASE1_STUDY.md`

### Phase 4: Design System Application to Components
- Enhanced OmniTokens.kt with hairlineColor(), hairlineStrongColor(), terminalTypography(), hairlineWidth
- Updated ExpressiveCard.kt: tightened radius from 14dp to 10dp, reduced sizes
- Updated SegmentedColumn/SegmentedList/SegmentedCard: replaced tonalElevation with hairline borders, tightened radius from extraLarge to shapeLarge (12dp)

### Phase 5: Screen Redesign (Partial)
- LabsScreen.kt: Applied design system (brandPrimary, hairline borders, tightened radius)
- DisplayScreen.kt: Applied design system (brandPrimary focused border)
- ShellScreen.kt: Applied design system (brandPrimary focused border)
- TerminalScreen.kt: Applied design system (hairline border on status card)
- SettingsScreen.kt: Applied design system (brandPrimary in section headers)
- ModulesScreen.kt: Applied design system (hairline borders, OmniTokens typography, no tonalElevation)

## Files Changed (This Session)
- `docs/uiux/PHASE1_STUDY.md` — Created
- `docs/project-memory/COMPLETED_WORK.md` — Updated
- `docs/project-memory/CURRENT_STATE.md` — Updated
- `docs/project-memory/IN_PROGRESS.md` — Updated
- `manager/src/main/java/moe/shizuku/manager/ui/theme/OmniTokens.kt` — Enhanced
- `manager/src/main/java/moe/shizuku/manager/ui/component/ExpressiveCard.kt` — Updated
- `manager/src/main/java/moe/shizuku/manager/ui/component/SegmentedList.kt` — Updated
- `manager/src/main/java/moe/shizuku/manager/ui/screen/LabsScreen.kt` — Updated
- `manager/src/main/java/moe/shizuku/manager/ui/screen/DisplayScreen.kt` — Updated
- `manager/src/main/java/moe/shizuku/manager/ui/screen/ShellScreen.kt` — Updated
- `manager/src/main/java/moe/shizuku/manager/ui/screen/TerminalScreen.kt` — Updated
- `manager/src/main/java/moe/shizuku/manager/ui/screen/SettingsScreen.kt` — Updated
- `manager/src/main/java/moe/shizuku/manager/module/ModulesScreen.kt` — Updated

## Tests Passed
- `:manager:compileDebugKotlin` - BUILD SUCCESSFUL
- `:manager:testDebugUnitTest` - BUILD SUCCESSFUL (all tests pass)

## Tests Failed
- None

## Not Completed
- Phase 5: Screen Redesign remaining screens (Debloater, Freezer, DeviceInfo, Power, etc.)
- Phase 6: Motion and Interaction improvements
- Phase 7: Quality audits (final)
- Phase 8: Final Review

## What the Next Agent Must Inspect
1. `docs/project-memory/CURRENT_STATE.md` - Full project state
2. `docs/project-memory/COMPLETED_WORK.md` - What was completed
3. `docs/project-memory/IN_PROGRESS.md` - Active tasks
4. `docs/uiux/PHASE1_STUDY.md` - Design research findings
5. `manager/src/main/java/moe/shizuku/manager/ui/theme/OmniTokens.kt` - Design tokens
6. `manager/src/main/java/moe/shizuku/manager/ui/component/` - Reusable components
7. `docs/uiux/DESIGN.md` - Design system reference

## Exact Next Task
Continue Phase 5: Screen Redesign
- Apply Awesome Design MD principles to remaining screens:
  - DebloaterScreen.kt
  - FreezerScreen.kt
  - DeviceInfoScreen.kt (already uses SegmentedCard which now has hairline borders)
  - PowerScreen.kt
  - ManageScreen.kt
  - PermissionsScreen.kt
  - ActivitiesScreen.kt
  - AppDetailScreen.kt
  - AppsScreen.kt (partially updated)
  - Remaining 20+ screens

## Commands to Continue
```bash
cd /home/krishna/Downloads/tv/OmniShizuku
./gradlew :manager:compileDebugKotlin    # Verify build
./gradlew :manager:testDebugUnitTest     # Run tests
```

## Notes for Next Agent
- The design system is now established: OmniTokens with hairline borders, single accent (brand indigo #3F51B5), tight radius (8-12px)
- Key pattern: replace `tonalElevation` with hairline borders on AMOLED theme, use OmniTokens.shapeLarge/Medium instead of MaterialTheme.shapes.extraLarge
- Use `OmniTokens.brandPrimary()` instead of `MaterialTheme.colorScheme.primary` for accent colors
- Use `OmniTokens.bodyMedium()`, `OmniTokens.displayMedium()`, etc. for typography
- XML Activities (NetworkFirewallActivity, BugReportDialogActivity) use old View system - leave as-is

## Labs TODO continuation (2026-11-30)
- Completed TODO rows 10 Power, 11 Display (existing timed live preview and reset), 12 SystemUI Tuner (added Minimal/Show all status-bar presets), and 14 Private DNS (existing Cloudflare/AdGuard/Quad9/custom presets).
- Fixed CI compile errors in Essentials and AppDetailScreen discovered on the previous run.
- Local :manager:testDebugUnitTest + :manager:assembleDebug passed using C:\Android\jdk21; GitHub Actions run 46449863997 passed and uploaded APK artifact.
- Continue with Labs rows 13, 15-23 and utilities rows 25-33. Some requirements target separate fork repositories; keep open until their source checkouts are available.


## SystemUI Tuner + App Ops expansion (2026-12-01)
- SystemUI Tuner is now six tabs: Status bar (icon blacklist, clock seconds, battery percentage, clock position with read-back verification), Immersive (global policies plus per-app rules driven by the accessibility foreground hook), Navigation (gesture/three-button), Shade (current QS tile list, honest unsupported rows), Advanced (three animation scales, root-only SystemUI restart, restore defaults) and the existing Settings Explorer.
- Per-app immersive stores the policy that was in force when it was switched on and restores it when a listed app leaves; it writes at most one policy per app change.
- Every tuner write reads back: a rejected key is reported "Not supported on this build" rather than shown as applied. Settings with no AOSP key are listed with the reason they are read-only.
- App Ops list gained Running (shell `ps`), Privileged (/system/priv-app) and Special access (overlay, notification listener, accessibility) filters, with the chip row now horizontally scrollable.
- New App audit screen (shield in the Apps toolbar): permission risk score from granted sensitive permissions, unused-app detector (real last-use with usage access, otherwise labelled last-update fallback), and JSON/CSV report sharing. The score is shown as reach, never as a malware verdict.
- :manager:compileDebugKotlin passed locally with C:\Android\jdk21 after the SystemUI Tuner changes; the App Ops additions are compiling in the follow-up build.
