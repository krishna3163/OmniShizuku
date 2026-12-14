# OmniShizuku Quick Settings Tiles

Version: 0.2.0

An offline-first ADB Module ZIP WebUI containing five confirmed quick controls and 81 on-demand device checks. It uses the **actual OmniShizuku ADB Module WebUI bridge**, not a mock bridge.

## Important scope

This ADB Module provides an interactive Quick Settings-style dashboard inside OmniShizuku. It does **not** register native Android notification-shade Quick Settings tiles. Android's native tiles require an installed APK component declaring `android.service.quicksettings.TileService`; an ADB Module ZIP cannot add that component to the Android package manager.

## Package layout

```
module.prop
action.sh
webui/
  index.html
  style.css
  tiles.js
  app.js
```

## Build the installable ZIP\n\nFrom the repository root, run:\n\n```sh\nsh plugins/quick-settings-tiles/package.sh\n```\n\nThe script creates `plugins/quick-settings-tiles/dist/omni-quick-settings-tiles-0.2.0.zip` and verifies the archive with `unzip -t`. The archive root contains `module.prop`, `action.sh`, and `webui/`.\n\n## Install and launch

1. Package the contents of this directory into a ZIP with `module.prop` at the ZIP root.
2. In OmniShizuku, open **Modules → Install Local ZIP** and install the package.
3. Enable the module.
4. Open the module's **WebUI** from its module card. Do not open `index.html` directly in Chrome or a file manager.
5. In module access settings, select **Full access**, or **Custom** with **WebUI shell bridge** enabled. Safe mode blocks shell execution.
6. If ReCommand is enabled, approve each command when prompted.

## Quick controls

The WebUI exposes five user-confirmed controls: Wi-Fi, mobile data, airplane mode, auto-rotate, and dark theme. Each control reads its current setting first, asks for confirmation, and then sends a fixed command through the OmniShizuku bridge. OEM/Android policy may reject an operation; the UI reports the command result and does not claim success when the bridge returns an error.

## Bridge contract

The WebUI uses only the host-provided APIs documented by OmniShizuku:

- `window.Shizuku.getModuleInfo()`
- `window.Shizuku.exec(command)`

The module declares `usesShellBridge=true`. The page checks bridge availability and shows a clear host/policy message instead of pretending checks ran.

## Safety

- 81 diagnostic checks are initiated only after the user taps **Run check** or **Run all checks**. The five quick controls change settings only after an explicit confirmation.
- Commands are static, bundled, read-only diagnostic commands; search input is never interpolated into shell commands.
- Diagnostic checks are read-only. The five confirmed quick controls intentionally change only their corresponding settings. No network requests, remote assets, downloads, or background service are used.
- Some Android properties/services vary by OEM or Android version; unsupported commands may return empty output or an error.
- Review the command list in `webui/tiles.js` before installing.

## Compatibility

Requires an OmniShizuku build that implements the documented ADB Module WebUI bridge. Shell execution also depends on the module being enabled and the user's access policy. The module does not bypass Android permissions or OEM restrictions.
