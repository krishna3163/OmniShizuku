# OmniShizuku Design System — Phase 5 Migration Status

## Migrated Screens (Batch A)
- `search/ui/UniversalSearchSheet.kt`: Migrated raw `OutlinedButton` -> `OmniButton` (`OUTLINED`) and 2 `Card` -> `OmniCard` (`FILLED`).
- `ui/screen/ShellScreen.kt`: Migrated `AlertDialog` -> `OmniDialog`.
- `ui/screen/CatalogScreen.kt`: Migrated 2 `Card` -> `OmniCard` (`FILLED`), 2 `AlertDialog` -> `OmniDialog`, and `CircularProgressIndicator` -> `OmniCircularProgress`.
- `ui/screen/LabsScreen.kt`: Migrated 3 `CircularProgressIndicator` -> `OmniCircularProgress`, 1 `Card` -> `OmniCard` (`FILLED`), and `OutlinedButton` ("Uninstall") -> `OmniButton` (`DESTRUCTIVE`).

## Remaining (Batches B & C)
- `ui/screen/LabsScreen.kt`: Remaining 1 `Card`, 1 `OutlinedButton`, 3 `AlertDialog`.
- `settings/SettingsScreen.kt`: `AlertDialog` -> `OmniDialog`/`OmniConfirmation`, `Slider` -> `OmniSlider`, `RadioButton` -> `OmniRadioButton`, `CircularProgressIndicator` -> `OmniCircularProgress`.
- `home/`: Raw buttons -> `OmniButton`, `AlertDialog` -> `OmniDialog`/`OmniConfirmation`.
- `ai/`: Raw buttons -> `OmniButton`, `AlertDialog` -> `OmniDialog`, `Slider` -> `OmniSlider`, `CircularProgressIndicator` -> `OmniCircularProgress`.
- `module/`: Raw buttons -> `OmniButton`, `Card` -> `OmniCard`, `AlertDialog` -> `OmniDialog`/`OmniConfirmation`.
