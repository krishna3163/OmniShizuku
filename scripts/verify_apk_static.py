#!/usr/bin/env python3
"""Static verification gate for OmniShizuku generated APKs and R8 mapping files.

Fails fast in CI before emulator booting if:
- R8 accidentally obfuscates or strips bootclasspath classes (such as org.xmlpull.v1.*)
  previously linked to fatal runtime crashes.
- Required runtime classes or resources (FileProvider XML, Crashlytics, Antivirus,
  BugReportDialog) are missing from the release build.
"""

from __future__ import annotations

import argparse
import re
import sys
import zipfile
from pathlib import Path

FORBIDDEN_MAPPING_PREFIXES = (
    "org.xmlpull.v1.",
    "android.content.res.XmlResourceParser",
    "android.util.AttributeSet",
)

REQUIRED_MAPPING_SYMBOLS = (
    "moe.shizuku.manager.MainActivity",
    "moe.shizuku.manager.settings.BugReportDialog",
    "moe.shizuku.manager.security.safety.PluginAntivirusScanner",
    "moe.shizuku.manager.utils.FirebaseTelemetry",
)


def verify_apk_archive(apk_path: Path) -> list[str]:
    """Check core archive entries and DEX presence in [apk_path]."""
    errors: list[str] = []
    if not apk_path.is_file() or apk_path.stat().st_size < 1_000_000:
        return [f"APK missing or unexpectedly tiny: {apk_path}"]

    with zipfile.ZipFile(apk_path, "r") as zf:
        names = set(zf.namelist())
        if "AndroidManifest.xml" not in names:
            errors.append("Missing AndroidManifest.xml in APK")
        if "resources.arsc" not in names:
            errors.append("Missing resources.arsc in APK")
        dex_entries = sorted(n for n in names if re.fullmatch(r"classes\d*\.dex", n))
        if not dex_entries:
            errors.append("No classes*.dex entries found in APK")
        has_xml_res = any(n.startswith("res/") and n.endswith(".xml") for n in names)
        if not has_xml_res:
            errors.append("No compiled XML resources found under res/ inside APK")

        # Verify FileProvider symbol exists in compiled DEX
        dex_blob = b"".join(zf.read(n) for n in dex_entries)
        if b"androidx/core/content/FileProvider" not in dex_blob and b"FileProvider" not in dex_blob:
            errors.append("FileProvider symbol missing from APK DEX")
    return errors


def verify_mapping_file(mapping_path: Path) -> list[str]:
    """Inspect R8 mapping.txt to ensure bootclasspath classes were not merged/obfuscated."""
    if not mapping_path.is_file():
        return [f"Mapping file not found: {mapping_path}"]

    errors: list[str] = []
    content = mapping_path.read_text(encoding="utf-8", errors="replace")
    top_level_classes: set[str] = set()
    for line in content.splitlines():
        if line and not line.startswith(" ") and " -> " in line:
            original = line.split(" -> ", 1)[0].strip()
            top_level_classes.add(original)
            for forbidden in FORBIDDEN_MAPPING_PREFIXES:
                if original.startswith(forbidden):
                    errors.append(
                        f"Forbidden bootclasspath class bundled/renamed by R8: {original}"
                    )

    for required in REQUIRED_MAPPING_SYMBOLS:
        if required not in top_level_classes:
            errors.append(f"Expected application class missing from R8 mapping: {required}")
    return errors


def main() -> int:
    parser = argparse.ArgumentParser(description="Verify OmniShizuku APK and R8 mapping")
    parser.add_argument("--apk", required=True, type=Path, help="Path to APK to inspect")
    parser.add_argument("--mapping", type=Path, default=None, help="Optional R8 mapping.txt")
    args = parser.parse_args()

    errors = verify_apk_archive(args.apk)
    if args.mapping is not None:
        errors.extend(verify_mapping_file(args.mapping))

    if errors:
        print("STATIC APK VERIFICATION FAILED:", file=sys.stderr)
        for err in errors:
            print(f"  - {err}", file=sys.stderr)
        return 1

    print(f"Static APK verification passed: {args.apk.name} ({args.apk.stat().st_size} bytes)")
    if args.mapping is not None:
        print(f"R8 mapping verification passed: {args.mapping}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
