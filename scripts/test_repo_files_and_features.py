#!/usr/bin/env python3
"""Static file, manifest, asset, license, and external-repo wiring integrity tests."""

from pathlib import Path
import json
import re
import unittest
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parent.parent

GRADLE_SUBPROJECTS = [
    "api",
    "common",
    "database",
    "server",
    "starter",
    "shell",
    "stub",
    "nightdog",
    "tasker",
    "manager",
]

EXTRACTED_MANAGER_PACKAGES = [
    "moe.shizuku.manager.doze",
    "moe.shizuku.manager.audio",
    "moe.shizuku.manager.themepatcher",
    "moe.shizuku.manager.freeze",
    "moe.shizuku.manager.lookback",
    "moe.shizuku.manager.wallyou",
    "com.droid.dolphy",
]


class RepoFileAndFeatureIntegrityTest(unittest.TestCase):

    def test_all_xml_files_are_well_formed(self) -> None:
        xml_count = 0
        for sub in GRADLE_SUBPROJECTS:
            src_dir = ROOT / sub / "src"
            if not src_dir.is_dir():
                continue
            for xml_path in src_dir.rglob("*.xml"):
                if "build" in xml_path.parts:
                    continue
                xml_count += 1
                try:
                    ET.parse(xml_path)
                except ET.ParseError as exc:
                    self.fail(f"Malformed XML file {xml_path.relative_to(ROOT)}: {exc}")
        self.assertGreater(xml_count, 50, "Expected at least 50 XML source files across subprojects")

    def test_all_json_assets_and_plugin_catalog_are_valid(self) -> None:
        json_paths = [
            ROOT / "manager" / "src" / "main" / "assets" / "contributors.json",
            ROOT / "manager" / "src" / "main" / "assets" / "trackers.json",
        ]
        for path in json_paths:
            self.assertTrue(path.is_file(), f"Missing JSON asset: {path.relative_to(ROOT)}")
            data = json.loads(path.read_text(encoding="utf-8-sig"))
            self.assertTrue(len(data) > 0, f"JSON asset is empty: {path.relative_to(ROOT)}")

        # Extracted plugin assets must stay outside the core host APK
        for removed in (
            ROOT / "manager" / "src" / "main" / "assets" / "uad_lists.json",
            ROOT / "manager" / "src" / "main" / "assets" / "axmanager_plugins.json",
            ROOT / "plugins" / "store.json",
        ):
            self.assertFalse(removed.exists(), f"Plugin asset should remain external: {removed.relative_to(ROOT)}")

    def test_source_files_have_valid_packages_and_no_stale_extracted_imports(self) -> None:
        pkg_re = re.compile(r"^\s*package\s+[a-zA-Z0-9_.]+", re.MULTILINE)
        src_count = 0
        for sub in GRADLE_SUBPROJECTS:
            src_root = ROOT / sub / "src"
            if not src_root.is_dir():
                continue
            for code_path in list(src_root.rglob("*.kt")) + list(src_root.rglob("*.java")):
                if "build" in code_path.parts or "assets" in code_path.parts:
                    continue
                src_count += 1
                text = code_path.read_text(encoding="utf-8", errors="replace")
                self.assertTrue(len(text.strip()) > 0, f"Empty source file: {code_path.relative_to(ROOT)}")
                self.assertRegex(text, pkg_re, f"Missing package declaration in {code_path.relative_to(ROOT)}")
                if sub == "manager" and code_path.name != "NotificationRegistry.kt":
                    for stale in EXTRACTED_MANAGER_PACKAGES:
                        self.assertNotRegex(
                            text,
                            re.compile(rf"^\s*import\s+{re.escape(stale)}\b", re.MULTILINE),
                            f"Stale import `{stale}` in {code_path.relative_to(ROOT)}",
                        )
        self.assertGreater(src_count, 200, "Expected >200 Kotlin/Java source files across subprojects")

    def test_external_plugin_repo_wiring_is_declared_correctly(self) -> None:
        manifest = (ROOT / "manager/src/main/AndroidManifest.xml").read_text(encoding="utf-8")
        self.assertIn("moe.shizuku.plugin.ACTION_LAB_PLUGIN", manifest)

        labs_catalog = (ROOT / "manager/src/main/java/moe/shizuku/manager/feature/plugin/LabsPluginStoreCatalog.kt").read_text(encoding="utf-8")
        self.assertIn("https://raw.githubusercontent.com/krishna3163/OmniShizuku-Labs/main/store.json", labs_catalog)

        magisk_store = (ROOT / "manager/src/main/java/moe/shizuku/manager/module/MagiskModuleStore.kt").read_text(encoding="utf-8")
        self.assertIn("https://raw.githubusercontent.com/krishna3163/OmniShizuku-AxPlugin/main/plugins.json", magisk_store)
        self.assertIn("https://raw.githubusercontent.com/krishna3163/OmniShizuku-ADB-Magisk/main/root-modules.json", magisk_store)
        self.assertIn("https://raw.githubusercontent.com/krishna3163/OmniShizuku-ADB-Magisk/main/non-root-modules.json", magisk_store)

        curated_store = (ROOT / "manager/src/main/java/moe/shizuku/manager/module/CuratedAppFeedStore.kt").read_text(encoding="utf-8")
        self.assertIn("krishna3163/best_shizuku_apps_for_android_no_root", curated_store)
        self.assertIn("krishna3163/best-root-apps-for-android", curated_store)

    def test_required_license_and_notice_files_exist(self) -> None:
        required_files = [
            "LICENSE",
            "NOTICE",
            "licenses/Apache-2.0.txt",
            "licenses/ADNS-MIT.txt",
            "licenses/Essentials-MIT.txt",
            "licenses/ODbL-1.0.txt",
            "licenses/ShizuKeeper-MIT.txt",
            "licenses/Shizuku-API-MIT.txt",
            "licenses/TRACKER_DATA_LICENSE.md",
        ]
        for rel in required_files:
            p = ROOT / rel
            self.assertTrue(p.is_file() and p.stat().st_size > 100, f"Invalid license file: {rel}")

        notice = (ROOT / "NOTICE").read_text(encoding="utf-8")
        for upstream in (
            "RikkaApps/Shizuku",
            "thedjchi/Shizuku",
            "rushiranpise/Shizuku-Next",
            "HmnDev-Tech/shevery",
            "sameerasw/essentials",
            "RBN-Apps/Quick-Tile-Settings",
            "AhmetCanArslan/ShizuWall",
            "Exodus Privacy",
            "ODbL",
            "ShizuStore",
            "DFRoot",
        ):
            self.assertIn(upstream, notice, f"Missing upstream attribution in NOTICE: {upstream}")

    def test_extracted_plugin_dirs_removed_from_host_repo(self) -> None:
        settings = (ROOT / "settings.gradle").read_text(encoding="utf-8")
        # :dolphy is now intentionally vendored as an embedded GPL-3.0 library module.
        for mod in ("plugin-core", "plugin-debloater", "plugin-enforcedoze", "plugin-shizutools", "plugin-wallyou"):
            self.assertNotIn(f":{mod}", settings, f"Extracted module :{mod} still in settings.gradle")
            self.assertFalse((ROOT / mod).exists(), f"Extracted plugin dir still in host repo: {mod}")
        # The top-level plugins/ directory is now the supported source location
        # for first-party ADB Module ZIP projects (for example, Quick Settings Tiles).
        # Only the legacy test-modules/ fixture directory must remain external.
        self.assertFalse(
            (ROOT / "test-modules").exists(),
            "Legacy extracted folder still in host repo: test-modules",
        )


if __name__ == "__main__":
    unittest.main()
