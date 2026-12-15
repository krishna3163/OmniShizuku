# Module Catalog

| Gradle Module | Directory | Purpose | Key Classes | Tests |
| --- | --- | --- | --- | --- |
| `:manager` | `manager/` | Main Android application, Compose UI, privilege managers, plugin stores, diagnostics | `HomeActivity`, `DetailHost`, `AdbModuleManager`, `ModuleWebViewActivity`, `ModuleJsBridge`, `ShizukuShell`, `BackupRestoreUtil`, `LogRedactor`, `DeviceCompatibilityHelper` | 57 unit test files, 6 `androidTest` files |
| `:common` | `common/` | Shared OS and environment utilities | `EnvironmentUtils`, `OsUtils` | `EnvironmentUtilsTest`, `OsUtilsTest` |
| `:database` | `database/` | Room persistence for activity logs and app context | `ActivityLogDao`, `AppContextManager` | `ActivityLogDaoTest`, `AppContextManagerTest` |
| `:server` | `server/` | Shizuku privileged server process & configuration | `ShizukuConfigManager` | `ShizukuConfigManagerTest` |
| `:starter` | `starter/` | Native/Java server starter binary | `Starter` | Verified via `:starter:assembleDebug` |
| `:shell` | `shell/` | `rish` terminal wrapper | `Shell` | Verified via `:shell:assembleDebug` |
| `:stub` | `stub/` | Stealth / stub APK generator support | `Stub` | Verified via `:stub:assembleDebug` |
| `:nightdog` | `nightdog/` | Background service watchdog & recovery | `NightDogCoordinator` | `NightDogCoordinatorTest` |
| `:tasker` | `tasker/` | Tasker & MacroDroid plugin contract | `PluginContract` | `PluginContractTest` |
| `:app-process` | `app-process/` | Native `app_process` launcher helper | Java/JNI sources | Compiled with NDK `29.0.14206865` |
| `:api` (submodule) | `api/` | Upstream `RikkaApps/Shizuku-API` (`:aidl`, `:rish`, `:shared`, `:api`, `:provider`, `:server-shared`) | `Shizuku`, `ShizukuProvider` | `porsh` & `sdk-extras` tests |
