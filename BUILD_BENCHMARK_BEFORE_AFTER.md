# OmniShizuku Build Benchmark: Before vs. After

All measurements were recorded on the local machine (Intel Pentium G4400 2C/2T @ 3.30GHz, 8 GB RAM, Windows 11 Pro, SSD C:) using `./gradlew :manager:assembleDebug --profile --console=plain`.

## 1. Configuration & Startup Comparison

| Metric | Before (Baseline) | After (Optimized) | Change |
|---|---:|---:|---|
| **Startup** | `50.445s` | `14.742s` | **-70.8%** |
| **Configuring Projects (Total)** | `1m 45.00s` | `39.511s` | **-62.4%** |
| `:aidl` configuration | `34.335s` | `0.389s` | **-98.9%** |
| `:server` configuration | `18.335s` | `0.277s` | **-98.5%** |
| `:database` configuration | `11.486s` | `0.434s` | **-96.2%** |
| `:tasker` configuration | `9.177s` | `0.262s` | **-97.1%** |

## 2. Build Execution Comparison

| Build Scenario | Before | After | Notes |
|---|---:|---:|---|
| **Baseline `:manager:assembleDebug` (56 executed, 328 UP-TO-DATE)** | `11m 9.72s` (670.87s) | — | `:manager:dexBuilderDebug` alone took `4m 15.70s`; Gradle daemon peaked at `2,453 MB` PM |
| **Incremental No-Op `:manager:assembleDebug`** | `3m 30s` (211.05s) | `2m 53.59s` (174.7s) | `-17.2%` overall; `copyDebugManagerApk` now `UP-TO-DATE`; remaining `1m 41s` is 16 CMake ABI checks |
| **Full `:manager:compileDebugKotlin` + APK Assembly (`-Xmx1536m` Kotlin)** | — | Failed at `27m 55s` | `OutOfMemoryError: Java heap space` in Kotlin K2/Compose compiler |
| **Full `:manager:compileDebugKotlin` + APK Assembly (`-Xmx2304m` Kotlin)** | ~45–55m (user reported) | `29m 43.87s` | `EXIT_CODE=0`, 31 executed, 356 up-to-date |

## 3. Memory Consumption

- **Before**: `org.gradle.jvmargs=-Xmx4096m` + `kotlin.daemon.jvmargs=-Xmx3072m` (7 GB+ max heap; Gradle daemon reached `2,453.1 MB` private memory / `2,122.4 MB` working set).
- **After**: `org.gradle.jvmargs=-Xmx1536m` + `kotlin.daemon.jvmargs=-Xmx2304m` (~3.75 GB combined max heap), preventing OOM in `:manager:compileDebugKotlin` while keeping total memory within 8 GB physical RAM.
