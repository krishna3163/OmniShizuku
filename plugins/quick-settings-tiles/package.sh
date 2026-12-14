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
rm -f "$OUT"
(
  cd "$ROOT"
  zip -qr "$OUT" module.prop action.sh webui
)
unzip -t "$OUT"
echo "Created: $OUT"
