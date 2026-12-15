#!/usr/bin/env python3
"""Prepare ordered GitHub Release assets and detailed Markdown release notes.

GitHub Releases displays custom uploaded assets sorted lexicographically by filename
and automatically appends ``Source code (zip)`` and ``Source code (tar.gz)`` last.
Prefixing assets ``01-`` .. ``05-`` guarantees the exact display order:

1. Universal signed release APK
2. arm64-v8a signed release APK
3. armeabi-v7a signed release APK
4. Debug APK
5. Signed Android App Bundle (.aab)
"""

from __future__ import annotations

import argparse
import re
import shutil
import subprocess
from pathlib import Path
from typing import Iterable


def classify_release_apk(path: Path) -> tuple[str, str]:
    """Return ``(order_prefix, arch_label)`` for a signed release APK."""
    name = path.name.lower()
    if "universal" in name:
        return ("01", "universal-release")
    if "arm64-v8a" in name or "arm64" in name:
        return ("02", "arm64-v8a-release")
    if "armeabi-v7a" in name or "armeabi" in name:
        return ("03", "armeabi-v7a-release")
    if "x86_64" in name:
        return ("03b", "x86_64-release")
    if "x86" in name:
        return ("03c", "x86-release")
    return ("03z", "release")


def collect_ordered_assets(
    *,
    label: str,
    release_apks: Iterable[Path],
    debug_apks: Iterable[Path],
    aab_files: Iterable[Path],
    out_dir: Path,
) -> list[Path]:
    """Copy APKs and AABs into *out_dir* with strict ``01-`` .. ``05-`` ordering."""
    out_dir.mkdir(parents=True, exist_ok=True)
    planned: list[tuple[str, str, Path]] = []

    for apk in sorted(release_apks, key=lambda p: p.name):
        if apk.name.endswith("-unsigned.apk"):
            continue
        prefix, arch_label = classify_release_apk(apk)
        target_name = f"{prefix}-omnishizuku-{label}-{arch_label}.apk"
        planned.append((prefix, target_name, apk))

    debug_list = sorted(debug_apks, key=lambda p: p.name)
    if debug_list:
        planned.append(("04", f"04-omnishizuku-{label}-debug.apk", debug_list[0]))

    aab_list = sorted(aab_files, key=lambda p: p.name)
    if aab_list:
        planned.append(("05", f"05-omnishizuku-{label}-release.aab", aab_list[0]))

    copied: list[Path] = []
    seen_names: set[str] = set()
    for _, target_name, src in sorted(planned, key=lambda item: (item[0], item[1])):
        final_name = target_name
        idx = 2
        while final_name in seen_names:
            stem = Path(target_name).stem
            suffix = Path(target_name).suffix
            final_name = f"{stem}-{idx}{suffix}"
            idx += 1
        seen_names.add(final_name)
        dest = out_dir / final_name
        shutil.copy2(src, dest)
        copied.append(dest)
    return copied


def _run_git(repo_dir: Path, *args: str) -> str:
    proc = subprocess.run(
        ["git", *args],
        cwd=repo_dir,
        capture_output=True,
        text=True,
        check=False,
    )
    if proc.returncode != 0:
        return ""
    return proc.stdout.strip()


def find_previous_tag(repo_dir: Path, current_tag: str | None = None) -> str | None:
    """Find the most recent reachable non-rolling tag before HEAD."""
    raw = _run_git(repo_dir, "tag", "--merged", "HEAD", "--sort=-creatordate")
    for tag in raw.splitlines():
        tag = tag.strip()
        if not tag or tag in {"latest", "dev-latest", current_tag}:
            continue
        if re.match(r"^v\d+\.\d+\.\d+", tag):
            return tag
    return None


def collect_commit_lines(
    repo_dir: Path,
    previous_tag: str | None = None,
    limit: int = 30,
) -> list[str]:
    """Return non-merge commit subjects from *repo_dir*."""
    rev_range = f"{previous_tag}..HEAD" if previous_tag else f"-n {limit}"
    args = ["log", "--no-merges", "--pretty=format:%h %s"]
    if previous_tag:
        args.append(rev_range)
    else:
        args.extend(["-n", str(limit)])
    out = _run_git(repo_dir, *args)
    if not out and previous_tag:
        out = _run_git(repo_dir, "log", "--no-merges", f"-n", str(limit), "--pretty=format:%h %s")
    return [line.strip() for line in out.splitlines() if line.strip()]


def render_release_notes(
    *,
    version: str,
    channel: str,
    commit_sha: str,
    repository: str,
    asset_names: list[str],
    commit_lines: list[str],
    previous_tag: str | None = None,
    extra_notes: str = "",
) -> str:
    """Render structured Markdown release notes with ordered download descriptions and changelog."""
    features: list[str] = []
    fixes: list[str] = []
    other: list[str] = []

    for line in commit_lines:
        parts = line.split(" ", 1)
        if len(parts) != 2:
            continue
        short_hash, subject = parts
        lowered = subject.lower()
        entry = f"- {subject} (`{short_hash}`)"
        if lowered.startswith("fix") or "fix" in lowered.split(":", 1)[0]:
            fixes.append(entry)
        elif (
            lowered.startswith("feat")
            or lowered.startswith("perf")
            or lowered.startswith("refactor")
            or lowered.startswith("docs")
        ):
            features.append(entry)
        else:
            other.append(entry)

    lines = [
        f"## OmniShizuku {version}",
        "",
        f"- **Channel:** {channel}",
        f"- **Commit:** `{commit_sha}`",
    ]
    if previous_tag:
        lines.append(
            f"- **Changes Since:** `{previous_tag}` "
            f"([Full Diff](https://github.com/{repository}/compare/{previous_tag}...{commit_sha}))"
        )
    lines.append("")

    if extra_notes.strip():
        lines.extend([extra_notes.strip(), ""])

    lines.extend([
        "### Downloads (Ordered)",
        "",
        "| # | Variant | Filename |",
        "| --- | --- | --- |",
    ])
    for idx, name in enumerate(asset_names, start=1):
        lower = name.lower()
        if "universal" in lower:
            variant = "Universal Release APK (Recommended)"
        elif "arm64-v8a" in lower:
            variant = "ARM64-v8a Release APK"
        elif "armeabi-v7a" in lower:
            variant = "ARMeabi-v7a Release APK"
        elif "debug" in lower:
            variant = "Debug APK (Testing / Logs)"
        elif lower.endswith(".aab"):
            variant = "Android App Bundle (.aab)"
        else:
            variant = "Release Artifact"
        lines.append(f"| {idx} | {variant} | `{name}` |")
    lines.append("| 6 | Source Code (zip / tar.gz) | Provided automatically at the bottom |")
    lines.append("")

    if features:
        lines.extend(["### New Features & Improvements", *features, ""])
    if fixes:
        lines.extend(["### Bug Fixes & Stability", *fixes, ""])
    if other:
        lines.extend(["### Maintenance & CI", *other[:10], ""])
    if not (features or fixes or other):
        lines.extend(["### Changes", "- Automated signed build from latest repository state.", ""])

    return "\n".join(lines).rstrip() + "\n"


def _scan_files(dirs: list[str], pattern: str) -> list[Path]:
    found: list[Path] = []
    for raw in dirs:
        base = Path(raw)
        if base.is_dir():
            found.extend(sorted(p for p in base.rglob(pattern) if p.is_file()))
    return found


def main() -> int:
    parser = argparse.ArgumentParser(description="Prepare ordered release assets and Markdown changelog")
    parser.add_argument("--version", required=True, help="Release version label for primary assets")
    parser.add_argument("--channel", required=True, help="Release channel (Stable, Beta, Main, Dev)")
    parser.add_argument("--commit", required=True, help="Full or short commit SHA")
    parser.add_argument("--repository", required=True, help="GitHub owner/repo")
    parser.add_argument("--release-dir", action="append", default=[], help="Directory containing signed APKs and AABs")
    parser.add_argument("--debug-dir", action="append", default=[], help="Directory containing debug APKs")
    parser.add_argument("--out-dir", required=True, type=Path, help="Output directory for versioned ordered assets")
    parser.add_argument("--latest-dir", type=Path, default=None, help="Optional output directory for rolling latest assets")
    parser.add_argument("--latest-label", default="latest", help="Label for rolling latest assets (default: latest)")
    parser.add_argument("--notes-out", type=Path, required=True, help="Path to write Markdown release notes")
    parser.add_argument("--latest-notes-out", type=Path, default=None, help="Optional path for rolling latest notes")
    parser.add_argument("--repo-root", type=Path, default=Path("."), help="Git repository root for commit history")
    parser.add_argument("--previous-tag", default="", help="Optional explicit base tag for changelog")
    parser.add_argument("--extra-notes", default="", help="Optional custom Markdown notes header")
    args = parser.parse_args()

    release_apks = [p for p in _scan_files(args.release_dir, "*.apk") if not p.name.endswith("-unsigned.apk")]
    aab_files = _scan_files(args.release_dir, "*.aab")
    debug_apks = _scan_files(args.debug_dir, "*.apk")

    copied = collect_ordered_assets(
        label=args.version,
        release_apks=release_apks,
        debug_apks=debug_apks,
        aab_files=aab_files,
        out_dir=args.out_dir,
    )
    if not copied:
        raise SystemExit("No release or debug assets found to stage.")

    prev_tag = args.previous_tag.strip() or find_previous_tag(args.repo_root, current_tag=args.version)
    commits = collect_commit_lines(args.repo_root, previous_tag=prev_tag)

    notes = render_release_notes(
        version=args.version,
        channel=args.channel,
        commit_sha=args.commit,
        repository=args.repository,
        asset_names=[p.name for p in copied],
        commit_lines=commits,
        previous_tag=prev_tag,
        extra_notes=args.extra_notes,
    )
    args.notes_out.parent.mkdir(parents=True, exist_ok=True)
    args.notes_out.write_text(notes, encoding="utf-8")

    if args.latest_dir is not None:
        latest_copied = collect_ordered_assets(
            label=args.latest_label,
            release_apks=release_apks,
            debug_apks=debug_apks,
            aab_files=aab_files,
            out_dir=args.latest_dir,
        )
        if args.latest_notes_out is not None:
            latest_notes = render_release_notes(
                version=f"{args.latest_label} ({args.version})",
                channel=args.channel,
                commit_sha=args.commit,
                repository=args.repository,
                asset_names=[p.name for p in latest_copied],
                commit_lines=commits,
                previous_tag=prev_tag,
                extra_notes=args.extra_notes,
            )
            args.latest_notes_out.parent.mkdir(parents=True, exist_ok=True)
            args.latest_notes_out.write_text(latest_notes, encoding="utf-8")

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
