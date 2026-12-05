"""Unit tests for tools/mcp/omnishizuku-fixer/server.py."""

from __future__ import annotations

import os
import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock

sys.path.insert(0, str(Path(__file__).resolve().parent))
import server  # noqa: E402


class ResolvePathTests(unittest.TestCase):
    def test_rejects_escape_and_sensitive_paths(self) -> None:
        for bad in (
            "",
            "../outside.txt",
            ".git/config",
            "manager/build/output.apk",
            "signing.properties",
            "local.properties",
            "release.keystore",
            ".env",
        ):
            with self.subTest(path=bad):
                with self.assertRaises(server.ToolError):
                    server.resolve_path(bad)

    def test_accepts_normal_repo_path(self) -> None:
        resolved = server.resolve_path("docs/mcp-agent-fixer.md")
        self.assertEqual(resolved, (server.REPO_ROOT / "docs/mcp-agent-fixer.md").resolve())


class FileToolsTests(unittest.TestCase):
    def test_write_and_edit_file_surgical(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp).resolve()
            with mock.patch.object(server, "REPO_ROOT", root):
                res = server.tool_write_file({"path": "src/Sample.kt", "content": "val x = 1\nval y = 2\n"})
                self.assertIn("Wrote", res)

                # Idempotent re-write
                res_same = server.tool_write_file({"path": "src/Sample.kt", "content": "val x = 1\nval y = 2\n"})
                self.assertIn("nothing written", res_same)

                # Unique surgical edit succeeds
                edit_res = server.tool_edit_file(
                    {"path": "src/Sample.kt", "old_text": "val x = 1", "new_text": "val x = 42"}
                )
                self.assertIn("1 replacement", edit_res)
                self.assertIn("val x = 42", (root / "src/Sample.kt").read_text(encoding="utf-8"))

                # Missing target raises ToolError
                with self.assertRaises(server.ToolError):
                    server.tool_edit_file({"path": "src/Sample.kt", "old_text": "missing", "new_text": "z"})

                # Ambiguous multi-match raises ToolError
                server.tool_write_file({"path": "src/Dup.kt", "content": "dup\ndup\n"})
                with self.assertRaises(server.ToolError):
                    server.tool_edit_file({"path": "src/Dup.kt", "old_text": "dup", "new_text": "one"})


class GradleAndProtocolTests(unittest.TestCase):
    def test_gradle_command_optional_aapt2_override(self) -> None:
        with mock.patch.dict(os.environ, {}, clear=True):
            cmd = server.gradle_command([":manager:compileDebugKotlin"])
            self.assertNotIn("aapt2FromMavenOverride", " ".join(cmd))

        with mock.patch.dict(os.environ, {"OMNISHIZUKU_AAPT2": "C:\\Android\\Sdk\\build-tools\\37.0.0\\aapt2.exe"}):
            cmd = server.gradle_command([":manager:assembleDebug"])
            self.assertIn("-Pandroid.aapt2FromMavenOverride=C:\\Android\\Sdk\\build-tools\\37.0.0\\aapt2.exe", cmd)

    def test_mcp_protocol_initialize_and_tools_list(self) -> None:
        init = server.handle({"jsonrpc": "2.0", "id": 1, "method": "initialize", "params": {}})
        self.assertEqual(init["result"]["serverInfo"]["name"], "omnishizuku-fixer")

        listed = server.handle({"jsonrpc": "2.0", "id": 2, "method": "tools/list", "params": {}})
        names = {tool["name"] for tool in listed["result"]["tools"]}
        expected = {
            "repo_status",
            "repo_diff",
            "list_issues",
            "get_issue",
            "list_pull_requests",
            "list_failed_runs",
            "list_run_jobs",
            "get_run_log",
            "read_file",
            "search_code",
            "edit_file",
            "write_file",
            "run_checks",
            "create_fix_pr",
        }
        self.assertTrue(expected.issubset(names))

        unknown = server.handle(
            {"jsonrpc": "2.0", "id": 3, "method": "tools/call", "params": {"name": "no_such_tool"}}
        )
        self.assertTrue(unknown["result"]["isError"])


class CreateFixPrGuardsTests(unittest.TestCase):
    def test_rejects_protected_and_invalid_branches(self) -> None:
        for branch in ("main", "master", "dev", "nightly", "release/1.0", "../bad", "-flag"):
            with self.subTest(branch=branch):
                with self.assertRaises(server.ToolError):
                    server.tool_create_fix_pr(
                        {
                            "branch": branch,
                            "title": "Fix",
                            "commit_message": "fix: test",
                            "files": ["docs/mcp-agent-fixer.md"],
                        }
                    )


if __name__ == "__main__":
    unittest.main()
