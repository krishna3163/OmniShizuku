# OmniShizuku Design System — Phase 7 Testing Guide

## Included Tests
- **Unit & Token Delegation Tests**: `manager/src/test/java/moe/shizuku/manager/ui/theme/OmniDesignTokensTest.kt`
- **Compose UI, Theme, State & Accessibility Tests**: `manager/src/androidTest/java/moe/shizuku/manager/ui/components/OmniDesignSystemComposeTest.kt`

## Run Commands
```bash
# Unit & token tests (JVM)
./gradlew :manager:testDebugUnitTest --tests "moe.shizuku.manager.ui.theme.OmniDesignTokensTest"

# Compose UI & accessibility tests (device/emulator)
./gradlew :manager:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=moe.shizuku.manager.ui.components.OmniDesignSystemComposeTest
```

## Screenshot Regression Note
No extra dependency (Paparazzi/Roborazzi) was added to `manager/build.gradle` to keep build setup lean. To enable automated screenshot diffs later, add either Paparazzi or Roborazzi in a dedicated PR and snapshot `OmniComponentGalleryScreen` across Light, Dark, and AMOLED themes.
