# OmniShizuku 3.x release and automation policy

## Branch flow

1. Create feature/fix/automation branches from `dev`.
2. Open pull requests into `dev`; CodeRabbit reviews each non-draft PR and CI builds a preview APK on every branch push.
3. Merge only after the required checks and review findings are resolved.
4. Every push to `dev` creates a versioned `dev` debug APK artifact and starts the Android, unit, instrumentation, static-analysis and security workflows.
5. Only `dev` may be promoted to `main`. The branch-policy workflow rejects pull requests from other branches directly into `main`.

GitHub branch protection is an account/repository setting and cannot be enabled by committing workflow files. In Settings -> Rules -> Rulesets, protect `main` and `dev`: require pull requests, require the branch-policy and CI checks, block force pushes/deletions, and restrict direct pushes to `main`. Keep `main` as the stable release source.

## Dev -> Beta

`Promote tested dev build to beta` checks hourly. It only promotes the current `dev` SHA when:
- APK build, Android verification, comprehensive module/unit tests, instrumentation/emulator tests, and CodeQL pass for that exact commit;
- every workflow actually triggered for that push is completed and green (skipped/neutral optional scanners do not block);
- the same successful required runs have completed at least 24 hours ago;
- no open issue is labelled `release-blocker`.

A new push to `dev` changes the SHA and restarts the 24-hour soak. Beta promotion rebuilds signed APKs/AAB from that exact SHA and publishes a GitHub prerelease. Configure the `beta-release` environment with required reviewers if a human approval is desired before publishing.

## Beta -> Stable

Stable publishing remains a manual owner-only action. Run `Publish stable release` only after beta has been available for at least 24 hours and the release has been tested. Supply the exact beta tag, a new stable semantic version, and the explicit release-ready confirmation.

The workflow verifies that:
- the beta is a real published prerelease and has completed its 24-hour soak;
- the beta source tree is identical to the current `main` tree (so untested changes cannot slip into stable);
- all required CI/build/instrumentation/security checks passed for the beta SHA;
- no open `release-blocker` issues remain.

The signed stable APKs/AAB are built from the exact beta-tested commit, not from an untested later commit. Stable tags are immutable. Configure the `stable-release` environment with required reviewers for a final approval gate.

## AI coding and review bots

- **Google Jules:** no longer a usable coding agent. Google made it read-only on November 11, 2026 and announced it will wind down on December 31, 2026.
- **GitHub Copilot coding agent:** `agent-autofix.yml` creates a focused issue after failed Android/security workflows and assigns Copilot to prepare a draft PR against the failed branch. `jules-autofix.yml` is now a daily queue sweep for unassigned bug/CI issues. Agents must not push directly to `dev` or `main`, merge PRs, or touch release signing secrets.
- **CodeRabbit:** `.coderabbit.yaml` enables automatic incremental reviews on PRs targeting `dev` and `main`. CodeRabbit is a reviewer, not the code-writing/fixing agent; Copilot handles authorized fixes.

One-time setup:
- Enable GitHub Copilot coding agent for this repository.
- Add repository secret `COPILOT_PAT` using a Copilot-enabled user token with repository metadata read and Actions, Contents, Issues and Pull requests write permissions.
- Install/enable the CodeRabbit GitHub App for this repository. The YAML config alone cannot install the app or grant access.
- Keep AI-generated changes in draft PRs; run the same CI gates before merging.

## Required release secrets and environments

Add repository secrets:
- `RELEASE_KEYSTORE_BASE64`
- `RELEASE_KEY_ALIAS`
- `RELEASE_KEY_PASSWORD`
- `RELEASE_STORE_PASSWORD`
- `COPILOT_PAT`

Configure `beta-release` and `stable-release` GitHub environments. Store signing secrets at the narrowest scope practical and require approvals for stable publishing.

## Crash reporting and privacy

Crash details remain on-device by default. The existing crash dialog keeps both user-controlled options:
- **Send with Gmail:** opens Gmail pre-addressed to the maintainer with the diagnostic attachment; the user reviews and taps Send.
- **Export logs:** opens the Android share sheet so the user chooses another app/destination.

The reporter's suggestion is being adopted as an optional future remote path: GlitchTip is the preferred first integration because it publishes explicit Android/Sentry SDK setup guidance. Remote reporting must be a separate, explicit opt-in, disabled by default, and must never replace or hide Gmail/manual export. Only a minimal crash event should be sent; full logcat, email addresses, user content, and raw diagnostic attachments stay local unless the user explicitly shares them. The GlitchTip DSN and consent UI must be configured before enabling any network transmission. Implementation is tracked in [issue #169](https://github.com/krishna3163/OmniShizuku/issues/169).
