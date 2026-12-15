# Engineering Changelog

## Unreleased (V3 Audit & Hardening — `feat/v3-audit-security-hardening`)

### Security & Privacy
- Added `LogRedactor` (`manager/.../utils/LogRedactor.kt`) and applied automatic redaction of GitHub PATs, Bearer/Authorization tokens, Sentry/GlitchTip DSN credentials, Wi-Fi PSKs, API keys, serial numbers, and email addresses in `LogShare.kt` and `BugsinkReporter.kt`.
- Hardened `DhizukuService.kt` with a 15-second command timeout, forced process termination, null-byte filtering, redacted command logging, and `1024..65535` TCP port validation.
- Hardened `PrivilegedFilesService.kt` with a 30-second execution timeout, 1 MiB output cap, forced termination, and path/command null-byte validation.
- Hardened `BackupRestoreUtil.kt` with `inspectBackup()` restore preview, 2048-entry and 64 MiB Zip-bomb limits, canonical path containment checks, `backup_manifest.json` metadata, and staged atomic module swap with rollback on failure.

### Compatibility, Privacy UI & Diagnostics
- Wired `BackupRestoreUtil.inspectBackup()` confirmation preview dialog into `SettingsScreen.kt` restore flow.
- Wired `DeviceCompatibilityHelper` into `HomeDiagnostics.kt` and `SecuritySettingsScreen.kt` (with OEM guidance dialog).
- Added Privacy & Telemetry Dashboard to `SecuritySettingsScreen.kt` (local-only crash capture toggle, authorized apps footprint, redacted log export, and one-tap clear logs/crash data).
- Added `DeviceCompatibilityHelper` (`manager/.../compat/DeviceCompatibilityHelper.kt`) for OEM family classification (Google Pixel, Samsung, Xiaomi/Redmi/POCO, OnePlus/OPPO/Realme, Motorola) and SDK capability/background-restriction guidance.

### CI/CD, Documentation & Localization
- Fixed `.github/workflows/agent-autofix.yml` to deduplicate open CI Auto-Fix issues by `(workflow, branch)` instead of per-commit SHA.
- Added `renovate.json` with grouped AndroidX/Compose, Kotlin/KSP, Gradle, and GitHub Actions rules, PR concurrency limits, and security priority.
- Updated `README.md` minimum SDK badges and requirements from Android 5.0 / API 21 to Android 8.0 / API 26 to match `build.gradle`.
- Removed Russian localization (`values-ru`, `values-ru-rBY`, `readme/README.ru.md`) while preserving all other supported languages.
- Added complete `docs/engineering/` audit, architecture, security, compatibility, testing, release, and roadmap documentation.
