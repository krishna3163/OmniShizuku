# OmniShizuku Labs — Design System Rules

## Color & Theme Tokens
- Reuse `MaterialTheme.colorScheme.*` and `ToolboxPalette` adapters exclusively for UI chrome, surfaces, dividers, text, switches, and buttons.
- Support Light, Dark, and AMOLED black surfaces seamlessly without hardcoded hex values (`Color(0x...)` allowed only for physical color outputs such as color pickers, RGB swatches, or lamp simulation).
- Preserve global `ShizukuTheme`, `ThemeStore`, `ThemeState`, `OmniTokens`, `LocalAmoledTheme`, and `LocalOmniSemanticColors`.

## Layout, Spacing & Touch Targets
- Screen horizontal padding: `16.dp` (phone portrait), adaptive max width (`600.dp–840.dp`) centered or 2-column grid on tablets/large screens.
- Minimum interactive touch target: `48.dp x 48.dp` on all buttons, icon buttons, switches, chips, and clickable rows.
- Card corners: consistent Material 3 Expressive rounded geometry; avoid mixing arbitrary radii inside the same screen.

## Controls
- **Sliders:** Always show label, live formatted value with unit, clear min/max bounds, and apply/debounce strategy so dragging never stalls the main thread or triggers HAL errors when disabled.
- **Switches:** Must reflect real persisted/live state, show explicit permission or Shizuku-disconnected rationale when disabled, and roll back on failure.
- **Dialogs/Sheets:** Scrollable body with edge-to-edge/IME insets, clear confirm/cancel hierarchy, confirmation for destructive/system-altering actions.
- **Accessibility:** Meaningful `contentDescription` on every interactive icon-only control; `null` strictly for decorative icons paired with visible text.
