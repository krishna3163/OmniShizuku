# OmniShizuku Labs — Complete Target File Index & Control Inventory

- **Target Archive:** `OmniShizuku-Labs-NewUI-LocalChanges.zip`
- **Live Repo Reference:** `krishna3163/OmniShizuku` (`dev` branch, 22 subdirectories under `manager/src/main/java/moe/shizuku/manager/labs`)
- **Manager Files in Archive:** 56 (33 Labs-owned, 23 adjacent `manager/` files)
- **OUT OF SCOPE:** `dolphy/` (**3,078 files**) — strictly untouched, zero edits, zero reformatting.

## Labs-Owned Files (33)

| Path | Lines | Composables | Buttons | Sliders | Switches | Dialogs | `Color(0x)` | `!!` | `cd=null` |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| `manager/src/main/aidl/moe/shizuku/manager/labs/toolbox/display/IToolboxDisplayBridge.aidl` | 8 | — | — | — | — | — | — | — | — |
| `manager/src/main/java/moe/shizuku/manager/labs/appmonitor/ActiveAppMonitorScreen.kt` | 656 | 3 | 7 | 0 | 1 | 1 | 0 | 0 | 5 |
| `manager/src/main/java/moe/shizuku/manager/labs/audiofocus/MixedAudioFocusScreen.kt` | 655 | 1 | 7 | 0 | 2 | 0 | 3 | 0 | 6 |
| `manager/src/main/java/moe/shizuku/manager/labs/bassbooster/BassBoosterScreen.kt` | 427 | 1 | 5 | 1 | 1 | 0 | 0 | 0 | 0 |
| `manager/src/main/java/moe/shizuku/manager/labs/callrecorder/ui/CallRecorderScreen.kt` | 1205 | 11 | 19 | 0 | 1 | 0 | 1 | 0 | 10 |
| `manager/src/main/java/moe/shizuku/manager/labs/callrecorder/ui/components/CallRecorderComponents.kt` | 406 | 8 | 9 | 1 | 0 | 4 | 6 | 0 | 3 |
| `manager/src/main/java/moe/shizuku/manager/labs/customsound/CustomSoundScreen.kt` | 435 | 1 | 10 | 0 | 0 | 0 | 1 | 0 | 1 |
| `manager/src/main/java/moe/shizuku/manager/labs/enforcedoze/EnforceDozeScreen.kt` | 820 | 6 | 6 | 1 | 5 | 0 | 4 | 0 | 7 |
| `manager/src/main/java/moe/shizuku/manager/labs/freezer/FreezerAdvancedSections.kt` | 603 | 8 | 21 | 1 | 2 | 4 | 0 | 0 | 2 |
| `manager/src/main/java/moe/shizuku/manager/labs/freezer/FreezerScreen.kt` | 928 | 3 | 12 | 0 | 1 | 0 | 1 | 1 | 4 |
| `manager/src/main/java/moe/shizuku/manager/labs/gestures/AdvancedGesturesScreen.kt` | 385 | 6 | 10 | 6 | 1 | 0 | 0 | 0 | 0 |
| `manager/src/main/java/moe/shizuku/manager/labs/haptics/CustomHapticScreen.kt` | 603 | 2 | 9 | 5 | 2 | 0 | 1 | 0 | 3 |
| `manager/src/main/java/moe/shizuku/manager/labs/localvpn/LocalVpnScreen.kt` | 639 | 11 | 25 | 1 | 2 | 3 | 0 | 0 | 1 |
| `manager/src/main/java/moe/shizuku/manager/labs/locationsimulation/LocationSimulationScreen.kt` | 992 | 2 | 8 | 0 | 0 | 0 | 1 | 0 | 1 |
| `manager/src/main/java/moe/shizuku/manager/labs/soundmaster/SoundMasterScreen.kt` | 1667 | 9 | 14 | 3 | 4 | 2 | 0 | 0 | 6 |
| `manager/src/main/java/moe/shizuku/manager/labs/systemuituner/SystemUiTunerScreen.kt` | 1078 | 10 | 15 | 3 | 1 | 2 | 0 | 0 | 3 |
| `manager/src/main/java/moe/shizuku/manager/labs/toolbox/ToolboxActions.kt` | 450 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `manager/src/main/java/moe/shizuku/manager/labs/toolbox/ToolboxHomeDashboard.kt` | 553 | 2 | 3 | 0 | 0 | 0 | 2 | 0 | 3 |
| `manager/src/main/java/moe/shizuku/manager/labs/toolbox/ToolboxInteractiveTools.kt` | 336 | 4 | 2 | 0 | 0 | 0 | 11 | 0 | 0 |
| `manager/src/main/java/moe/shizuku/manager/labs/toolbox/ToolboxLabsTab.kt` | 470 | 4 | 0 | 0 | 0 | 0 | 0 | 0 | 2 |
| `manager/src/main/java/moe/shizuku/manager/labs/toolbox/ToolboxThemeAndModels.kt` | 747 | 6 | 0 | 0 | 0 | 0 | 9 | 0 | 5 |
| `manager/src/main/java/moe/shizuku/manager/labs/toolbox/ToolboxToolDetailScreen.kt` | 2434 | 8 | 27 | 0 | 2 | 0 | 51 | 0 | 2 |
| `manager/src/main/java/moe/shizuku/manager/labs/toolbox/display/ToolboxDisplayBridgeService.kt` | 295 | 0 | 0 | 0 | 0 | 0 | 0 | 2 | 0 |
| `manager/src/main/java/moe/shizuku/manager/labs/toolbox/display/ToolboxDisplayController.kt` | 287 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `manager/src/main/java/moe/shizuku/manager/labs/toolbox/engines/ToolboxAppsEngine.kt` | 217 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `manager/src/main/java/moe/shizuku/manager/labs/toolbox/engines/ToolboxAudioLightEngine.kt` | 295 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `manager/src/main/java/moe/shizuku/manager/labs/toolbox/engines/ToolboxAutomateEverydayEngine.kt` | 238 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `manager/src/main/java/moe/shizuku/manager/labs/toolbox/engines/ToolboxOverlayService.kt` | 370 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `manager/src/main/java/moe/shizuku/manager/labs/toolbox/engines/ToolboxPowerNetworkEngine.kt` | 219 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `manager/src/main/java/moe/shizuku/manager/labs/volumebooster/VolumeBoosterScreen.kt` | 410 | 1 | 4 | 1 | 1 | 0 | 0 | 0 | 0 |
| `manager/src/main/java/moe/shizuku/manager/ui/screen/LabsScreen.kt` | 2785 | 6 | 20 | 0 | 0 | 3 | 1 | 0 | 13 |
| `manager/src/main/java/moe/shizuku/manager/ui/screen/LabsStoreScreen.kt` | 996 | 2 | 5 | 0 | 0 | 1 | 0 | 0 | 9 |
| `manager/src/main/java/moe/shizuku/manager/ui/screen/LabsToggleScreen.kt` | 1536 | 4 | 12 | 0 | 1 | 3 | 0 | 0 | 4 |

## Adjacent `manager/` Files Present in Archive (23, Out of Primary Labs Redesign Scope)

| Path | Lines | Role |
|---|---:|---|
| `manager/src/main/AndroidManifest.xml` | 1058 | Host/adjacent feature screen or manifest |
| `manager/src/main/java/moe/shizuku/manager/debloater/DebloaterScreen.kt` | 1312 | Host/adjacent feature screen or manifest |
| `manager/src/main/java/moe/shizuku/manager/dnd/AutoDndScreen.kt` | 511 | Host/adjacent feature screen or manifest |
| `manager/src/main/java/moe/shizuku/manager/dns/PrivateDnsScreen.kt` | 741 | Host/adjacent feature screen or manifest |
| `manager/src/main/java/moe/shizuku/manager/essentials/BatteryCenterScreen.kt` | 1295 | Host/adjacent feature screen or manifest |
| `manager/src/main/java/moe/shizuku/manager/essentials/CaffeinateScreen.kt` | 458 | Host/adjacent feature screen or manifest |
| `manager/src/main/java/moe/shizuku/manager/essentials/PocketModeScreen.kt` | 388 | Host/adjacent feature screen or manifest |
| `manager/src/main/java/moe/shizuku/manager/essentials/ShutUpScreen.kt` | 668 | Host/adjacent feature screen or manifest |
| `manager/src/main/java/moe/shizuku/manager/pip/UniversalPiPScreen.kt` | 510 | Host/adjacent feature screen or manifest |
| `manager/src/main/java/moe/shizuku/manager/plusfeatures/OmniPlusSettingsScreen.kt` | 551 | Host/adjacent feature screen or manifest |
| `manager/src/main/java/moe/shizuku/manager/quicktiles/QuickTileSettingsScreen.kt` | 980 | Host/adjacent feature screen or manifest |
| `manager/src/main/java/moe/shizuku/manager/rotation/RotationScreen.kt` | 747 | Host/adjacent feature screen or manifest |
| `manager/src/main/java/moe/shizuku/manager/shizuwall/ShizuWallScreen.kt` | 611 | Host/adjacent feature screen or manifest |
| `manager/src/main/java/moe/shizuku/manager/tether/TetherScreen.kt` | 902 | Host/adjacent feature screen or manifest |
| `manager/src/main/java/moe/shizuku/manager/ui/component/IntentForm.kt` | 578 | Host/adjacent feature screen or manifest |
| `manager/src/main/java/moe/shizuku/manager/ui/screen/ActivitiesScreen.kt` | 735 | Host/adjacent feature screen or manifest |
| `manager/src/main/java/moe/shizuku/manager/ui/screen/ForceDarkScreen.kt` | 666 | Host/adjacent feature screen or manifest |
| `manager/src/main/java/moe/shizuku/manager/ui/screen/HidingScreen.kt` | 1038 | Host/adjacent feature screen or manifest |
| `manager/src/main/java/moe/shizuku/manager/ui/screen/InstallerScreen.kt` | 1923 | Host/adjacent feature screen or manifest |
| `manager/src/main/java/moe/shizuku/manager/ui/screen/IntentsScreen.kt` | 563 | Host/adjacent feature screen or manifest |
| `manager/src/main/java/moe/shizuku/manager/ui/screen/ManageScreen.kt` | 844 | Host/adjacent feature screen or manifest |
| `manager/src/main/java/moe/shizuku/manager/ui/screen/ThemeSettingsScreen.kt` | 1022 | Host/adjacent feature screen or manifest |
| `manager/src/main/java/moe/shizuku/manager/ui/screen/WifiPasswordsScreen.kt` | 1435 | Host/adjacent feature screen or manifest |
