# Release Engineering

## 1. Branch & Promotion Flow
- **Protected Promotion Path:** Feature branches -> `dev` -> `main` (enforced by `.github/workflows/branch-policy.yml`).
- **Beta Releases:** `.github/workflows/beta-promotion.yml` builds signed APKs/AABs from `dev`, verifies signatures with `apksigner`, runs `scripts/verify_apk_static.py`, and publishes a GitHub prerelease.
- **Stable Releases:** `.github/workflows/release.yml` requires:
  1. Repository owner verification (`krishna3163`).
  2. A published beta prerelease that has completed a **24-hour soak**.
  3. Exact tree match between the tested beta commit and `main`.
  4. All mandatory workflows (`verify-android.yml`, `comprehensive-test-matrix.yml`, `android-instrumentation.yml`, `codeql.yml`, `apk-build.yml`) passing on the beta commit.
  5. Zero open `release-blocker` issues.
  6. Explicit `confirm_release_ready: true` dispatch input.

## 2. Signing & Artifact Validation
- Release signing credentials are supplied exclusively via GitHub Actions secrets (`RELEASE_KEYSTORE_BASE64`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`, `RELEASE_STORE_PASSWORD`) and deleted in an `if: always()` cleanup step.
- `scripts/verify_apk_static.py` validates APK structure and checks `mapping.txt` to ensure R8 did not leak bootclasspath classes (`org/xmlpull/**`, `android/content/res/XmlResourceParser`, `android/util/AttributeSet`).
- `scripts/prepare_release_assets.py` formats release notes and stages per-ABI and universal APKs + AAB.
