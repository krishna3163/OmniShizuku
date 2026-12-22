# SoundMaster DSP Suite — Wiring, Attribution & License Guide

This PR adds the standardized preset schema, AutoEQ & PA-CEQ importers, honest `AudioCompatibilityManager`, Shizuku volume-key permission workflow, compressor state model, and unit tests **additively** so existing `DspModels.kt`, `DspEngine.kt`, `AutoEqRepository.kt`, `SoundMasterScreen.kt`, and `SoundMasterDspTest.kt` are never blindly overwritten.

## Poweramp-Inspired 4-Tab Wiring (`SoundMasterScreen.kt`)
1. **Equalizer**: Horizontal-scrollable bands (`SoundMasterPreset.DEFAULT_10_BAND_FREQUENCIES`: `31`–`16K` Hz + Preamp), `BandOverlapMode` (`Envelope | Cascade`), `SoundMasterValueUnit` (`Hidden | dB | %`), Bass/Treble tone knobs, live curve & FFT toggle, Preset picker trigger, overflow menu (`Auto Save`, `Lock`, `Save/Assign`, `Rename`, `Share`, `Export`, `Import`, `Restore Defaults`).
2. **Compressor / Volume**: Bind the 6 rotary knobs (`Attack`, `Release`, `Ratio`, `Frequency`, `Threshold`, `Makeup Gain`), `Compressor` enable/disable toggle (`shouldProcessCompression()` true bypass when off; dim inactive knobs), `Balance`, `Reset`, and Master `Volume`.
3. **Presets**: Bind `SoundMasterPresetCodec.searchAndFilter(...)`, filter chips (`User`, `Built-in`, `AutoEQ`, `PA-CEQ`, `Graphic`, `Parametric`, `Assigned`, `Favorites`), JSON import/export (`toJson` / `fromJson`), and AutoEQ/PA-CEQ importers.
4. **Settings & Diagnostics**: Render `AudioCompatibilityManager.inspect(context)` honest status badges, copyable `buildVolumeKeyAdbCommand(packageName)`, and one-tap `grantVolumeKeyLongPressViaShizuku(context)`.

## Preset Source Attribution & Licenses
- **AutoEQ** (`https://github.com/jaakkopasanen/AutoEq`): Verify exact per-file license metadata on import; preserve original manufacturer, model, preamp, Q-factor, and filter types without flattening parametric filters.
- **PA-CEQ** (`https://github.com/Bronya-Rand/PA-CEQ`): Compatible Poweramp JSON exports are parsed with strict range validation and explicit error/warning reporting. Verify source license before bundling any preset file.
- **OmniShizuku**: Licensed under **GPL-3.0**. Independent implementation using Poweramp Equalizer only as a functional/UX organization reference (no proprietary assets, branding, or private pipeline code).
