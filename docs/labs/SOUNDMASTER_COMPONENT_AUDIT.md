# SoundMaster DSP Component Audit

Audit of existing controls in `SoundMasterScreen.kt` against `SoundMasterEngine` / `DspEngine` and Android platform capabilities.

| Component / Control | Status | Notes |
|---|---|---|
| TopAppBar Master Switch | `WORKING` | Updates `config.masterEnabled` on `SoundMasterEngine`. |
| TopAppBar Audition Play/Stop | `WORKING` | Calls `SoundMasterEngine.toggleAuditionPlayer()`. |
| Mode Selector (`SoundMasterMode`) | `WORKING` | Switches between Audition and `SYSTEM_AUDIO`, attaching session 0 when selected. |
| `EqCurveAndSpectrumCard` | `WORKING` | Renders live biquad frequency response curve and FFT spectrum; drag updates `updateBand`. |
| EQ Topology (`EqBandMode`) | `WORKING` | Calls `SoundMasterEngine.setBandMode(context, mode)`. |
| Built-in Presets Row | `WORKING` | Applies `SoundMasterPresets.ALL_PRESETS` via `SoundMasterEngine.applyPreset`. |
| Preamp Gain & Channel Balance | `WORKING` | Updates `config.preampDb` and `config.channelBalance` on `SoundMasterEngine`. |
| Per-Band Gain / FilterType / Q | `WORKING` | Calls `SoundMasterEngine.updateBand(...)` directly on `SoundMasterEngine`. |
| Bass Boost / Compressor / Limiter | `WORKING` | Updates `config.bassBoost`, `config.compressor`, `config.limiter` on `SoundMasterEngine`. |
| Spatial & Convolver IR | `WORKING` | Loads `.wav` IR via `loadConvolverWav` and updates `config.spatial` / `config.convolver`. |
| AutoEQ Offline & GitHub Fetch | `WORKING` | Applies `AutoEqTarget` via `applyAutoEqTarget`. |
| Band Overlap Mode (`Envelope`/`Cascade`) | `NOT_IMPLEMENTED` (pre-wiring) | Added in `SoundMasterPresetSchema.kt` (PR #1080); wired in Equalizer tab. |
| Value Unit (`Hidden`/`dB`/`%`) | `NOT_IMPLEMENTED` (pre-wiring) | Added in `SoundMasterPresetSchema.kt` (PR #1080); wired in Equalizer tab. |
| EQ Overflow Menu (`Auto Save`, `Lock`, `Export`, etc.) | `NOT_IMPLEMENTED` (pre-wiring) | Wired in Equalizer tab top bar / card. |
| Compressor True Bypass Dimming & 6-Knob Schema | `PARTIALLY_WORKING` | Existing compressor lacked `shouldProcessCompression()` visual bypass dimming and frequency control; wired via `SoundMasterCompressorState`. |
| PA-CEQ / AutoEQ Text Importers & Search/Filter | `NOT_IMPLEMENTED` (pre-wiring) | Wired in Presets tab via `SoundMasterPresetImporters` and `SoundMasterPresetCodec.searchAndFilter`. |
| System-Wide Global EQ (`session 0`) | `UNSUPPORTED_DEVICE` (non-root OEMs) | Honest status reported via `AudioCompatibilityManager.inspect(context)`; never faked. |
| Volume Key Long-Press Listener | `PARTIALLY_WORKING` | Requires `SET_VOLUME_KEY_LONG_PRESS_LISTENER`; wired with ADB command copy + verified `grantVolumeKeyLongPressViaShizuku`. |
