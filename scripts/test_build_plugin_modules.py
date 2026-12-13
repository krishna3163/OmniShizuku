#!/usr/bin/env python3
"""Tests external Labs plugin & ADB module connections after plugin extraction."""

from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parent.parent


class BuildPluginModulesTest(unittest.TestCase):
    def test_systemui_tuner_and_companion_plugins_point_to_omnishizuku_labs(self) -> None:
        lab_plugin_kt = (
            ROOT / "manager" / "src" / "main" / "java" / "moe" / "shizuku" / "manager" / "feature" / "plugin" / "LabPlugin.kt"
        ).read_text(encoding="utf-8")
        self.assertIn(
            "https://raw.githubusercontent.com/krishna3163/OmniShizuku-Labs/main/zips/omnishizuku-systemui-tuner.zip",
            lab_plugin_kt,
        )
        self.assertIn('githubRepo = "krishna3163/OmniShizuku-Labs"', lab_plugin_kt)


if __name__ == "__main__":
    unittest.main()
