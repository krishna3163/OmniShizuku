#!/usr/bin/env python3
"""OmniShizuku agent fixer: a small MCP server over stdio.

Supports the full autonomous repair loop for both GitHub Issues and failing CI runs:

    (list_issues / get_issue  OR  list_failed_runs / list_run_jobs / get_run_log)
    -> search_code / read_file -> edit_file / write_file -> run_checks -> create_fix_pr

Dependencies: Python 3.10+ standard library, `git`, and the `gh` CLI
(`gh auth login`). It deliberately refuses to push directly to protected branches
(`main`, `master`, `dev`, `nightly`, `release/*`): fixes leave on a new branch with
a pull request (linked via `Fixes #<issue>` when `issue_number` is provided).

Protocol: MCP over stdio, one JSON-RPC 2.0 object per line. Diagnostics go to
stderr so stdout stays a clean protocol stream.
"""

from __future__ import annotations

import json
import os
import re
import subprocess
import sys
from pathlib import Path

SERVER_NAME = "omnishizuku-fixer"
SERVER_VERSION = "1.1.0"
PROTOCOL_VERSION = "2024-11-05"

# tools/mcp/omnishizuku-fixer/server.py -> repository root
REPO_ROOT = Path(__file__).resolve().parents[3]

PROTECTED_BRANCHES = {"main", "master", "dev", "nightly"}
BRANCH_RE = re.compile(r"^[A-Za-z0-9][A-Za-z0-9._/-]{2,80}$")
BLOCKED_PATH_PARTS = {".git", ".gradle", ".kotlin", "build", "node_modules"}
BLOCKED_FILE_NAMES = {
    ".env",
    "signing.properties",
    "local.properties",
}
BLOCKED_SUFFIXES = (".jks", ".keystore", ".p12", ".pfx")

CHECKS = {
    "compile": [":manager:compileDebugKotlin"],
    "unit-tests": [":manager:testDebugUnitTest"],
    "all-tests": [
        ":common:testDebugUnitTest",
        ":database:testDebugUnitTest",
        ":server:testDebugUnitTest",
        ":manager:testDebugUnitTest",
    ],
    "labs-tests": [
        ":manager:testDebugUnitTest",
        "--tests",
        "*FeatureRegistryTest*",
        "--tests",
        "*LabsSearchTest*",
    ],
    "assemble-debug": [":manager:assembleDebug"],
}

TOOLS = [
    {
        "name": "repo_status",
        "description": (
            "Show the current branch, its divergence from origin, and the uncommitted files. "
            "Run this before editing so a fix starts from a known state."
        ),
        "inputSchema": {"type": "object", "properties": {}, "additionalProperties": False},
    },
    {
        "name": "repo_diff",
        "description": "Show the uncommitted diff: a stat line plus the patch, truncated.",
        "inputSchema": {
            "type": "object",
            "properties": {
                "max_chars": {"type": "integer", "minimum": 1000, "maximum": 60000}
            },
            "additionalProperties": False,
        },
    },
    {
        "name": "list_issues",
        "description": (
            "List GitHub issues for this repository. Defaults to open issues so an agent can "
            "pick up reported bugs or errors."
        ),
        "inputSchema": {
            "type": "object",
            "properties": {
                "state": {"type": "string", "enum": ["open", "closed", "all"]},
                "label": {"type": "string"},
                "limit": {"type": "integer", "minimum": 1, "maximum": 30},
            },
            "additionalProperties": False,
        },
    },
    {
        "name": "get_issue",
        "description": "Read the full body, labels, and comments of one GitHub issue by number.",
        "inputSchema": {
            "type": "object",
            "properties": {
                "issue_number": {"type": "integer", "minimum": 1},
                "max_chars": {"type": "integer", "minimum": 1000, "maximum": 60000},
            },
            "required": ["issue_number"],
            "additionalProperties": False,
        },
    },
    {
        "name": "list_pull_requests",
        "description": "List pull requests so the agent avoids duplicating an existing open fix PR.",
        "inputSchema": {
            "type": "object",
            "properties": {
                "state": {"type": "string", "enum": ["open", "closed", "merged", "all"]},
                "limit": {"type": "integer", "minimum": 1, "maximum": 30},
            },
            "additionalProperties": False,
        },
    },
    {
        "name": "list_failed_runs",
        "description": (
            "List recent GitHub Actions runs for this repository. Defaults to failed runs, "
            "which is where a fix loop starts."
        ),
        "inputSchema": {
            "type": "object",
            "properties": {
                "status": {
                    "type": "string",
                    "enum": [
                        "failure",
                        "success",
                        "in_progress",
                        "cancelled",
                        "timed_out",
                        "queued",
                        "all",
                    ],
                },
                "limit": {"type": "integer", "minimum": 1, "maximum": 30},
            },
            "additionalProperties": False,
        },
    },
    {
        "name": "get_run_log",
        "description": (
            "Fetch the log of one workflow run, failed steps first. Returns the tail of the log "
            "bounded by max_chars, which is where the error usually is."
        ),
        "inputSchema": {
            "type": "object",
            "properties": {
                "run_id": {"type": "integer", "minimum": 1},
                "max_chars": {"type": "integer", "minimum": 2000, "maximum": 60000},
            },
            "required": ["run_id"],
            "additionalProperties": False,
        },
    },
    {
        "name": "list_run_jobs",
        "description": "List the jobs of a workflow run with their status, so a failing job is named before its log is read.",
        "inputSchema": {
            "type": "object",
            "properties": {"run_id": {"type": "integer", "minimum": 1}},
            "required": ["run_id"],
            "additionalProperties": False,
        },
    },
    {
        "name": "read_file",
        "description": "Read a text file from the repository, relative to its root.",
        "inputSchema": {
            "type": "object",
            "properties": {
                "path": {"type": "string"},
                "max_chars": {"type": "integer", "minimum": 1000, "maximum": 200000},
            },
            "required": ["path"],
            "additionalProperties": False,
        },
    },
    {
        "name": "search_code",
        "description": (
            "Search the repository for a regular expression, ripgrep if available and git grep "
            "otherwise. Returns file:line matches."
        ),
        "inputSchema": {
            "type": "object",
            "properties": {
                "pattern": {"type": "string"},
                "glob": {"type": "string"},
                "max_results": {"type": "integer", "minimum": 1, "maximum": 200},
            },
            "required": ["pattern"],
            "additionalProperties": False,
        },
    },
    {
        "name": "edit_file",
        "description": (
            "Apply a surgical search-and-replace inside an existing repository file. "
            "`old_text` must match exact file contents uniquely once. Refuses .git, build output, "
            "keystores, signing and env files."
        ),
        "inputSchema": {
            "type": "object",
            "properties": {
                "path": {"type": "string"},
                "old_text": {"type": "string"},
                "new_text": {"type": "string"},
            },
            "required": ["path", "old_text", "new_text"],
            "additionalProperties": False,
        },
    },
    {
        "name": "write_file",
        "description": (
            "Write a text file inside the repository, creating parent directories. Refuses "
            ".git, build output, keystores, signing and env files. Use this to apply a fix."
        ),
        "inputSchema": {
            "type": "object",
            "properties": {
                "path": {"type": "string"},
                "content": {"type": "string"},
            },
            "required": ["path", "content"],
            "additionalProperties": False,
        },
    },
    {
        "name": "run_checks",
        "description": (
            "Run one of the project's verification tasks and return the exit code with the tail "
            "of its output. Long: a clean compile can take up to an hour."
        ),
        "inputSchema": {
            "type": "object",
            "properties": {
                "task": {"type": "string", "enum": list(CHECKS.keys())},
                "timeout_seconds": {"type": "integer", "minimum": 60, "maximum": 3600},
            },
            "required": ["task"],
            "additionalProperties": False,
        },
    },
    {
        "name": "create_fix_pr",
        "description": (
            "Commit the listed modified, new, or deleted tracked files on a new branch, push that "
            "branch and open a pull request against main. Refuses protected branch names, empty "
            "changes and paths outside the repository. Optionally links `Fixes #<issue_number>`. "
            "This is the only tool that pushes."
        ),
        "inputSchema": {
            "type": "object",
            "properties": {
                "branch": {"type": "string"},
                "title": {"type": "string"},
                "body": {"type": "string"},
                "commit_message": {"type": "string"},
                "files": {
                    "type": "array",
                    "items": {"type": "string"},
                    "minItems": 1,
                },
                "issue_number": {"type": "integer", "minimum": 1},
                "base": {"type": "string"},
                "draft": {"type": "boolean"},
            },
            "required": ["branch", "title", "commit_message", "files"],
            "additionalProperties": False,
        },
    },
]


class ToolError(Exception):
    """A failure the agent should read and act on, not a protocol error."""


def log(message: str) -> None:
    print(f"[{SERVER_NAME}] {message}", file=sys.stderr, flush=True)


def run(args, timeout=120, cwd=None):
    return subprocess.run(
        args,
        cwd=str(cwd or REPO_ROOT),
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
        timeout=timeout,
    )


def git(args, timeout=120):
    return run(["git", *args], timeout=timeout)


def tail(text: str, limit: int) -> str:
    if len(text) <= limit:
        return text
    return (
        f"... truncated, showing the last {limit} of {len(text)} characters ...\n"
        + text[-limit:]
    )


def resolve_path(raw: str) -> Path:
    if not raw or not raw.strip():
        raise ToolError("path is empty")
    candidate = Path(raw)
    if not candidate.is_absolute():
        candidate = REPO_ROOT / candidate
    resolved = candidate.resolve()
    try:
        resolved.relative_to(REPO_ROOT)
    except ValueError:
        raise ToolError(f"'{raw}' is outside the repository") from None
    parts = set(resolved.relative_to(REPO_ROOT).parts)
    if parts & BLOCKED_PATH_PARTS:
        raise ToolError(f"'{raw}' is inside a directory this server does not touch")
    if resolved.name in BLOCKED_FILE_NAMES or resolved.name.endswith(BLOCKED_SUFFIXES):
        raise ToolError(f"'{raw}' looks like a secret or signing file; refusing to touch it")
    return resolved


def gradle_command(tasks):
    wrapper = "gradlew.bat" if os.name == "nt" else "./gradlew"
    cmd = [str(REPO_ROOT / wrapper), *tasks, "--no-daemon"]
    aapt2_override = (
        os.environ.get("OMNISHIZUKU_AAPT2")
        or os.environ.get("AAPT2_OVERRIDE")
        or ""
    ).strip()
    if aapt2_override:
        cmd.append(f"-Pandroid.aapt2FromMavenOverride={aapt2_override}")
    return cmd


def _gh_json(args, timeout=120):
    result = run(["gh", *args], timeout=timeout)
    if result.returncode != 0:
        raise ToolError(f"gh {args[0]} failed: {result.stderr.strip() or result.stdout.strip()}")
    raw = (result.stdout or "").strip()
    return json.loads(raw) if raw else None


def tool_repo_status(_args):
    branch = git(["rev-parse", "--abbrev-ref", "HEAD"]).stdout.strip()
    status = git(["status", "--short", "--branch"]).stdout.strip()
    ahead_behind = ""
    ab = git(["rev-list", "--left-right", "--count", f"origin/{branch}...HEAD" if branch != "HEAD" else "HEAD...HEAD"])
    if ab.returncode == 0 and ab.stdout.strip():
        behind, ahead = ab.stdout.split()
        ahead_behind = f"{ahead} ahead, {behind} behind origin/{branch}"
    return {"branch": branch, "status": status, "divergence": ahead_behind}


def tool_repo_diff(args):
    limit = int(args.get("max_chars") or 20000)
    stat = git(["diff", "--stat"]).stdout.strip()
    patch = git(["diff", "--", "."]).stdout
    staged = git(["diff", "--cached", "--stat"]).stdout.strip()
    text = []
    if stat:
        text.append(f"Unstaged stat:\n{stat}")
    if staged:
        text.append(f"Staged stat:\n{staged}")
    if not text:
        text.append("No uncommitted changes.")
    if patch:
        text.append("Patch:\n" + tail(patch, limit))
    return "\n\n".join(text)


def tool_list_issues(args):
    state = args.get("state") or "open"
    limit = int(args.get("limit") or 10)
    command = [
        "issue",
        "list",
        f"--state={state}",
        f"--limit={limit}",
        "--json",
        "number,title,state,labels,author,updatedAt,url",
    ]
    label = (args.get("label") or "").strip()
    if label:
        command.extend(["--label", label])
    issues = _gh_json(command) or []
    if not issues:
        return f"No {state} issues found."
    lines = []
    for item in issues:
        labels = ",".join(lbl.get("name", "") for lbl in (item.get("labels") or [])) or "-"
        author = (item.get("author") or {}).get("login") or "-"
        lines.append(
            f"#{item.get('number')} | {item.get('state')} | {item.get('title')} | "
            f"labels:{labels} | @{author} | {item.get('updatedAt')} | {item.get('url')}"
        )
    return "\n".join(lines)


def tool_get_issue(args):
    issue_number = int(args["issue_number"])
    limit = int(args.get("max_chars") or 20000)
    data = _gh_json(
        [
            "issue",
            "view",
            str(issue_number),
            "--json",
            "number,title,body,state,labels,comments,url",
        ]
    )
    if not data:
        raise ToolError(f"Issue #{issue_number} returned no data.")
    labels = ", ".join(lbl.get("name", "") for lbl in (data.get("labels") or [])) or "(none)"
    parts = [
        f"Issue #{data.get('number')}: {data.get('title')}",
        f"State: {data.get('state')} | Labels: {labels}",
        f"URL: {data.get('url')}",
        "",
        "## Body",
        (data.get("body") or "").strip() or "(empty)",
    ]
    comments = data.get("comments") or []
    if comments:
        parts.extend(["", f"## Comments ({len(comments)})"])
        for c in comments:
            author = (c.get("author") or {}).get("login") or "unknown"
            parts.append(f"### @{author} ({c.get('createdAt', '')})\n{(c.get('body') or '').strip()}")
    text = "\n".join(parts)
    if len(text) > limit:
        return f"... truncated to {limit} characters ...\n" + text[:limit]
    return text


def tool_list_pull_requests(args):
    state = args.get("state") or "open"
    limit = int(args.get("limit") or 10)
    prs = _gh_json(
        [
            "pr",
            "list",
            f"--state={state}",
            f"--limit={limit}",
            "--json",
            "number,title,state,isDraft,headRefName,updatedAt,url",
        ]
    ) or []
    if not prs:
        return f"No {state} pull requests found."
    lines = []
    for item in prs:
        draft_tag = " (draft)" if item.get("isDraft") else ""
        lines.append(
            f"#{item.get('number')} | {item.get('state')}{draft_tag} | "
            f"{item.get('headRefName')} | {item.get('title')} | {item.get('url')}"
        )
    return "\n".join(lines)


def tool_list_failed_runs(args):
    status = args.get("status") or "failure"
    limit = int(args.get("limit") or 10)
    command = [
        "gh",
        "run",
        "list",
        f"--limit={limit}",
        "--json",
        "databaseId,name,workflowName,headBranch,headSha,conclusion,status,createdAt,url",
    ]
    if status != "all":
        command.append(f"--status={status}")
    result = run(command, timeout=120)
    if result.returncode != 0:
        raise ToolError(f"gh run list failed: {result.stderr.strip() or result.stdout.strip()}")
    runs = json.loads(result.stdout or "[]")
    if not runs:
        return f"No {status} runs found."
    lines = []
    for item in runs:
        lines.append(
            f"{item.get('databaseId')} | {item.get('workflowName') or item.get('name')} | "
            f"{item.get('status')}/{item.get('conclusion') or '-'} | "
            f"{item.get('headBranch')} @ {(item.get('headSha') or '')[:8]} | "
            f"{item.get('createdAt')} | {item.get('url')}"
        )
    return "\n".join(lines)


def tool_get_run_log(args):
    run_id = int(args["run_id"])
    limit = int(args.get("max_chars") or 20000)
    failed = run(["gh", "run", "view", str(run_id), "--log-failed"], timeout=180)
    text = failed.stdout.strip()
    source = "failed steps"
    if failed.returncode != 0 or not text:
        full = run(["gh", "run", "view", str(run_id), "--log"], timeout=240)
        if full.returncode != 0:
            raise ToolError(
                f"gh run view {run_id} failed: "
                f"{full.stderr.strip() or failed.stderr.strip() or 'no output'}"
            )
        text = full.stdout.strip()
        source = "full log"
    if not text:
        return f"Run {run_id} produced no log output ({source})."
    return f"Log source: {source}\n\n" + tail(text, limit)


def tool_list_run_jobs(args):
    run_id = int(args["run_id"])
    result = run(
        [
            "gh",
            "run",
            "view",
            str(run_id),
            "--json",
            "jobs",
            "--jq",
            '.jobs[] | "\\(.name) | \\(.status)/\\(.conclusion // "-") | \\(.url)"',
        ],
        timeout=120,
    )
    if result.returncode != 0:
        raise ToolError(f"gh run view failed: {result.stderr.strip()}")
    return result.stdout.strip() or "No jobs reported."


def tool_read_file(args):
    path = resolve_path(args["path"])
    limit = int(args.get("max_chars") or 20000)
    if not path.is_file():
        raise ToolError(f"'{args['path']}' is not a file")
    try:
        text = path.read_text(encoding="utf-8")
    except UnicodeDecodeError:
        raise ToolError(f"'{args['path']}' is not a UTF-8 text file") from None
    if len(text) > limit:
        return f"... truncated to {limit} characters ...\n" + text[:limit]
    return text


def tool_search_code(args):
    pattern = args["pattern"]
    glob = args.get("glob")
    max_results = int(args.get("max_results") or 80)
    try:
        rg = run(
            [
                "rg",
                "--line-number",
                "--no-heading",
                "--color=never",
                "--max-count",
                str(max_results),
            ]
            + (["--glob", glob] if glob else [])
            + [pattern, "."],
            timeout=120,
        )
        if rg.returncode == 0 and rg.stdout.strip():
            return rg.stdout.strip()
    except FileNotFoundError:
        # ripgrep is optional; git grep is part of every checkout.
        pass

    gg = run(["git", "grep", "-n", "-I", "-E", pattern, "--", glob or "."], timeout=120)
    if gg.returncode == 0 and gg.stdout.strip():
        return gg.stdout.strip()
    return "No matches."


def tool_edit_file(args):
    path = resolve_path(args["path"])
    old_text = args["old_text"]
    new_text = args["new_text"]
    if not path.is_file():
        raise ToolError(f"'{args['path']}' is not a file")
    if not old_text:
        raise ToolError("old_text must not be empty")
    try:
        text = path.read_text(encoding="utf-8")
    except UnicodeDecodeError:
        raise ToolError(f"'{args['path']}' is not a UTF-8 text file") from None
    count = text.count(old_text)
    if count == 0:
        raise ToolError(f"old_text was not found in '{args['path']}'")
    if count > 1:
        raise ToolError(
            f"old_text matched {count} times in '{args['path']}'; include more context to match uniquely"
        )
    updated = text.replace(old_text, new_text, 1)
    path.write_text(updated, encoding="utf-8", newline="\n")
    return f"Edited {path.relative_to(REPO_ROOT)} (1 replacement)."


def tool_write_file(args):
    path = resolve_path(args["path"])
    content = args["content"]
    path.parent.mkdir(parents=True, exist_ok=True)
    existing = path.read_text(encoding="utf-8") if path.is_file() else None
    if existing == content:
        return f"{args['path']} already has that content; nothing written."
    path.write_text(content, encoding="utf-8", newline="\n")
    return f"Wrote {len(content)} characters to {path.relative_to(REPO_ROOT)}."


def tool_run_checks(args):
    task = args["task"]
    if task not in CHECKS:
        raise ToolError(
            f"unknown check '{task}'; choose one of: {', '.join(sorted(CHECKS))}"
        )
    timeout = int(args.get("timeout_seconds") or 2400)
    command = gradle_command(CHECKS[task])
    java_home = os.environ.get("JAVA_HOME")
    result = run(command, timeout=timeout)
    output = tail((result.stdout or "") + (result.stderr or ""), 8000)
    header = (
        f"task: {task}\ncommand: {' '.join(CHECKS[task])}\n"
        f"exit: {result.returncode}\nJAVA_HOME: {java_home or '(unset)'}\n"
    )
    return header + "\n" + output


def tool_create_fix_pr(args):
    branch = str(args["branch"]).strip()
    title = str(args["title"]).strip()
    message = str(args["commit_message"]).strip()
    body = str(args.get("body") or "").strip()
    files = [str(f) for f in args["files"]]
    issue_number = args.get("issue_number")
    base = str(args.get("base") or "main").strip()
    draft = bool(args.get("draft", True))

    if not BRANCH_RE.match(branch):
        raise ToolError("branch must be 3-80 characters of letters, digits, '.', '_', '/' or '-'")
    if branch.lower() in PROTECTED_BRANCHES or branch.lower().startswith("release/"):
        raise ToolError("refusing to commit to a protected branch; pick a fix branch name")
    if not BRANCH_RE.match(base):
        raise ToolError("base branch name is invalid")
    if git(["rev-parse", "--verify", "--quiet", branch]).returncode == 0:
        raise ToolError(f"branch '{branch}' already exists locally")
    remote = git(["ls-remote", "--exit-code", "--heads", "origin", branch])
    if remote.returncode == 0:
        raise ToolError(f"branch '{branch}' already exists on origin")
    if not message:
        raise ToolError("commit_message is empty")

    resolved = []
    for raw in files:
        path = resolve_path(raw)
        rel = path.relative_to(REPO_ROOT).as_posix()
        if not path.exists():
            tracked = git(["ls-files", "--error-unmatch", "--", rel])
            if tracked.returncode != 0:
                raise ToolError(f"'{raw}' does not exist and is not tracked by git")
        resolved.append(rel)

    orig_branch = git(["rev-parse", "--abbrev-ref", "HEAD"]).stdout.strip()
    checkout = git(["checkout", "-b", branch])
    if checkout.returncode != 0:
        raise ToolError(f"could not create branch: {checkout.stderr.strip()}")

    def _rollback_branch() -> None:
        if orig_branch and orig_branch != "HEAD":
            git(["checkout", orig_branch])
        git(["branch", "-D", branch])

    add = git(["add", "-A", "--", *resolved])
    if add.returncode != 0:
        _rollback_branch()
        raise ToolError(f"git add failed: {add.stderr.strip()}")

    if git(["diff", "--cached", "--quiet"]).returncode == 0:
        _rollback_branch()
        raise ToolError("nothing staged: the listed files are unchanged")

    commit = git(["commit", "-m", message])
    if commit.returncode != 0:
        git(["reset"])
        _rollback_branch()
        raise ToolError(f"git commit failed: {commit.stderr.strip() or commit.stdout.strip()}")

    push = git(["push", "-u", "origin", branch], timeout=300)
    if push.returncode != 0:
        raise ToolError(
            f"branch '{branch}' committed locally but git push failed: "
            f"{push.stderr.strip() or push.stdout.strip()}"
        )

    pr_body = body or f"Automated fix.\n\nCommit: {commit.stdout.strip()}"
    if issue_number is not None:
        ref = f"#{int(issue_number)}"
        if not re.search(rf"(?i)\b(?:fix(?:e[sd])?|close[sd]?|resolve[sd]?)\s+{re.escape(ref)}\b", pr_body):
            pr_body = f"{pr_body}\n\nFixes {ref}"

    pr_command = [
        "gh",
        "pr",
        "create",
        "--base",
        base,
        "--head",
        branch,
        "--title",
        title,
        "--body",
        pr_body,
    ]
    if draft:
        pr_command.append("--draft")
    pr = run(pr_command, timeout=180)
    if pr.returncode != 0:
        raise ToolError(
            f"branch pushed, but gh pr create failed: {pr.stderr.strip() or pr.stdout.strip()}"
        )

    diffstat = git(["diff", "--stat", "HEAD^", "HEAD"]).stdout.strip()
    return "\n".join(
        part
        for part in (
            f"Branch: {branch}",
            f"Commit: {commit.stdout.strip().splitlines()[0] if commit.stdout.strip() else ''}",
            diffstat,
            f"Pull request: {pr.stdout.strip()}",
            "CI runs on the pull request; open its checks to confirm the fix.",
        )
        if part
    )


HANDLERS = {
    "repo_status": tool_repo_status,
    "repo_diff": tool_repo_diff,
    "list_issues": tool_list_issues,
    "get_issue": tool_get_issue,
    "list_pull_requests": tool_list_pull_requests,
    "list_failed_runs": tool_list_failed_runs,
    "get_run_log": tool_get_run_log,
    "list_run_jobs": tool_list_run_jobs,
    "read_file": tool_read_file,
    "search_code": tool_search_code,
    "edit_file": tool_edit_file,
    "write_file": tool_write_file,
    "run_checks": tool_run_checks,
    "create_fix_pr": tool_create_fix_pr,
}


def make_result(payload, is_error=False):
    text = payload if isinstance(payload, str) else json.dumps(payload, indent=2, ensure_ascii=False)
    return {"content": [{"type": "text", "text": text}], "isError": is_error}


def handle(request):
    method = request.get("method")
    params = request.get("params") or {}
    request_id = request.get("id")

    if method == "initialize":
        return {
            "jsonrpc": "2.0",
            "id": request_id,
            "result": {
                "protocolVersion": PROTOCOL_VERSION,
                "capabilities": {"tools": {"listChanged": False}},
                "serverInfo": {"name": SERVER_NAME, "version": SERVER_VERSION},
                "instructions": (
                    "Fix GitHub issues or failing OmniShizuku builds. Loop: "
                    "(list_issues/get_issue or list_failed_runs/list_run_jobs/get_run_log) -> "
                    "search_code/read_file -> edit_file/write_file -> run_checks -> create_fix_pr. "
                    "create_fix_pr is the only tool that pushes, and it always opens a pull request "
                    "on a new branch instead of pushing directly to main."
                ),
            },
        }

    if method in ("notifications/initialized", "initialized"):
        return None

    if method == "ping":
        return {"jsonrpc": "2.0", "id": request_id, "result": {}}

    if method == "tools/list":
        return {"jsonrpc": "2.0", "id": request_id, "result": {"tools": TOOLS}}

    if method == "tools/call":
        name = params.get("name")
        arguments = params.get("arguments") or {}
        handler = HANDLERS.get(name)
        if handler is None:
            return {
                "jsonrpc": "2.0",
                "id": request_id,
                "result": make_result(f"Unknown tool: {name}", is_error=True),
            }
        try:
            payload = handler(arguments)
            return {"jsonrpc": "2.0", "id": request_id, "result": make_result(payload)}
        except ToolError as error:
            return {"jsonrpc": "2.0", "id": request_id, "result": make_result(str(error), True)}
        except subprocess.TimeoutExpired as error:
            return {
                "jsonrpc": "2.0",
                "id": request_id,
                "result": make_result(f"Command timed out: {error}", True),
            }
        except Exception as error:  # noqa: BLE001 - surfaced to the agent, not swallowed
            log(f"tool {name} crashed: {error!r}")
            return {
                "jsonrpc": "2.0",
                "id": request_id,
                "result": make_result(f"{type(error).__name__}: {error}", True),
            }

    if request_id is None:
        return None

    return {
        "jsonrpc": "2.0",
        "id": request_id,
        "error": {"code": -32601, "message": f"Method not found: {method}"},
    }


def main():
    log(f"serving {REPO_ROOT}")
    for line in sys.stdin:
        line = line.strip()
        if not line:
            continue
        try:
            request = json.loads(line)
        except json.JSONDecodeError as error:
            log(f"ignoring unparsable line: {error}")
            continue
        response = handle(request)
        if response is not None:
            sys.stdout.write(json.dumps(response, ensure_ascii=False) + "\n")
            sys.stdout.flush()


if __name__ == "__main__":
    main()
