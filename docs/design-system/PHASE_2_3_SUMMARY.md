# OmniShizuku Design System — Phase 2 & Phase 3

## Phase 2: Central Token Consolidation
- Added `ui/theme/Dimensions.kt`: `OmniDimensions`, `OmniIconSizes`, `OmniTouchTargets`.
- Updated `ui/theme/Tokens.kt`: exposed `dimensions`, `iconSizes`, and `touchTargets` on `OmniDesignTokens`.
- Updated `ui/theme/OmniTokens.kt`: delegated spacing, hairline width, touch targets, icon sizes, dimensions, and motion durations to `OmniDesignTokens` while preserving 100% backward compatibility.

## Phase 3: Unified Wrappers & Missing Components
- `ui/components/actions/OmniUnifiedActions.kt`: `OmniButton`, `OmniIconButton`, `OmniFAB`, `OmniSplitButton`, `OmniActionMenu`.
- `ui/components/containment/OmniUnifiedContainers.kt`: `OmniCard`, `OmniSurface`, `OmniGlassSurface`.
- `ui/components/communication/OmniAlert.kt`: `OmniAlert`.
- `ui/components/progress/OmniProgressExtras.kt`: `OmniSkeleton`, `OmniDownloadProgress`.
- `ui/components/selection/OmniSelectionExtras.kt`: `OmniRadioButton`, `OmniSlider`, `OmniSegmentedControl`.
- `ui/components/textinput/OmniDropdown.kt`: `OmniDropdown`.
- `ui/components/feedback/OmniFeedback.kt`: `OmniDialog`, `OmniBottomSheet`, `OmniConfirmation`, `OmniTooltip`.

## Verification Checklist
Run in Android Studio / CI (not executed in sandbox without Android SDK):
1. `./gradlew :manager:compileDebugKotlin`
2. `./gradlew :manager:testDebugUnitTest`
3. Check `OmniConfirmDialog` parameter names if `destructive` differs on your branch.
