# OmniShizuku Architecture

## 1. High-Level System Architecture

OmniShizuku is a multi-module Android privilege-management and device-utility platform built on **Java 21**, **Kotlin 2.4**, and **Jetpack Compose Material 3 Expressive**.

```text
+-------------------------------------------------------------------+
| :manager (com.krishna.omnishizuku)                                |
|  - Compose UI: Home, Modules, Labs, System/Comput, Settings       |
|  - Privilege Backends: Shizuku Binder, Root (libsu), Wireless ADB,|
|    Dhizuku Device Owner                                           |
|  - Plugin Engines: AdbModuleManager, ModuleWebViewActivity,       |
|    LabPluginManager, DolphyScreen, BackupRestoreUtil              |
+-------------------------------+-----------------------------------+
                                | Binder / AIDL / AppProcess / Room
       +------------------------+------------------------+
       v                        v                        v
+--------------+      +------------------+      +------------------+
| :server      |      | :api (:aidl,     |      | :database (Room) |
| Shizuku      |      | :shared, :rish,  |      | ActivityLogDao   |
| Daemon &     |      | :provider)       |      | AppContextMgr    |
| ConfigMgr    |      +------------------+      +------------------+
+--------------+
       ^
       | Watchdog / Automation / Stubs
+------+-------+----------------+----------------+-----------------+
| :nightdog    | :tasker        | :starter       | :shell / :stub  |
| Watchdog     | Tasker/Macro   | Native/Java    | rish & stealth  |
+--------------+----------------+----------------+-----------------+
```

## 2. Privilege & Execution Paths

1. **Shizuku Binder (`moe.shizuku.server.IShizukuService`):** Primary unprivileged-to-shell bridge via `ShizukuShell.kt` (`runShellResult`, `runShellCommand`, `newShellProcess`) with a 15s timeout and `PrivilegedFilesService.kt` (`IPrivilegedFiles`) with a 30s timeout.
2. **Wireless ADB & Pairing (`AdbPairingStateMachine`, `AdbStartStateMachine`, `MultiDeviceShizukuManager`):** Uses mDNS discovery + TLS pairing on Android 11+ (API 30+), or TCP/5555 fallback.
3. **Root (`com.topjohnwu.superuser.Shell`):** Optional root shell fallback for Private DNS, module actions, and companion app management.
4. **Dhizuku (`DhizukuService.kt`):** Device/Profile Owner `DevicePolicyManager` bridge for `enableAdb`, `getAdbPort`, `bindAdbTcp` (ports `1024..65535`), and bounded `runCommand` (15s timeout).

## 3. Navigation & UI Structure

- **`HomeActivity.kt`**: Hosts the 5-tab navigation (`Home`, `Modules`, `Labs`, `System/Comput`, `Settings`) with `ExpressiveFloatingNavigationBar` / `RefreshedNavigationBar`, `UniversalSearchSheet`, `CustomizeNavBarSheet`, and `DetailHost.kt` for sub-screens (`Detail` enum).
- **Theme**: `ShizukuExpressiveTheme` (`ui/theme/Theme.kt`, `ui/compose/`).
