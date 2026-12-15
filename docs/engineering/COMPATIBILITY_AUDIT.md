# Android & OEM Compatibility Audit

## 1. Platform Baseline (Verified from `build.gradle`)
- **Minimum SDK:** API 26 (Android 8.0 Oreo)
- **Target SDK:** API 37 (Android 17)
- **Compile SDK:** API 37.1 (`buildToolsVersion = "37.0.0"`, `ndkVersion = "29.0.14206865"`)
- **Java / Kotlin:** Java 21 bytecode, Kotlin `2.4.21`

## 2. OEM Compatibility Matrix & Diagnostics (`DeviceCompatibilityHelper.kt`)

| OEM Family | Background Restriction Risk | Known Restrictions & Mitigations | Verification Status |
| --- | --- | --- | --- |
| **Google Pixel** | Low | Stock AOSP Wireless Debugging (API 30+), Battery Unrestricted mode. | Logic unit-tested; CI emulator matrix covers API 29, 33, 35. |
| **Samsung (One UI)** | Medium | Sleeping/Deep Sleeping apps kill `NightDog` watchdog; require Unrestricted battery. | Logic unit-tested; physical Samsung device validation required. |
| **Xiaomi / Redmi / POCO (MIUI / HyperOS)** | High | Requires `USB debugging (Security settings)` for shell grants, MIUI Autostart, and Battery `No restrictions`. | Logic unit-tested; physical Xiaomi/Redmi device validation required. |
| **OnePlus / OPPO / Realme (ColorOS / OxygenOS)** | High | Requires `Disable permission monitoring` in Developer Options, Auto-launch, and recent-task lock. | Logic unit-tested; physical BBK device validation required. |
| **Motorola** | Low-Medium | Adaptive Battery can throttle Wireless ADB watchdog; set Battery to Unrestricted. | Logic unit-tested; physical Motorola device validation required. |

## 3. Emulator Matrix Status
- **Configured in `.github/workflows/android-instrumentation.yml`:** API 29 (`Nexus 5X`), API 33 (`pixel_4`), API 35 (`pixel_7`).
- **Not run in sandbox:** Android Emulator (no KVM/emulator image in container). Physical OEM hardware testing remains required.
