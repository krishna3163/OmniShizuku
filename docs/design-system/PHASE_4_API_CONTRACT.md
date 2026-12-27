# OmniShizuku Design System — Phase 4 API Contract

Shared foundation added in `ui/components/core/OmniComponentContracts.kt`:
- `OmniComponentSize` (`SMALL`, `MEDIUM`, `LARGE`)
- `OmniInteractionState` (`Ready`, `Loading`, `Disabled`, `Error`)
- `OmniSurfaceState` (`DEFAULT`, `SELECTED`, `DISABLED`)
- `Modifier.omniSemantics(contentDescription, role, enabled, isLoading)`

| Component | Variants | Sizes | Loading | Disabled | Icons | Semantics |
| --- | --- | --- | :---: | :---: | :---: | :---: |
| `OmniButton` | `PRIMARY`, `TONAL`, `OUTLINED`, `ELEVATED`, `TEXT`, `DESTRUCTIVE` | `SMALL`, `MEDIUM`, `LARGE` | Yes | Yes | Leading/Trailing | `Role.Button`, `disabled()`, `stateDescription="Loading"` |
| `OmniIconButton` | `STANDARD`, `FILLED`, `TONAL`, `OUTLINED` | `SMALL`, `MEDIUM`, `LARGE` | Yes | Yes | Required | 48dp min touch target, `contentDescription`, `Role.Button` |
| `OmniFAB` | Standard / Extended | `SMALL`, `STANDARD`, `LARGE`, `EXTENDED` | Yes | Yes | Required | `Role.Button`, `disabled()`, `stateDescription="Loading"` |
| `OmniSplitButton` | Primary + Menu | Medium | Yes | Yes | Leading | `omniSemantics` + `"More actions"` |
| `OmniCard` | `EXPRESSIVE`, `FILLED`, `OUTLINED` | Flexible | — | Yes | Slot | `Role.Button` (when clickable), `disabled()` |
| `OmniSurface` | `DEFAULT`, `SELECTED`, `DISABLED` | Flexible | — | Yes | Slot | AMOLED hairline + semantic border |
| `OmniRadioButton` | Standalone / Row | Min 48dp | — | Yes | — | `Role.RadioButton`, `disabled()` |
| `OmniSlider` | Optional label & value | Full width | — | Yes | — | `omniSemantics` |
| `OmniSegmentedControl` | Pill segmented | Full width | — | Yes | — | `omniSemantics` |

All existing Expressive components (`OmniPrimaryButton`, `OmniExpressiveCard`, `OmniConfirmDialog`, etc.) remain unchanged and backward-compatible.
