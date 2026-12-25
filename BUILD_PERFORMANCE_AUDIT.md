# OmniShizuku Build Performance Audit

## 1. Hardware & Environment Assessment

| Component | Detected Specification |
|---|---|
| **CPU** | Intel(R) Pentium(R) CPU G4400 @ 3.30GHz (2 Cores / 2 Threads, 3312 MHz) |
| **RAM** | 8 GB total (~7.88 GB / 8,268,136 KB visible; ~2.28 GB / 2,390,328 KB free before build) |
| **OS** | Microsoft Windows 11 Pro (Version 10.0.26300) |
| **Storage (C:)** | TEAM T253X1240G 223.57 GB SSD (195.19 GB used, 27.29 GB free) |
| **Storage (D:)** | TOSHIBA DT01ACA100 931.51 GB HDD (295.70 GB used, 635.79 GB free) |
| **Gradle Daemon JDK** | Eclipse Temurin / OpenJDK 21 (`C:\Users\Krishna Kumar\.jdks\jdk-21.0.13.1+2` via `C:\Users\Krishna Kumar\.gradle\gradle.properties`) |
| **Gradle Version** | 9.8.2 |
| **Android Gradle Plugin** | 9.5.3 |
| **Kotlin / KSP** | Kotlin 2.4.21 (Gradle KSP 2.3.12) |
| **Android SDK** | `compileSdk = 37` (`compileSdkMinor = 1`), `buildToolsVersion = 37.0.0`, `ndkVersion = 29.0.14206865`, `cmake = 3.22.1` |

## 2. Project Structure & Expensive Components

- **17+ Gradle subprojects** (`:manager`, `:server`, `:starter`, `:shell`, `:stub`, `:common`, `:nightdog`, `:tasker`, `:database`, `:app-process`, `:api/*`).
- **`:manager` module** is a large Android application combining Jetpack Compose (`compose-bom:2026.12.00`, `material3:1.5.0`, Wear Compose, TV Compose), Room + KSP (`2.8.5`), Sentry Android (`8.68.0`), ML Kit GenAI + LiteRT-LM (`litertlm-android:0.19.1`), Rhino JS (`1.7.15.1`), ARSCLib (`1.4.0`), APKSig, BouncyCastle, and native CMake JNI builds (`manager` + `rish`) across **4 ABIs** (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`).
- **Embedded sub-APKs/DEX**: `:manager` depends on `:shell:copyDebugShellDex` and `:stub:copyDebugStubApk` (which builds both `shizuku` and `dhizuku` flavors of `:stub`).

## 3. Original Build Bottlenecks Identified

1. **JVM Heap Over-Allocation Causing OS Pagefile Thrashing (`gradle.properties`)**:
   - Original config requested `org.gradle.jvmargs=-Xmx4096m` + `kotlin.daemon.jvmargs=-Xmx3072m` = **7 GB+ of JVM heap** on an **8 GB RAM** Windows 11 PC with only ~2.28 GB free RAM.
   - This forced Windows to heavily page JVM heaps to disk, slowing `dexBuilderDebug` (`4m 15.70s` alone in baseline) and daemon startup (`50.445s`).
2. **Duplicate Kotlin/AGP Plugin Loading Across Subprojects (`build.gradle`)**:
   - Gradle emitted warnings that the Kotlin Gradle plugin was loaded multiple times across `:aidl`, `:server`, `:database`, `:manager`, and `:tasker`.
   - Project configuration took **1m 45.00s** (`:aidl` `34.335s`, `:server` `18.335s`, `:database` `11.486s`, `:manager` `10.103s`, `:tasker` `9.177s`).
3. **Parallel Execution & Configure-on-Demand Disabled (`gradle.properties`)**:
   - `org.gradle.parallel=false` left the second CPU core idle during independent module builds, and all subprojects were configured on every invocation.
4. **Always-Dirty APK Copy Task (`manager/build.gradle`)**:
   - `copyDebugManagerApk` / `copyReleaseManagerApk` lacked `inputs`/`outputs` declarations, so it re-executed even on no-op incremental builds.
5. **4-ABI CMake Native Builds on Every Debug Build**:
   - `:manager` and `:rish` invoke CMake/Ninja for all 4 ABIs (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`) on every debug build (`16` CMake tasks total).
6. **Missing `local.properties`**:
   - Without `ANDROID_HOME` in the environment, `local.properties` was absent.
