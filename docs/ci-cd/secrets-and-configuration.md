# OmniShizuku — CI/CD Secrets, Variables & Configuration Reference

## Overview
This document records the GitHub Actions secrets and repository variables used by the OmniShizuku CI/CD infrastructure, their sensitivity, and behavior when absent.

---

## 1. Secrets Reference Catalog

| Secret Name | Associated Workflows | Required / Optional | Sensitivity | Fallback When Absent |
| :--- | :--- | :--- | :--- | :--- |
| `RELEASE_KEYSTORE_BASE64` | `release.yml`, `apk-build.yml` | Required for non-PR release builds | Critical | Release build fails before Gradle; pull-request and debug builds do not receive it |
| `RELEASE_KEY_ALIAS` | `release.yml`, `apk-build.yml` | Required for non-PR release builds | High | Release build fails before Gradle |
| `RELEASE_KEY_PASSWORD` | `release.yml`, `apk-build.yml` | Required for non-PR release builds | Critical | Release build fails before Gradle |
| `RELEASE_STORE_PASSWORD` | `release.yml`, `apk-build.yml` | Required for non-PR release builds | Critical | Release build fails before Gradle |
| `JULES_API_KEY` | None in this checkout | Unused | Critical | No Jules workflow or script exists to consume it |
| `GEMINI_API_KEYS` | `ai-triage.yml` | Optional | High | Skips AI triage step with a `::notice` without failing the workflow |
| `MODERATION_TOKEN` | `ai-triage.yml` | Optional | High | Operates in "soft" moderation mode (redact & close without deletion) |
| `NS_TOKEN` | `nowsecure.yml`, `nowsecure-mobile-sbom.yml` | Optional | High | Skips scan & upload; issues warning notice |
| `APPKNOX_ACCESS_TOKEN` | `appknox.yml` | Optional | High | Skips scan & upload; issues warning notice |
| `ZSCAN_CLIENT_SECRET` | `zscan.yml` | Optional | High | Skips scan & upload; issues warning notice |
| `CX_CLIENT_ID` | `checkmarx-one.yml` | Optional | Medium | Skips Checkmarx scan; issues notice |
| `CX_CLIENT_SECRET` | `checkmarx-one.yml` | Optional | High | Skips Checkmarx scan; issues notice |
| `CX_TENANT` | `checkmarx-one.yml` | Optional | Low | Skips Checkmarx scan; issues notice |
| `CODACY_PROJECT_TOKEN` | `codacy.yml` | Optional | High | Runs default open rules; guards SARIF upload |
| `NEURALEGION_TOKEN` | `neuralegion.yml` | Optional | High | Skips DAST scan; issues warning notice |
| `BLACKDUCKSCA_TOKEN` | `black-duck-security-scan-ci.yml` | Optional | High | Skips Black Duck SCA; issues notice |
| `COVERITY_PASSPHRASE` | `black-duck-security-scan-ci.yml` | Optional | High | Skips Coverity scan |
| `POLARIS_ACCESS_TOKEN`| `black-duck-security-scan-ci.yml` | Optional | High | Skips Polaris scan |
| `SRM_API_KEY` | `black-duck-security-scan-ci.yml` | Optional | High | Skips SRM scan |

---

## 2. Repository Variables Catalog

| Variable Name | Associated Workflows | Required / Optional | Purpose |
| :--- | :--- | :--- | :--- |
| `NOWSECURE_GROUP_ID` | `nowsecure.yml`, `nowsecure-mobile-sbom.yml` | Optional | Platform group ID for NowSecure vulnerability dashboard |
| `ZSCAN_CLIENT_ID` | `zscan.yml` | Optional | Zimperium client identification string |
| `ZSCAN_CLIENT_ENV` | `zscan.yml` | Optional | Zimperium tenant environment (`default` if omitted) |
| `BLACKDUCKSCA_URL` | `black-duck-security-scan-ci.yml` | Optional | Server URL for Black Duck SCA endpoint |
| `COVERITY_URL` | `black-duck-security-scan-ci.yml` | Optional | Server URL for Coverity static analysis |
| `POLARIS_SERVER_URL` | `black-duck-security-scan-ci.yml` | Optional | Server URL for Polaris DevSecOps hub |
| `SRM_URL` | `black-duck-security-scan-ci.yml` | Optional | Server URL for Software Risk Manager |

---

## 3. Release Signing

The existing repository secrets are consumed by `apk-build.yml` and the owner-gated `release.yml`. The keystore is decoded under the runner temporary directory; passwords and alias are injected only into the release Gradle step. Release builds fail if any signing input is absent or invalid. Debug builds always use the Android debug signing config and never require release secrets. Pull-request builds assemble debug only and do not receive signing secrets.

For local release builds, `signing.gradle` also supports the existing ignored root `signing.properties` format (`KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEYSTORE_ALIAS`, and `KEYSTORE_ALIAS_PASSWORD`).

## 4. Other Integrations

- `JULES_API_KEY` is not referenced: no Jules integration or automation script exists in this checkout.
- **AI Triage Setup:**
   - Add `GEMINI_API_KEYS`: Comma-separated Google Gemini API keys obtained from Google AI Studio.

