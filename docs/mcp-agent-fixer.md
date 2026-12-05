# MCP Agent Fixer

A local MCP server that lets any AI agent inspect open **GitHub issues** or **failing CI builds**, read and surgically patch the code, verify compilation and unit tests, and open a pull request on this repository — without a cloud runner and without ever pushing directly to protected branches like `main`.

- Server: [`tools/mcp/omnishizuku-fixer/server.py`](../tools/mcp/omnishizuku-fixer/server.py) ([`labs_tools.py`](../tools/mcp/omnishizuku-fixer/labs_tools.py))
- Unit tests: [`tools/mcp/omnishizuku-fixer/test_server.py`](../tools/mcp/omnishizuku-fixer/test_server.py)
- Client config: [`.mcp.json`](../.mcp.json) at the repository root
- Dependencies: Python 3.10+ standard library, `git`, and the `gh` CLI (plus optional `adb` for live device checks). Nothing extra to install.

## What it is for

1. **Fix issues & failing CI builds**: inspect GitHub Issues or Actions failures, patch surgically, run Gradle checks, and open a PR.
2. **Build & test custom Labs from any use case**: check if a requested feature works on OmniShizuku (Shizuku ADB shell vs Root-only vs Device Owner vs Android API), test commands directly on a connected device via `adb` (`probe_adb`), generate full Labs boilerplate + tests (`scaffold_lab`), verify with `run_checks`, and open a PR.

```text
Fixes:
  list_issues / get_issue  OR  list_failed_runs / get_run_log
  -> search_code / read_file -> edit_file / write_file -> run_checks -> create_fix_pr

Custom Labs:
  get_project_guide / list_labs -> analyze_lab_use_case -> (optional probe_adb)
  -> scaffold_lab -> edit_file -> run_checks (labs-tests / compile) -> create_fix_pr
```

`create_fix_pr` is the only tool that pushes, and it pushes a **new branch** and opens a
**pull request** against `main` (automatically adding `Fixes #<issue_number>` when given).
The agent cannot push directly to `main`, `master`, `dev`, `nightly`, or `release/*`.

## Setup

```bash
# once, on the machine that also has the repository checked out
gh auth login          # needs repo + workflow scopes
gh auth status         # confirm

python tools/mcp/omnishizuku-fixer/server.py   # starts the stdio server; Ctrl+C to stop
```

The server prints a line to stderr (`serving /path/to/repo`) and then waits for JSON-RPC on
stdin. It is meant to be started by the MCP client, not by hand.

### Claude Code / Codex / Gemini CLI / Antigravity

`.mcp.json` is already in the repository root:

```json
{
  "mcpServers": {
    "omnishizuku-fixer": {
      "command": "python",
      "args": ["tools/mcp/omnishizuku-fixer/server.py"],
      "env": {}
    }
  }
}
```

Approve the `omnishizuku-fixer` server when the client prompts, or point your client's MCP configuration at `.mcp.json` / `python tools/mcp/omnishizuku-fixer/server.py`.

### Cursor / VS Code Copilot

Add the same `omnishizuku-fixer` block to `.cursor/mcp.json` (Cursor) or `.vscode/mcp.json` (VS Code). If `python` is not on `PATH`, use the full path (Windows example: `C:\\Python315\\python.exe` or `py`). On Windows, if AGP's cached `aapt2` daemon fails to start, set `"OMNISHIZUKU_AAPT2": "C:\\Android\\Sdk\\build-tools\\37.0.0\\aapt2.exe"` inside `"env"`.

### Other clients

Any client that speaks MCP over stdio works: run `python tools/mcp/omnishizuku-fixer/server.py`
as the server command. Keep the working directory at the repository root or rely on the server
resolving it from its own path — it does not depend on the caller's cwd.

## Tools

| Tool | Arguments | What it does |
| --- | --- | --- |
| `repo_status` | — | Branch, divergence from `origin`, uncommitted files. |
| `repo_diff` | `max_chars?` | Unstaged and staged stat, plus a truncated patch. |
| `list_issues` | `state?`, `label?`, `limit?` | GitHub issues (`open` by default) to discover bug reports. |
| `get_issue` | `issue_number`, `max_chars?` | Full issue body, labels, URL, and comments. |
| `list_pull_requests` | `state?`, `limit?` | Existing PRs (`open` by default) to avoid duplicates. |
| `list_failed_runs` | `status?`, `limit?` | Recent Actions runs; failed ones by default. |
| `list_run_jobs` | `run_id` | Jobs of a run with status and URL, to name the failing job. |
| `get_run_log` | `run_id`, `max_chars?` | Failed-step log first, full log as fallback, tail-bounded. |
| `read_file` | `path`, `max_chars?` | Reads a UTF-8 text file inside the repo. |
| `search_code` | `pattern`, `glob?`, `max_results?` | `ripgrep`, falling back to `git grep`. |
| `edit_file` | `path`, `old_text`, `new_text` | Surgical single-occurrence search-and-replace edit. |
| `write_file` | `path`, `content` | Writes a whole UTF-8 repo file, creating directories. |
| `get_project_guide` | `topic?` | Live contributor paths, Shizuku/Root/DeviceOwner helpers, Gradle commands, and Labs guide. |
| `list_labs` | `category?`, `query?` | List built-in Labs from `FeatureRegistry.kt` with providers and `minApi`. |
| `analyze_lab_use_case` | `use_case`, `commands?`, `apis?`, `min_api?` | Check whether a use case works on OmniShizuku (`SHIZUKU_AND_ROOT` vs `ROOT_ONLY` vs `ANDROID_API_ONLY`), detect overlap, check `adb` device readiness. |
| `probe_adb` | `action`, `command?`, `serial?` | Run `devices`, safe `shell_check` commands on a real device, `install_debug`, or `logcat`. |
| `scaffold_lab` | `detail_name`, `title`, `category`, ... | Wire a new Lab across `Detail.kt`, `FeatureRegistry.kt`, `LabsScreen.kt`, `DetailHost.kt`, `labs_strings.xml`, Screen `.kt`, and Unit Test `.kt` (`dry_run` supported). |
| `run_checks` | `task`, `timeout_seconds?` | `compile`, `unit-tests`, `all-tests`, `labs-tests`, or `assemble-debug` via Gradle. |
| `create_fix_pr` | `branch`, `title`, `commit_message`, `files[]`, `issue_number?`, `body?`, `base?`, `draft?` | Commit modified/new/deleted tracked files on a new branch, push, open a PR (`Fixes #<n>` when `issue_number` is set). |

### Built-in MCP Resources & Prompts

- **Resources**: `omnishizuku://guide/contributing`, `omnishizuku://guide/labs`, `omnishizuku://guide/mcp`
- **Prompts**: `fix-issue`, `fix-ci-error`, `create-custom-lab`

`run_checks` uses `gradlew` (or `gradlew.bat` on Windows) with `--no-daemon`, honours `JAVA_HOME`
and optional `OMNISHIZUKU_AAPT2` / `AAPT2_OVERRIDE`, and caps at one hour.

## Verifying the MCP server itself

```bash
python -m unittest discover -s tools/mcp/omnishizuku-fixer -v
```

## Safety rules built into the server

- **Paths are confined to the repository.** `..` escapes are rejected.
- **Secrets and build output are off limits.** `.env*`, `signing.properties`, `local.properties`,
  keystores, `.git`, `.gradle`, `build/` and `node_modules/` are refused by `write_file`.
- **Protected branches.** `create_fix_pr` refuses `main`, `master`, `dev`, `nightly`, `release/*`,
  and any branch that already exists locally or on `origin`.
- **No empty commits.** If the listed files have no changes, it rolls back and says so.
- **Targeted shell surface.** `run_checks` only runs the whitelisted Gradle verification tasks (`compile`, `unit-tests`, `all-tests`, `labs-tests`, `assemble-debug`); there is no arbitrary shell tool.
- **Honest failures.** Errors come back as `isError` results with the command's own stderr, so the
  agent sees the real reason instead of a success.

## Example prompts for an agent

**Fixing a GitHub issue:**

> Use the `omnishizuku-fixer` MCP server. Check `repo_status`, inspect issue #123 with
> `get_issue`, check `list_pull_requests` to make sure no PR is open for it yet, locate the cause,
> apply a minimal fix with `edit_file`, run `all-tests` or `assemble-debug`, and open a PR with
> `create_fix_pr` (`issue_number: 123`, branch `fix/issue-123-<slug>`).

**Fixing a failing CI build:**

> Use the `omnishizuku-fixer` MCP server. Find the latest failed CI run via `list_failed_runs`,
> read the failing job log with `get_run_log`, fix only the broken code, verify with `run_checks`,
> and open a draft PR on a branch named `fix/ci-<short-reason>`.

**Build and test a custom Lab from a use case:**

> Use the `omnishizuku-fixer` MCP server. I want a new Lab for inspecting active Android media
> sessions (`dumpsys media_session`). Call `get_project_guide`, `list_labs`, and
> `analyze_lab_use_case` to verify whether it works on OmniShizuku without root. If an adb
> device is connected, test the command via `probe_adb`. Then call `scaffold_lab`, customize the
> generated screen, run `labs-tests` and `compile` via `run_checks`, and open a draft PR on
> `feat/media-session-lab`.

Two habits worth stating in any prompt:

1. Read `repo_status` first, so a fix is never made on top of unrelated uncommitted work.
2. Only pass the exact files changed to `create_fix_pr`; unrelated working-tree changes stay uncommitted.

## Limitations

- **Nothing runs on its own.** The server is a set of tools; the agent must be asked (or scheduled)
  to use them. There is no daemon watching CI.
- **It fixes what it is told to fix.** There is no test triage, no flaky-test retry, no automatic
  merge of green PRs.
- **Local only.** It uses the machine's `gh` login and checked-out repository; CI runs on the PR
  that it opens.
- **No AAB/APK uploads.** Artifacts are produced by the existing workflows, not by this server.
- **Long builds.** `run_checks` on a cold cache is what makes the loop slow; prefer a focused
  compile over a full test run for small fixes.
