# V3 Improvement Roadmap

## P0 — Critical Stability, Security & Documentation (Completed / In Progress)
- [x] Fix `README.md` SDK mismatch (`Android 8.0+` / `API 26+` matching `build.gradle`).
- [x] Remove Russian localization (`values-ru`, `values-ru-rBY`, `readme/README.ru.md`) while preserving all other languages.
- [x] Add `LogRedactor.kt` and apply redaction to `LogShare.kt` and `BugsinkReporter.kt`.
- [x] Add bounded timeouts (`15s` / `30s`), `destroyForcibly()`, port bounds, and path validation to `DhizukuService.kt` and `PrivilegedFilesService.kt`.
- [x] Harden `BackupRestoreUtil.kt` with Zip-bomb limits, canonical path checks, `inspectBackup()` preview, and staged rollback.
- [x] Deduplicate `.github/workflows/agent-autofix.yml` issues by `(workflow, branch)` and add grouped `renovate.json`.
- [x] Create `docs/engineering/` documentation suite and review open PRs `#286`, `#289`, `#283`.

## P1 — Core Platform Reliability
- [x] Add `DeviceCompatibilityHelper.kt` for OEM & Android version diagnostics + unit tests.
- [ ] Wire `DeviceCompatibilityHelper` and `BackupRestoreUtil.inspectBackup()` into Compose Settings/Home diagnostics UI.
- [ ] Add runtime instrumentation tests for `ModuleWebViewActivity` redirect/iframe isolation.

## P2 — Product & UI Polish
- [ ] Split oversized UI files (`HomeActivity.kt`, `ShellScreen.kt`) into focused view models and screen components.
- [ ] Resolve remaining Material 3 & Android API deprecation warnings (`AutoMirrored` icons, `SliderState`, `ListItem` overloads).
- [x] Add Privacy & Telemetry Dashboard and OEM Compatibility section in `SecuritySettingsScreen.kt` (local-only crash capture toggle, authorized apps footprint, redacted log export, one-tap clear cached logs/crash data, and OEM compatibility guidance dialog).

## P3 — Advanced Capabilities
- [ ] Expand Tasker/MacroDroid integration tests and offline plugin repository verification.
- [ ] Verify tablet/landscape adaptive layouts across all detail screens.
