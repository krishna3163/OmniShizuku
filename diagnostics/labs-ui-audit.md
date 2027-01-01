# OmniShizuku Labs — Screen-by-Screen UI & Control Audit

- **Hardcoded `Color(0x...)` in Labs-owned files:** **92** (concentrated in `ToolboxToolDetailScreen.kt` with 51, `ToolboxInteractiveTools.kt` with 11, `ToolboxThemeAndModels.kt` with 9).
- **Icons with `contentDescription = null`:** **90** (must verify decorative vs interactive icon buttons for TalkBack).
- **Empty `onClick = {}` handlers:** **0** detected across all 32 Labs Kotlin files.
- **Note on `ToolboxPalette`:** Already properly delegates most surface/text/accent tokens to `MaterialTheme.colorScheme.*` (`ToolboxThemeAndModels.kt:70-112`).

## Priority Findings

| Severity | File | Finding | Recommended Fix |
|---|---|---|---|
| High | `ToolboxToolDetailScreen.kt` | 2,434 lines; 51 hardcoded `Color(0x...)` values (including preview/canvas tints) | Extract preview palettes into `ToolboxPalette`/semantic tokens and split screen into per-category composables |
| Medium | `ToolboxInteractiveTools.kt` | 11 hardcoded `Color(0x...)` values | Replace UI chrome colors with `MaterialTheme.colorScheme.*`; keep physical color swatches (ruler/lamp/RGB) clearly labeled |
| Medium | `ToolboxDisplayBridgeService.kt:196,218` | 2 non-null assertions (`!!`) on reflection/mirror container | Replace with explicit null checks returning descriptive error strings (`"mirror:wm_null"`, `"mirror:container_null"`) |
| Low | `FreezerScreen.kt:424` | Unnecessary `!!` after `capability != null` check | Smart-cast with `val cap = capability; if (cap != null && !cap.isAvailable)` |
| Medium | `CallRecorderComponents.kt`, `EnforceDozeScreen.kt`, `MixedAudioFocusScreen.kt` | 6, 4, and 3 hardcoded `Color(0x...)` values respectively | Migrate status/badge colors to `MaterialTheme.colorScheme` / Omni semantic colors |
| Medium | `LabsScreen.kt` (13), `CallRecorderScreen.kt` (10), `LabsStoreScreen.kt` (9) | High count of `contentDescription = null` | Audit interactive `IconButton` / clickable icons to add TalkBack labels; keep decorative icons `null` |
| Low | `ToolboxThemeAndModels.kt:67` | Comment references `newui.zip` / `Android Toolbox` | Update internal documentation to reflect OmniShizuku Labs independent M3 Expressive design |

## Per-Screen Control Summary (Sliders / Switches / Buttons / Dialogs)

| Screen | Buttons | Sliders | Switches | Dialogs |
|---|---:|---:|---:|---:|
| `ActiveAppMonitorScreen.kt` | 7 | 0 | 1 | 1 |
| `MixedAudioFocusScreen.kt` | 7 | 0 | 2 | 0 |
| `BassBoosterScreen.kt` | 5 | 1 | 1 | 0 |
| `CallRecorderScreen.kt` | 19 | 0 | 1 | 0 |
| `CustomSoundScreen.kt` | 10 | 0 | 0 | 0 |
| `EnforceDozeScreen.kt` | 6 | 1 | 5 | 0 |
| `FreezerScreen.kt` | 12 | 0 | 1 | 0 |
| `AdvancedGesturesScreen.kt` | 10 | 6 | 1 | 0 |
| `CustomHapticScreen.kt` | 9 | 5 | 2 | 0 |
| `LocalVpnScreen.kt` | 25 | 1 | 2 | 3 |
| `LocationSimulationScreen.kt` | 8 | 0 | 0 | 0 |
| `SoundMasterScreen.kt` | 14 | 3 | 4 | 2 |
| `SystemUiTunerScreen.kt` | 15 | 3 | 1 | 2 |
| `ToolboxHomeDashboard.kt` | 3 | 0 | 0 | 0 |
| `ToolboxLabsTab.kt` | 0 | 0 | 0 | 0 |
| `ToolboxToolDetailScreen.kt` | 27 | 0 | 2 | 0 |
| `VolumeBoosterScreen.kt` | 4 | 1 | 1 | 0 |
| `LabsScreen.kt` | 20 | 0 | 0 | 3 |
| `LabsStoreScreen.kt` | 5 | 0 | 0 | 1 |
| `LabsToggleScreen.kt` | 12 | 0 | 1 | 3 |
