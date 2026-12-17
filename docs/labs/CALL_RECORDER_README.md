# OmniShizuku Labs — Call Recorder

An independently engineered, privacy-first call and audio recorder integrated into **OmniShizuku Labs** (`moe.shizuku.manager.labs.callrecorder`).

## Key Features

- **Recording Dashboard:** Real-time service status, microphone & phone-state permission checks, Shizuku status, honest capability assessment, live animated waveform, storage meter, and last-recording summary.
- **Manual Recording Controls:** Start, pause, resume (API 24+), and stop with foreground notification controls (`CallRecordingForegroundService`).
- **Opt-In Call Detection:** Standard `ACTION_PHONE_STATE` detection for incoming/outgoing cellular calls with configurable filters (manual-only vs. automatic, incoming/outgoing toggles, unknown-number handling).
- **Recording History & Player:** Search, filter (All / Incoming / Outgoing / Manual), sort (Date / Duration / Size), built-in player with seek slider, rename, delete (with confirmation), share via `FileProvider`, and export to `Music/OmniShizuku Recordings` via `MediaStore`.
- **Settings:** Audio format (AAC `.m4a`, Opus `.ogg` on API 29+, AMR-WB `.3gp`), quality preset, audio source (`MIC`, `VOICE_COMMUNICATION`, `VOICE_RECOGNITION`, experimental `VOICE_CALL`), filename template, retention policy with auto-cleanup, and notification toggle.
- **Permission & Privacy Center:** Transparent per-permission breakdown (why needed, mandatory vs. optional, grant/revoke guidance, denial behaviour) and mandatory legal consent acknowledgment.
- **Device Compatibility Diagnostics:** Checks API level, manufacturer/model, Shizuku connection, microphone/telephony availability, and reports honest capability tiers without misleading green indicators.

## Honest Limitations

Android restricts third-party apps from capturing privileged cellular call audio (`VOICE_CALL`, `CAPTURE_AUDIO_OUTPUT`). **Shizuku does not automatically bypass Android's call-recording restrictions** for a standard app process. On many devices, standard API capture records your microphone reliably and may capture both sides only when speakerphone is active or the OEM permits the selected audio route.

## Privacy

- Stored locally in app-private storage (`filesDir/call_recordings/`).
- No automatic cloud upload, no telemetry, no hidden recording, and no `MANAGE_EXTERNAL_STORAGE` or `READ_CALL_LOG` permission.

## Build & Test

Run unit tests for the Call Recorder package from the OmniShizuku repository root:

```bash
./gradlew :manager:testDebugUnitTest --tests "moe.shizuku.manager.labs.callrecorder.*"
```

Build the debug APK:

```bash
./gradlew :manager:assembleDebug
```

## License & Attribution

This module is an original, clean-room implementation written specifically for OmniShizuku under OmniShizuku's existing repository license. No source code, layouts, assets, identifiers, or hidden-API stubs were copied from `kitsumed/ShizuCallRecorder` (GPL-3.0 with Section 7 Additional Terms).
