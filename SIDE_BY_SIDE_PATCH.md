# Side-by-side install patch (OmniShizuku + stock Shizuku)

This fork/documents a patched OmniShizuku build that can be installed **alongside the original stock Shizuku** (`moe.shizuku.privileged.api`) without replacing it.

## Why the patch was needed

The stock OmniShizuku APK declares the same permission and provider authorities as stock Shizuku, so Android refuses to install it when stock Shizuku is already present:

- `INSTALL_FAILED_DUPLICATE_PERMISSION`: `moe.shizuku.manager.permission.MANAGER` (already owned by `moe.shizuku.privileged.api`)
- `INSTALL_FAILED_CONFLICTING_PROVIDER`: `moe.shizuku.privileged.api.shizuku` (already used by `moe.shizuku.privileged.api`)
- `moe.shizuku.privileged.api.connector` (same conflict)

## What changed

Binary same-length string replacements (to keep AXML/DEX offsets valid), then re-signed with a debug key:

| Original | Patched | Where |
|---|---|---|
| `moe.shizuku.manager.permission.MANAGER` (38) | `com.krishna.omnishizuku.perm.MANAGER12` (38) | `AndroidManifest.xml` (UTF-16LE) + `classes2.dex` (ASCII) |
| `moe.shizuku.privileged.api.shizuku` (34) | `com.krishna.omnishizuku.api_provdr` (34) | `AndroidManifest.xml` (UTF-16LE) provider authority |
| `moe.shizuku.privileged.api.connector` (36) | `com.krishna.omnishizuku.api_connectr` (36) | `AndroidManifest.xml` (UTF-16LE) provider authority |

Other `moe.shizuku.privileged.api.*` intent action strings were left unchanged (they do not block install).

## Notes

- The patched APK is **re-signed** with a local debug key, so official OmniShizuku releases will not install over this build as an update (repeat the patch+re-sign for future updates).
- Package name remains `com.krishna.omnishizuku` (does not replace stock Shizuku).
- Built/patched from: `krishna3163/OmniShizuku` latest release `v3.0.0-main.894` (arm64-v8a), original APK SHA-256 `2f9c902c051f755374ad921b641a43de978376858470ec73f2e022f22004729c`.

## Reproduce (patch script)

```bash
#!/usr/bin/env bash
set -euo pipefail
# Usage: ./patch-side-by-side.sh input.apk output.apk debug.keystore
IN="$1"; OUT="$2"; KS="$3"
WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT
cp "$IN" "$WORK/orig.apk"
cd "$WORK"
unzip -q orig.apk -d unpacked
python3 - <<'PY'
import os
repls = [
    ('moe.shizuku.manager.permission.MANAGER', 'com.krishna.omnishizuku.perm.MANAGER12'),
    ('moe.shizuku.privileged.api.connector',   'com.krishna.omnishizuku.api_connectr'),
    ('moe.shizuku.privileged.api.shizuku',     'com.krishna.omnishizuku.api_provdr'),
]
for root,dirs,files in os.walk('unpacked'):
    for fn in files:
        p=os.path.join(root,fn)
        b=open(p,'rb').read(); changed=False
        for old,new in repls:
            assert len(old)==len(new)
            for enc in ('ascii','utf-16-le'):
                o,n=old.encode(enc),new.encode(enc)
                if o in b: b=b.replace(o,n); changed=True
        if changed: open(p,'wb').write(b)
PY
rm -rf unpacked/META-INF
(cd unpacked && zip -q -r ../unsigned.apk . -n resources.arsc)
zipalign -p -f 4 unsigned.apk aligned.apk
apksigner sign --ks "$KS" --ks-pass pass:android --key-pass pass:android --out "$OUT" aligned.apk
echo "patched: $OUT"
```
