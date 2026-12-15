# OmniShizuku Repository Audit

**Audit Date:** 2026-12-15  
**Base Commit:** `23eed1df` (`main` — Merge pull request #301 `feat/wallpaper-app-and-labs`)  
**Working Branch:** `feat/v3-audit-security-hardening`

## 1. Repository Structure & Scale

| Area | Path | Source Count / Contents | Notes |
| --- | --- | --- | --- |
| Root Build | `build.gradle`, `settings.gradle`, `gradle.properties`, `signing.gradle` | Java 21, AGP `9.5.0-rc01`, Kotlin `2.4.21`, `minSdk 26`, `targetSdk 37`, `compileSdk 37.1` | Security resolution strategy forces patched BouncyCastle, Netty, Guava, `org.json` |
| Manager App | `manager/` | 583 Kotlin + 44 Java files | Compose Material 3 Expressive UI, Shizuku/ADB/Root/Dhizuku backends, Modules, Labs, Dolphy, Diagnostics |
| Upstream API Submodule | `api/` (`RikkaApps/Shizuku-API`) | `:aidl`, `:rish`, `:shared`, `:api`, `:provider`, `:server-shared` | Git submodule |
| Common Utilities | `common/` | 13 Java files + 2 unit test files | Shared environment & OS utilities |
| Database Layer | `database/` | 18 Kotlin files + 2 unit test files | Room DAOs (`ActivityLogDao`, `AppContextManager`) |
| Privileged Server | `server/` | 4 Kotlin + 8 Java files + 1 unit test file | Shizuku server binder & `ShizukuConfigManager` |
| Starter / Shell / Stub / App-Process | `starter/`, `shell/`, `stub/`, `app-process/` | 17 Java files | Native/Java daemon starter, `rish` shell, stub APK, `app_process` entry |
| Background Watchdog | `nightdog/` | 4 Kotlin files + 1 unit test file | `NightDogCoordinator` service watchdog |
| Tasker Integration | `tasker/` | 4 Kotlin files + 1 unit test file | `PluginContract` Tasker/MacroDroid bridge |
| Automation & Verification Scripts | `scripts/`, `tools/mcp/` | 7 Python/Bash scripts, MCP server | `verify_apk_static.py`, `prepare_release_assets.py`, `test_repo_files_and_features.py` |
| CI/CD Workflows | `.github/workflows/` | 24 workflow files | Build, instrumentation, security scans, beta/stable release, AI triage/autofix |

## 2. Open Pull Requests Inspected

| PR | Branch | Target | Findings |
| --- | --- | --- | --- |
| **#286** | `codex/quick-settings-tiles-functional-webui` | `dev` | Oversized multi-domain PR (876 KB+ diff) bundling Quick Settings Tiles / Private DNS benchmark / Dolphy / About / `HomeActivity` changes and **adding `io.sentry:sentry-android:8.+` with a hardcoded GlitchTip DSN in `AndroidManifest.xml`**, which conflicts with OmniShizuku's zero-tracker privacy policy (Issue #132) and must not be merged as-is. |
| **#289** | `fix/allow-first-party-adb-module-sources` | `dev` | Small, clean 9-line test fix in `scripts/test_repo_files_and_features.py` allowing top-level `plugins/` for first-party ADB module ZIP sources while keeping `test-modules/` blocked. Safe to adopt once `plugins/` is introduced. |
| **#283** | `renovate/configure` | `main` | Minimal `renovate.json` (`config:recommended` only) without dependency grouping, PR concurrency limits, or schedule; also targets `main` directly (blocked by `branch-policy.yml` unless routed through `dev`). Superseded by grouped `renovate.json` on this branch. |

## 3. Open Issues Summary

- **13 noisy CI Auto-Fix issues** (`#285`, `#287`, `#291`–`#296`, `#298`–`#300`, `#303`, `#304`) caused by `.github/workflows/agent-autofix.yml` keying issue titles by commit `SHORT_SHA` instead of `(workflow, branch)`. Fixed in this branch.
- **#132** ("Improve privacy, remove Google Trackers"): Verified `FirebaseTelemetry.kt` on `main` is already a local-only no-op with zero Firebase/Google Analytics SDKs; added `LogRedactor` for exported logs and Bugsink crash summaries.
- **#134** ("I helped with the translation into my language"): Localization PR/request; Russian localization (`values-ru`, `values-ru-rBY`, `readme/README.ru.md`) removed per V3 directive while preserving all other languages.
- **#288** ("siento que la batería de mi celular dura menos"): User-reported battery drain concern; addressed via `DeviceCompatibilityHelper` diagnostics and watchdog/background guidance.

## 4. Key Mismatches & Fixes Applied in This Audit

1. **README SDK Mismatch:** `README.md` advertised `Android 5.0+` / `API 21+`, whereas `build.gradle` configures `minSdk = 26` (Android 8.0+) and `targetSdk = 37`. Corrected in `README.md`.
2. **Sensitive Log Redaction:** `LogShare.kt` and `BugsinkReporter.kt` exported raw logcat and crash summaries without redacting tokens, DSNs, Wi-Fi PSKs, serials, or emails. Added `LogRedactor.kt` + unit tests.
3. **Unbounded Service Timeouts:** `DhizukuService.kt` and `PrivilegedFilesService.kt` called `process.waitFor()` with no timeout. Added bounded timeouts (`15s` / `30s`), `destroyForcibly()`, port range checks, and null-byte path validation.
4. **Destructive Restore Ordering:** `BackupRestoreUtil.kt` wiped `modulesRoot` before validating the backup ZIP and lacked Zip-bomb caps. Added `inspectBackup()` preview, 2048-entry / 64 MiB limits, canonical path checks, and staged atomic swap with rollback.
