# Side-by-side install patch (OmniShizuku + stock Shizuku)

This documents a patched OmniShizuku build that can be installed **alongside the original stock Shizuku** (`moe.shizuku.privileged.api`) without replacing it.

## Why the patch was needed

The stock OmniShizuku APK declares the same permission and provider authorities as stock Shizuku, so Android refuses to install it when stock Shizuku is already present:

- `INSTALL_FAILED_DUPLICATE_PERMISSION`: `moe.shizuku.manager.permission.MANAGER` (already owned by `moe.shizuku.privileged.api`)
- `INSTALL_FAILED_CONFLICTING_PROVIDER`: `moe.shizuku.privileged.api.shizuku` (already used by `moe.shizuku.privileged.api`)
- `moe.shizuku.privileged.api.connector` (same conflict)

## What changed

Binary same-length string replacements (to keep AXML/DEX offsets valid), then re-signed with a debug key:

| Original | Patched | Where |
|---|---|---|
| `moe.shizuku.manager.permission.MANAGER` (38) | `moe.shizuku.manager.permission.MANAG12` (38) | `AndroidManifest.xml` (UTF-16LE) + `classes2.dex` (ASCII/MUTF-8) |
| `moe.shizuku.privileged.api.shizuku` (34) | `com.krishna.omnishizuku.api_provdr` (34) | `AndroidManifest.xml` (UTF-16LE) provider authority |
| `moe.shizuku.privileged.api.connector` (36) | `com.krishna.omnishizuku.api_connectr` (36) | `AndroidManifest.xml` (UTF-16LE) provider authority |

Important patch details:
- The permission replacement must keep DEX `string_ids` sort order (the original is in the `moe.shizuku.manager.permission.*` range). A replacement that sorts differently breaks dex verification (`Out-of-order string_ids`).
- After editing any `.dex`, recompute the DEX SHA-1 signature (header offset 12, 20 bytes, over bytes 32..end) and Adler32 checksum (header offset 8, over bytes 12..end), or Android rejects the dex (`Bad checksum`).
- Preserve `META-INF/services/*` when repacking (remove only signature files like `MANIFEST.MF`, `*.SF`, `*.RSA/DSA/EC`). Deleting services breaks ServiceLoader-based components (e.g. `kotlinx-coroutines` Main dispatcher).
- Repack with `resources.arsc` stored uncompressed (`zip -n resources.arsc`) and `zipalign -p -f 4`.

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
import os, zlib, hashlib, struct
repls = [
    ('moe.shizuku.manager.permission.MANAGER', 'moe.shizuku.manager.permission.MANAG12'), # keep dex sort order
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
def fix_dex(path):
    b = bytearray(open(path,'rb').read())
    if b[:4] != b'dex\n': return
    b[12:32] = hashlib.sha1(bytes(b[32:])).digest()
    struct.pack_into('<I', b, 8, zlib.adler32(bytes(b[12:])) & 0xffffffff)
    open(path,'wb').write(b)
for root,dirs,files in os.walk('unpacked'):
    for fn in files:
        if fn.endswith('.dex'): fix_dex(os.path.join(root,fn))
PY
# keep META-INF/services, drop signatures
mkdir -p /tmp/meta_keep
unzip -q orig.apk "META-INF/services/*" -d /tmp/meta_keep || true
rm -rf unpacked/META-INF
mkdir -p unpacked/META-INF
cp -r /tmp/meta_keep/META-INF/services unpacked/META-INF/ 2>/dev/null || true
rm -rf /tmp/meta_keep
(cd unpacked && zip -q -r ../unsigned.apk . -n resources.arsc)
zipalign -p -f 4 unsigned.apk aligned.apk
apksigner sign --ks "$KS" --ks-pass pass:android --key-pass pass:android --out "$OUT" aligned.apk
echo "patched: $OUT"
```
