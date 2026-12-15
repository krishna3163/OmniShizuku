#!/usr/bin/env python3
"""Unit tests for release asset ordering and changelog rendering."""

from pathlib import Path
import sys
import tempfile
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parent))
import prepare_release_assets as pra


class PrepareReleaseAssetsTest(unittest.TestCase):

    def test_assets_are_prefixed_in_requested_display_order(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            tmp_path = Path(tmp)
            rel_dir = tmp_path / "release"
            dbg_dir = tmp_path / "debug"
            out_dir = tmp_path / "out"
            rel_dir.mkdir()
            dbg_dir.mkdir()

            for name in (
                "manager-arm64-v8a-release.apk",
                "manager-armeabi-v7a-release.apk",
                "manager-universal-release.apk",
                "manager-universal-unsigned.apk",
                "manager-release.aab",
            ):
                (rel_dir / name).write_bytes(b"test")
            (dbg_dir / "manager-debug.apk").write_bytes(b"debug")

            copied = pra.collect_ordered_assets(
                label="v3.0.0",
                release_apks=[p for p in rel_dir.glob("*.apk") if not p.name.endswith("-unsigned.apk")],
                debug_apks=list(dbg_dir.glob("*.apk")),
                aab_files=list(rel_dir.glob("*.aab")),
                out_dir=out_dir,
            )

            expected = [
                "01-omnishizuku-v3.0.0-universal-release.apk",
                "02-omnishizuku-v3.0.0-arm64-v8a-release.apk",
                "03-omnishizuku-v3.0.0-armeabi-v7a-release.apk",
                "04-omnishizuku-v3.0.0-debug.apk",
                "05-omnishizuku-v3.0.0-release.aab",
            ]
            self.assertEqual([p.name for p in copied], expected)
            self.assertEqual(sorted(p.name for p in copied), expected)

    def test_release_notes_group_features_fixes_and_list_ordered_downloads(self) -> None:
        notes = pra.render_release_notes(
            version="v3.0.0",
            channel="Stable",
            commit_sha="c6d9d8b8",
            repository="krishna3163/OmniShizuku",
            asset_names=[
                "01-omnishizuku-v3.0.0-universal-release.apk",
                "02-omnishizuku-v3.0.0-arm64-v8a-release.apk",
                "03-omnishizuku-v3.0.0-armeabi-v7a-release.apk",
                "04-omnishizuku-v3.0.0-debug.apk",
                "05-omnishizuku-v3.0.0-release.aab",
            ],
            commit_lines=[
                "c6d9d8b8 feat(diagnostics): integrate GlitchTip Sentry Android SDK",
                "ec80ac66 fix(ui,stores): fix nav order and Dolphy NPE crash",
                "1234abcd chore(deps): update build tools",
            ],
            previous_tag="v2.0.54",
        )
        self.assertIn("### Downloads (Ordered)", notes)
        self.assertIn("Universal Release APK (Recommended)", notes)
        self.assertIn("Android App Bundle (.aab)", notes)
        self.assertIn("Source Code (zip / tar.gz)", notes)
        self.assertIn("### New Features & Improvements", notes)
        self.assertIn("GlitchTip Sentry Android SDK", notes)
        self.assertIn("### Bug Fixes & Stability", notes)
        self.assertIn("Dolphy NPE crash", notes)


if __name__ == "__main__":
    unittest.main()
