#!/usr/bin/env bash
set -euo pipefail

# Vendors cameleonnbss/dolphy-enhanced directly into :dolphy as an embedded Android library
# inside OmniShizuku (no separate APK or launcher icon), preserving GPL-3.0 notices.
#
# Usage:
#   ./scripts/sync_dolphy_enhanced.sh [dolphy_ref]
# Example:
#   ./scripts/sync_dolphy_enhanced.sh main

DOLPHY_REF="${1:-main}"
BRANCH="$(git rev-parse --abbrev-ref HEAD)"
if [[ "$BRANCH" == "dev" || "$BRANCH" == "main" ]]; then
  echo "ERROR: Refusing to modify '$BRANCH' directly. Switch to a feature branch first." >&2
  exit 1
fi

TMP_DIR="$(mktemp -d)"
cleanup() { rm -rf "$TMP_DIR"; }
trap cleanup EXIT

echo "Cloning cameleonnbss/dolphy-enhanced ($DOLPHY_REF)..."
git clone --depth 1 --branch "$DOLPHY_REF" https://github.com/cameleonnbss/dolphy-enhanced.git "$TMP_DIR/dolphy-enhanced"
DOLPHY_SHA="$(git -C "$TMP_DIR/dolphy-enhanced" rev-parse HEAD)"
DOLPHY_DATE="$(git -C "$TMP_DIR/dolphy-enhanced" show -s --format=%cs HEAD)"
echo "Upstream commit: $DOLPHY_SHA ($DOLPHY_DATE)"

rm -rf dolphy
mkdir -p dolphy licenses
cp -a "$TMP_DIR/dolphy-enhanced/app/." dolphy/
cp "$TMP_DIR/dolphy-enhanced/LICENSE" licenses/GPL-3.0-dolphy-enhanced.txt
rm -rf dolphy/build

export DOLPHY_SHA DOLPHY_DATE
python3 - << 'PY'
import os, re, pathlib

# 1. Convert dolphy/build.gradle(.kts) from com.android.application -> com.android.library
for name in ("dolphy/build.gradle.kts", "dolphy/build.gradle"):
    p = pathlib.Path(name)
    if not p.exists():
        continue
    text = p.read_text(encoding="utf-8")
    text = re.sub(r'id\(["\']com\.android\.application["\']\)', 'id("com.android.library")', text)
    text = re.sub(r'alias\(libs\.plugins\.android\.application\)', 'id("com.android.library")', text)
    text = re.sub(r'^\s*applicationId\s*=\s*["\'][^"\']+["\']\s*\n', '', text, flags=re.M)
    text = re.sub(r'^\s*applicationId\s+["\'][^"\']+["\']\s*\n', '', text, flags=re.M)
    text = re.sub(r'^\s*versionCode\s*=?\s*\d+\s*\n', '', text, flags=re.M)
    text = re.sub(r'^\s*versionName\s*=?\s*["\'][^"\']+["\']\s*\n', '', text, flags=re.M)
    text = re.sub(r'^\s*signingConfig\s*=?\s*[^\n]+\n', '', text, flags=re.M)
    p.write_text(text, encoding="utf-8")
    print(f"Converted {name} to com.android.library")

# 2. Remove standalone LAUNCHER intent-filter & conflicting <application> icon/label attributes
manifest = pathlib.Path("dolphy/src/main/AndroidManifest.xml")
if manifest.exists():
    m = manifest.read_text(encoding="utf-8")
    m = re.sub(
        r'<intent-filter[^>]*>(?:(?!</intent-filter>).)*android\.intent\.category\.LAUNCHER(?:(?!</intent-filter>).)*</intent-filter>',
        '<!-- LAUNCHER removed: embedded inside OmniShizuku only -->',
        m,
        flags=re.S,
    )
    m = re.sub(r'\s+android:icon="[^"]*"', '', m)
    m = re.sub(r'\s+android:roundIcon="[^"]*"', '', m)
    m = re.sub(r'\s+android:label="[^"]*"', '', m)
    manifest.write_text(m, encoding="utf-8")
    print("Updated dolphy/src/main/AndroidManifest.xml (removed LAUNCHER filter)")

# 3. Ensure include ':dolphy' is in settings.gradle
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

# 4. Update THIRD_PARTY_NOTICES.md with GPL-3.0 upstream attribution
sha = os.environ.get("DOLPHY_SHA", "unknown")
date = os.environ.get("DOLPHY_DATE", "unknown")
notice = pathlib.Path("THIRD_PARTY_NOTICES.md")
marker = "<!-- DOLPHY_ENHANCED_VENDOR_START -->"
block = f"""{marker}
## Dolphy Enhanced (Embedded `:dolphy` Module)

- **Upstream Repository:** https://github.com/cameleonnbss/dolphy-enhanced
- **Original Upstream Project:** Dolphy by `unvoiddd` — GPL-3.0
- **License:** GNU General Public License v3.0 (`licenses/GPL-3.0-dolphy-enhanced.txt`)
- **Vendored Commit:** `{sha}` ({date})
- **Modifications for OmniShizuku:** Converted from `com.android.application` to `com.android.library`, removed standalone `LAUNCHER` intent-filter and conflicting `<application>` icon/label attributes so Dolphy runs exclusively inside OmniShizuku.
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
echo "  1. Add 'implementation project(\":dolphy\")' to manager/build.gradle (align SDK/Kotlin versions if Gradle flags mismatches)."
echo "  2. Launch Dolphy's main Activity (from dolphy/src/main/AndroidManifest.xml) inside OmniShizuku's Labs tab."
echo "  3. Keep Dolphy's GPL-3.0 attribution visible in OmniShizuku's About screen."
echo "  4. Run ./gradlew :manager:assembleDebug and commit on '$BRANCH'."
