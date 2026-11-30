# In Progress - OmniShizuku

## Active Tasks
- **Cross-fork additions from `labs_ui_todo.md`**: Entries for Nightzuku, Xhizuku, Stellar, Shizuku-Next, Shizako, Mixer, MicUp, Porter, and shevery target repositories not present in this checkout; keep them open until those source trees are supplied.
- **Security hardening remainder**: Per-app sensor/camera/microphone indicators remain open. Shell and ADB module action authentication gates compile successfully.
- Phase 2 Advanced Labs: Audio Stream Master profiles and the first Advanced
  Display Manager implementation are staged for build/device validation.
  Privacy Dashboard and automation remain staged work.
- Phase 2 Advanced Labs: Audio Stream Master profiles are implemented and
  awaiting build validation; Display rollback, Privacy Dashboard, and
  automation remain staged work.
- CI verification foundation: latest-main APK, Android CI, and API 35
  instrumentation validation passed; Codacy's external scan remains in progress.

## Recently Completed (Labs, 2026-11-06)
- **Batch 1 (LAB-000)**: Labs modular architecture, search, 4 category headers, tool counters, and unified tokens.
- **Batch 2 (LAB-001..LAB-008)**: App Management suite redesigns, header/description standardization with `LabToolScaffold`, destructive confirmations in Debloater, Freezer, and Optimizer.
- **Batch 3 (LAB-009..LAB-023)**: System Controls suite (Power, Display, Wi-Fi Passwords, Tuner, Doze, DNS, Audio Master, Carrier Tether, Mixed Audio, SoundMaster, UniversalPiP, Screen Security, Auto DND, Theme Patcher, DFRoot) verified and standardized with state handling.
- **Batch 4 (LAB-024..LAB-037)**: Utilities & Developer Tools (Shell, Log, Device Info, Activities, Files, Installer, Terminal Apps, LocalShell, Intents, Stealth, Permissions, Shizuku Store, Call Recording, WallYou) verified and standardized.
- **Batch 5 (LAB-038..LAB-039)**: Companion Apps (Quick Settings Tiles, ShizuWall) package detection, setup, release fallback, and launch triggers verified.
- **Batch 6**: Design tokens (`OmniTokens`), accessibility, responsive layouts, amoled borders, light/dark themes, and full build verification (`:manager:compileDebugKotlin`, `:manager:testDebugUnitTest`, `:manager:assembleDebug`).

## Build & Test Evidence
- `:manager:compileDebugKotlin` -> PASS (5m 31s)
- `:manager:testDebugUnitTest` -> PASS (3m 30s)
- `:manager:assembleDebug` -> PASS (2m 5s) - output: `manager/build/outputs/apk/debug/manager-debug.apk` (62MB)

## Latest GitHub Verification (2026-11-13)
- Commit `4b03953`: Android CI, APK build/publish, and API 35 instrumentation
  all passed.
- Instrumentation executed 5 tests: 5 passed, 0 failed, 0 skipped.
- Physical Shizuku/root/ADB/Dhizuku and OEM verification remain NOT_RUN.
- Coverage percentage is not yet measured; no coverage gate is claimed.

- Labs TODO progress: rows 1-12 and 14 complete; next audit/implementation is rows 13, 15-23 and utilities. Cross-repository fork lists remain dependent on separate source trees.


- Labs rows 1-12, 14, 16-17 complete. Rows 13, 15, 18-23 and utilities 25-33 still need implementation/audit.


- Labs rows 1-12, 14, 16-17, 25, and 30 complete. Outstanding core Labs rows: 13, 15, 18-23, 26-29, 31-33.


- Labs rows 1-12, 14, 16-17, 25, 30-31, and 33 complete. Outstanding core Labs rows: 13, 15, 18-23, 26-29, and 32.


- Labs rows 1-12, 14-18, 20, 25, 30-31, and 33 complete. Outstanding core Labs rows: 13, 19, 21-23, 26-29, 32.


- Labs rows 1-20 (except 21-23), 25, 30-31, and 33 complete. Outstanding rows: 21-23, 26-29, 32.


- Labs rows 1-20 (except 21, 23), 22, 25, 27, 30-31, and 33 complete. Remaining Labs items are 21, 23, 26, 28-29, and 32; cross-repository/product scope remains in the TODO.


- Labs rows 23 (Theme Patcher), 28 (Intents), and 32 (Wi-Fi Passwords) are now checked complete. Wi-Fi includes SSID search, sensitive copy, per-network QR join code, import/export, and network actions; QR generation runs off the UI thread. Intents includes supported action presets, editable string extras, safely quoted command preview/copy, auth-token inclusion, and a local ten-entry history. Remaining Labs rows are 21 (real app/schedule automation), 26 (terminal font/theme/quick-key controls), and 29 (explicit stealth status and quick toggle). The other open TODO sections are much broader and include many features beyond this Labs batch.
- Labs row 28 (Intents) is complete: supported action presets, editable string extras, safely quoted shell command preview/copy, auth-token inclusion, and a local ten-entry command history are available. `:manager:compileDebugKotlin` passed after the builder and asynchronous Wi-Fi QR changes. The previous GitHub run for `da0da77` failed on the QR delegated-property smart cast; that was fixed locally and will be included in the next push so CI verifies the corrected version. Wi-Fi row 32 and Intent row 28 are now checked in the Desktop TODO.
- Audit follow-up: Theme Patcher row 23 is checked based on the implemented category-filtered overlay palette (including live color overlay apply/disable) and the TODO's matching completed polish entry for Monet/accent presets and live preview.
- Labs row 29 (Stealth) now has an explicit state card for visible/hidden/renamed-copy states alongside the existing state-aware hide/unhide/rebuild action. Local `:manager:compileDebugKotlin` passed after this UI update. Only Labs rows 21 (app/schedule automation) and 26 (terminal font/theme/quick keys) remain open in the section of 38 Labs tools.
