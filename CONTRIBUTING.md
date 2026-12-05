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

## Automated Fixes via MCP (for AI Agents)

This repository includes an out-of-the-box Model Context Protocol server ([`.mcp.json`](.mcp.json) -> [`tools/mcp/omnishizuku-fixer/server.py`](tools/mcp/omnishizuku-fixer/server.py)) so any AI coding agent can inspect open GitHub issues or failing CI runs, apply scoped fixes, run Gradle verification, and open a PR without ever pushing directly to `main`.

See [docs/mcp-agent-fixer.md](docs/mcp-agent-fixer.md) for setup, available tools, and example prompts, and [docs/labs-guide.md](docs/labs-guide.md) when adding Labs features.

## Attention!

- Do not create a lot of branches in this repo. Use "dev" branch for fixes and new features.
- Do not use "main" branch before test and total check by Owner.
