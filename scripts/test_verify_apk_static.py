#!/usr/bin/env python3
"""Unit tests for scripts/verify_apk_static.py."""

from __future__ import annotations

import tempfile
import unittest
import zipfile
from pathlib import Path

from verify_apk_static import verify_apk_archive, verify_mapping_file


class VerifyApkStaticTest(unittest.TestCase):
    def test_valid_apk_and_mapping_pass(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            tmp_dir = Path(tmp)
            apk = tmp_dir / "app-universal-release.apk"
            with zipfile.ZipFile(apk, "w") as zf:
                zf.writestr("AndroidManifest.xml", b"\x03\x00\x08\x00")
                zf.writestr("resources.arsc", b"\x02\x00\x0c\x00")
                zf.writestr("res/xml/file_paths.xml", b"<paths/>")
                # Pad DEX past 1MB size check and include FileProvider marker
                zf.writestr("classes.dex", b"dex\n035\x00" + b"androidx/core/content/FileProvider" + b"\x00" * 1_100_000)

            mapping = tmp_dir / "mapping.txt"
            mapping.write_text(
                "\n".join(
                    [
                        "moe.shizuku.manager.MainActivity -> moe.shizuku.manager.MainActivity:",
                        "moe.shizuku.manager.settings.BugReportDialog -> a.b:",
                        "moe.shizuku.manager.security.safety.PluginAntivirusScanner -> a.c:",
                        "moe.shizuku.manager.utils.FirebaseTelemetry -> a.d:",
                    ]
                ),
                encoding="utf-8",
            )

            self.assertEqual([], verify_apk_archive(apk))
            self.assertEqual([], verify_mapping_file(mapping))

    def test_bootclasspath_leak_in_mapping_fails(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            mapping = Path(tmp) / "mapping.txt"
            mapping.write_text(
                "\n".join(
                    [
                        "org.xmlpull.v1.XmlPullParser -> rikka.shizuku.on1:",
                        "moe.shizuku.manager.MainActivity -> moe.shizuku.manager.MainActivity:",
                        "moe.shizuku.manager.settings.BugReportDialog -> a.b:",
                        "moe.shizuku.manager.security.safety.PluginAntivirusScanner -> a.c:",
                        "moe.shizuku.manager.utils.FirebaseTelemetry -> a.d:",
                    ]
                ),
                encoding="utf-8",
            )
            errors = verify_mapping_file(mapping)
            self.assertTrue(any("org.xmlpull.v1.XmlPullParser" in e for e in errors))


if __name__ == "__main__":
    unittest.main()
