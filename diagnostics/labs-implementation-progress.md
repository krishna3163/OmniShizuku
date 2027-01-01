# OmniShizuku Labs — 134-Tool Implementation Progress Ledger

| Status | Count | Meaning |
|---|---:|---|
| `inspected` + `mapped` (in `ToolboxToolDetailScreen.kt`) | 111 | Reference entry & OmniShizuku detail route verified statically; runtime/device QA pending |
| `inspected` + `mapped` (dedicated screen/handler) | 21 | 20 exact matches + `logs` → `logcat_viewer`; runtime/device QA pending |
| `partial` | 1 | `raw` → `settings_assistant` (candidate for dedicated Raw Settings editor) |
| `new proposal` | 1 | `overlays` (RRO overlay switches — not present in Labs yet) |
| `function verified` / `tests passed` | 0 | Requires real Gradle build & Android device/emulator execution |

All 134 reference tools are accounted for with exact `file:line` pointers in `diagnostics/labs-reference-audit.md` and `diagnostics/labs-feature-mapping.md`.
