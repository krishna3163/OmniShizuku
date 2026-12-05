# Labs Guide — Adding Your Own Services

This guide covers the two ways to put something into the Labs tab of OmniShizuku:

1. **Without code** — add your own app, link, or shell command as a "My services" row from inside the app.
2. **With code** — add a real built-in Labs feature with its own screen.

Start with the first one if you just want a shortcut. Use the second when the thing you are adding needs a UI of its own.

---

## Part 1 — Add a service from inside the app (no code)

Labs → top bar → the puzzle-piece icon ("Add a service").

### Fields

| Field | What to put there |
| --- | --- |
| **Name** | What the row is called in the list. Required. |
| **Description** | Optional. Also searched, so add words you would type to find it later. |
| **Action** | What tapping the row does — `App`, `Link`, or `Command`. |
| **Target** | Depends on the action, see below. Required. |

### The three actions

- **App** — target is a package name, e.g. `com.android.settings`. Tapping launches the app.
- **Link** — target is a URL, e.g. `https://example.com`. Tapping opens it in whatever app handles it.
- **Command** — target is a shell command, e.g. `dumpsys battery reset`. Tapping asks for confirmation and then runs it with `Shell.cmd(...)` from libsu, so it executes in the active Shizuku or root shell. If neither backend is available, the command fails and a toast says so.

### Where the rows appear

- A section called **My services** at the end of the Labs list, in both list and grid views.
- Searches match the name, description, target, and the action name.
- The **Active now** filter hides them, because a custom row is a shortcut rather than a mode that can be on or off.
- Rows are stored per install in the `custom_labs` preferences file as JSON. They are not synced anywhere and not exported with backups unless the app's data is backed up.

### Removing one

Open the same dialog — every entry is listed above the form with a delete button. There is no edit: delete and add it again with the corrected values.

### Limits

- A custom row cannot open a screen of its own. It can only launch, open, or run. If you need a UI, follow Part 2.
- Commands run with whatever the Shizuku/root shell can do. The app does not parse or validate the command, so a typo can affect the device — that is why every run is confirmed first.
- Prefer a package name over an activity name: `App` uses `getLaunchIntentForPackage`, so the app's own launcher activity is used.

---

## Part 2 — Add a built-in Labs feature (code or AI via MCP)

> **Fast path with AI + MCP:** Instead of wiring all files manually, any AI connected to `.mcp.json` (`omnishizuku-fixer`) can call `analyze_lab_use_case` (to verify Shizuku/Root/Android compatibility), `probe_adb` (optional live device test), and `scaffold_lab` (auto-generates Steps 1–6 + a unit test), then verify with `run_checks`. See [MCP Agent Fixer Guide](mcp-agent-fixer.md).

A built-in feature has four pieces: an entry in the `Detail` enum, metadata in `FeatureRegistry`, a row in the Labs list, and a screen that the row opens. Miss one and either the row does nothing or a unit test fails.

### Step 1 — Add the detail

File: `manager/src/main/java/moe/shizuku/manager/ui/Detail.kt`

```kotlin
enum class Detail(...) {
    APP_OPS,
    SHELL,
    // ...
    MY_FEATURE,   // <- add it here
}
```

`Detail` is the app-wide id for "a place you can navigate to". Everything else keys off it.

### Step 2 — Register it

File: `manager/src/main/java/moe/shizuku/manager/feature/registry/FeatureRegistry.kt`

```kotlin
definition(
    Detail.MY_FEATURE,
    FeatureCategory.UTILITIES,      // APP_MANAGEMENT | SYSTEM_CONTROLS | UTILITIES | COMPANION_APPS
    "My feature",                   // title used for search/metadata
    "keyword another keyword"       // space-separated search terms
)
```

The registry is the machine-readable source of truth: stable id, category, capability requirements, and search keywords. Two things matter here:

- **Keywords are what search finds.** The Labs search indexes them alongside the row label, so add the words people would actually type ("battery", "adb", "dns", …).
- **Providers.** Features that need a privileged backend must be added to the `requiresShell` set inside `definition(...)`, which makes the registry require `SHIZUKU` or `ROOT`. Android-API-only features need nothing. Use `experimental = true` for anything unfinished; it makes the registry report the feature as `EXPERIMENTAL` (the Labs "Experimental features" chip currently only toggles its own state and does not filter rows yet).

`FeatureRegistryTest.everyLabsDetailHasRegistryMetadata` fails the build if a `Detail` is missing from the registry, so do this step even if the feature is not listed in Labs yet.

### Step 3 — Add the row to the Labs list

File: `manager/src/main/java/moe/shizuku/manager/ui/screen/LabsScreen.kt`

Add a `LabEntry` to the `builtInEntries` list:

```kotlin
LabEntry(
    R.string.my_feature_title,          // string resource, or pass a String label
    Icons.Outlined.Bolt,                // header import is androidx.compose.material.icons.outlined.*
    Detail.MY_FEATURE,
    LabCategory.UTILITIES,              // APP_MANAGEMENT | SYSTEM_CONTROLS | UTILITIES | COMPANION_APPS
    "search terms for this row"
),
```

Rules of thumb used by the existing rows:

- One row per place you go. If six screens are the same list with a different switch, they get one row (see hiding modes).
- The category decides which section header the row lands under, and the sections are ordered by the `LabCategory` declaration.
- Keep the search terms out of the visible label; the label stays short.

### Step 4 — Route it to a screen

File: `manager/src/main/java/moe/shizuku/manager/home/DetailHost.kt`

```kotlin
Detail.MY_FEATURE -> moe.shizuku.manager.ui.screen.MyFeatureScreen(onBack = onBack)
```

`onBack` is how the screen leaves; every Labs screen takes it. If the screen needs a `bottomPadding`, pass it the way the neighbours do.

### Step 5 — Write the screen

Put it where related features live (`ui/screen/`, or a feature package such as `callrecorder/`). Two conventions worth following, because the rest of Labs depends on them:

- **Do not fake state.** Read real device data or show an error; a row that claims something is active must be able to prove it.
- **Confirm destructive actions.** Debloat, freeze, uninstall, reboot, and shell commands all ask first.

### Step 6 — Strings

Add labels, descriptions, and the category strings where the neighbours are:

- `manager/src/main/res/values/labs_strings.xml` — Labs section titles, counts, hints.
- `manager/src/main/res/values/strings.xml` — screen titles and in-screen text.

Hard-coded English in a screen works but is not translated; resources are the convention for anything shipped.

### Step 7 — Optional: make it pinnable

File: `manager/src/main/java/moe/shizuku/manager/home/NavBarCustomization.kt` (`NavBarConfigStore`)

```kotlin
val AVAILABLE_PINNABLE_LABS: List<NavSlot.PinnedLab> = listOf(
    // ...
    NavSlot.PinnedLab(Detail.MY_FEATURE, "My feature", Icons.Rounded.Bolt),
)
```

Only add features that make sense as a tab — a screen you sit in, not a one-shot tool.

---

## Verify your work

```bash
./gradlew :manager:compileDebugKotlin          # the change compiles
./gradlew :manager:testDebugUnitTest --tests "*FeatureRegistryTest*"
./gradlew :manager:testDebugUnitTest --tests "*LabsSearchTest*"
```

Then open Labs and check four things by hand: the row is in the right section, its label and description read correctly, searching for one of your keywords finds it, and tapping it opens the screen and back returns to Labs.

If you changed search behaviour, extend `manager/src/test/java/moe/shizuku/manager/ui/screen/LabsSearchTest.kt` — it covers the pure filtering function and needs no device.

---

## Which route should you use?

| You want… | Route |
| --- | --- |
| A shortcut to an app, a URL, or one command | In-app "My services" (Part 1) |
| A toggle, a list, a form, a live view | Built-in feature (Part 2) |
| Something to give to other people | Built-in feature, or a PR that adds the `LabEntry` |

Custom rows are local to the install and cannot be shared; a built-in entry ships with the app.
