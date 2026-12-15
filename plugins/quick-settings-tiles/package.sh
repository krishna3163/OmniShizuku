#!/usr/bin/env sh
set -eu

ROOT=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
OUT=${1:-"$ROOT/../dist/omni-quick-settings-tiles-0.2.0.zip"}

command -v zip >/dev/null 2>&1 || {
  echo "Error: zip is required to package this module." >&2
  exit 1
}
command -v unzip >/dev/null 2>&1 || {
  echo "Error: unzip is required to verify the generated archive." >&2
  exit 1
}

mkdir -p "$(dirname -- "$OUT")"
TMP="${OUT}.tmp.$$"
trap 'rm -f "$TMP"' EXIT HUP INT TERM
(
  cd "$ROOT"
  zip -qr "$TMP" module.prop action.sh webui
)
unzip -t "$TMP"
mv -f "$TMP" "$OUT"
trap - EXIT HUP INT TERM
echo "Created: $OUT"
