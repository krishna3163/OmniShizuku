# OmniShizuku Material 3 Expressive Design System

OmniShizuku targets **Jetpack Compose BOM `2026.12.00`** with **`androidx.compose.material3:material3:1.5.0`** (`ExperimentalMaterial3ExpressiveApi` enabled globally in `manager/build.gradle`).

## 1. Architecture

```text
manager/src/main/java/moe/shizuku/manager/ui/
├── theme/
│   ├── Color.kt         # Light, dark, AMOLED schemes + semantic colors (yellow brand accent)
│   ├── Shape.kt         # Varied expressive shape scale + segmented list shapes
│   ├── Type.kt          # Display-to-body typography hierarchy + monospace terminal style
│   ├── Spacing.kt       # 4dp spacing & elevation tokens (48dp min touch target)
│   ├── Motion.kt        # Spring/bezier specs + reduced-motion helper
│   ├── Tokens.kt        # Unified OmniDesignTokens facade
│   ├── OmniTokens.kt    # Existing token aliases (preserved for compatibility)
│   └── Theme.kt         # Existing ShizukuTheme / ThemeStore (preserved)
└── components/
    ├── actions/ExpressiveActions.kt
    ├── communication/ExpressiveCommunication.kt
    ├── containment/ExpressiveContainment.kt
    ├── navigation/ExpressiveNavigation.kt
    ├── selection/ExpressiveSelection.kt
    └── textinput/ExpressiveTextInput.kt
```

## 2. Core Principles
- **Brand identity**: crisp white/light and charcoal/dark tonal surfaces with amber-yellow (`#EAB308`) reserved for primary accents and key actions.
- **Shapes**: pill primary buttons, `20.dp` soft-square FABs, `24.dp` cards, `32.dp` dialogs, and segmented top/middle/bottom list radii.
- **Motion**: spring physics for press/spatial feedback, bezier easing for effects, and `rememberReducedMotionEnabled()` honoring `Settings.Global.ANIMATOR_DURATION_SCALE`.
- **Accessibility**: 48dp minimum touch targets, semantic `heading()`/`liveRegion` roles, WCAG >= 4.5:1 contrast validated in `OmniExpressiveThemeTest`.

## 3. Usage Example

```kotlin
OmniAdaptiveNavigationScaffold(
    destinations = destinations,
    selectedId = activeTab,
    onSelect = { activeTab = it },
    topBar = { OmniLargeTopAppBar(title = "OmniShizuku") }
) { padding ->
    OmniExpressiveCard(modifier = Modifier.padding(padding)) {
        OmniStatusBadge(label = "Running", tone = OmniStatusTone.SUCCESS)
        OmniPrimaryButton(onClick = { /* action */ }) { Text("Open Modules") }
    }
}
```

## 4. Rollout Status
- **Phase 1 & Phase 2 (this Draft PR)**: Theme tokens, core component wrappers, unit tests, and docs.
- **Phases 3–6 (follow-up PRs)**: Screen-by-screen migration across Home Dashboard, Modules, Plugin Store, Installed Plugins, Shizuku/ADB, Settings, and remaining screens; Compose UI tests and previews.
