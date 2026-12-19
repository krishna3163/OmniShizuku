#!/usr/bin/env bash
set -euo pipefail

# Patch an OmniShizuku APK so it can be installed side by side with stock
# Shizuku (moe.shizuku.privileged.api) without uninstalling stock Shizuku.
#
# Usage:
#   bash scripts/patch_side_by_side.sh <input.apk> <output.apk> <keystore.jks>
#
# Optional environment variables:
#   KS_PASS    Keystore password (default: env:KS_PASS or prompted by apksigner;
#              falls back to "pass:android" only when KS_PASS is explicitly set
#              or when using a standard debug keystore? No - fail clearly if missing)
#   KEY_PASS   Key password (defaults to KS_PASS when omitted)
#   KEY_ALIAS  Key alias inside the keystore (optional)

usage() {
  echo "Usage: $0 <input.apk> <output.apk> <keystore.jks>" >&2
  echo "Set KS_PASS (and optionally KEY_PASS, KEY_ALIAS) in the environment for non-interactive signing." >&2
  exit 2
}

if [[ $# -ne 3 ]]; then
  usage
fi

# Verify required tools exist before doing any work.
for tool in python3 unzip zip zipalign apksigner; do
  if ! command -v "$tool" >/dev/null 2>&1; then
    echo "Error: required tool '$tool' not found in PATH." >&2
    exit 1
  fi
done

resolve_abs_path() {
  python3 -c 'import os, sys; print(os.path.realpath(os.path.abspath(sys.argv[1])))' "$1"
}

IN_ABS="$(resolve_abs_path "$1")"
OUT_ABS="$(resolve_abs_path "$2")"
KS_ABS="$(resolve_abs_path "$3")"

if [[ ! -f "$IN_ABS" ]]; then
  echo "Error: input APK not found: $IN_ABS" >&2
  exit 1
fi

if [[ ! -f "$KS_ABS" ]]; then
  echo "Error: keystore not found: $KS_ABS" >&2
  exit 1
fi

if [[ "$OUT_ABS" == "$IN_ABS" ]]; then
  echo "Error: output path must differ from input APK path ($IN_ABS)." >&2
  exit 1
fi

if [[ "$OUT_ABS" == "$KS_ABS" ]]; then
  echo "Error: output path must differ from keystore path ($KS_ABS)." >&2
  exit 1
fi

OUT_DIR="$(dirname "$OUT_ABS")"
mkdir -p "$OUT_DIR"

WORK="$(mktemp -d)"
cleanup() {
  rm -rf "$WORK"
}
trap cleanup EXIT

cp "$IN_ABS" "$WORK/orig.apk"
unzip -q "$WORK/orig.apk" -d "$WORK/unpacked"

python3 - "$WORK/unpacked" <<'PY'
import hashlib
import os
import struct
import sys
import zlib

unpacked_dir = sys.argv[1]

repls = [
    # Keep same byte length and preserve DEX string_ids sort order.
    ("moe.shizuku.manager.permission.MANAGER", "moe.shizuku.manager.permission.MANAG12"),
    ("moe.shizuku.privileged.api.connector", "com.krishna.omnishizuku.api_connectr"),
    ("moe.shizuku.privileged.api.shizuku", "com.krishna.omnishizuku.api_provdr"),
]

for old, new in repls:
    if len(old) != len(new):
        raise SystemExit(f"Replacement length mismatch: {old!r} ({len(old)}) != {new!r} ({len(new)})")

replaced_counts = {old: 0 for old, _ in repls}

for root, _, files in os.walk(unpacked_dir):
    for fn in files:
        path = os.path.join(root, fn)
        with open(path, "rb") as f:
            data = f.read()
        changed = False
        for old, new in repls:
            for enc in ("ascii", "utf-16-le"):
                o = old.encode(enc)
                n = new.encode(enc)
                count = data.count(o)
                if count:
                    data = data.replace(o, n)
                    replaced_counts[old] += count
                    changed = True
        if changed:
            with open(path, "wb") as f:
                f.write(data)

def fix_dex(path: str) -> None:
    with open(path, "rb") as f:
        buf = bytearray(f.read())
    if buf[:4] != b"dex\n":
        return
    buf[12:32] = hashlib.sha1(bytes(buf[32:])).digest()
    struct.pack_into("<I", buf, 8, zlib.adler32(bytes(buf[12:])) & 0xFFFFFFFF)
    with open(path, "wb") as f:
        f.write(buf)

for root, _, files in os.walk(unpacked_dir):
    for fn in files:
        if fn.endswith(".dex"):
            fix_dex(os.path.join(root, fn))

# Remove only APK signature metadata inside META-INF while preserving
# META-INF/services/* and any other unrelated metadata entries.
meta_inf = os.path.join(unpacked_dir, "META-INF")
sig_suffixes = (".sf", ".rsa", ".dsa", ".ec")
if os.path.isdir(meta_inf):
    for entry in os.listdir(meta_inf):
        full = os.path.join(meta_inf, entry)
        lower = entry.lower()
        if os.path.isfile(full) and (lower == "manifest.mf" or lower.endswith(sig_suffixes)):
            os.remove(full)

print("Replacement counts:")
for old, count in replaced_counts.items():
    print(f"  {old}: {count}")
PY

(cd "$WORK/unpacked" && zip -q -r "$WORK/unsigned.apk" . -n resources.arsc)
zipalign -p -f 4 "$WORK/unsigned.apk" "$WORK/aligned.apk"

SIGN_ARGS=(sign --ks "$KS_ABS" --out "$OUT_ABS")
if [[ -n "${KS_PASS:-}" ]]; then
  SIGN_ARGS+=(--ks-pass "pass:${KS_PASS}")
fi
if [[ -n "${KEY_PASS:-}" ]]; then
  SIGN_ARGS+=(--key-pass "pass:${KEY_PASS}")
elif [[ -n "${KS_PASS:-}" ]]; then
  SIGN_ARGS+=(--key-pass "pass:${KS_PASS}")
fi
if [[ -n "${KEY_ALIAS:-}" ]]; then
  SIGN_ARGS+=(--ks-key-alias "$KEY_ALIAS")
fi

apksigner "${SIGN_ARGS[@]}" "$WORK/aligned.apk"
apksigner verify "$OUT_ABS"

echo "Patched and verified APK written to: $OUT_ABS"
