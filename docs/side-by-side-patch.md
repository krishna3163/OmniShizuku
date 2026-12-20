# Side-by-side install patch (OmniShizuku + stock Shizuku)

This guide and helper script (`scripts/patch_side_by_side.sh`) let you produce a locally re-signed OmniShizuku APK that installs **alongside stock Shizuku** (`moe.shizuku.privileged.api`) without uninstalling stock Shizuku.

> **Status:** Community workaround / local repacking guide. For official builds, follow releases on `krishna3163/OmniShizuku`.
>
> **Looking to replace stock Shizuku for apps that hardcode `moe.shizuku.privileged.api` (such as Hex Installer)?** Use the built-in `-PshizukuCompat=true` Gradle build option instead — see [Shizuku-Compatible Build (`-PshizukuCompat=true`)](../README.md#shizuku-compatible-build--pshizukucompattrue). This side-by-side patch is only for keeping default OmniShizuku (`com.krishna.omnishizuku`) installed *alongside* stock Shizuku.

## Why conflicts happen

Stock OmniShizuku shares a permission name and content-provider authorities with stock Shizuku, so Android rejects installing both apps at the same time:

- `INSTALL_FAILED_DUPLICATE_PERMISSION`: `moe.shizuku.manager.permission.MANAGER` (owned by `moe.shizuku.privileged.api`)
- `INSTALL_FAILED_CONFLICTING_PROVIDER`: `moe.shizuku.privileged.api.shizuku`
- `INSTALL_FAILED_CONFLICTING_PROVIDER`: `moe.shizuku.privileged.api.connector`

## What `scripts/patch_side_by_side.sh` changes

The script performs same-length binary string replacements so AXML and DEX offsets remain valid:

| Original | Patched | Length | Where |
| --- | --- | --- | --- |
| `moe.shizuku.manager.permission.MANAGER` | `moe.shizuku.manager.permission.MANAG12` | 38 | `AndroidManifest.xml` (UTF-16LE) + DEX (ASCII/MUTF-8) |
| `moe.shizuku.privileged.api.shizuku` | `com.krishna.omnishizuku.api_provdr` | 34 | `AndroidManifest.xml` (UTF-16LE) |
| `moe.shizuku.privileged.api.connector` | `com.krishna.omnishizuku.api_connectr` | 36 | `AndroidManifest.xml` (UTF-16LE) |

Key implementation safeguards:

1. **Absolute paths & safety checks:** Resolves input APK, output APK, and keystore paths before touching the temp directory, fails clearly when required tools or files are missing, and refuses to overwrite the input APK or keystore.
2. **Private temp workspace:** Uses a unique `mktemp -d` directory with an `EXIT` trap instead of any shared `/tmp` path.
3. **Preserve non-signature `META-INF` entries:** Deletes only top-level `META-INF/MANIFEST.MF` and `*.SF`, `*.RSA`, `*.DSA`, `*.EC` files while keeping `META-INF/services/*` (required by `ServiceLoader` components such as `kotlinx-coroutines`) and all other metadata.
4. **DEX integrity:** Preserves `string_ids` sort order and recomputes each modified `.dex` file's SHA-1 signature (offset `12`, bytes `32..end`) and Adler-32 checksum (offset `8`, bytes `12..end`).
5. **Repack, align, sign, and verify:** Stores `resources.arsc` uncompressed (`zip -n resources.arsc`), runs `zipalign -p -f 4`, signs via `apksigner`, and verifies the final APK signature with `apksigner verify`.

Other `moe.shizuku.privileged.api.*` intent action strings remain unchanged because they do not block side-by-side installation.

## Usage

Prerequisites: `python3`, `unzip`, `zip`, `zipalign`, and `apksigner` in `PATH`.

```bash
chmod +x scripts/patch_side_by_side.sh

# Non-interactive signing (recommended for local scripts)
KS_PASS="android" bash scripts/patch_side_by_side.sh \
  path/to/OmniShizuku.apk \
  path/to/OmniShizuku-side-by-side.apk \
  path/to/debug.keystore
```

You can also pass `KEY_PASS` and `KEY_ALIAS` if your keystore uses a separate key password or custom alias. If `KS_PASS` is omitted, `apksigner` will prompt interactively.

## Signing & update compatibility notes

- **Different signing key:** The patched APK is signed with your local keystore, **not** the official OmniShizuku release key.
- **No in-place official updates:** Official OmniShizuku releases cannot install directly over this patched build (and this patched build cannot install directly over an official OmniShizuku build).
- **Updating later:** To update the patched build while keeping app data, repeat the patch + re-sign step using the **same** local keystore.
- **Switching back to official builds:** You must uninstall the patched build before installing an official release APK (which clears app data unless you back it up first).
- **Package name unchanged:** The package ID remains `com.krishna.omnishizuku`, so it installs beside `moe.shizuku.privileged.api`.
