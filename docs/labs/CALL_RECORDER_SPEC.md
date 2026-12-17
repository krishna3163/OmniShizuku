# OmniShizuku Labs — Independent Call Recorder Behavioural Specification & Clean-Room Architecture

## 1. Clean-Room & License Compliance Statement

This specification is produced strictly from **Phase 1 behavioural research** of publicly documented capabilities, Android platform documentation, and Shizuku API documentation.

- **Reference repository audited (research only):** `https://github.com/kitsumed/ShizuCallRecorder`
- **Reference license:** GNU GPL v3.0 **with Additional Terms under Section 7** (brand/trademark protection, app store/publicity restrictions, mandatory renaming & package ID change for forks, mandatory fork disclosure, and repository attribution for modified versions).
- **Clean-room boundary:**
  - **Zero** source files (Kotlin, Java, AIDL, XML, Gradle, shell scripts) from `kitsumed/ShizuCallRecorder` were copied, adapted, translated, or ported.
  - **Zero** package names, class names, internal architectures, hidden-API stubs, UI layouts, icons, strings, or branding from the reference project were reused.
  - OmniShizuku's existing `plugin.shizucallrecorder` curated external catalog entry remains untouched for users who prefer to install the standalone upstream APK separately.
  - This built-in **OmniShizuku Labs → Call Recorder** module is authored independently under `moe.shizuku.manager.labs.callrecorder` using official Android SDK APIs (`MediaRecorder`, `MediaPlayer`, `TelephonyManager`, `AudioManager`, `MediaStore`, `FileProvider`), Jetpack Compose Material 3 Expressive, and OmniShizuku's own `LabCapabilityDetector` / `LabOperationEngine` / `ShizukuStateMachine`.
- **Dependencies:** Zero new third-party Gradle dependencies added. Reuses existing OmniShizuku dependencies (`kotlinx-coroutines`, `kotlinx-serialization-json`, Jetpack Compose Material 3 Expressive, `androidx.lifecycle`, `androidx.core`, `rikka.shizuku:api`).
- **Legal disclaimer:** This engineering analysis does not constitute legal advice. Call-recording legality varies by jurisdiction and often requires one-party or all-party consent.

---

## 2. Reference Capability Research (Technology-Neutral Behavioural Summary)

### File & Subsystem Inventory Audited (Research Only)
- License & build metadata: `LICENSE` (GPL-3.0 + Section 7), `aboutLibrariesConfig/`, `gradle/libs.versions.toml` (`shizuku-api` 13.1.5, Compose BOM, `libphonenumber`, `aboutlibraries`).
- Documentation: `README.md`, `docs/configuration.md`, `docs/troubleshooting.md`, `docs/troubleshooting/silent-recording-or-missing-one-side.md`, `docs/troubleshooting/permissions-granting-issues.md`, `docs/troubleshooting/background-application-startup-failures.md`, `docs/troubleshooting/work-profile-and-private-space-call-detection.md`.
- Manifest capability survey: `app/src/main/AndroidManifest.xml` (permission declarations for Shizuku, phone state, call log, contacts, notifications, overlay, foreground services `dataSync|specialUse`, `InCallService`, `NotificationListenerService`, `PHONE_STATE` receiver).

### Observable Capabilities Matrix

| Capability | Status in OmniShizuku Built-In | Notes & Technical Reality |
|---|---|---|
| Manual call/voice recording (mic / voice comm) | **Supported** | Uses official `MediaRecorder` API with `FOREGROUND_SERVICE_MICROPHONE` on Android 14+. |
| Pause / Resume recording | **Supported (API 24+)** | Uses `MediaRecorder.pause()` / `resume()` (supported on OmniShizuku `minSdk = 26`). |
| Incoming / Outgoing call detection | **Supported (Standard API)** | Uses `BroadcastReceiver` on `ACTION_PHONE_STATE` and `TelephonyManager` with `READ_PHONE_STATE`. |
| Automatic recording on call start | **Supported (Opt-In, Best-Effort)** | Disabled by default; requires explicit user enablement, consent notice acceptance, and `RECORD_AUDIO` + `READ_PHONE_STATE`. |
| Two-sided Cellular / VoLTE capture | **Device- & OEM-Dependent (Experimental)** | Android restricts `VOICE_CALL` to apps holding `CAPTURE_AUDIO_OUTPUT`. Shizuku does not grant this permission to normal app processes. Speakerphone or OEM-unlocked routes may capture both sides. |
| Uplink / Downlink stereo separation | **Unavailable via Standard API** | Standard Android `MediaRecorder` cannot split cellular uplink/downlink without privileged system/shell audio capture hooks. |
| Bluetooth / Wired headset capture | **Best-Effort** | Microphone capture captures local voice; remote caller audio on BT/wired headsets is typically blocked by Android OS audio routing policies. |
| Speakerphone capture | **Best-Effort** | Acoustic pickup via device microphone often captures both sides on speakerphone, quality varies by hardware AEC. |
| Wi-Fi Calling & Third-Party VoIP | **Best-Effort / Experimental** | Standard `TelephonyManager` does not reliably detect third-party VoIP apps (e.g., WhatsApp, Signal). Requires manual recording trigger. |
| Recording formats | **Supported** | AAC-LC (`.m4a`, MPEG-4 container), Opus (`.ogg`, API 29+ with automatic AAC fallback on API 26–28), AMR-WB (`.3gp`). |
| Local private storage + Export | **Supported** | Stored in `filesDir/call_recordings/` (private app storage). Explicit share via `FileProvider` and export via `MediaStore.Audio.Media`. |
| Shizuku diagnostics & permission state | **Supported** | Uses OmniShizuku's existing `LabCapabilityDetector` and `ShizukuStateMachine`. |

---

## 3. Permission & Privilege Matrix

OmniShizuku **does not** add `READ_CALL_LOG`, `MANAGE_EXTERNAL_STORAGE`, `INTERACT_ACROSS_PROFILES`, `INTERACT_ACROSS_USERS`, or `MANAGE_ONGOING_CALLS` for this feature. Only minimal permissions already declared in OmniShizuku's manifest are used:

| Permission / Privilege | Purpose | Required? | User Action | Revocation Behaviour |
|---|---|---|---|---|
| `RECORD_AUDIO` | Capturing microphone/audio input during recording sessions | **Mandatory** for recording | Runtime permission prompt when starting/enabling recording | Recording immediately stops safely and UI transitions to permission-required state |
| `READ_PHONE_STATE` | Detecting incoming/outgoing/idle cellular call transitions | **Optional** (required for auto-record & call detection) | Runtime permission prompt when enabling call detection | Automatic call detection disables cleanly; manual recording still works |
| `READ_CONTACTS` | Resolving display names for contact-based recording filters | **Optional** | Runtime permission prompt when enabling contact filters | Contact filters fall back safely; numbers/unknown status still work |
| `POST_NOTIFICATIONS` (API 33+) | Displaying foreground recording indicator and status alerts | **Version-dependent** (API 33+) | Runtime permission prompt | Foreground service still runs, notification may be suppressed by OS |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_MICROPHONE` | Keeping active recording alive reliably under Android 14+ FGS enforcement | **Mandatory** (manifest-declared) | Granted at install time; paired with `RECORD_AUDIO` at runtime | Android blocks starting microphone FGS without `RECORD_AUDIO` |
| Shizuku (`moe.shizuku.manager.permission.API_V23` / binder) | Diagnostics, device audio capability probing, optional privileged checks | **Optional** | Authorize Shizuku inside OmniShizuku | Privileged diagnostics show *Disconnected*; standard recording/playback continues |
| `MANAGE_EXTERNAL_STORAGE` | **NOT requested** | No | N/A | Uses app-private internal storage + `MediaStore` + `FileProvider` |
| `READ_CALL_LOG` | **NOT requested** | No | N/A | Keeps privacy surface minimal; unknown/redacted numbers handled honestly |

---

## 4. Architecture (`moe.shizuku.manager.labs.callrecorder`)

```text
manager/src/main/java/moe/shizuku/manager/labs/callrecorder/
├── domain/
│   ├── model/
│   │   ├── CallRecorderModels.kt        # RecordingFormat, AudioSourceOption, CallDirection, CallRecordEntry, RecordingSettings, PermissionItemStatus, CompatibilityReport, DiagnosticLevel
│   │   └── RecordingState.kt            # Sealed RecordingState + CallDetectionState
│   └── repository/
│       └── CallRecorderRepository.kt    # Clean repository interface
├── data/
│   ├── local/
│   │   ├── RecordingPreferencesStore.kt # SharedPreferences persistence for settings & legal consent flag
│   │   ├── RecordingStorageManager.kt   # App-private filesDir/call_recordings/, JSON metadata index, filename formatter, retention cleanup, MediaStore export, FileProvider share URI
│   │   └── RecordingRepositoryImpl.kt   # Implements CallRecorderRepository with StateFlow
├── permissions/
│   └── RecordingPermissionManager.kt    # Evaluates permissions, permanent denial, Shizuku status, revocation safety
├── detection/
│   ├── CallDetectionManager.kt          # Thread-safe call state machine (Idle/Ringing/Offhook -> Incoming/Outgoing)
│   └── CallStateBroadcastReceiver.kt    # Standard ACTION_PHONE_STATE BroadcastReceiver
├── recording/
│   ├── AudioCaptureManager.kt           # MediaRecorder lifecycle, codec/source fallback, amplitude sampling, error handling
│   └── RecordingController.kt           # Thread-safe orchestrator with coroutine mutex, timer, state recovery, storage guard
├── playback/
│   └── RecordingPlayerManager.kt        # MediaPlayer wrapper with progress polling, seek, pause/resume, error handling
├── diagnostics/
│   └── CompatibilityDiagnostics.kt      # Honest API/OEM/Shizuku/mic/telephony/audio-source capability probe
├── service/
│   └── CallRecordingForegroundService.kt # FGS (microphone|specialUse) with Stop/Pause/Resume actions & ongoing notification
├── viewmodel/
│   └── CallRecorderViewModel.kt         # StateFlow UI state, search/filter/sort, settings updates, lifecycle refresh
└── ui/
    ├── CallRecorderScreen.kt            # Main tabbed Material 3 Expressive screen (Dashboard, History, Settings, Privacy, Diagnostics)
    └── components/
        └── CallRecorderComponents.kt    # Animated waveform, status pills, permission cards, player sheet, legal consent dialog
```

---

## 5. Android Version Compatibility Notes

| Android Version | API | Key Constraints |
|---|---|---|
| Android 8.0–10 | 26–29 | Opus recording requires API 29+ (auto-falls back to AAC-LC `.m4a`). Legacy audio routing still restricts third-party `VOICE_CALL`. |
| Android 11 | 30 | Stricter background mic rules; active foreground service notification required while recording. |
| Android 12–12L | 31–32 | Foreground service launch restrictions from background; microphone privacy indicator active; `TelephonyCallback` introduced (API 31). |
| Android 13 | 33 | `POST_NOTIFICATIONS` runtime permission required to display recording notification. |
| Android 14 | 34 | Mandatory `foregroundServiceType="microphone"` and `RECORD_AUDIO` before starting microphone FGS from visible app/allowed trigger. |
| Android 15–16+ | 35–37 | Further tightened background FGS startup timeouts & privacy indicators. Standard apps cannot start microphone FGS silently from background. |

---

## 6. Privacy & Security Guarantees

1. **Local-only by default:** All audio files stay inside `context.filesDir/call_recordings/`.
2. **Zero cloud upload / zero AI upload / zero content telemetry:** No network calls exist anywhere in the `callrecorder` package.
3. **No silent recording:** A persistent foreground notification and in-app animated waveform are always active during capture.
4. **Explicit deletion:** Deleting a recording removes both the audio file on disk and its metadata entry immediately.
5. **Safe failure recovery:** On initialization failure, permission revocation, low storage (< 25 MB), or service destruction, `MediaRecorder` is safely released and partial/corrupted zero-byte files are cleaned up.
6. **Legal consent gate:** Users must explicitly acknowledge local call-recording consent laws before starting recording or enabling automatic recording.
