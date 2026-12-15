# OmniShizuku Labs: System Tuning & App Installer

OmniShizuku Labs integrates a hardware-aware system tuning hub and an advanced APK installation manager directly into the native OmniShizuku architecture, permission model, and Shizuku/Root execution pipeline.

## 1. App Installer

Accessible from **Labs -> Package installer** (`Detail.INSTALL`) or from the **Labs Tuning -> Settings** tab.

- **Installer Profiles**: Create, edit, duplicate, delete, save, cancel, and reset named installation profiles with configurable authorizer backend, installation mode (Dialog / Session), Toast preferences (`Never`, `Always`, `Important events only`), and auto-approve settings.
- **Advanced Options**: Target user selection (probed via `pm list users`), installation reason (`User`, `Policy`, `Device Restore`, `Device Setup`, `Unknown` on Android 8+), package source (`Store`, `Local File`, `Downloaded File`, `Other`, `Unspecified` on Android 13+), custom installer package (`-i`), manual DEX optimization, and optional automatic APK deletion after success.
- **Installation Flags & Safety**:
  - Install for all users, allow test-only APKs (`-t`), allow downgrade (`-d`), bypass low target SDK block (`--bypass-low-target-sdk-block` on Android 14+), request update ownership (`--request-update-ownership` on Android 14+), and runtime permission grant (`-g`).
  - **Special Permissions**: Sensitive permissions such as `SYSTEM_ALERT_WINDOW`, `MANAGE_EXTERNAL_STORAGE`, `REQUEST_INSTALL_PACKAGES`, and `BIND_ACCESSIBILITY_SERVICE` are never silently granted; they are surfaced before installation with explicit explanations of manual user approval requirements.
- **Split & Batch Workflows**: Supports single APKs, multi-APK batch queues with per-item selection, and `.apks`/`.xapk`/`.apkm` split archives with ABI/density entry inspection and per-split selection.

## 2. System Tuning Hub (`LabsTuningHubScreen`)

Accessible from **Labs -> Performance profiles** (`Detail.OPTIMIZER`) with a 5-tab Material 3 interface (`Dashboard`, `Optimize`, `Debloat`, `Terminal`, `Settings`).

- **Dashboard**:
  - Real-time hardware telemetry (CPU load/frequency, RAM usage, battery %, temperature, health, and cycle count on Android 14+ / supported sysfs, active refresh rate, display resolution, storage usage) with lifecycle-aware polling that pauses when backgrounded.
  - 0–100 **Optimization Score** computed from actual device configuration across System, Bloatware, Battery, and Memory categories.
  - **Wakelock & Drain Spotter**: Inspects `dumpsys power`, `dumpsys alarm`, and active processes, explicitly distinguishing live measurements from unavailable telemetry.
  - **8 Quick Actions**: Debloat Manager, Optimize Device, Deep Storage & Cache Cleaner, Trim Runtime RAM, Hardware Storage TRIM (`fstrim`), Battery Analysis, Memory Analysis, and Wakelock Analysis.
- **Optimize**:
  - **4 Hardware-Aware Profiles**: `Extreme Gaming`, `Adaptive Endurance`, `OmniShizuku Fluid`, and `Reset to Stock`. Each profile previews exact setting changes, validates API & privilege compatibility, backs up original values, and reports per-operation success/failure.
  - **Display & Animations**: Supported refresh rate modes (30/60/90/120 Hz + stock dynamic), animation scales (`0.0x`, `0.25x`, `0.50x`, `1.0x`), Predictive Back detection, and render resolution scaling (`100%`, `90%`, `85%`, `75%`, reset).
  - **Input Latency & GPU Acceleration**, **Network & Latency Control** (Private DNS presets with confirmation dialog, radio scan savers), **System & Power Management** (Phantom Process Killer, Aggressive Doze, Standby Buckets, Adaptive Battery, Auto Battery Saver triggers), **Storage & Memory** (`fstrim`, ZRAM compaction with before/after stats, cache/diagnostic inspection), and **ART Runtime Compilation** (`speed-profile`, `speed`, `quicken` gated `< API 31`, `bg-dexopt-job`, `sm idle-maint`, and package-specific compilation).
- **Debloat**:
  - Filters for `All`, `System`, `User`, and `Preinstalled` packages, risk classification (`Safe`, `Moderate`, `Advanced`, `Critical`), install source & APK size, essential system package protection (`SystemUI`, `Phone`, `Settings`, etc.), JSON backup/export/import, and batch disable/uninstall/restore.
- **Terminal & Settings**:
  - Built-in privileged command runner with command history, execution timing, UID/Shizuku status, and `LogRedactor` output sanitization, plus operation history and rollback access.

## Known Android & OEM Limitations

- **Root-only properties**: `debug.hwui.renderer` and `debug.sf.*` hardware renderer props cannot be modified via ADB/Shizuku UID 2000 and are intentionally kept read-only unless running with root.
- **Battery Cycle Count & Health**: Cycle count requires Android 14+ (`BATTERY_PROPERTY_CYCLE_COUNT`) or readable kernel sysfs nodes; unavailable values are reported honestly as unavailable.
- **ART `quicken` mode**: Deprecated/removed in Android 12 (API 31+) and gated accordingly.
- **OEM Restrictions**: Some OEM ROMs (MIUI/HyperOS, ColorOS, OneUI) restrict `pm` flags, `wm size`, or `settings put` keys even under ADB/Shizuku; individual operations report device refusals transparently.
