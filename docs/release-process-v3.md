# OmniShizuku 3.x release process

## Development builds

Push development work to `dev`. `Build Android APK` creates versioned debug APK artifacts for pushes and pull requests. It has no signing or publishing permissions. `Verify Android Changes`, `Comprehensive File & Feature Tests`, `Android Instrumentation`, and CodeQL run against the same commit. Failed checks create one tracked issue and ask GitHub Copilot coding agent to prepare a draft pull request when configured.

## Beta builds

`Promote tested dev build to beta` checks once per hour. It promotes only the current `dev` commit, after all four required workflows succeeded for that exact commit and their successful runs are at least 24 hours old. It reruns unit tests, builds and verifies signed APKs and an AAB, then waits at the `beta-release` environment before publishing a GitHub prerelease. Configure required reviewers there to approve beta signing. A newer `dev` push restarts the 24-hour window. Beta releases do not replace the stable update channel.

## Stable builds

Run `Publish stable release` manually after the 3.x work is complete and reviewed. The workflow accepts unused stable semantic versions from `v3.0.0` onward, pins the build to the exact `main` commit whose Android, instrumentation, comprehensive-test, and CodeQL runs have all been green for at least 24 hours, reruns tests, signs and verifies the release outputs, and publishes the stable release. The general APK workflow cannot publish a release from a tag push. Configure the GitHub `stable-release` environment with required reviewers to add an explicit final approval gate.

## GitHub setup required

Add these repository secrets for signed beta and stable builds:

- `RELEASE_KEYSTORE_BASE64`
- `RELEASE_KEY_ALIAS`
- `RELEASE_KEY_PASSWORD`
- `RELEASE_STORE_PASSWORD`

To enable automated CI fixes, enable GitHub Copilot coding agent for the repository and add `COPILOT_PAT` with the documented permissions in `.github/workflows/copilot-auto.yml`. The agent is asked to open a draft PR; it does not merge or push directly to `main` or `dev`.

Google Jules is currently read-only and is scheduled to wind down on December 31, 2026. Use the CI auto-fix workflow instead while Jules is unavailable.

## Crash reports and user logs

Logs stay on the device until the user chooses to export or share them. CI artifacts contain build logs and test reports for a limited retention period; the app does not send crash logs to a hosted service automatically.
