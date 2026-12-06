#!/usr/bin/env python3
"""Tests deterministic ADB Module ZIP packaging and safety constraints."""

from pathlib import Path
import unittest
import zipfile

ROOT = Path(__file__).resolve().parent.parent


class BuildPluginModulesTest(unittest.TestCase):
    def test_systemui_tuner_zip_structure_is_valid_and_safe(self) -> None:
        zip_path = ROOT / "plugins" / "zips" / "omnishizuku-systemui-tuner.zip"
        self.assertTrue(zip_path.is_file(), f"Missing module zip: {zip_path}")

        with zipfile.ZipFile(zip_path, "r") as zf:
            names = zf.namelist()
            self.assertIn("module.prop", names)
            self.assertIn("action.sh", names)
            self.assertIn("webroot/index.html", names)
            for name in names:
                self.assertFalse(name.startswith("/"), f"Unsafe leading slash in {name}")
                self.assertNotIn("..", name.split("/"), f"Path traversal in {name}")

            prop_text = zf.read("module.prop").decode("utf-8")
            self.assertIn("id=omnishizuku_systemui_tuner", prop_text)
            self.assertIn("usesShellBridge=true", prop_text)


if __name__ == "__main__":
    unittest.main()
