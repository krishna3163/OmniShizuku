# OmniShizuku Labs Plugin Architecture

OmniShizuku supports modular, install-and-uninstall Labs features without bundling external or differently licensed third-party source code inside the main repository.

## Supported Plugin Formats

1. **Standalone Plugin APKs (`PluginKind.COMPANION_APK`)**
   - Full Android apps with their own UI, permissions, services, and licenses (for example, `you-apps/WallYou` or `kitsumed/ShizuCallRecorder`).
   - OmniShizuku discovers installed plugin APKs automatically when they declare `OmniPluginContract.ACTION_LAB_PLUGIN`, or tracks unmodified third-party apps via curated/user-added package adapters (`LabPluginStore`).
   - Installing uses Shizuku/root `AppInstall` when available, or falls back to Android's `PackageInstaller` session (`AppUpdateInstaller`) / GitHub release browser fallback.
   - Uninstalling uses `PackageTools.uninstallForUser` (when privileged shell is active) or Android's uninstall confirmation dialog (`ApkUtils.uninstallPackage`).

2. **ADB Module ZIPs (`PluginKind.ADB_MODULE`)**
   - Lightweight shell, `service.sh`, `action.sh`, and `webroot/index.html` modules installed into `files/adb_modules/` via `AdbModuleManager`.
   - Managed directly inside both **Modules** and **Labs -> Plugins** (launches `ModuleWebViewActivity` or runs `action.sh`, and deletes cleanly on uninstall).

3. **Manageable Built-in Labs (`BuiltInLabVisibilityStore`)**
   - Built-in Labs features can be hidden/removed from Labs individually (long-press any feature or toggle inside **Plugin Hub -> Built-in**) and restored anytime.

## Open Plugin APK Contract (`OmniPluginContract`)

External Android apps can auto-register in OmniShizuku Labs by exporting an `Activity` with the following intent filter and metadata:

```xml
<activity
    android:name=".PluginEntryActivity"
    android:exported="true">
    <intent-filter>
        <action android:name="moe.shizuku.plugin.ACTION_LAB_PLUGIN" />
        <category android:name="android.intent.category.DEFAULT" />
    </intent-filter>

    <meta-data
        android:name="moe.shizuku.plugin.id"
        android:value="com.example.myplugin" />
    <meta-data
        android:name="moe.shizuku.plugin.name"
        android:value="My Tool" />
    <meta-data
        android:name="moe.shizuku.plugin.description"
        android:value="Short summary shown in OmniShizuku Labs" />
    <meta-data
        android:name="moe.shizuku.plugin.category"
        android:value="Utilities" />
    <meta-data
        android:name="moe.shizuku.plugin.requires_shizuku"
        android:value="true" />
</activity>
```

When launched from OmniShizuku, the caller passes:
- `moe.shizuku.plugin.extra.CALLER_PACKAGE` (`String`)
- `moe.shizuku.plugin.extra.SHIZUKU_READY` (`Boolean`)

## Core Implementation Files

- `manager/src/main/java/moe/shizuku/manager/feature/plugin/OmniPluginContract.kt`
- `manager/src/main/java/moe/shizuku/manager/feature/plugin/LabPlugin.kt`
- `manager/src/main/java/moe/shizuku/manager/feature/plugin/LabPluginStore.kt`
- `manager/src/main/java/moe/shizuku/manager/feature/plugin/BuiltInLabVisibilityStore.kt`
- `manager/src/main/java/moe/shizuku/manager/feature/plugin/LabPluginManager.kt`
- `manager/src/main/java/moe/shizuku/manager/ui/screen/LabsPluginHubDialog.kt`
- `manager/src/main/java/moe/shizuku/manager/ui/screen/LabsScreen.kt`
