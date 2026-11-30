# DFRoot compatibility audit

## Result

DFRoot compatibility is **not certified** for any kernel or device family by the
checked-in project. The current source provides only a small runtime preflight;
it does not contain a maintained, independently verified kernel compatibility
matrix. Do not interpret the feature listing or an Android-version check as a
hardware support claim.

## Evidence from this checkout

- The manager checks for the native `libdfroot.so`, the selected SU-manager
  package and Android 9+ before entering the native path.
- The native build is conditional on packaged kernel-module artifacts. A
  source checkout without those artifacts can build the rest of the app, but
  cannot demonstrate a working DFRoot path.
- The runtime does not establish a validated device/vendor/kernel allowlist,
  nor does the repository contain device test evidence covering Android 17.
- Presence of an expected node or native library is not proof that the device's
  kernel, ABI, SELinux policy, vendor changes, or SU manager are compatible.

## Safe support statement

Treat DFRoot as an experimental, user-initiated integration. Report only
preflight facts read from the current device; do not promise compatibility based
solely on Android release, kernel version string, manufacturer, or model.
Missing native artifacts and unverified environments must remain unsupported
and fail closed. Device-family claims require reproducible tests on the exact
kernel builds and ABI variants before a compatibility entry is added.
