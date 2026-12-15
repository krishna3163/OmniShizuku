# Technical Debt Register

| ID | Category | Location | Issue | Impact & Action |
| --- | --- | --- | --- | --- |
| TD-01 | Oversized Files | `manager/.../HomeActivity.kt` (~1900 lines), `AdbModuleManager.kt` (1129 lines), `ShellScreen.kt` (~1400 lines) | Large monolithic files mix UI, state, and business logic. | Incrementally extract view models / sub-composables in future batches. |
| TD-02 | Compiler Deprecations | `ApkAnalyzerScreen.kt`, `ForceDarkScreen.kt`, `ThemeSettingsScreen.kt`, `WifiPasswordsScreen.kt`, `MultiDeviceShizukuManager.kt`, `ApkSigner.kt` | Deprecated Material icons (`Icons.Rounded.CompareArrows`, `Sort`, `OpenInNew`, `Send`), `ListItem` overloads, `Slider` overloads, `LocalClipboardManager`, `WifiManager.connectionInfo`. | Clean up warnings module-by-module without breaking behavior. |
| TD-03 | Legacy Naming | `utils/FirebaseTelemetry.kt` | Class is named `FirebaseTelemetry` despite being a 100% local-only crash helper with zero Firebase SDKs. | Rename to `LocalCrashCapture` in a dedicated refactor PR when safe. |
| TD-04 | CI Noise | `.github/workflows/agent-autofix.yml` | Previously created duplicate `[CI Auto-Fix]` issues per commit SHA. | **Fixed** on this branch by deduplicating on `(workflow, branch)`. |
| TD-05 | Documentation Drift | `README.md` | Advertised Android 5.0+ / API 21+ while `minSdk = 26`. | **Fixed** on this branch (`Android 8.0+` / `API 26+`). |
| TD-06 | Android Lint | `:manager:lintDebug` | Marked `continue-on-error: true` in `.github/workflows/android.yml`. | Audit lint baseline and promote critical lint checks to blocking. |
