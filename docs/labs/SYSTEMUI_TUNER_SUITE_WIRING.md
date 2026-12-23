# SystemUI Tuner Suite Wiring Guide

This PR adds the Level 1 (Essential), Level 2 (Advanced), and capability-gated Level 3 (Experimental) backend models, engine, and unit tests **additively** so existing `SystemUiTunerManager.kt`, `SystemUiTunerModels.kt`, and `SystemUiTunerScreen.kt` are never blindly overwritten.

## Wire into `SystemUiTunerScreen.kt`
- **Status Bar**: Bind `StatusBarIconSlot.entries` using `SystemUiTunerSuiteEngine.toggleBlacklistSlot(...)` and preset chips from `SystemUiTunerPresets.STATUS_BAR_PRESETS`.
- **Animations**: Bind `AnimationPreset.entries` to `SystemUiTunerSuiteEngine.applyAnimationPreset(context, preset)` + Restore button calling `restorePreviousAnimations(context)`.
- **Demo Mode**: Bind `DemoModeConfig` inputs to `applyDemoMode(context, config)` and **Exit Demo Mode** to `exitDemoMode()`.
- **Settings Editor**: Add `SettingsTable` segmented selector (`System | Secure | Global`), key validation via `isValidSettingKey`, confirmation dialog when `isDangerousKey(key)` is true, change history from `loadHistory(context)`, and JSON export/import via `exportBackupJson`.
- **QS Layout Backup**: Call `saveQsLayoutBackup(context, name)` and `restoreQsLayoutBackup(context, backup)`.
- **Diagnostics**: Render `SystemUiTunerSuiteEngine.collectDiagnostics(context)` as honest status chips.
- **Experimental (Level 3)**: Render `SystemUiTunerPresets.EXPERIMENTAL_TWEAKS` with their explicit `SupportStatus` badge and `note`.
