# OmniShizuku Build Configuration & Usage Guide

## 1. PowerShell Build Scripts (Windows)

Run these from the repository root (`C:\Users\Krishna Kumar\OmniShizuku`):

- **Debug APK (universal)**:
  ```powershell
  .\build-debug.ps1
  ```
- **Debug APK (single ABI for faster local iteration on low-end PC)**:
  ```powershell
  .\build-debug.ps1 -Abi arm64-v8a
  ```
- **Release APK**:
  ```powershell
  .\build-release.ps1
  ```
- **Single Module Build or Unit Tests**:
  ```powershell
  .\build-module.ps1 -Module :manager -Task testDebugUnitTest
  ```
- **Profiled Benchmark**:
  ```powershell
  .\build-benchmark.ps1
  ```
- **Clean Build (use only when caches are corrupted or for clean release verification)**:
  ```powershell
  .\build-clean.ps1 -Variant Debug
  ```

All scripts:
- Use `.\gradlew.bat` (preserving project configuration and build caches).
- Print wall-clock duration (and generated APK paths for APK build scripts, or the HTML profile path and summary for `build-benchmark.ps1`).
- Save logs to `out\logs\`.

## 2. Low-End PC Best Practices

1. **Do not run multiple Gradle builds simultaneously** (e.g., avoid building in Android Studio while running `build-debug.ps1`).
2. **Avoid `clean` during normal development** — incremental builds reuse Kotlin, KSP, and Dex caches.
3. **Use `-Abi arm64-v8a`** when testing on a physical 64-bit ARM phone to avoid running CMake for all 4 ABIs (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`).
4. **Keep `gradle.properties` heap limits** (`-Xmx1536m` Gradle, `-Xmx2304m` Kotlin) on 8 GB RAM machines; lowering Kotlin below `2048m` risks `OutOfMemoryError` in `:manager:compileDebugKotlin`.
