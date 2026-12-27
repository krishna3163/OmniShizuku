# OmniShizuku Design System — Phase 5 Migration Status

## Migrated Screens
- `search/ui/UniversalSearchSheet.kt`: Migrated raw `OutlinedButton` -> `OmniButton` (`OUTLINED`) and 2 `Card` -> `OmniCard` (`FILLED`).
- `ui/screen/ShellScreen.kt`: Migrated `AlertDialog` -> `OmniDialog`.
- `ui/screen/CatalogScreen.kt`: Migrated 2 `Card` -> `OmniCard` (`FILLED`), 2 `AlertDialog` -> `OmniDialog`, and `CircularProgressIndicator` -> `OmniCircularProgress`.
- `ui/screen/LabsScreen.kt`: Migrated 3 `CircularProgressIndicator` -> `OmniCircularProgress`, 1 `Card` -> `OmniCard` (`FILLED`), and `OutlinedButton` ("Uninstall") -> `OmniButton` (`DESTRUCTIVE`).
- `settings/SettingsScreen.kt`: Migrated 3 `RadioButton` -> `OmniRadioButton`, 1 `Slider` -> `OmniSlider`, and 1 `CircularProgressIndicator` -> `OmniCircularProgress`.

## Verified Clean / Not Present on Base Branch
- `home/`: No raw `AlertDialog`, `Button`, or `OutlinedButton` found.
- `ai/`: Package not present on `dev` / `feat/design-system`.

## Remaining Legacy Usages
- `ui/screen/ShellScreen.kt`: 1 `AlertDialog`
- `ui/screen/LabsScreen.kt`: 1 `Card`, 1 `OutlinedButton`, 3 `AlertDialog`
- `settings/SettingsScreen.kt`: `AlertDialog`s
- `module/catalog/CatalogScreen.kt`, `module/catalog/TvCatalogScreen.kt`, `module/update/AppUpdateSettingsGroup.kt`, `module/update/UpdateSettingsScreen.kt`: `AlertDialog`s
