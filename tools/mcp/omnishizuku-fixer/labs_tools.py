"""Labs discovery, feasibility analysis, scaffolding, and ADB verification tools."""

from __future__ import annotations

import os
import re
import shutil
import subprocess
import zipfile
from html import escape as html_escape
from pathlib import Path
from xml.sax.saxutils import escape as xml_escape

VALID_CATEGORIES = ("APP_MANAGEMENT", "SYSTEM_CONTROLS", "UTILITIES", "COMPANION_APPS")
DETAIL_NAME_RE = re.compile(r"^[A-Z][A-Z0-9_]{2,40}$")
ICON_NAME_RE = re.compile(r"^[A-Z][A-Za-z0-9]{1,40}$")
PLUGIN_ID_RE = re.compile(r"^[a-z][a-z0-9._-]{1,63}$")
PACKAGE_ID_RE = re.compile(r"^[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*)+$")

PLUGIN_AUDIT_RULES = (
    ("HIGH", re.compile(r"(?i)\brm\s+-[rf]*r[rf]*\s+/"), "Destructive recursive delete from root"),
    ("HIGH", re.compile(r"(?i)\b(mkfs|dd\s+.*\bof=/dev/|reboot\s+(bootloader|recovery|fastboot|edl))"), "Partition wipe / critical reboot command"),
    ("HIGH", re.compile(r"(?i)(curl|wget|fetch)\b[^\n|]*\|\s*(sh|ash|bash)"), "Pipes remote script directly into shell"),
    ("HIGH", re.compile(r"(?i)/data/system\b|/data/misc/adb"), "Modifies sensitive system/ADB state files"),
    ("HIGH", re.compile(r"(?i)base64\s+(-d|--decode)\b[^\n|]*\|\s*(sh|ash|bash|eval)"), "Executes base64-decoded payload"),
    ("MEDIUM", re.compile(r"(?i)\bsu(\s+-c|\s+root|\s*$)|/data/adb\b"), "Invokes su / root paths"),
    ("MEDIUM", re.compile(r"(?i)\bpm\s+uninstall\b"), "Uninstalls Android packages"),
    ("MEDIUM", re.compile(r"(?i)http://(?!127\.0\.0\.1|localhost|module\.local)"), "Uses unencrypted HTTP URL"),
    ("MEDIUM", re.compile(r"(?i)\b(READ_CALL_LOG|READ_SMS|READ_CONTACTS|BIND_ACCESSIBILITY_SERVICE)\b"), "Requests sensitive user-data permission"),
)

# Safety guard so adb shell probes cannot run destructive wipe/erase commands.
DESTRUCTIVE_ADB_PATTERNS = (
    re.compile(r"(?i)\brm\s+-[rf]*r[rf]*\s+/"),
    re.compile(r"(?i)\bmkfs\b"),
    re.compile(r"(?i)\bdd\s+.*\bof=/dev/"),
    re.compile(r"(?i)\breboot\s+(bootloader|recovery|fastboot|edl)\b"),
    re.compile(r"(?i)\brecovery\s+--wipe"),
)

ROOT_HINT_PATTERNS = (
    (re.compile(r"(?i)\b(su|magisk|kernelsu|apatch)\b"), "invokes su / root framework"),
    (re.compile(r"(?i)/data/adb\b"), "touches /data/adb (root-only)"),
    (re.compile(r"(?i)\b(iptables|ip6tables|nft|modprobe|insmod|setenforce)\b"), "requires kernel/netfilter privileges"),
    (re.compile(r"(?i)\bmount\s+-o\s+remount\b"), "remounts partitions (root-only)"),
    (re.compile(r"(?i)ctl\.restart\b"), "restarts init services (root-only)"),
    (re.compile(r"(?i)>\s*/sys/|>\s*/proc/"), "writes protected sysfs/procfs nodes (often root-only)"),
)

DEVICE_OWNER_HINT_PATTERNS = (
    (re.compile(r"(?i)\b(devicepolicymanager|dpm|device\s*owner|dhizuku)\b"), "uses Device Owner / DPM delegation"),
    (re.compile(r"(?i)\b(setApplicationHidden|lockNow|wipeData)\b"), "requires active Device Admin / Owner"),
)

SHIZUKU_SHELL_HINT_PATTERNS = (
    (re.compile(r"(?i)\b(settings\s+(get|put|list|delete)|cmd\s+|pm\s+|am\s+|appops\s+|dumpsys\s+|wm\s+|input\s+|device_config\s+|svc\s+|service\s+call|getprop|logcat)\b"), "supported via Shizuku/ADB shell (`runShellCommand`)"),
)


def parse_registered_labs(repo_root: Path) -> list[dict]:
    """Parse FeatureRegistry.kt to list all registered built-in Labs features."""
    registry_path = repo_root / "manager/src/main/java/moe/shizuku/manager/feature/registry/FeatureRegistry.kt"
    text = registry_path.read_text(encoding="utf-8")

    requires_match = re.search(r"val\s+requiresShell\s*=\s*detail\s+in\s+setOf\((.*?)\)", text, re.S)
    requires_shell = set(re.findall(r"Detail\.([A-Z0-9_]+)", requires_match.group(1))) if requires_match else set()

    pattern = re.compile(
        r'definition\(\s*Detail\.([A-Z0-9_]+)\s*,\s*FeatureCategory\.([A-Z0-9_]+)\s*,\s*'
        r'"([^"]+)"\s*,\s*"([^"]*)"(?:\s*,\s*(.*?))?\s*\)',
        re.S,
    )
    entries = []
    for match in pattern.finditer(text):
        detail, category, title, keywords, extras = match.groups()
        extras = extras or ""
        min_api_m = re.search(r"minApi\s*=\s*(\d+)", extras)
        exp_m = re.search(r"experimental\s*=\s*(true|false)", extras)
        needs_shell = detail in requires_shell
        entries.append(
            {
                "id": detail.lower(),
                "detail": detail,
                "category": category,
                "title": title,
                "keywords": keywords,
                "requires_shell": needs_shell,
                "required_providers": ["SHIZUKU", "ROOT"] if needs_shell else ["ANDROID_API"],
                "min_api": int(min_api_m.group(1)) if min_api_m else 26,
                "experimental": (exp_m.group(1) == "true") if exp_m else False,
            }
        )
    return entries


def _kotlin_string(value: str) -> str:
    return (
        value.replace("\\", "\\\\")
        .replace('"', '\\"')
        .replace("$", "\\$")
        .replace("\n", "\\n")
    )


def _detail_to_pascal(detail_name: str) -> str:
    return "".join(part.capitalize() for part in detail_name.split("_") if part)


def _run_adb(args: list[str], timeout: int = 30) -> subprocess.CompletedProcess[str]:
    return subprocess.run(
        ["adb", *args],
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
        timeout=timeout,
    )


def _adb_connected_devices() -> tuple[bool, list[str]]:
    if not shutil.which("adb"):
        return False, []
    try:
        res = _run_adb(["devices"], timeout=10)
    except (OSError, subprocess.TimeoutExpired):
        return False, []
    if res.returncode != 0:
        return True, []
    serials = []
    for line in res.stdout.splitlines()[1:]:
        parts = line.split()
        if len(parts) >= 2 and parts[1] == "device":
            serials.append(parts[0])
    return True, serials


def tool_get_project_guide(repo_root: Path, args: dict) -> dict:
    """Return accurate contributor architecture & helper guide read from the live repo."""
    topic = (args.get("topic") or "overview").strip().lower()
    labs = parse_registered_labs(repo_root)
    adb_available, serials = _adb_connected_devices()

    guide = {
        "repository": "OmniShizuku",
        "topic": topic,
        "built_in_labs_count": len(labs),
        "adb_available": adb_available,
        "connected_adb_devices": serials,
        "key_paths": {
            "detail_enum": "manager/src/main/java/moe/shizuku/manager/ui/Detail.kt",
            "feature_registry": "manager/src/main/java/moe/shizuku/manager/feature/registry/FeatureRegistry.kt",
            "labs_catalog": "manager/src/main/java/moe/shizuku/manager/ui/screen/LabsScreen.kt",
            "detail_router": "manager/src/main/java/moe/shizuku/manager/home/DetailHost.kt",
            "nav_pinning": "manager/src/main/java/moe/shizuku/manager/home/NavBarCustomization.kt",
            "labs_strings": "manager/src/main/res/values/labs_strings.xml",
            "shell_helper": "manager/src/main/java/moe/shizuku/manager/utils/ShizukuShell.kt",
            "device_owner": "manager/src/main/java/moe/shizuku/manager/deviceowner/DeviceOwnerManager.kt",
            "registry_test": "manager/src/test/java/moe/shizuku/manager/feature/registry/FeatureRegistryTest.kt",
            "mcp_docs": "docs/mcp-agent-fixer.md",
            "labs_docs": "docs/labs-guide.md",
        },
        "runtime_helpers": {
            "execute_shizuku_shell": "moe.shizuku.manager.utils.runShellCommand(cmd: String): String?",
            "check_shizuku_running": "moe.shizuku.manager.utils.ShizukuStateMachine.isRunning(): Boolean",
            "check_root": "com.topjohnwu.superuser.Shell.getShell().isRoot",
            "check_device_owner": "moe.shizuku.manager.deviceowner.DeviceOwnerManager.isOwner(context)",
        },
        "gradle_verification_tasks": [
            "compile -> :manager:compileDebugKotlin",
            "unit-tests -> :manager:testDebugUnitTest",
            "all-tests -> :common:testDebugUnitTest :database:testDebugUnitTest :server:testDebugUnitTest :manager:testDebugUnitTest",
            "labs-tests -> :manager:testDebugUnitTest --tests *FeatureRegistryTest* --tests *LabsSearchTest*",
            "assemble-debug -> :manager:assembleDebug",
        ],
        "recommended_ai_workflow": [
            "1. Inspect repo_status and list_issues / list_failed_runs / list_labs.",
            "2. For a new Lab use case, run analyze_lab_use_case (and probe_adb if a device is connected).",
            "3. Generate wiring with scaffold_lab (or apply surgical edit_file / write_file edits).",
            "4. Verify with run_checks ('labs-tests', 'compile', or 'all-tests') before opening a PR.",
            "5. Open a PR on a clean branch via create_fix_pr (never pushes directly to main).",
        ],
    }

    if topic in ("contributing", "all"):
        contrib = repo_root / "CONTRIBUTING.md"
        if contrib.is_file():
            guide["contributing_md"] = contrib.read_text(encoding="utf-8")[:6000]
    if topic in ("labs", "all"):
        labs_doc = repo_root / "docs/labs-guide.md"
        if labs_doc.is_file():
            guide["labs_guide_md"] = labs_doc.read_text(encoding="utf-8")[:8000]
    return guide


def tool_list_labs(repo_root: Path, args: dict) -> dict:
    """List built-in Labs from FeatureRegistry.kt with optional filtering."""
    labs = parse_registered_labs(repo_root)
    category = (args.get("category") or "").strip().upper()
    query = (args.get("query") or "").strip().lower()

    if category:
        if category not in VALID_CATEGORIES:
            raise ValueError(f"Unknown category '{category}'; choose one of {', '.join(VALID_CATEGORIES)}")
        labs = [item for item in labs if item["category"] == category]
    if query:
        labs = [
            item
            for item in labs
            if query in item["id"] or query in item["title"].lower() or query in item["keywords"].lower()
        ]
    return {"count": len(labs), "labs": labs}


def tool_analyze_lab_use_case(repo_root: Path, args: dict) -> dict:
    """Evaluate whether a proposed Lab use case works on OmniShizuku and recommend implementation."""
    use_case = str(args.get("use_case") or "").strip()
    if not use_case:
        raise ValueError("use_case must not be empty")
    commands = [str(c).strip() for c in (args.get("commands") or []) if str(c).strip()]
    apis = [str(a).strip() for a in (args.get("apis") or []) if str(a).strip()]
    min_api = int(args.get("min_api") or 26)

    combined = "\n".join([use_case, *commands, *apis])

    root_reasons = [msg for pat, msg in ROOT_HINT_PATTERNS if pat.search(combined)]
    do_reasons = [msg for pat, msg in DEVICE_OWNER_HINT_PATTERNS if pat.search(combined)]
    shizuku_reasons = [msg for pat, msg in SHIZUKU_SHELL_HINT_PATTERNS if pat.search(combined)]

    if root_reasons:
        compatibility = "ROOT_ONLY"
        required_providers = ["ROOT"]
        requires_shell = True
    elif shizuku_reasons or commands:
        compatibility = "SHIZUKU_AND_ROOT"
        required_providers = ["SHIZUKU", "ROOT"]
        requires_shell = True
    elif do_reasons:
        compatibility = "DEVICE_OWNER_OR_ANDROID_API"
        required_providers = ["ANDROID_API"]
        requires_shell = False
    else:
        compatibility = "ANDROID_API_ONLY"
        required_providers = ["ANDROID_API"]
        requires_shell = False

    warnings = []
    if root_reasons:
        warnings.append(
            "Selected commands/APIs require root (" + "; ".join(root_reasons) + "). "
            "Standard ADB/Wireless ADB Shizuku sessions without root will fail; guard with Shell.getShell().isRoot."
        )
    if do_reasons:
        warnings.append(
            "Feature touches Device Owner / Admin APIs (" + "; ".join(do_reasons) + "). "
            "Guard with DeviceOwnerManager.isOwner(context) or Dhizuku."
        )
    if re.search(r"(?i)\b(adb|wireless debugging|pair)\b", combined) and min_api < 30:
        min_api = 30
        warnings.append("Wireless debugging / ADB pairing features typically require minApi = 30 (Android 11+).")

    # Overlap matching against existing Labs
    tokens = {t for t in re.findall(r"[a-z0-9]{3,}", combined.lower()) if t not in {"with", "for", "and", "the", "app"}}
    overlaps = []
    for item in parse_registered_labs(repo_root):
        haystack = f"{item['id']} {item['title']} {item['keywords']}".lower()
        score = sum(1 for tok in tokens if tok in haystack)
        if score > 0:
            overlaps.append({"detail": item["detail"], "title": item["title"], "category": item["category"], "score": score})
    overlaps.sort(key=lambda x: (-x["score"], x["detail"]))

    adb_available, serials = _adb_connected_devices()
    return {
        "feasible_on_omnishizuku": True,
        "compatibility": compatibility,
        "recommended_min_api": min_api,
        "requires_shell": requires_shell,
        "required_providers": required_providers,
        "signals": {
            "shizuku_shell": shizuku_reasons,
            "root_only": root_reasons,
            "device_owner": do_reasons,
        },
        "warnings": warnings,
        "closest_existing_labs": overlaps[:5],
        "adb_device_ready_for_live_probe": bool(serials),
        "adb_available": adb_available,
        "connected_devices": serials,
        "next_step_suggestion": (
            "If you want to verify shell commands on the attached device first, call `probe_adb` with `action='shell_check'`. "
            "Then call `scaffold_lab` to generate the Lab and `run_checks` (`labs-tests`, `compile`) to verify."
            if serials
            else "Call `scaffold_lab` (optionally with `dry_run=true` first) to wire the Lab into Detail, FeatureRegistry, LabsScreen, DetailHost, Screen, and unit tests, then verify with `run_checks`."
        ),
    }


def tool_probe_adb(repo_root: Path, args: dict) -> dict:
    """Verify commands, APK install, or logs on a connected Android device via adb."""
    if not shutil.which("adb"):
        raise RuntimeError("`adb` executable was not found on PATH.")

    action = (args.get("action") or "devices").strip()
    serial = (args.get("serial") or "").strip()
    base = ["-s", serial] if serial else []

    if action == "devices":
        res = _run_adb(["devices", "-l"], timeout=15)
        if res.returncode != 0:
            raise RuntimeError(res.stderr.strip() or res.stdout.strip())
        _, serials = _adb_connected_devices()
        info = []
        for s in serials[:3]:
            sdk = _run_adb(["-s", s, "shell", "getprop", "ro.build.version.sdk"], timeout=10).stdout.strip()
            model = _run_adb(["-s", s, "shell", "getprop", "ro.product.model"], timeout=10).stdout.strip()
            shizuku_ps = _run_adb(["-s", s, "shell", "pidof", "moe.shizuku.privileged.api"], timeout=10).stdout.strip()
            info.append({"serial": s, "sdk": sdk, "model": model, "shizuku_running": bool(shizuku_ps)})
        return {"raw": res.stdout.strip(), "online_devices": info}

    _, serials = _adb_connected_devices()
    if not serials:
        raise RuntimeError("No online adb device found. Connect a device with USB/Wireless debugging enabled.")

    if action == "shell_check":
        command = (args.get("command") or "").strip()
        if not command:
            raise ValueError("command is required for shell_check")
        for pat in DESTRUCTIVE_ADB_PATTERNS:
            if pat.search(command):
                raise ValueError(f"Refusing potentially destructive adb shell command: '{command}'")
        res = _run_adb([*base, "shell", command], timeout=30)
        return {
            "command": command,
            "exit_code": res.returncode,
            "stdout": res.stdout.strip()[:8000],
            "stderr": res.stderr.strip()[:4000],
            "works_on_device_adb_shell": res.returncode == 0,
        }

    if action == "install_debug":
        apk = repo_root / "manager/build/outputs/apk/debug/manager-debug.apk"
        if not apk.is_file():
            raise RuntimeError(f"Debug APK not found at {apk}. Run `run_checks` with `task='assemble-debug'` first.")
        res = _run_adb([*base, "install", "-r", str(apk)], timeout=120)
        if res.returncode != 0:
            raise RuntimeError(res.stderr.strip() or res.stdout.strip())
        return {"installed": str(apk.relative_to(repo_root)), "output": res.stdout.strip()}

    if action == "logcat":
        res = _run_adb([*base, "logcat", "-d", "-t", "200", "-v", "brief"], timeout=20)
        if res.returncode != 0:
            raise RuntimeError(res.stderr.strip() or res.stdout.strip())
        lines = [
            ln
            for ln in res.stdout.splitlines()
            if any(tag in ln for tag in ("Shizuku", "OmniShizuku", "AndroidRuntime", "System.err", "FATAL"))
        ]
        return {"matched_lines": len(lines), "log": "\n".join(lines[-120:]) or "No matching error/Shizuku log lines."}

    raise ValueError(f"Unknown probe_adb action '{action}'")


def tool_scaffold_lab(repo_root: Path, args: dict) -> dict:
    """Wire a brand-new built-in Lab across Detail, FeatureRegistry, LabsScreen, DetailHost, Screen, Strings, and Tests."""
    detail_name = str(args["detail_name"]).strip().upper()
    title = str(args["title"]).strip()
    description = str(args.get("description") or f"Manage and inspect {title} on this device.").strip()
    keywords = str(args.get("keywords") or title.lower()).strip()
    category = str(args["category"]).strip().upper()
    requires_shell = bool(args.get("requires_shell", True))
    min_api = int(args.get("min_api") or 26)
    experimental = bool(args.get("experimental", True))
    icon = str(args.get("icon") or "Build").strip()
    shell_command = str(args.get("shell_command") or "").strip()
    dry_run = bool(args.get("dry_run", False))

    if not DETAIL_NAME_RE.match(detail_name):
        raise ValueError("detail_name must be 3-41 UPPER_SNAKE_CASE characters starting with A-Z")
    if category not in VALID_CATEGORIES:
        raise ValueError(f"category must be one of: {', '.join(VALID_CATEGORIES)}")
    if not ICON_NAME_RE.match(icon):
        raise ValueError("icon must be a valid Material Outlined icon identifier (e.g. Build, Tune, Bolt)")
    if not title:
        raise ValueError("title must not be empty")

    snake = detail_name.lower()
    pascal = _detail_to_pascal(detail_name)
    screen_name = f"{pascal}Screen"
    test_name = f"{pascal}LabTest"

    detail_path = repo_root / "manager/src/main/java/moe/shizuku/manager/ui/Detail.kt"
    registry_path = repo_root / "manager/src/main/java/moe/shizuku/manager/feature/registry/FeatureRegistry.kt"
    labs_screen_path = repo_root / "manager/src/main/java/moe/shizuku/manager/ui/screen/LabsScreen.kt"
    detail_host_path = repo_root / "manager/src/main/java/moe/shizuku/manager/home/DetailHost.kt"
    strings_path = repo_root / "manager/src/main/res/values/labs_strings.xml"
    screen_path = repo_root / f"manager/src/main/java/moe/shizuku/manager/ui/screen/{screen_name}.kt"
    test_path = repo_root / f"manager/src/test/java/moe/shizuku/manager/ui/screen/{test_name}.kt"

    detail_txt = detail_path.read_text(encoding="utf-8")
    registry_txt = registry_path.read_text(encoding="utf-8")
    labs_txt = labs_screen_path.read_text(encoding="utf-8")
    host_txt = detail_host_path.read_text(encoding="utf-8")
    strings_txt = strings_path.read_text(encoding="utf-8")

    if re.search(rf"\b{detail_name}\b", detail_txt):
        raise ValueError(f"Detail.{detail_name} already exists in Detail.kt")
    if screen_path.exists():
        raise ValueError(f"Screen file already exists: {screen_path.relative_to(repo_root)}")
    if test_path.exists():
        raise ValueError(f"Test file already exists: {test_path.relative_to(repo_root)}")

    # 1. Detail.kt
    # Detail.kt: append after the current final enum entry so the new entry keeps the
    # trailing semicolon (the anchor used to be MORE_APPS, which is no longer last).
    detail_match = re.search(r"^(    [A-Z][A-Z0-9_]*);$", detail_txt, re.MULTILINE)
    if detail_match is None:
        raise RuntimeError("Could not find the final 'NAME;' enum entry in Detail.kt")
    last_detail = detail_match.group(1)
    new_detail_txt = detail_txt.replace(
        f"{last_detail};", f"{last_detail},\n    {detail_name};", 1
    )

    # 2. FeatureRegistry.kt
    reg_anchor = '        definition(Detail.MORE_APPS, FeatureCategory.COMPANION_APPS, "Shizuku Store", "catalog applications")'
    if reg_anchor not in registry_txt:
        raise RuntimeError("Could not find Detail.MORE_APPS anchor in FeatureRegistry.kt")
    extra_args = []
    if min_api != 26:
        extra_args.append(f"minApi = {min_api}")
    if experimental:
        extra_args.append("experimental = true")
    extra_suffix = (", " + ", ".join(extra_args)) if extra_args else ""
    reg_entry = (
        f'        definition(Detail.{detail_name}, FeatureCategory.{category}, '
        f'"{_kotlin_string(title)}", "{_kotlin_string(keywords)}"{extra_suffix})'
    )
    new_registry_txt = registry_txt.replace(reg_anchor, f"{reg_anchor},\n{reg_entry}", 1)
    if requires_shell:
        shell_anchor = "Detail.LOCAL_SHELL, Detail.FILES, Detail.INSTALL\n        )"
        if shell_anchor not in new_registry_txt:
            raise RuntimeError("Could not find requiresShell closing anchor in FeatureRegistry.kt")
        new_registry_txt = new_registry_txt.replace(
            shell_anchor,
            f"Detail.LOCAL_SHELL, Detail.FILES, Detail.INSTALL, Detail.{detail_name}\n        )",
            1,
        )

    # 3. LabsScreen.kt
    labs_anchor_head = (
        '            LabEntry(\n'
        '                "Wallpaper Labs", Icons.Outlined.Science, Detail.WALLPAPER_LABS,\n'
        '                LabCategory.SYSTEM_CONTROLS, "wallpaper labs experiments palette parallax blur live video api"\n'
        '            ),'
    )
    labs_anchor = f"{labs_anchor_head}\n        )"
    if labs_anchor not in labs_txt:
        raise RuntimeError("Could not find builtInEntries closing anchor in LabsScreen.kt")
    labs_entry = (
        f"            LabEntry(\n"
        f"                R.string.lab_{snake}, Icons.Outlined.{icon}, Detail.{detail_name},\n"
        f'                LabCategory.{category}, "{_kotlin_string(keywords)}"\n'
        f"            ),"
    )
    new_labs_txt = labs_txt.replace(
        labs_anchor,
        f"{labs_anchor_head}\n{labs_entry}\n        )",
        1,
    )

    # 4. DetailHost.kt
    host_anchor = "                    Detail.LABS_STORE -> moe.shizuku.manager.ui.screen.LabsStoreScreen(bottomPadding = 0.dp, onBack = onBack)"
    if host_anchor not in host_txt:
        raise RuntimeError("Could not find LABS_STORE route anchor in DetailHost.kt")
    new_host_txt = host_txt.replace(
        host_anchor,
        f"{host_anchor}\n                    Detail.{detail_name} -> moe.shizuku.manager.ui.screen.{screen_name}(bottomPadding = 0.dp, onBack = onBack)",
        1,
    )

    # 5. labs_strings.xml
    strings_anchor = "</resources>"
    if strings_anchor not in strings_txt:
        raise RuntimeError("Could not find </resources> in labs_strings.xml")
    strings_add = (
        f'    <string name="lab_{snake}">{xml_escape(title)}</string>\n'
        f'    <string name="labs_{snake}_desc">{xml_escape(description)}</string>\n'
        f"</resources>"
    )
    new_strings_txt = strings_txt.replace(strings_anchor, strings_add, 1)

    # 6. Generated Compose Screen
    default_cmd = shell_command or "getprop ro.build.version.release"
    cmd_escaped = _kotlin_string(default_cmd)
    provider_label = "Shizuku / Root Shell" if requires_shell else "Android API"
    requires_shell_literal = "true" if requires_shell else "false"
    screen_code = f'''package moe.shizuku.manager.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.R
import moe.shizuku.manager.utils.ShizukuStateMachine
import moe.shizuku.manager.utils.runShellCommand

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun {screen_name}(bottomPadding: Dp, onBack: () -> Unit) {{
    val scope = rememberCoroutineScope()
    val requiresShizuku = {requires_shell_literal}
    var shizukuReady by remember {{ mutableStateOf(false) }}
    var command by remember {{ mutableStateOf("{cmd_escaped}") }}
    var output by remember {{ mutableStateOf<String?>(null) }}
    var errorMessage by remember {{ mutableStateOf<String?>(null) }}
    var running by remember {{ mutableStateOf(false) }}

    LaunchedEffect(Unit) {{
        shizukuReady = withContext(Dispatchers.IO) {{ ShizukuStateMachine.isRunning() }}
    }}

    fun executeCommand() {{
        if (running) return
        running = true
        errorMessage = null
        scope.launch {{
            val ready = withContext(Dispatchers.IO) {{ ShizukuStateMachine.isRunning() }}
            shizukuReady = ready
            if (requiresShizuku && !ready) {{
                errorMessage = "Shizuku service is not running. Start Shizuku first and retry."
                running = false
                return@launch
            }}
            if (!requiresShizuku && !ready) {{
                output = "Android API mode active (Shizuku shell optional; implement Android API action here)."
                running = false
                return@launch
            }}
            val result = withContext(Dispatchers.IO) {{ runShellCommand(command) }}
            if (result == null) {{
                errorMessage = "Command returned null (permission denied, timed out, or failed)."
                output = null
            }} else {{
                output = result.ifBlank {{ "(completed with empty output)" }}
            }}
            running = false
        }}
    }}

    Scaffold(
        topBar = {{
            TopAppBar(
                title = {{ Text(stringResource(R.string.lab_{snake})) }},
                navigationIcon = {{
                    IconButton(onClick = onBack) {{
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }}
                }}
            )
        }}
    ) {{ innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding + 16.dp))
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {{
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {{
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {{
                    Text(
                        text = stringResource(R.string.labs_{snake}_desc),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "Backend: {provider_label} • Shizuku: ${{if (shizukuReady) "Running" else "Stopped"}}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }}
            }}

            OutlinedTextField(
                value = command,
                onValueChange = {{ command = it }},
                label = {{ Text("Shell Command") }},
                modifier = Modifier.fillMaxWidth(),
                singleLine = false
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {{
                Button(onClick = {{ executeCommand() }}, enabled = !running && command.isNotBlank()) {{
                    Text(if (running) "Running..." else "Run")
                }}
                OutlinedButton(onClick = {{ output = null; errorMessage = null }}) {{
                    Text("Clear")
                }}
            }}

            errorMessage?.let {{ err ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {{
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(14.dp)
                    )
                }}
            }}

            output?.let {{ text ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
                    modifier = Modifier.fillMaxWidth()
                ) {{
                    SelectionContainer {{
                        Text(
                            text = text,
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(14.dp)
                        )
                    }}
                }}
            }}

            Spacer(modifier = Modifier.height(8.dp))
        }}
    }}
}}
'''

    # 7. Generated Unit Test
    provider_assertion = (
        "assertTrue(definition.requiredProviders.contains(FeatureProvider.SHIZUKU))"
        if requires_shell
        else "assertTrue(definition.requiredProviders.contains(FeatureProvider.ANDROID_API))"
    )
    test_code = f'''package moe.shizuku.manager.ui.screen

import moe.shizuku.manager.feature.registry.FeatureCategory
import moe.shizuku.manager.feature.registry.FeatureProvider
import moe.shizuku.manager.feature.registry.FeatureRegistry
import moe.shizuku.manager.ui.Detail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class {test_name} {{

    @Test
    fun registeredWithExpectedMetadata() {{
        val definition = FeatureRegistry.require(Detail.{detail_name})
        assertEquals("{snake}", definition.id)
        assertEquals(FeatureCategory.{category}, definition.category)
        assertEquals({min_api}, definition.minApi)
        {provider_assertion}
    }}
}}
'''

    planned_files = [
        str(p.relative_to(repo_root).as_posix())
        for p in (detail_path, registry_path, labs_screen_path, detail_host_path, strings_path, screen_path, test_path)
    ]

    if dry_run:
        return {
            "dry_run": True,
            "detail": detail_name,
            "screen": screen_name,
            "test": test_name,
            "files_to_modify_or_create": planned_files,
        }

    detail_path.write_text(new_detail_txt, encoding="utf-8", newline="\n")
    registry_path.write_text(new_registry_txt, encoding="utf-8", newline="\n")
    labs_screen_path.write_text(new_labs_txt, encoding="utf-8", newline="\n")
    detail_host_path.write_text(new_host_txt, encoding="utf-8", newline="\n")
    strings_path.write_text(new_strings_txt, encoding="utf-8", newline="\n")
    screen_path.parent.mkdir(parents=True, exist_ok=True)
    screen_path.write_text(screen_code, encoding="utf-8", newline="\n")
    test_path.parent.mkdir(parents=True, exist_ok=True)
    test_path.write_text(test_code, encoding="utf-8", newline="\n")

    return {
        "scaffolded": True,
        "detail": detail_name,
        "screen": screen_name,
        "test": test_name,
        "files_changed": planned_files,
        "verify_next": "Run `run_checks` with `task='labs-tests'` and `task='compile'` to verify on OmniShizuku.",
    }


def tool_scaffold_plugin(repo_root: Path, args: dict) -> dict:
    """Generate a standalone OmniShizuku plugin (ADB Module ZIP or OmniPlugin APK contract)."""
    plugin_id = str(args.get("plugin_id") or "").strip().lower()
    if not PLUGIN_ID_RE.match(plugin_id) or ".." in plugin_id:
        raise ValueError("plugin_id must match ^[a-z][a-z0-9._-]{1,63}$ without '..'")

    plugin_type = str(args.get("plugin_type") or "adb_module").strip().lower()
    if plugin_type not in ("adb_module", "apk_contract"):
        raise ValueError("plugin_type must be 'adb_module' or 'apk_contract'")

    name = str(args.get("name") or plugin_id).strip()
    description = str(args.get("description") or f"OmniShizuku plugin for {name}").strip()
    author = str(args.get("author") or "OmniShizuku Contributor").strip()
    shell_command = str(args.get("shell_command") or "getprop ro.build.version.release").strip()
    requires_shizuku = bool(args.get("requires_shizuku", True))
    package_zip = bool(args.get("package_zip", plugin_type == "adb_module"))
    dry_run = bool(args.get("dry_run", False))

    package_name = str(args.get("package_name") or f"io.github.omnishizuku.{plugin_id.replace('-', '_').replace('.', '_')}").strip()
    if plugin_type == "apk_contract" and not PACKAGE_ID_RE.match(package_name):
        raise ValueError("package_name must be a valid Android applicationId (e.g. com.example.plugin)")

    out_dir = repo_root / "plugins" / "generated" / plugin_id
    zip_out = repo_root / "plugins" / "generated" / f"{plugin_id}.zip"

    if plugin_type == "adb_module":
        safe_cmd_js = (
            shell_command
            .replace("\\", "\\\\")
            .replace('"', '\\"')
            .replace("'", "\\'")
            .replace("\r", "")
            .replace("\n", "\\n")
            .replace("<", "\\u003c")
            .replace(">", "\\u003e")
        )
        html_name = html_escape(name)
        html_desc = html_escape(description)
        files = {
            "module.prop": (
                f"id={plugin_id}\n"
                f"name={name}\n"
                f"version=v1.0.0\n"
                f"versionCode=1\n"
                f"author={author}\n"
                f"description={description}\n"
                f"usesShellBridge={'true' if requires_shizuku else 'false'}\n"
            ),
            "action.sh": (
                "#!/system/bin/sh\n"
                f"# Action script for {name}\n"
                f"{shell_command}\n"
            ),
            "webroot/index.html": f"""<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>{html_name}</title>
  <style>
    body {{ font-family: system-ui, sans-serif; margin: 16px; background: #111318; color: #e2e2e9; }}
    button {{ padding: 10px 16px; border-radius: 10px; border: 0; background: #adc6ff; color: #002e69; font-weight: 600; }}
    pre {{ background: #1e2027; padding: 12px; border-radius: 10px; overflow-x: auto; }}
  </style>
</head>
<body>
  <h2>{html_name}</h2>
  <p>{html_desc}</p>
  <button onclick="runPlugin()">Run Command</button>
  <pre id="out">Ready.</pre>
  <script>
    function runPlugin() {{
      if (!window.Shizuku) {{
        document.getElementById('out').textContent = 'Enable Full Trust + Full Access to use Shizuku JS bridge.';
        return;
      }}
      const res = JSON.parse(window.Shizuku.exec('{safe_cmd_js}'));
      document.getElementById('out').textContent = res.stdout || res.stderr || ('exitCode=' + res.exitCode);
    }}
  </script>
</body>
</html>
""",
            "README.md": (
                f"# {name}\n\n"
                f"{description}\n\n"
                f"- **Type:** ADB Module ZIP (`module.prop` + `webroot/index.html` + `action.sh`)\n"
                f"- **Install:** Open OmniShizuku -> Labs -> Labs Store -> Install Local ZIP\n"
            ),
        }
    else:
        files = {
            "AndroidManifest.xml": f"""<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="{package_name}">
    <application android:label="{xml_escape(name)}">
        <activity
            android:name=".PluginEntryActivity"
            android:exported="true">
            <intent-filter>
                <action android:name="moe.shizuku.plugin.ACTION_LAB_PLUGIN" />
                <category android:name="android.intent.category.DEFAULT" />
            </intent-filter>
            <meta-data android:name="moe.shizuku.plugin.id" android:value="{package_name}" />
            <meta-data android:name="moe.shizuku.plugin.name" android:value="{xml_escape(name)}" />
            <meta-data android:name="moe.shizuku.plugin.description" android:value="{xml_escape(description)}" />
            <meta-data android:name="moe.shizuku.plugin.category" android:value="Plugins" />
            <meta-data android:name="moe.shizuku.plugin.requires_shizuku" android:value="{'true' if requires_shizuku else 'false'}" />
        </activity>
    </application>
</manifest>
""",
            "PluginEntryActivity.kt": f"""package {package_name}

import android.app.Activity
import android.os.Bundle
import android.widget.TextView

class PluginEntryActivity : Activity() {{
    override fun onCreate(savedInstanceState: Bundle?) {{
        super.onCreate(savedInstanceState)
        val caller = intent.getStringExtra("moe.shizuku.plugin.extra.CALLER_PACKAGE").orEmpty()
        val shizukuReady = intent.getBooleanExtra("moe.shizuku.plugin.extra.SHIZUKU_READY", false)
        setContentView(TextView(this).apply {{
            text = "{_kotlin_string(name)} launched from $caller (Shizuku ready=$shizukuReady)"
            setPadding(48, 48, 48, 48)
        }})
    }}
}}
""",
            "README.md": (
                f"# {name} (OmniPlugin Contract APK)\n\n"
                f"Build this standalone APK with package `{package_name}`. Once installed, OmniShizuku discovers it automatically in Labs.\n"
            ),
        }

    planned = [str((out_dir / rel).relative_to(repo_root).as_posix()) for rel in files]
    if plugin_type == "adb_module" and package_zip:
        planned.append(str(zip_out.relative_to(repo_root).as_posix()))

    if dry_run:
        return {
            "dry_run": True,
            "plugin_id": plugin_id,
            "plugin_type": plugin_type,
            "files_to_create": planned,
        }

    for rel, content in files.items():
        dest = out_dir / rel
        dest.parent.mkdir(parents=True, exist_ok=True)
        dest.write_text(content, encoding="utf-8", newline="\n")

    if plugin_type == "adb_module" and package_zip:
        zip_out.parent.mkdir(parents=True, exist_ok=True)
        with zipfile.ZipFile(zip_out, "w", compression=zipfile.ZIP_DEFLATED) as zf:
            for rel in files:
                zf.write(out_dir / rel, arcname=rel)

    return {
        "scaffolded": True,
        "plugin_id": plugin_id,
        "plugin_type": plugin_type,
        "files_created": planned,
        "zip_path": str(zip_out.relative_to(repo_root).as_posix()) if (plugin_type == "adb_module" and package_zip) else None,
        "store_entry": {
            "id": f"adbmodule.{plugin_id}" if plugin_type == "adb_module" else f"plugin.{plugin_id}",
            "name": name,
            "description": description,
            "author": author,
            "repo_full_name": "<owner>/<repo>",
            "kind": "ADB_MODULE" if plugin_type == "adb_module" else "COMPANION_APK",
            "package_name": package_name if plugin_type == "apk_contract" else None,
            "requires_shizuku": requires_shizuku,
        },
    }


def tool_audit_plugin_zip(repo_root: Path, args: dict) -> dict:
    """Statically scan a plugin ZIP archive for Zip-Slip paths, zip bombs, ELF binaries, and risky scripts."""
    raw_path = str(args.get("zip_path") or "").strip()
    if not raw_path:
        raise ValueError("zip_path is required")
    candidate = Path(raw_path)
    repo_resolved = repo_root.resolve()
    if candidate.is_absolute():
        target = candidate.resolve()
    else:
        target = (repo_resolved / candidate).resolve()
        target.relative_to(repo_resolved)
    if not target.is_file():
        raise FileNotFoundError(f"ZIP file not found: {raw_path}")

    zip_slip_entries = []
    findings = []
    files_scanned = 0
    total_entries = 0
    total_bytes = 0
    max_entry_bytes = 1024 * 1024
    max_entries = 4096
    max_total_bytes = 32 * 1024 * 1024
    text_exts = {".sh", ".prop", ".html", ".htm", ".js", ".ts", ".json", ".xml", ".kt", ".java", ".py", ".txt", ".md"}

    with zipfile.ZipFile(target, "r") as zf:
        for info in zf.infolist():
            total_entries += 1
            if total_entries > max_entries:
                findings.append({"file": target.name, "severity": "HIGH", "reason": "Archive entry count exceeds 4096 (possible zip bomb)"})
                break
            name = info.filename
            if name.startswith("/") or name.startswith("\\") or ".." in Path(name).parts or "\x00" in name:
                zip_slip_entries.append(name)
            if info.is_dir():
                continue

            with zf.open(info, "r") as member:
                raw_bytes = member.read(max_entry_bytes + 1)
            total_bytes += len(raw_bytes)
            if total_bytes > max_total_bytes:
                findings.append({"file": name, "severity": "HIGH", "reason": "Cumulative archive size exceeds 32 MB safety limit"})
                break
            if len(raw_bytes) > max_entry_bytes:
                findings.append({"file": name, "severity": "HIGH", "reason": "Decompressed entry exceeds 1 MB text/script scan limit"})
                continue

            if raw_bytes.startswith(b"\x7fELF"):
                findings.append({"file": name, "severity": "HIGH", "reason": "Unexpected native ELF binary inside plugin ZIP"})
                continue

            ext = Path(name).suffix.lower()
            if ext not in text_exts and Path(name).name not in ("module.prop", "action.sh", "service.sh", "post-fs-data.sh", "install.sh"):
                continue
            files_scanned += 1
            data = raw_bytes.decode("utf-8", errors="replace")
            for severity, pattern, reason in PLUGIN_AUDIT_RULES:
                if pattern.search(data):
                    findings.append({"file": name, "severity": severity, "reason": reason})

    if zip_slip_entries or any(f["severity"] == "HIGH" for f in findings):
        risk_level = "HIGH"
    elif findings:
        risk_level = "MEDIUM"
    else:
        risk_level = "LOW"

    return {
        "zip_path": str(target),
        "risk_level": risk_level,
        "files_scanned": files_scanned,
        "zip_slip_entries": zip_slip_entries,
        "findings": findings,
        "recommendation": (
            "Safe baseline: no dangerous patterns detected in static scan."
            if risk_level == "LOW"
            else "Review flagged findings carefully before installing."
        ),
    }
