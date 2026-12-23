# GMSO (`G-Play-Service-Optimizer`) `service.sh` Compatibility Fix Notes

When running `G-Play-Service-Optimizer (GMSO)` (by Kazuyoo, GPL-3.0) inside OmniShizuku Module Runner on Android 14–17 devices, four issues caused errors and a 60s timeout (`exit code 124`):

1. **Empty PID passed to `send-trim-memory` / `freeze`**
   - Symptom: `java.lang.IllegalArgumentException: Unknown process: `
   - Fix: Check `pids="$(pidof "$gms" 2>/dev/null || true)"` and iterate only numeric PIDs when non-empty.
2. **Resource overlay packages matched by `grep "gms"`**
   - Symptom: Wasted runtime on `com.google.android.overlay.gmsconfig.asi`, `.geotz`, `.personalsafety`.
   - Fix: Filter out `revanced|overlay|auto_generated`.
3. **Missing optional Android services & locked SDK sandbox**
   - Symptom: `cmd: Can't find service: ufw`, `cmd: Can't find service: tare`, `Error: SDK sandbox state cannot be changed (permanently disabled).`
   - Fix: Check `service check <svc> | grep -q ": found$"` before calling `cmd ufw` / `cmd tare`, and skip `cmd sdk_sandbox set-state`.
4. **60s timeout & unsafe global commands**
   - Symptom: `[!] Process timed out after 60s (exit code 124)`
   - Fix: Remove heavy per-3rd-party-app × 12 component loop, remove `pm compile --reset -f` from the loop, remove `am kill-all "$gms"` (kills all background apps), and remove `cmd activity compat disable-all`.

## Wiring into `AdbModuleManager.kt`
- Optionally replace the fixed `SCRIPT_TIMEOUT_SECONDS` with `ModuleScriptRunnerHelper.recommendedTimeoutSeconds(scriptName)`.
- Run `ModuleScriptRunnerHelper.diagnoseOutput(output, exitCode)` when displaying module run results to surface actionable hints.
