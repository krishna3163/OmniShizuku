#!/usr/bin/env bash
set -euo pipefail

# Vendors cameleonnbss/dolphy-enhanced directly into :dolphy as an embedded Android library
# inside OmniShizuku (no separate APK or launcher icon), preserving GPL-3.0 notices and
# OmniShizuku-owned integration files.
#
# Usage:
#   bash scripts/sync_dolphy_enhanced.sh [dolphy_ref]
#   (or chmod +x scripts/sync_dolphy_enhanced.sh && ./scripts/sync_dolphy_enhanced.sh [dolphy_ref])
# Example:
#   bash scripts/sync_dolphy_enhanced.sh main

REPO_ROOT="$(git rev-parse --show-toplevel)"
cd "$REPO_ROOT"

DOLPHY_REF="${1:-main}"
BRANCH="$(git rev-parse --abbrev-ref HEAD)"
if [[ "$BRANCH" == "dev" || "$BRANCH" == "main" ]]; then
  echo "ERROR: Refusing to modify '$BRANCH' directly. Switch to a feature branch first." >&2
  exit 1
fi

TMP_DIR="$(mktemp -d)"
cleanup() { rm -rf "$TMP_DIR"; }
trap cleanup EXIT

# Preserve OmniShizuku-owned integration files before replacing dolphy/
PRESERVE_DIR="$TMP_DIR/preserve"
mkdir -p "$PRESERVE_DIR"
PRESERVED_FILES=(
  "dolphy/build.gradle.kts"
  "dolphy/proguard-rules.pro"
  "dolphy/src/main/java/com/droid/dolphy/DolphyHostInit.kt"
  "dolphy/src/main/java/com/droid/dolphy/DolphyFileProvider.kt"
)
for rel in "${PRESERVED_FILES[@]}"; do
  if [[ -f "$rel" ]]; then
    mkdir -p "$PRESERVE_DIR/$(dirname "$rel")"
    cp -a "$rel" "$PRESERVE_DIR/$rel"
  fi
done

echo "Cloning cameleonnbss/dolphy-enhanced ($DOLPHY_REF)..."
git clone --depth 1 --branch "$DOLPHY_REF" https://github.com/cameleonnbss/dolphy-enhanced.git "$TMP_DIR/dolphy-enhanced"
DOLPHY_SHA="$(git -C "$TMP_DIR/dolphy-enhanced" rev-parse HEAD)"
DOLPHY_DATE="$(git -C "$TMP_DIR/dolphy-enhanced" show -s --format=%cs HEAD)"
echo "Upstream commit: $DOLPHY_SHA ($DOLPHY_DATE)"

# Stage the replacement tree in TMP_DIR so interruptions leave fewer partial writes
STAGE_DIR="$TMP_DIR/stage/dolphy"
mkdir -p "$STAGE_DIR" licenses
cp -a "$TMP_DIR/dolphy-enhanced/app/." "$STAGE_DIR/"
rm -rf "$STAGE_DIR/build"

# Restore OmniShizuku-owned integration files into the staged tree
for rel in "${PRESERVED_FILES[@]}"; do
  if [[ -f "$PRESERVE_DIR/$rel" ]]; then
    mkdir -p "$STAGE_DIR/${rel#dolphy/}"
    rmdir "$STAGE_DIR/${rel#dolphy/}" 2>/dev/null || true
    mkdir -p "$(dirname "$STAGE_DIR/${rel#dolphy/}")"
    cp -a "$PRESERVE_DIR/$rel" "$STAGE_DIR/${rel#dolphy/}"
    echo "Preserved host integration file: $rel"
  fi
done

export DOLPHY_SHA DOLPHY_DATE STAGE_DIR
python3 - << 'PY'
import os, re, pathlib

stage = pathlib.Path(os.environ["STAGE_DIR"])

# 1. Convert build.gradle(.kts) only when no preserved host-compatible build.gradle.kts exists
preserved_kts = stage / "build.gradle.kts"
if not preserved_kts.exists():
    for name in ("build.gradle.kts", "build.gradle"):
        p = stage / name
        if not p.exists():
            continue
        text = p.read_text(encoding="utf-8")
        text = re.sub(r'id\(["\']com\.android\.application["\']\)', 'id("com.android.library")', text)
        text = re.sub(r'alias\(libs\.plugins\.android\.application\)', 'id("com.android.library")', text)
        text = re.sub(r'^\s*applicationId\s*=\s*["\'][^"\']+["\']\s*\n', '', text, flags=re.M)
        text = re.sub(r'^\s*applicationId\s+["\'][^"\']+["\']\s*\n', '', text, flags=re.M)
        text = re.sub(r'^\s*versionCode\s*=?\s*\d+\s*\n', '', text, flags=re.M)
        text = re.sub(r'^\s*versionName\s*=?\s*["\'][^"\']+["\']\s*\n', '', text, flags=re.M)
        # Remove full signingConfig assignment including multiline if/else continuation
        text = re.sub(
            r'^\s*signingConfig\s*=\s*if\s*\([^\n]*\n(?:\s*else\s+[^\n]*\n)?',
            '',
            text,
            flags=re.M,
        )
        text = re.sub(r'^\s*signingConfig\s*=?\s*[^\n]+\n', '', text, flags=re.M)
        p.write_text(text, encoding="utf-8")
        print(f"Converted {p} to com.android.library (review catalog aliases against settings.gradle)")

# 2. Sanitize AndroidManifest.xml strictly scoped to <application> and embedded constraints
manifest = stage / "src/main/AndroidManifest.xml"
if manifest.exists():
    m = manifest.read_text(encoding="utf-8")
    # Remove standalone LAUNCHER intent-filter
    m = re.sub(
        r'<intent-filter[^>]*>(?:(?!</intent-filter>).)*android\.intent\.category\.LAUNCHER(?:(?!</intent-filter>).)*</intent-filter>',
        '<!-- LAUNCHER removed: Dolphy runs exclusively inside OmniShizuku -->',
        m,
        flags=re.S,
    )
    # Strip conflicting attributes ONLY on the <application ...> opening tag
    conflicting_app_attrs = (
        "android:name",
        "android:icon",
        "android:roundIcon",
        "android:label",
        "android:theme",
        "android:dataExtractionRules",
        "android:fullBackupContent",
        "android:usesCleartextTraffic",
    )
    def clean_app_tag(match: re.Match) -> str:
        tag = match.group(0)
        for attr in conflicting_app_attrs:
            tag = re.sub(rf'\s+{re.escape(attr)}="[^"]*"', '', tag)
        return tag
    m = re.sub(r'<application\b[^>]*>', clean_app_tag, m, count=1, flags=re.S)
    # Remove duplicate ShizukuProvider (provided by OmniShizuku :manager)
    m = re.sub(
        r'<provider\b[^>]*android:name="rikka\.shizuku\.ShizukuProvider"[^>]*(?:/>|>.*?</provider>)',
        '<!-- ShizukuProvider removed: provided by OmniShizuku :manager -->',
        m,
        flags=re.S,
    )
    # Give Dolphy its own FileProvider subclass to avoid colliding with host FileProvider
    m = m.replace(
        'android:name="androidx.core.content.FileProvider"',
        'android:name="com.droid.dolphy.DolphyFileProvider"',
    )
    manifest.write_text(m, encoding="utf-8")
    print("Updated dolphy/src/main/AndroidManifest.xml (scoped <application> cleanup + FileProvider subclass)")

# 3. Strip stray import lines from assets/deauther.json if present upstream
deauther = stage / "src/main/assets/deauther.json"
if deauther.exists():
    raw = deauther.read_text(encoding="utf-8")
    brace = raw.find("{")
    if brace > 0 and raw[:brace].strip().startswith("import "):
        deauther.write_text(raw[brace:], encoding="utf-8")
        print("Stripped invalid leading import lines from assets/deauther.json")
PY

rm -rf dolphy
mv "$STAGE_DIR" dolphy
cp "$TMP_DIR/dolphy-enhanced/LICENSE" licenses/GPL-3.0-dolphy-enhanced.txt

python3 - << 'PY'
import os, re, pathlib

# 4. Ensure include ':dolphy' is in settings.gradle
for sg_name in ("settings.gradle", "settings.gradle.kts"):
    sg = pathlib.Path(sg_name)
    if not sg.exists():
        continue
    s = sg.read_text(encoding="utf-8")
    if "':dolphy'" not in s and '":dolphy"' not in s:
        line = '\ninclude(":dolphy")\n' if sg_name.endswith(".kts") else "\ninclude ':dolphy'\n"
        sg.write_text(s + line, encoding="utf-8")
        print(f"Added :dolphy to {sg_name}")
    break

# 5. Update THIRD_PARTY_NOTICES.md with GPL-3.0 upstream attribution
sha = os.environ.get("DOLPHY_SHA", "unknown")
date = os.environ.get("DOLPHY_DATE", "unknown")
notice = pathlib.Path("THIRD_PARTY_NOTICES.md")
marker = "<!-- DOLPHY_ENHANCED_VENDOR_START -->"
block = f"""{marker}
## Dolphy Enhanced (Embedded `:dolphy` Library Module)

- **Upstream Repository:** https://github.com/cameleonnbss/dolphy-enhanced
- **Original Upstream Project:** Dolphy by `unvoiddd` — GPL-3.0
- **License:** GNU General Public License v3.0 (`licenses/GPL-3.0-dolphy-enhanced.txt`)
- **Vendored Commit:** `{sha}` ({date})
- **Modifications for OmniShizuku:**
  - Converted `:dolphy` from `com.android.application` to `com.android.library` aligned with OmniShizuku AGP `9.4.1` / Kotlin `2.4.21` / Compose BOM `2026.12.00` with real Chaquopy `17.2.0` (Python runtime enabled).
  - Removed standalone `LAUNCHER` intent-filter, duplicate `ShizukuProvider`, and conflicting `<application>` attributes from `dolphy/src/main/AndroidManifest.xml` so Dolphy runs exclusively inside OmniShizuku.
  - Added `DolphyHostInit.kt` and `DolphyFileProvider.kt` so Dolphy initializes without replacing OmniShizuku's `Application` class or colliding with the host `FileProvider`.
<!-- DOLPHY_ENHANCED_VENDOR_END -->
"""
existing = notice.read_text(encoding="utf-8") if notice.exists() else "# Third-Party Notices\n\n"
if marker in existing:
    existing = re.sub(
        r'<!-- DOLPHY_ENHANCED_VENDOR_START -->.*?<!-- DOLPHY_ENHANCED_VENDOR_END -->',
        block.strip(),
        existing,
        flags=re.S,
    )
else:
    existing = existing.rstrip() + "\n\n" + block
notice.write_text(existing, encoding="utf-8")
print("Updated THIRD_PARTY_NOTICES.md")
PY

echo ""
echo "Done! Next steps:"
echo "  1. Verify 'implementation project(\":dolphy\")' in manager/build.gradle."
echo "  2. Launch Dolphy's main Activity (from dolphy/src/main/AndroidManifest.xml) inside OmniShizuku's Labs tab."
echo "  3. Keep Dolphy's GPL-3.0 attribution visible in OmniShizuku's About screen."
echo "  4. Run ./gradlew :manager:assembleDebug and commit on '$BRANCH'."
