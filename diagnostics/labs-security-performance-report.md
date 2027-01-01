# OmniShizuku Labs — Security, Performance & Accessibility Report

## Shell & Privilege Safety
- **Labs-owned files:** **0** occurrences of `sh -c`, `su -c`, or `Runtime.getRuntime().exec`.
- `ToolboxActions.kt` routes shell actions through `LabsShellHelper` (allowlisted/bounded Shizuku helper).
- **GPL v3 Hygiene:** `android-toolbox-main.zip` is GNU GPL v3. No source code, icons, fonts, or assets were copied.

## Null Safety (`!!`)
1. `manager/src/main/java/moe/shizuku/manager/labs/toolbox/display/ToolboxDisplayBridgeService.kt:196` — `.invoke(null)!!` on `WindowManagerGlobal.getWindowManagerService()`.
2. `manager/src/main/java/moe/shizuku/manager/labs/toolbox/display/ToolboxDisplayBridgeService.kt:218` — `val container = mirrorContainer!!`.
3. `manager/src/main/java/moe/shizuku/manager/labs/freezer/FreezerScreen.kt:424` — `if (capability != null && !capability!!.isAvailable)`.

## Performance & Maintainability
- `ToolboxToolDetailScreen.kt` (2,434 lines) and `LabsScreen.kt` (2,785 lines) are very large single-file composables; splitting them by category/section will improve readability and incremental Compose compiler performance.

## Accessibility
- Review all `IconButton` / clickable icons using `contentDescription = null` (top counts: `LabsScreen.kt`: 13, `CallRecorderScreen.kt`: 10, `LabsStoreScreen.kt`: 9, `EnforceDozeScreen.kt`: 7, `MixedAudioFocusScreen.kt`: 6, `SoundMasterScreen.kt`: 6).
- Confirm minimum `48.dp` touch targets on sliders, toggles, and compact header chips.
