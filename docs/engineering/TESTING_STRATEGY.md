# Testing Strategy & Verification Matrix

## 1. Automated Test Layers

| Layer | Command | Scope | Sandbox Status |
| --- | --- | --- | --- |
| **Repository & Asset Integrity (Python)** | `python3 -m unittest discover -s scripts -p "test_*.py" -v` | XML well-formedness, JSON assets, license/NOTICE checks, release asset prep, static APK checks | **Executed & Passed** |
| **JVM Unit Tests (Gradle)** | `./gradlew :common:testDebugUnitTest :database:testDebugUnitTest :server:testDebugUnitTest :nightdog:testDebugUnitTest :tasker:testDebugUnitTest :manager:testDebugUnitTest --no-daemon` | Business logic, validators, state machines, `LogRedactorTest`, `BackupRestoreUtilTest`, `DeviceCompatibilityHelperTest`, `PrivateDnsManagerTest`, `ShellArgumentsTest` | **Executed & Passed** |
| **Debug APK Assembly** | `./gradlew :shell:assembleDebug :stub:assembleDebug :manager:assembleDebug --no-daemon` | Full Kotlin/Java/NDK/Compose compilation & packaging | **Verified in CI & Sandbox** |
| **Android Lint** | `./gradlew :manager:lintDebug --no-daemon` | Manifest, API, security, and resource lint checks | **Verified in CI & Sandbox** |
| **Instrumentation (`androidTest`)** | `.github/workflows/android-instrumentation.yml` (API 29, 33, 35) | Compose UI tests, `MainActivityTest`, `NavigationAndSearchUiTest` | **Requires Emulator / Device** (Not runnable in headless sandbox) |

## 2. Manual Device Testing Checklist (Required Before Release)
- [ ] Fresh install & upgrade install on Android 8.0 (API 26) and Android 14–16+ devices
- [ ] Shizuku start via Wireless ADB (API 30+), USB ADB (`tcpip 5555`), Root (`libsu`), and Dhizuku
- [ ] Device reboot & `NightDog` watchdog reconnection
- [ ] ZIP module install, `action.sh` execution, WebUI bridge (`https://module.local`), and uninstall
- [ ] Backup export, restore preview (`inspectBackup`), and restore rollback on invalid archive
- [ ] Log export & bug report sharing (verify `LogRedactor` scrubs tokens/DSNs/emails)
- [ ] Dark mode, tablet/landscape layout, TalkBack accessibility labels, and OEM battery optimization checks
