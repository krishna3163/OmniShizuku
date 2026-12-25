# OmniShizuku Build Optimization Report

## 1. Summary of Changes Made

All changes were made on a separate Git branch (`perf/build-optimization-and-glitchtip-fixes`) with existing uncommitted changes preserved and configuration backups stored in the session scratch directory.

### A. `gradle.properties`
- **Rebalanced JVM heaps for 8 GB RAM**:
  - `org.gradle.jvmargs=-Xmx1536m -XX:MaxMetaspaceSize=512m -XX:+UseG1GC -XX:SoftRefLRUPolicyMSPerMB=0 -Dfile.encoding=UTF-8` (down from `-Xmx4096m`)
  - `kotlin.daemon.jvmargs=-Xmx2304m -XX:MaxMetaspaceSize=512m -XX:+UseG1GC` (down from `-Xmx3072m`, but above `-Xmx1536m` after benchmarking showed `:manager:compileDebugKotlin` OOMs at `1536m`)
  - Combined max heap is `~3.75 GB`, fitting alongside Windows 11 without severe pagefile thrashing.
- **Enabled safe parallelism & caching**:
  - `org.gradle.parallel=true`
  - `org.gradle.workers.max=2` (matched to 2-core / 2-thread Pentium G4400)
  - `org.gradle.configureondemand=true`
  - `org.gradle.vfs.watch=true`
  - `kotlin.incremental=true`, `kotlin.incremental.java=true`, `kotlin.compiler.execution.strategy=daemon`
  - `android.enableJetifier=false`
- **Preserved security & release settings**:
  - Kept `kotlin.build.cache.serialization.enabled=false` (GHSA mitigation).
  - Kept `android.enableR8.fullMode=true`, `android.useAndroidX=true`, `android.nonTransitiveRClass=true`.

### B. Root `build.gradle`
- Declared shared plugins (`com.android.application`, `com.android.library`, `com.google.devtools.ksp`, `org.jetbrains.kotlin.jvm`, `org.jetbrains.kotlin.plugin.compose`, `org.jetbrains.kotlin.plugin.serialization`, `dev.rikka.tools.refine`) with `apply false` in the root `plugins { ... }` block so Gradle loads them once in the root classloader instead of repeatedly per subproject.

### C. `manager/build.gradle`
- Added proper `inputs.files(...)` and `outputs.file(...)` to `copy${buildTypeCapitalized}ManagerApk` so the task is `UP-TO-DATE` when the APK has not changed.
- Added opt-in `-PabiFilter=<abi>` support (e.g. `-PabiFilter=arm64-v8a`) for fast local debug builds without changing default universal APK or release split behavior (note: `-Abi` sets `ndk.abiFilters` for CMake/JNI native libs).

### D. `local.properties` (gitignored)
- Added `sdk.dir=C\:\\Users\\Krishna Kumar\\AppData\\Local\\Android\\Sdk` so Gradle wrapper commands work without manually exporting `ANDROID_HOME`.

### E. Windows PowerShell Build Scripts
Created:
- `build-debug.ps1`
- `build-release.ps1`
- `build-module.ps1`
- `build-clean.ps1`
- `build-benchmark.ps1`

## 2. Verification & Remaining Bottlenecks

- **Full `:manager` Kotlin + Compose compilation** (`:manager:compileDebugKotlin`) on a 2-core Pentium G4400 still takes significant CPU time when `:manager` is compiled from scratch (`29m 43s` for a full `:manager` recompile + APK assembly), because `:manager` is a single large module with K2 + Jetpack Compose + Room KSP.
- **16 CMake tasks** (`:manager` + `:rish` across 4 ABIs) run on every debug build unless `-Abi arm64-v8a` is passed to `build-debug.ps1`.
- **Incremental builds** (when `:manager` Kotlin is `UP-TO-DATE`) now complete in **2m 53s** (down from `3m 30s` / `11m 9s` when dexing ran), with configuration time reduced from **1m 45s** to **39.5s**.

## 3. Rollback Instructions

To revert the build configuration changes to their pre-PR revision (after stashing or committing any unrelated local edits):
```powershell
git checkout <pre-PR-commit> -- gradle.properties build.gradle manager/build.gradle
```
And remove the added PowerShell scripts (`build-*.ps1`) and `local.properties` if desired.
