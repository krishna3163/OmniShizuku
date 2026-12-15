# Security Audit

**Audit Date:** 2026-12-15  
**Scope:** Privileged shell/Binder execution, plugin & ZIP handling, WebView/WebUI bridge, backup/restore, and logging/privacy.

## Findings & Remediations

| ID | Severity | Area | Finding | Status & Fix |
| --- | --- | --- | --- | --- |
| SEC-01 | High | `DhizukuService.kt` | `runCommand` and `runAdbTcpBindCommand` called `process.waitFor()` with no timeout, logged raw commands, and accepted any positive port. | **Fixed:** Added 15s timeout, `destroyForcibly()`, null-byte check, `1024..65535` port validation, and redacted command logging. |
| SEC-02 | High | `PrivilegedFilesService.kt` | `exec(command)` had no execution timeout or output size cap, risking hung Binder threads or OOM. | **Fixed:** Added 30s timeout, `destroyForcibly()`, 1 MiB output cap, and null-byte/blank-path validation. |
| SEC-03 | High | `LogShare.kt`, `BugsinkReporter.kt` | Exported logcat, diagnostic summaries, and crash reports could contain GitHub PATs, Bearer tokens, DSN keys, Wi-Fi PSKs, serials, or emails. | **Fixed:** Created `LogRedactor.kt` and applied it to all exported logs, summaries, and Bugsink payloads; verified with `LogRedactorTest.kt`. |
| SEC-04 | High | `BackupRestoreUtil.kt` | `restore()` deleted `modulesRoot` before validating the ZIP and lacked entry-count / uncompressed-byte limits (Zip-bomb & data-loss risk). | **Fixed:** Added `inspectBackup()` validation, 2048-entry / 64 MiB limits, canonical path containment, and staged swap with rollback; verified with `BackupRestoreUtilTest.kt`. |
| SEC-05 | Medium | PR #286 (`AndroidManifest.xml`) | PR #286 proposed adding `io.sentry:sentry-android:8.+` with a hardcoded GlitchTip DSN without explicit user consent. | **Blocked:** PR #286 not merged; `main` retains privacy-preserving opt-in `BugsinkReporter` and local-only `FirebaseTelemetry`. |
| SEC-06 | Medium | `ModuleWebViewActivity.kt` / `ModuleJsBridge.kt` | WebView enables JS and attaches 7 bridge aliases (`Shizuku`, `OmniShizuku`, `ksu`, etc.). `isOriginValid()` checks `https://module.local` or `file://` within `webRoot`, and `shouldOverrideUrlLoading` intercepts external `http`/`https`. | **Verified (Static):** Bridge requires `module.enabled`, `canExposeWebBridge`, and `declaresShellBridge || trusted || AxManager`. **Remaining Risk:** Runtime iframe/redirect edge cases require instrumentation testing on device. |
| SEC-07 | Low | `AdbModuleManager.kt` | `modulesRoot` sets world-readable/executable permissions (`setReadable(true, false)`) so `app_process` / shell UID can read module files. | **Accepted Design:** Required for Shizuku shell UID access; mitigate by never storing secrets inside `adb_modules/`. |
