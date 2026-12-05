# Contributing Guidelines

Thank you for contributing to the OmniShizuku repository. Please follow these guidelines to ensure a smooth review process.

## Issue Reporting
- **Use Templates:** Use the provided GitHub Issue templates and fill them out completely.
- **Search for Duplicates:** Search open and closed issues before posting. An automated bot flags similar issues.
- **Provide Text Logs:** Provide logs as text in Markdown code blocks (```log). Do not upload screenshots of text logs.
- **Provide Reproduction Steps:** Include clear, step-by-step instructions to reproduce the issue.

## Pull Requests
- **Scope:** Keep PRs focused on a single issue or feature.
- **Compile and Test:** Ensure the code compiles and tests pass (`./gradlew :common:testDebugUnitTest :database:testDebugUnitTest :server:testDebugUnitTest :manager:testDebugUnitTest :manager:assembleDebug --no-daemon`) without introducing warnings.
- **Architecture:** Follow the existing architecture. This fork uses Jetpack Compose, Material 3 Expressive, and targets Android 16/17 SDKs. Use `enableEdgeToEdge()` for window insets.
- **UI Changes:** Include before and after screenshots (or a video) for UI changes.
- **Git History:** Squash commits into logical units with clear messages.

## Code Style
- Follow standard Kotlin idioms.
- Use state hoisting and avoid deep nesting in Compose. Use `ShizukuExpressiveTheme`.
- Run internal linters before submitting.

## Contributing with AI Agents (MCP)

This repository includes an out-of-the-box Model Context Protocol server ([`.mcp.json`](.mcp.json) -> [`tools/mcp/omnishizuku-fixer/server.py`](tools/mcp/omnishizuku-fixer/server.py)) so any AI coding agent has everything needed to contribute:

- **Inspect & Fix Bugs/CI**: `list_issues`, `get_issue`, `list_failed_runs`, `get_run_log`, `search_code`, `read_file`, surgical `edit_file`, `run_checks`, and `create_fix_pr`.
- **Create & Test Custom Labs from Use Cases**: `get_project_guide`, `list_labs`, `analyze_lab_use_case` (evaluates Shizuku ADB vs Root-only vs Device Owner vs Android API compatibility), `probe_adb` (tests commands directly on an attached Android device), and `scaffold_lab` (wires `Detail.kt`, `FeatureRegistry.kt`, `LabsScreen.kt`, `DetailHost.kt`, `labs_strings.xml`, a Compose Screen, and a unit test).
- **Safe PR Workflow**: `create_fix_pr` refuses direct pushes to `main` and opens a PR on a new branch (auto-linking `Fixes #<issue_number>`).

See [docs/mcp-agent-fixer.md](docs/mcp-agent-fixer.md) for setup, full tool specs, and example prompts, and [docs/labs-guide.md](docs/labs-guide.md) when adding Labs features manually or via AI.

## Attention!

- Do not create a lot of branches in this repo. Use "dev" branch for fixes and new features.
- Do not use "main" branch before test and total check by Owner.
