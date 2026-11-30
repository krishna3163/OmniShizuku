# Master TODO - OmniShizuku UI/UX Engineering Program

## Status Legend
- [ ] Pending
- [~] In Progress
- [x] Completed
- [!] Blocked
- [-] Deferred

---

## Phase 0 — Discovery

| ID | Priority | Title | Requirements | Affected | Dependencies | Acceptance Criteria | Status |
|----|----------|-------|-------------|----------|--------------|---------------------|--------|
| P0-01 | P0 | Inspect source architecture | Read all modules, packages, build files | All | None | Architecture documented in BASELINE_AUDIT.md | [x] |
| P0-02 | P0 | Inspect existing UI | Read all screens, components, theme | All screens | None | UI patterns documented | [x] |
| P0-03 | P0 | Inspect feature completeness | List all features, status | All features | None | FEATURE_STATUS.md created | [x] |
| P0-04 | P0 | Establish baseline build | Run compile + tests | Build | None | Build SUCCESSFUL, tests PASS | [x] |
| P0-05 | P0 | Inspect Git state | Branch, commits, uncommitted changes | Git | None | Git state documented | [x] |

---

## Phase 1 — Tooling

| ID | Priority | Title | Requirements | Affected | Dependencies | Acceptance Criteria | Status |
|----|----------|-------|-------------|----------|--------------|---------------------|--------|
| P1-01 | P1 | Research UI UX Pro Max | Inspect repo, installation, skills | docs/uiux/research/ | None | UI_UX_PRO_MAX_RESEARCH.md created | [ ] |
| P1-02 | P1 | Research Impeccable | Inspect repo, commands, methods | docs/uiux/research/ | None | IMPECCABLE_RESEARCH.md created | [ ] |
| P1-03 | P1 | Research Emil Kowalski Skills | Read skill files, adapt to Android | docs/uiux/research/ | None | EMIL_SKILLS_RESEARCH.md created | [ ] |
| P1-04 | P1 | Research Awesome Design MD | Inspect DESIGN.md references | docs/uiux/research/ | None | AWESOME_DESIGN_MD_RESEARCH.md created | [ ] |
| P1-05 | P1 | Install compatible tools | Install skills that work with this agent | docs/ | None | Tools verified available | [ ] |
| P1-06 | P1 | Document commands | Record all available commands | docs/uiux/research/ | None | Command reference documented | [ ] |

---

## Phase 2 — Product and Design System

| ID | Priority | Title | Requirements | Affected | Dependencies | Acceptance Criteria | Status |
|----|----------|-------|-------------|----------|--------------|---------------------|--------|
| P2-01 | P1 | Define product identity | User personas, core principles, navigation model | docs/uiux/PRODUCT.md | P1 phase | PRODUCT.md written | [ ] |
| P2-02 | P1 | Define design system | Color tokens, typography, spacing, shapes, elevation | docs/uiux/DESIGN.md | P2-01 | DESIGN.md written with token system | [ ] |
| P2-03 | P1 | Create component inventory | List all existing components, variants | docs/uiux/COMPONENT_INVENTORY.md | P2-02 | Inventory complete | [ ] |
| P2-04 | P1 | Create screen inventory | List all screens, current state | docs/uiux/SCREEN_INVENTORY.md | P2-02 | Inventory complete | [ ] |

---

## Phase 3 — UI Audit

| ID | Priority | Title | Requirements | Affected | Dependencies | Acceptance Criteria | Status |
|----|----------|-------|-------------|----------|--------------|---------------------|--------|
| P3-01 | P1 | Audit Home Dashboard | Review against DESIGN.md | HomeScreen | P2 phase | Issues identified and prioritized | [ ] |
| P3-02 | P1 | Audit Settings Screen | Review against DESIGN.md | SettingsScreen | P2 phase | Issues identified and prioritized | [ ] |
| P3-03 | P1 | Audit Apps Screen | Review against DESIGN.md | AppsScreen | P2 phase | Issues identified and prioritized | [ ] |
| P3-04 | P1 | Audit Labs Screen | Review against DESIGN.md | LabsScreen | P2 phase | Issues identified and prioritized | [ ] |
| P3-05 | P1 | Audit all remaining screens | 15+ screens | All screens | P2 phase | All screens audited | [ ] |
| P3-06 | P1 | Identify duplicated components | Find copy-paste UI patterns | All components | P3 phase | Duplication documented | [ ] |
| P3-07 | P1 | Accessibility audit | TalkBack, contrast, touch targets | All screens | P3 phase | ACCESSIBILITY_AUDIT.md created | [ ] |
| P3-08 | P1 | Performance audit | Scroll jank, recomposition, main thread | All screens | P3 phase | PERFORMANCE_AUDIT.md created | [ ] |

---

## Phase 4 — Foundation

| ID | Priority | Title | Requirements | Affected | Dependencies | Acceptance Criteria | Status |
|----|----------|-------|-------------|----------|--------------|---------------------|--------|
| P4-01 | P1 | Implement shared design tokens | Color, typography, spacing, shape tokens | ui/theme/ | P2-02 | Token system in code | [ ] |
| P4-02 | P1 | Implement reusable components | Buttons, switches, status indicators, section headings | ui/component/ | P4-01 | Components compiled and used | [ ] |
| P4-03 | P1 | Establish navigation consistency | Tab bar, detail screens, back handling | ShizukuApp.kt | P4-02 | Navigation unified | [ ] |
| P4-04 | P1 | Empty/loading/error states | Consistent states across screens | All screens | P4-02 | States implemented | [ ] |
| P4-05 | P1 | Theme consistency | Dark, light, AMOLED, system color | ui/theme/ | P4-01 | All themes verified | [ ] |

---

## Phase 5 — Screen Redesign

| ID | Priority | Title | Requirements | Affected | Dependencies | Acceptance Criteria | Status |
|----|----------|-------|-------------|----------|--------------|---------------------|--------|
| P5-01 | P1 | Home Dashboard | Device identity, status, quick actions | HomeScreen | P4 phase | Redesigned, quality gates pass | [x] |
| P5-02 | P1 | Connection Centre | Shizuku, ADB, wireless debugging, root | Settings-related | P4 phase | Redesigned, quality gates pass | [x] |
| P5-03 | P1 | App Manager | List, filters, search, actions | AppsScreen | P4 phase | Redesigned, quality gates pass | [~] |
| P5-04 | P1 | Debloater | Discovery, risk, selection, preview | DebloaterScreen | P4 phase | Redesigned, quality gates pass | [ ] |
| P5-05 | P1 | Automation Centre | Tasks, triggers, execution state | Labs-related | P4 phase | Redesigned, quality gates pass | [ ] |
| P5-06 | P1 | Module Manager | Installed modules, status, actions | ModulesScreen | P4 phase | Redesigned, quality gates pass | [ ] |
| P5-07 | P1 | Terminal | Command input, output history | TerminalScreen | P4 phase | Redesigned, quality gates pass | [ ] |
| P5-08 | P1 | File Manager | Navigation, info, permissions | FilesScreen | P4 phase | Redesigned, quality gates pass | [ ] |
| P5-09 | P1 | Call Recording | Status, controls, recordings | CallRecorderScreen | P4 phase | Redesigned, quality gates pass | [ ] |
| P5-10 | P1 | Device Diagnostics | CPU, memory, storage, battery | DeviceInfoScreen | P4 phase | Redesigned, quality gates pass | [ ] |
| P5-11 | P1 | Settings | Appearance, theme, behavior, permissions | SettingsScreen | P4 phase | Redesigned, quality gates pass | [ ] |
| P5-12 | P2 | Remaining screens | All other screens not listed above | All remaining | P4 phase | All redesigned | [ ] |

---

## Phase 6 — Motion and Interaction

| ID | Priority | Title | Requirements | Affected | Dependencies | Acceptance Criteria | Status |
|----|----------|-------|-------------|----------|--------------|---------------------|--------|
| P6-01 | P2 | Audit existing animations | Review all animated transitions | All screens | P5 phase | Animation inventory | [ ] |
| P6-02 | P2 | Identify animation opportunities | High-value transitions only | All screens | P6-01 | Opportunities documented | [ ] |
| P6-03 | P2 | Remove unnecessary animations | Eliminate decorative motion | All screens | P6-02 | Unnecessary animations removed | [ ] |
| P6-04 | P2 | Implement high-value transitions | Screen navigation, dialogs, bottom sheets | All screens | P6-03 | Transitions implemented | [ ] |
| P6-05 | P2 | Optimize animation performance | Frame rate, main thread | All screens | P6-04 | No jank | [ ] |
| P6-06 | P2 | Verify reduced-motion support | Accessibility setting respected | All screens | P6-04 | Reduced motion works | [ ] |

---

## Phase 7 — Quality

| ID | Priority | Title | Requirements | Affected | Dependencies | Acceptance Criteria | Status |
|----|----------|-------|-------------|----------|--------------|---------------------|--------|
| P7-01 | P1 | Accessibility audit | TalkBack, labels, contrast, touch targets | All screens | P5 phase | All issues fixed | [ ] |
| P7-02 | P1 | Theme audit | Dark, light, AMOLED, system color | All screens | P5 phase | All themes verified | [ ] |
| P7-03 | P1 | Screen-size audit | Phone, tablet, foldable | All screens | P5 phase | All form factors work | [ ] |
| P7-04 | P1 | UI overflow testing | Long text, many items | All screens | P5 phase | No overflow | [ ] |
| P7-05 | P1 | Interaction testing | Button taps, switches, gestures | All screens | P5 phase | All interactions work | [ ] |
| P7-06 | P1 | Build testing | Debug + release builds | Build | P5 phase | Both build successfully | [ ] |
| P7-07 | P1 | Regression testing | Existing features still work | All features | P5 phase | No regressions | [ ] |

---

## Phase 8 — Final Review

| ID | Priority | Title | Requirements | Affected | Dependencies | Acceptance Criteria | Status |
|----|----------|-------|-------------|----------|--------------|---------------------|--------|
| P8-01 | P2 | Impeccable critique | Review against design principles | All screens | P7 phase | Critique documented | [ ] |
| P8-02 | P2 | Impeccable audit | Quality audit | All screens | P8-01 | Audit completed | [ ] |
| P8-03 | P2 | Impeccable polish | Final visual polish | All screens | P8-02 | Polish applied | [ ] |
| P8-04 | P2 | Emil animation review | Motion quality review | All screens | P6 phase | Animations verified | [ ] |
| P8-05 | P2 | Final screenshots | Document final state | docs/uiux/screenshots/ | P8 phase | Screenshots captured | [ ] |
| P8-06 | P2 | Documentation update | All memory files current | docs/ | P8 phase | All docs updated | [ ] |
| P8-07 | P2 | Handoff preparation | SESSION_HANDOFF.md complete | docs/project-memory/ | P8 phase | Handoff ready | [ ] |

---

## Notes
- Only mark a task [x] after implementation AND verification
- If a feature doesn't exist, classify as planned or missing
- Never erase previous project history
- Update all memory files at every meaningful checkpoint

---

## Labs Redesign (LAB-001..LAB-039)

| ID | Priority | Title | Requirements | Affected | Dependencies | Acceptance Criteria | Status |
|----|----------|-------|-------------|----------|--------------|---------------------|--------|
| LAB-000 | P0 | Labs complete audit | Audit all 39 entries | docs/uiux/LABS_COMPLETE_AUDIT.md | None | Audit doc created | [x] |
| LAB-001 | P1 | App Ops detail redesign | Per-app ops | AppOpsScreen | LAB-000 | Redesigned + tested | [ ] |
| LAB-002 | P1 | Firewall detail redesign | Network rules | FirewallScreen | LAB-000 | Redesigned + tested | [ ] |
| LAB-003 | P1 | Autostart detail redesign | Startup mgmt | AutostartScreen | LAB-000 | Redesigned + tested | [ ] |
| LAB-004 | P1 | Hiding detail redesign | Visibility mgmt | HidingScreen | LAB-000 | Redesigned + tested | [ ] |
| LAB-005 | P1 | Force Dark detail redesign | Per-app dark | ForceDarkScreen | LAB-000 | Redesigned + tested | [ ] |
| LAB-006 | P1 | Debloater detail redesign | Package mgmt | DebloaterScreen | LAB-000 | Redesigned + tested | [ ] |
| LAB-007 | P1 | App Freezer detail redesign | Freeze apps | FreezerScreen | LAB-000 | Redesigned + tested | [ ] |
| LAB-008 | P1 | Axeron Gaming Optimizer redesign | Perf profiles | OptimizerScreen | LAB-000 | Redesigned + tested | [ ] |
| LAB-009 | P1 | Power detail redesign | Restart actions | PowerScreen | LAB-000 | Redesigned + tested | [ ] |
| LAB-010 | P1 | Display detail redesign | Resolution/dpi | DisplayScreen | LAB-000 | Redesigned + tested | [~] |
| LAB-011 | P1 | Wi-Fi Passwords redesign | Saved networks | WifiPasswordsScreen | LAB-000 | Redesigned + tested | [ ] |
| LAB-012 | P1 | SystemUI Tuner redesign | Status bar | SystemUiTunerScreen | LAB-000 | Redesigned + tested | [ ] |
| LAB-013 | P1 | Enforce Doze redesign | Doze controls | EnforceDozeScreen | LAB-000 | Redesigned + tested | [ ] |
| LAB-014 | P1 | Private DNS redesign | DNS config | PrivateDnsScreen | LAB-000 | Redesigned + tested | [ ] |
| LAB-015 | P1 | Audio Stream Master redesign | Volume streams | AudioMasterScreen | LAB-000 | Redesigned + tested | [ ] |
| LAB-016 | P1 | Carrier Tethering redesign | Tethering | TetherScreen | LAB-000 | Redesigned + tested | [ ] |
| LAB-017 | P1 | Mixed Audio redesign | Audio focus | MixedAudioScreen | LAB-000 | Redesigned + tested | [ ] |
| LAB-018 | P1 | SoundMaster redesign | Per-app volume | SoundMasterScreen | LAB-000 | Redesigned + tested | [ ] |
| LAB-019 | P1 | UniversalPiP redesign | PiP controls | UniversalPipScreen | LAB-000 | Redesigned + tested | [ ] |
| LAB-020 | P1 | Screen Security & DRM redesign | FLAG_SECURE info | SecurityScreen | LAB-000 | Redesigned + tested | [ ] |
| LAB-021 | P1 | Auto DND redesign | DND automation | AutoDndScreen | LAB-000 | Redesigned + tested | [ ] |
| LAB-022 | P1 | Theme Patcher redesign | Theme patching | ThemePatcherScreen | LAB-000 | Redesigned + tested | [ ] |
| LAB-023 | P1 | DFRoot redesign | Kernel compat | DfrootScreen | LAB-000 | Redesigned + tested | [x] |
| LAB-024 | P1 | Shell redesign | Terminal | ShellScreen | LAB-000 | Redesigned + tested | [ ] |
| LAB-025 | P1 | Log redesign | Logcat | LogScreen | LAB-000 | Redesigned + tested | [ ] |
| LAB-026 | P1 | Device Info redesign | Hardware info | DeviceInfoScreen | LAB-000 | Redesigned + tested | [ ] |
| LAB-027 | P1 | Activities Launcher redesign | Activity launch | ActivitiesScreen | LAB-000 | Redesigned + tested | [ ] |
| LAB-028 | P1 | Files redesign | File browser | FilesScreen | LAB-000 | Redesigned + tested | [ ] |
| LAB-029 | P1 | App Installer redesign | APK install | InstallScreen | LAB-000 | Redesigned + tested | [ ] |
| LAB-030 | P1 | Terminal Apps redesign | Terminal integration | TerminalScreen | LAB-000 | Redesigned + tested | [ ] |
| LAB-031 | P1 | LocalShell redesign | Local ADB bridge | LocalShellScreen | LAB-000 | Redesigned + tested | [ ] |
| LAB-032 | P1 | Intents redesign | Intent builder | IntentsScreen | LAB-000 | Redesigned + tested | [ ] |
| LAB-033 | P1 | Stealth Mode redesign | Package visibility | StealthScreen | LAB-000 | Redesigned + tested | [ ] |
| LAB-034 | P1 | Permissions redesign | Runtime perms | PermissionsScreen | LAB-000 | Redesigned + tested | [ ] |
| LAB-035 | P1 | Shizuku Store redesign | App catalog | MoreAppsScreen | LAB-000 | Redesigned + tested | [ ] |
| LAB-036 | P1 | Call Recording redesign | Recording engine | CallRecordingScreen | LAB-000 | Redesigned + tested | [ ] |
| LAB-037 | P1 | WallYou redesign | Wallpaper engine | WallYouScreen | LAB-000 | Redesigned + tested | [ ] |
| LAB-038 | P1 | Quick Settings Tiles companion | Integration | Companion entry | LAB-000 | Redesigned + tested | [ ] |
| LAB-039 | P1 | ShizuWall companion | Integration | Companion entry | LAB-000 | Redesigned + tested | [ ] |

---

## Top Shizuku Forks & GitHub Issues Parity

| ID | Priority | Title | Source / Reference | Affected | Status |
|----|----------|-------|-------------------|----------|--------|
| FORK-01 | P0 | Fix Issue #73 permission reset across stop/start | Issue #73 | `ShizukuConfigManager.java` | [x] |
| FORK-02 | P0 | Fix Issue #86 `agy fix` missing fallback key & empty logcat bug | Issue #86 | `AgyCliEngine.kt`, `TerminalScreen.kt` | [x] |
| FORK-03 | P0 | In-app self-update race fix + rolling `latest` push detection + installer fallback | `krishna3163/OmniShizuku` | `AppUpdateInstaller.kt`, `SheveryUpdateChecker.kt`, `UpdateHelper.kt`, `AppUpdateSettingsGroup.kt`, `HomeScreen.kt`, `SettingsScreen.kt` | [x] |
| FORK-04 | P0 | Crash reporting opt-in consent (`Send reports` / `Don't send`) & Firebase `omnishiziku` gating | `ShizukuSettings`, Crashlytics | `ShizukuApplication.kt`, `HomeScreen.kt`, `SettingsScreen.kt`, `AndroidManifest.xml`, `BugReportDialog.kt` | [x] |
| FORK-05 | P0 | Legacy `rish` compatibility foreground service (low-priority notif for older clients e.g. MT Manager) | `LegacyRishCompatibilityService` | `LegacyRishCompatibilityService.kt`, `AndroidManifest.xml` | [x] |
| FORK-06 | P0 | Shizuku+ App Safety Check in access requests & Settings (Offline Source & Signer, VirusTotal 70 scanners, Pithus malware intel, Key-required skip state) | `thejaustin/ShizukuPlus` | `AppSafetyChecker.kt`, `AppSafetyInfo.kt`, `AppSafetyCheckSection.kt`, `RequestPermissionActivity.kt`, `SettingsScreen.kt` | [x] |
| FORK-07 | P0 | Auto-restart server after app update (`MY_PACKAGE_REPLACED`) | `thejaustin/ShizukuPlus` | `AppUpdateRestartReceiver.kt`, `AndroidManifest.xml`, `SettingsScreen.kt` | [x] |
| FORK-08 | P1 | Manual "Add app by package name" in App Management | `HmnDev-Tech/shevery` | `AddAuthorizedAppDialog.kt`, `AppsScreen.kt` | [x] |
| FORK-09 | P0 | Binder dispatch startup guard (skip `FLAG_STOPPED` apps on startup, eliminate client `forceStop` retry storm, bounded dispatch pool) | `HmnDev-Tech/shevery` 14.6.1 | `ShizukuService.java`, `BinderSender.kt` | [x] |
| FORK-10 | P1 | `AdbPairingService` timeout watchdog & search teardown + Android 14+ `foregroundServiceType` audit | `thedjchi/Shizuku`, `roro2239/Stellar` | `AdbPairingService.kt`, `AndroidManifest.xml` | [x] |
| FORK-11 | P2 | Unit test regression suite (`ShizukuConfigManagerTest`, `AgyCliEngineTest`, `UpdateRollingReleaseTest`, `AppSafetyCheckerAndRestartTest`) | Internal | `server/src/test`, `manager/src/test` | [x] |
| FORK-12 | P2 | Service Doctor crash notice naming likely cause (`PhantomProcessKiller`, USB off, battery optimization) | `ShizukuPlus` | `HomeDiagnostics.kt`, `HomeScreen.kt` | [ ] |
| FORK-13 | P2 | Apps list expand-to-stop attached client processes & per-surface look / custom hex accent | `Shizuku-Next`, `ShizukuPlus` | `AppsScreen.kt`, `Theme.kt` | [ ] |
| FORK-14 | P3 | Share APK (`ACTION_SEND`) direct into Package Installer Pro & multi-process same-UID client isolation | `InstallWithOptions`, `Stellar` | `InstallerScreen.kt`, `ShizukuClientManager.java` | [ ] |

---

## `sameerasw/essentials` Parity (Releases v1.0–v22.0-beta.1 & Issues #1711–#1913)

| ID | Priority | Feature / Fix | Source Ref | Affected | Status |
|----|----------|--------------|------------|----------|--------|
| ESS-01 | P0 | Unified `EssentialsAccessibilityService` + `EssentialsNotificationListener` + `EssentialsHealth` (`#1895` Settings.Secure reconciliation + 1-tap Shizuku auto-enable) | Essentials Core / `#1895` | `essentials/service/EssentialsAccessibilityService.kt`, `EssentialsNotificationListener.kt`, `EssentialsHealth.kt`, `EssentialsHealthBanner.kt` | [x] |
| ESS-02 | P0 | Replace broken `PocketModeEngine` (`pocketContext=null` bug) & leaking `PocketModeService` with `PocketModeController` (proximity+light, double-tap bypass, auto-lock, screen-off cleanup) | Essentials `PocketModeHandler` | `PocketModeController.kt`, `PocketModeService.kt`, `PocketModeScreen.kt` | [x] |
| ESS-03 | P0 | Replace leaking static `SmartPixelsEngine` with `SmartPixelsController` (`DisplayManager` external-display pause, API 35 screen-recording guard, 30m burn-in shift) | Essentials `SmartPixelsHandler` | `SmartPixelsController.kt`, `SmartPixelsScreen.kt` | [x] |
| ESS-04 | P0 | Replace preview-only `EdgeLightingEngine` with real `EdgeLightingOverlayController` (`Pulse`/`Neon Glow`/`Sweep`/`Indicator`/`Ripple`, `#1899` screen-off wake window, `#28/#55` skip silent/ongoing, `#61` teardown) | Essentials `NotificationLightingHandler` / `#1899` | `EdgeLightingOverlayController.kt`, `EdgeLightingScreen.kt` | [x] |
| ESS-05 | P0 | Replace shell-only `VolumeSkipperEngine` with real `ButtonRemapController` (`onKeyEvent` volume hold, volume-dialog pause, screen-off gate `#107`, Next/Prev/Play-Pause/Flashlight/Mute/Ringer) | Essentials `ButtonRemapHandler` | `ButtonRemapController.kt`, `MediaKeyScreen.kt` | [x] |
| ESS-06 | P0 | Replace empty 51-line `IslandService` with live `IslandStateStore` + `IslandOverlayController` (`smallIcon` `#1726`, keyed notification removal `#1740/#1711`, AOD screen-off teardown `#1861`, safe width clamp `#1738`) | Essentials `IslandCoordinator` | `IslandStateStore.kt`, `IslandOverlayController.kt`, `IslandService.kt`, `IslandScreen.kt` | [x] |
| ESS-07 | P1 | Unhide all fixed Essentials modules in `EssentialsScreen.kt` and `LabsScreen.kt` | UI Navigation | `EssentialsScreen.kt`, `LabsScreen.kt` | [x] |
| ESS-08 | P1 | Add 6 Essentials Quick Settings tiles (`SmartPixels`, `EdgeLighting`, `SoundMode`, `StayAwake`, `LockScreen`, `RefreshRate`) | Essentials `services/tiles/*` | `EssentialsTiles.kt`, `AndroidManifest.xml`, `strings.xml` | [x] |
| ESS-09 | P2 | Duo overlay + Island secondary bubble & orbital charging tracer + OTP quick-copy | Essentials v17–v22 | `IslandOverlayController.kt`, `EssentialsNotificationListener.kt` | [ ] |
| ESS-10 | P2 | DIY Automation Modes / Geofence & Time triggers + Widget Stack + App Lock / Conscious Gate (excluding WebView `#1775`) + Freeze by tags | Essentials v14–v22 | `essentials/`, `freeze/`, `security/` | [ ] |
| ESS-11 | P2 | Dynamic AOD Wallpaper (with OneUI wake teardown & bitmap downscaling), Face Unlock screen illumination, Config share/import | Essentials v15–v21 | `display/`, `essentials/` | [ ] |
| ESS-12 | P2 | Universal/Essential Search (apps, MediaStore, math evaluator) & Screenshot Auto-Clean | Essentials v17–v21 | `ui/screen/`, `files/` | [ ] |


---

## Security Action Gates

| ID | Priority | Task | Affected | Status |
|----|----------|------|----------|--------|
| SEC-01 | P1 | Require configured biometric/session authentication before in-app shell commands and ADB module install/update/toggle/script/WebUI/trust/delete actions; recheck installation after the document picker returns | `ShellScreen.kt`, `ModulesScreen.kt`, `AuthManager.kt`, `SecuritySettings.kt` | [x] |
| SEC-02 | P2 | Per-app camera, microphone, and sensor privacy indicators | `security/`, app operation state | [ ] |

## Installer Batch Queue

| ID | Priority | Task | Affected | Status |
|----|----------|------|----------|--------|
| INST-01 | P1 | Select and install APK/APKS/XAPK/APKM batches sequentially with progress and per-package results; retain metadata preview and split-package support | `InstallerScreen.kt`, `AppInstall.kt` | [x] |

## Manage and Hiding Batch Actions

| ID | Priority | Task | Affected | Status |
|----|----------|------|----------|--------|
| MANAGE-01 | P1 | Bulk select apps and set a curated app-op mode from Manage, with explicit confirmation and result count | `ManageScreen.kt`, `PackageTools.kt` | [x] |
| HIDE-01 | P1 | Bulk hide/unhide selected apps with confirmation, while retaining system/user filtering | `LabsToggleScreen.kt`, `Hiding.kt` | [x] |

## Core Labs UI and Bulk Actions

| ID | Priority | Task | Affected | Status |
|----|----------|------|----------|--------|
| ESS-HUB-01 | P1 | Show tracked active state and provide quick controls for Force Dark, Auto DND, and freezer scheduling | `EssentialsScreen.kt` | [x] |
| PERM-GROUP-01 | P1 | Group app permissions and summarize granted counts while retaining direct grant/revoke switches | `PackageTools.kt`, `AppDetailScreen.kt` | [x] |
| FORCE-DARK-01 | P1 | Confirm and apply Force Dark to or from all currently visible apps | `ForceDarkScreen.kt`, `ForceDark.kt` | [x] |

## Power Screen Follow-up

| ID | Priority | Task | Affected | Status |
|----|----------|------|----------|--------|
| LAB-POWER-01 | P1 | Add confirmed safe-mode reboot alongside reboot, recovery, bootloader, and shutdown actions | PowerScreen.kt, strings.xml | [x] |


| LAB-TUNER-01 | P2 | Add status-bar icon quick presets while preserving unknown/vendor blacklist entries | SystemUiTunerScreen.kt, SystemSettingsManager.kt | [x] |


| LAB-TETHER-01 | P2 | Show tether bypass state and provide apply/restore controls | TetherScreen.kt, TetherManager.kt | [x] |
| LAB-MIXED-AUDIO-01 | P2 | Search apps and control per-app playback/focus AppOps | MixedAudioScreen.kt | [x] |


| LAB-SHELL-01 | P2 | Persist command history, save command bookmarks, search output, and copy/export command output | ShellScreen.kt | [x] |
| LAB-LOG-01 | P2 | Add V/D/I/W/E filters alongside search, export, and live tail-follow | LogScreen.kt | [x] |


| LAB-DEVICE-INFO-01 | P2 | Copy an all-sections device report including battery, hardware, memory/storage, thermal, CPU, usage, and Shizuku data | DeviceInfoScreen.kt | [x] |
| LAB-FILES-01 | P2 | Add clickable path breadcrumbs and share a selected privileged file via a read-only URI grant; retain size/date and file actions | FilesScreen.kt, PrivilegedFileProvider.kt | [x] |


| LAB-AUDIO-MASTER-01 | P2 | Provide stream volume controls and supported per-app output routing, with saved sound presets | AudioMasterScreen.kt, SoundMasterActivity.kt, SoundProfileManager.kt | [x] |
| LAB-SOUNDMASTER-01 | P2 | Provide per-app equalizer controls and reversible sound-profile presets | SoundMasterActivity.kt, SoundProfileManager.kt | [x] |
| LAB-SCREEN-SECURITY-01 | P2 | Expose supported screenshot/FLAG_SECURE settings with current state | ScreenSecurityScreen.kt, ScreenSecurityManager.kt | [x] |


| LAB-DOZE-WHITELIST-01 | P1 | Search installed user apps, add/remove from the system device-idle whitelist, and verify reported state; preserve existing Doze blocklist selections | DozeScreen.kt, DozeDialogs.kt, EnforceDozeManager.kt | [x] |
| LAB-PIP-01 | P2 | Search user apps and control the PICTURE_IN_PICTURE app-op per package | UniversalPiPScreen.kt, UniversalPipManager.kt | [x] |


| LAB-OPTIMIZER-01 | P1 | Compile an installed package with confirmation/progress/results; retain cache trim and report accurate sync-buffer behavior | OptimizerScreen.kt, OptimizerManager.kt | [x] |
| LAB-LOCAL-SHELL-01 | P2 | Show local sandbox fallback status when Shizuku is unavailable and cap output at 800 lines | LocalShellScreen.kt | [x] |

