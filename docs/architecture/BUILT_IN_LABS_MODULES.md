# Built-in Labs Modules: Privacy, Architecture & License Plan

**Status:** Architecture foundation; implementation must be delivered incrementally and verified before any catalog entry is advertised as built-in.

## Product goal

Labs features should run as first-party Android library modules inside the single OmniShizuku installation. Installing or enabling a first-party Labs feature must never install a second APK.

The six target entries are:

| Labs entry | Current repository state | Target |
|---|---|---|
| ShizuCallRecorder | External upstream APK reference | Port/adapt GPL-3.0 source as a host library module, subject to call-recording API and device compatibility review |
| Universal Debloater | Existing :plugin-debloater Android application module | Convert UI/logic into a library feature and route through the host |
| Dolphy Hardware Lab | Existing :dolphy Android library module | Keep as a library; remove duplicate app/provider ownership and integrate through host navigation |
| SystemUI Tuner | ADB ZIP/WebUI module | Port safe settings into a built-in feature using typed host operations; do not execute downloaded shell scripts |
| EnforceDoze | Existing :plugin-enforcedoze Android application module | Convert screens/services/receivers into host-owned components and lifecycle |
| ShizuTools Suite | Existing :plugin-shizutools Android application module | Convert feature screens/services into host-owned library code |

A source repository may remain separate as an upstream reference or contribution target. Runtime packaging is what changes: first-party features are compiled into OmniShizuku, not installed from the Labs catalog as APKs.

## Security model: one host, explicit capabilities

Shizuku is a privileged-operation bridge. It is not a permission manager or a sandbox. Android runtime permissions are granted to the OmniShizuku package after the merged manifest is installed. A library cannot obtain a separate Android permission identity merely by being a Gradle module.

Therefore, centralise feature access through a host-owned capability broker:

1. Every built-in module declares the exact capabilities it needs in a reviewed descriptor.
2. The user enables a feature explicitly. Sensitive capabilities are requested only when the user invokes the feature that needs them.
3. The broker checks both Android permission state and the user's per-module capability grants before every sensitive operation.
4. Shizuku operations go through typed, allow-listed host APIs. Modules must not receive an unrestricted shell executor or raw Binder handle by default.
5. Revoking a module grant blocks future broker calls immediately. The UI must explain when an Android-level permission must also be revoked in system settings.
6. Each module gets a separate app-private data namespace. Modules must not read another module's private data through shared helper APIs.
7. A local audit trail records module ID, capability, operation category, timestamp and outcome. Do not log call audio, contact data, file contents, tokens or other sensitive payloads.
8. Disabled modules must not register background work, receivers, services or scheduled jobs. Host-owned lifecycle code must stop and clean up module work on disable.
9. Dangerous operations (package uninstall/disable, persistent Doze changes, audio capture, NFC/Bluetooth actions, shell writes) require a clear confirmation describing the exact effect.

### Important Android limitation

Because bundled modules share the OmniShizuku package UID and manifest, Android does not provide a separate OS permission grant per module. The broker is a strong application-level control and audit boundary, not a kernel-enforced sandbox against malicious code already bundled into the same app. Treat every imported source file and dependency as trusted application code only after review. Do not dynamically load unreviewed DEX/JAR code from Labs.

## Proposed module contract

Implement this contract in the host before migrating feature screens:

- Stable module ID and display metadata.
- Declared capability set and human-readable purpose for each capability.
- Host-owned navigation entry / Compose destination.
- Explicit onEnable, onDisable, and onDestroy lifecycle.
- Host-injected repositories and narrow operation interfaces.
- Per-module settings/data namespace.
- Tests proving denied/revoked capabilities block the operation.
- No module-owned launcher activity, Shizuku provider, application class, exported receiver or independent permission prompt.

The module descriptor is metadata, not a security token. The broker must verify grants at the point of use; hiding a button is not authorization.

## Migration sequence

### Phase 1 — host security foundation

- Add the module contract, capability broker, grant store and audit repository under the manager/host.
- Add unit tests for no grant, grant, revocation, stale grant, disabled module and Shizuku unavailable states.
- Inventory the merged manifest and remove permissions that are not required by an enabled first-party feature.
- Add a privacy screen showing each module's requested capabilities, current grants and recent operations.

### Phase 2 — migrate existing first-party modules

- Dolphy is already a Gradle library module, but its manifest currently declares broad permissions and app-owned components. Remove duplicate Shizuku provider ownership and move navigation/lifecycle to the host.
- Convert Debloater, EnforceDoze and ShizuTools from com.android.application to com.android.library only after their activities, services, receivers, resources, manifest entries and application-ID assumptions are migrated.
- Extract reusable feature UI into host destinations. Replace plugin APK discovery/installation with built-in module registration.
- Preserve optional services and Quick Settings tiles only when the host manifest and lifecycle own them and the user enables them.

### Phase 3 — upstream source ports

- ShizuCallRecorder: review current upstream source, Android call-recording restrictions, supported devices, audio capture indicators, storage handling and every dependency before porting. Do not promise universal call recording.
- SystemUI Tuner: replace ZIP-installed scripts with typed broker operations. Retain only supported, reversible settings. No arbitrary script execution.
- Keep the upstream source URL, exact commit/tag, license, copyright holders and modification notes for every imported component.

### Phase 4 — catalog and release

- Add a distinct BUILT_IN_MODULE kind only after a feature is actually registered and shipped in the host.
- Built-in entries use Enable / Open / Disable / Update-with-app actions. They never expose APK download/install actions.
- Community Companion APK and third-party ADB ZIP types remain separate and clearly labelled.
- Add release CI checks for module registration, manifest permission inventory, license notices, source availability, dependency licenses, unit tests and APK install/build.

## License and provenance policy

The current OmniShizuku repository declares GPL-3.0 and already has a root NOTICE with upstream attributions. The existing notice records ShizuTools, UAD-NG, EnforceDoze and Dolphy-App as GPL-3.0 sources. ShizuCallRecorder's upstream repository also declares GPL-3.0. Confirm each exact upstream revision and its license files again at the time of import.

For every imported source or asset:

- Preserve original copyright and author headers.
- Include the exact applicable license text and required NOTICE/attribution material.
- Mark modified files prominently and describe the nature/date of changes.
- Record upstream repository URL, immutable commit SHA or release tag, imported paths and local modifications in a provenance manifest.
- Keep asset/data licenses separate where they differ from the source-code license (for example CC0, CC BY-SA or ODbL datasets).
- Review all transitive dependencies and generated/bundled assets; a repository's top-level license does not automatically cover every asset or dependency.
- Provide the corresponding source and build/install scripts for distributed GPL-covered binaries, and keep the combined distribution compliant with GPL-3.0.
- Do not relicense third-party code as solely authored by OmniShizuku. Keep each upstream author's attribution.
- Run automated license scanning, but require human review for ambiguous, missing or conflicting licenses. Never import code with unknown or incompatible licensing until resolved.

GPL compliance reduces copyright risk but cannot guarantee that a repository or release can never receive a takedown, DMCA notice or platform moderation action. The defensible approach is accurate provenance, license compliance, preserved source, prompt handling of claims and no false authorship claims. This document is an engineering checklist, not legal advice.

## Current implementation blockers (verified in the repository)

- PluginKind currently contains only COMPANION_APK and ADB_MODULE; the catalog cannot yet represent a built-in feature.
- plugin-debloater, plugin-enforcedoze and plugin-shizutools are currently Android application modules with their own application IDs and launcher activities.
- dolphy is already an Android library module, but its manifest still declares many permissions and a Shizuku provider/activity that need host ownership review.
- ShizuCallRecorder is currently referenced as an external package/repository, not included as a host library.
- SystemUI Tuner is currently distributed as an ADB module ZIP.
- The Labs Store and plugin manager still contain APK install/discovery paths. Changing catalog strings alone would not make these features built-in.

## Definition of done

- A clean install of OmniShizuku can open all six built-in features without installing any companion APK or downloading an executable plugin.
- Each feature is registered in the host and has a dedicated settings/details screen.
- No feature can use a sensitive host capability without a current broker grant and any required Android permission.
- Revocation and disable stop subsequent operations and background work.
- The merged manifest has a reviewed, documented permission inventory.
- No unreviewed remote code or shell script is executed.
- License/provenance checks pass and all required source/notice material ships with the release.
- Debug and release builds, unit tests, lint and relevant UI/device tests pass.
