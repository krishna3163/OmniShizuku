#!/usr/bin/env python3
"""
Repo-wide file, asset, XML, JSON, license, and modular feature integrity tests.
Covers every subproject in OmniShizuku so broken manifests, corrupt JSON assets,
stale references to extracted packages, or missing license notices fail fast.
"""

from pathlib import Path
import json
import re
import unittest
import xml.etree.ElementTree as ET
import zipfile

ROOT = Path(__file__).resolve().parent.parent

GRADLE_SUBPROJECTS = [
    "common",
    "database",
    "server",
    "starter",
    "shell",
    "stub",
    "nightdog",
    "tasker",
    "manager",
    "dolphy",
    "plugin-core",
    "plugin-debloater",
    "plugin-enforcedoze",
    "plugin-shizutools",
    "plugin-wallyou",
]

EXTRACTED_MANAGER_PACKAGES = [
    "moe.shizuku.manager.debloater",
    "moe.shizuku.manager.doze",
    "moe.shizuku.manager.audio",
    "moe.shizuku.manager.themepatcher",
    "moe.shizuku.manager.freeze",
    "moe.shizuku.manager.lookback",
    "moe.shizuku.manager.wallyou",
    "net.youapps.wallpaper_apis",
]


class RepoFileAndFeatureIntegrityTest(unittest.TestCase):

    def test_all_xml_files_are_well_formed(self) -> None:
        xml_count = 0
        for sub in GRADLE_SUBPROJECTS:
            src_dir = ROOT / sub / "src"
            if not src_dir.is_dir():
                continue
            for xml_path in src_dir.rglob("*.xml"):
                # Skip generated or third-party build outputs if any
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
            ROOT / "plugins" / "store.json",
            ROOT / "manager" / "src" / "main" / "assets" / "axmanager_plugins.json",
            ROOT / "manager" / "src" / "main" / "assets" / "contributors.json",
            ROOT / "manager" / "src" / "main" / "assets" / "trackers.json",
            ROOT / "plugin-debloater" / "src" / "main" / "assets" / "uad_lists.json",
        ]
        for path in json_paths:
            self.assertTrue(path.is_file(), f"Missing JSON asset: {path.relative_to(ROOT)}")
            data = json.loads(path.read_text(encoding="utf-8-sig"))
            self.assertTrue(len(data) > 0, f"JSON asset is empty: {path.relative_to(ROOT)}")

        store = json.loads((ROOT / "plugins" / "store.json").read_text(encoding="utf-8"))
        ids = [entry["id"] for entry in store]
        self.assertEqual(len(ids), len(set(ids)), "Duplicate plugin IDs in plugins/store.json")
        self.assertNotIn("plugin.wallyou", ids, "plugin.wallyou must remain hidden from plugins/store.json")
        for expected in (
            "plugin.shizucallrecorder",
            "plugin.debloater",
            "plugin.dolphy",
            "module.systemui_tuner",
            "plugin.enforcedoze",
            "plugin.shizutools",
        ):
            self.assertIn(expected, ids, f"Missing expected store entry: {expected}")

        # Verify large UAD asset moved out of core :manager APK
        self.assertFalse(
            (ROOT / "manager" / "src" / "main" / "assets" / "uad_lists.json").exists(),
            "uad_lists.json must not remain bundled inside core :manager assets",
        )

    def test_source_files_have_valid_packages_and_no_stale_extracted_imports(self) -> None:
        pkg_re = re.compile(r"^\s*package\s+[a-zA-Z0-9_.]+", re.MULTILINE)
        src_count = 0
        for sub in GRADLE_SUBPROJECTS:
            # dolphy assets contain unrelated scripts; only check Kotlin/Java dirs
            src_root = ROOT / sub / "src"
            if not src_root.is_dir():
                continue
            for code_path in list(src_root.rglob("*.kt")) + list(src_root.rglob("*.java")):
                if "build" in code_path.parts or "assets" in code_path.parts:
                    continue
                src_count += 1
                text = code_path.read_text(encoding="utf-8", errors="replace")
                self.assertTrue(
                    len(text.strip()) > 0,
                    f"Empty source file: {code_path.relative_to(ROOT)}",
                )
                self.assertRegex(
                    text,
                    pkg_re,
                    f"Missing package declaration in {code_path.relative_to(ROOT)}",
                )
                if sub == "manager" and code_path.name != "NotificationRegistry.kt":
                    for stale in EXTRACTED_MANAGER_PACKAGES:
                        self.assertNotRegex(
                            text,
                            re.compile(rf"^\s*import\s+{re.escape(stale)}\b", re.MULTILINE),
                            f"Stale import `{stale}` in {code_path.relative_to(ROOT)}",
                        )
        self.assertGreater(src_count, 200, "Expected >200 Kotlin/Java source files across subprojects")

    def test_bundled_and_companion_plugin_manifests_are_declared_correctly(self) -> None:
        bundled_manifests = [
            ("plugin-debloater/src/main/AndroidManifest.xml", "plugin.debloater"),
            ("plugin-enforcedoze/src/main/AndroidManifest.xml", "plugin.enforcedoze"),
            ("plugin-shizutools/src/main/AndroidManifest.xml", "plugin.shizutools"),
        ]
        for rel_manifest, expected_id in bundled_manifests:
            content = (ROOT / rel_manifest).read_text(encoding="utf-8")
            self.assertIn(expected_id, content, rel_manifest)
            self.assertIn('android:exported="false"', content, rel_manifest)
            self.assertNotIn("android.intent.category.LAUNCHER", content, rel_manifest)
            self.assertNotIn("android.intent.action.MAIN", content, rel_manifest)

        dolphy_manifest = (ROOT / "dolphy/src/main/AndroidManifest.xml").read_text(encoding="utf-8")
        self.assertNotIn("moe.shizuku.plugin.ACTION_LAB_PLUGIN", dolphy_manifest)
        self.assertNotIn("rikka.shizuku.ShizukuProvider", dolphy_manifest)
        self.assertNotIn("android.intent.category.LAUNCHER", dolphy_manifest)
        self.assertNotIn("android.intent.action.MAIN", dolphy_manifest)

        companion_manifests = [
            ("plugin-wallyou/src/main/AndroidManifest.xml", "plugin.wallyou"),
        ]
        for rel_manifest, expected_id in companion_manifests:
            content = (ROOT / rel_manifest).read_text(encoding="utf-8")
            self.assertIn("moe.shizuku.plugin.ACTION_LAB_PLUGIN", content, rel_manifest)
            self.assertIn(expected_id, content, rel_manifest)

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
            "licenses/ShizuTools-GPL-3.0.txt",
            "licenses/TRACKER_DATA_LICENSE.md",
            "dolphy/LICENSE.txt",
            "plugin-wallyou/LICENSE",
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
            "EnforceDoze",
            "legendsayantan/ShizuTools",
            "RBN-Apps/Quick-Tile-Settings",
            "AhmetCanArslan/ShizuWall",
            "Exodus Privacy",
            "ODbL",
            "ShizuStore",
            "DFRoot",
        ):
            self.assertIn(upstream, notice, f"Missing upstream attribution in NOTICE: {upstream}")

    def test_module_zips_match_source_directories(self) -> None:
        mod_dir = ROOT / "plugins" / "modules" / "systemui-tuner"
        zip_file = ROOT / "plugins" / "zips" / "omnishizuku-systemui-tuner.zip"
        self.assertTrue(zip_file.is_file(), "Missing generated omnishizuku-systemui-tuner.zip")
        expected_members = {p.relative_to(mod_dir).as_posix() for p in mod_dir.rglob("*") if p.is_file()}
        with zipfile.ZipFile(zip_file, "r") as zf:
            self.assertEqual(set(zf.namelist()), expected_members)


if __name__ == "__main__":
    unittest.main()
