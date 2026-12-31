<div align="center">

<img src="manager/src/main/res/mipmap-xxxhdpi/icon.png" width="128" height="128" alt="OmniShizuku Logo">

# OmniShizuku

**A powerful, feature-rich fork of Shizuku with enhanced modules, modern UI, and extended system control capabilities.**

[![GitHub](https://img.shields.io/badge/GitHub-krishna3163%2FOmniShizuku-blue?logo=github&style=for-the-badge)](https://github.com/krishna3163/OmniShizuku)
[![Telegram](https://img.shields.io/badge/Telegram-Join%20Community-2CA5E0?logo=telegram&style=for-the-badge)](https://t.me/OmniShizuku)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg?style=for-the-badge)](LICENSE)
[![Android](https://img.shields.io/badge/Android-8.0%2B-green?logo=android&style=for-the-badge)](https://developer.android.com)
[![API](https://img.shields.io/badge/API%20Level-26%2B-brightgreen?style=for-the-badge)](https://developer.android.com/guide/topics/manifest/uses-sdk-element)
[![Shizuku](https://img.shields.io/badge/Powered%20by-Shizuku%20API-orange?style=for-the-badge)](https://github.com/RikkaApps/Shizuku)

🌐 **Documentation available in:** [English](./README.md) • [हिन्दी](./readme/README.hi.md) • [Español](./readme/README.es.md) • [Français](./readme/README.fr.md) • [中文（简体）](./readme/README.zh.md) • [中文（繁體）](./readme/README.zh_tw.md) • [العربية](./readme/README.ar.md) • [日本語](./readme/README.ja.md) • [Português](./readme/README.pt.md) • [Қазақша](./readme/README.kk.md) • [Qazaqşa](./readme/README.kk-Latn.md)

</div>

---

## 📖 Table of Contents

- [Overview](#-overview)
- [Screenshots](#-screenshots)
- [Why Use OmniShizuku?](#-why-use-omnishizuku)
- [Key Features](#-key-features)
  - [Built-in Stores & Catalogs](#-built-in-stores--catalogs)
  - [Labs - Advanced System Tools (60 Tools)](#labs---advanced-system-tools)
  - [Modules System](#modules-system)
  - [Call Recording](#call-recording)
  - [AI & Developer Features](#ai--developer-features)
  - [UI/UX Enhancements](#uiux-enhancements)
- [Feature Comparison](#-feature-comparison-with-other-shizuku-forks)
- [System Requirements](#-system-requirements)
- [Installation](#-installation)
- [Getting Started](#-getting-started)
- [Building from Source](#-building-from-source)
- [Architecture & Security](#-architecture--security)
- [Permissions Explained](#-permissions-explained)
- [Contributing](#-contributing)
- [Credits & Acknowledgments](#-credits--acknowledgments)
- [License](#-license)
- [Support](#-support)
- [Star History](#-star-history)

---

## 🔍 Overview

**OmniShizuku** is an extensively enhanced, open-source fork of the original [Shizuku](https://github.com/RikkaApps/Shizuku) project. It extends Shizuku's powerful system-level API access by combining it with a vast collection of practical utilities, system tweaks, privacy controls, and an intuitive modern interface.

🌐 **Documentation available in:** [English](./README.md) • [हिन्दी](./readme/README.hi.md) • [Español](./readme/README.es.md) • [Français](./readme/README.fr.md) • [中文（简体）](./readme/README.zh.md) • [中文（繁體）](./readme/README.zh_tw.md) • [العربية](./readme/README.ar.md) • [日本語](./readme/README.ja.md) • [Português](./readme/README.pt.md) • [Қазақша](./readme/README.kk.md) • [Qazaqşa](./readme/README.kk-Latn.md)
Built with **Material Design 3 Expressive**, OmniShizuku empowers users to take full control of their Android device without requiring full root access in most cases - leveraging Shizuku's ADB/root bridging capabilities. From display customization and battery optimization to app management, debloating, call recording, and advanced automation, OmniShizuku is your all-in-one system utility suite.

---

## 📸 Screenshots

| **Home & Status** | **App Permissions** | **ADB Modules** | **Labs Catalog** | **Comput (Terminal & AI)** | **Settings** |
|:---:|:---:|:---:|:---:|:---:|:---:|
| <img src="screenshots/home.png" width="165" alt="Home Screen" /> | <img src="screenshots/manage_apps.png" width="165" alt="Manage Authorized Apps" /> | <img src="screenshots/modules.png" width="165" alt="ADB Modules" /> | <img src="screenshots/labs.png" width="165" alt="Labs Catalog" /> | <img src="screenshots/comput.png" width="165" alt="Comput Console" /> | <img src="screenshots/settings.png" width="165" alt="Settings Screen" /> |
| Real-time service status & wireless ADB pairing | Whitelist mode, granular permissions & session-only access | Magisk/KernelSU-style ZIP module installer & manager | 39+ powerful system controls & tweaks | Privileged shell terminal with Gemini/AI generation | Device Owner, backups, automation & security config |

---

### 🔬 Featured Labs & System Capabilities

| **System Controls & Power Tools** | **Native ShizuWall Firewall** |
|:---:|:---:|
| <img src="screenshots/labs_tools.png" width="260" alt="Labs System Tools" /> | <img src="screenshots/shizuwall.png" width="260" alt="ShizuWall Firewall" /> |
| Enforce Doze, Mixed Audio, Private DNS & Screen Security | Zero-VPN native firewall with tracker scanner & appop rules |

---

## 💡 Why Use OmniShizuku?

- **All-in-One Solution** - No need for multiple root/ADB apps. Everything from debloating to display tweaks in one place.
- **No Root Required** - Works with Shizuku via Wireless ADB (Android 11+) or ADB, making it accessible to a wider audience.
- **Modern & Intuitive UI** - Clean Material 3 Expressive interface with smooth animations, dynamic theming, and optimized layouts for phones, tablets, TVs and Wear OS.
- **Actively Enhanced** - Regular updates with new features, bug fixes, and improvements beyond the original Shizuku.
- **Privacy-Focused** - Granular control over app permissions, appops, hiding features, and system-level restrictions.
- **Safe & Reversible** - Most changes are reversible, with backup/restore capabilities for debloating and module management.
- **Extensible Module System** - Community-driven modules with built-in catalog, discovery, and installation support.
- **Enterprise-Grade Stability** - Defensive coding practices, crash handling, timeout safeguards, and OEM compatibility fixes.

---

## ✨ Key Features

### 🛒 Built-in Stores & Catalogs

OmniShizuku unifies app, module, and plugin discovery into cohesive Material 3 stores (with search, category filters, release/update checks, and direct download/install):

| Store / Catalog | Where to Find | What It Provides |
| --- | --- | --- |
| **Shizuku Store** | Apps Tab (`Shizuku Apps → Shizuku Store`) & Labs | Built-in catalog to discover, browse, and download open-source Android apps powered by Shizuku. |
| **Curated Shizuku** | Apps Tab (`Shizuku Apps → Curated Shizuku`) | Curated feed of recommended Shizuku-compatible apps with quick install and status tracking. |
| **Root Catalog** | Apps Tab (`Root Apps → Root Catalog`) | Curated directory of open-source root utilities and companion apps for rooted devices. |
| **AxPlugin Store** | Apps Tab (`AxManager → AxPlugin Store`) | Dedicated store for AxManager-compatible plugins alongside your installed AxManager plugins. |
| **Module Store** | Apps Tab (`ADB / Magisk → Module Store`) | GitHub-backed catalog of ADB & Magisk-style Shizuku modules (`shevery-modules`) with WebUI support, update checks, and 1-tap install. |
| **Labs Store** | Labs Tab (`Plugins & Extensions → Labs Store`) | Extensible plugin market for downloadable Labs extensions (`.zip`/`.apk` GitHub plugins) with offline cache sync and audit info. |
| **Dolphy Plugin Store** | Labs Tab (`Dolphy Hardware Lab`) | Hardware lab store for BLE, NFC, IR (IRDB), and Flipper-compatible plugin packs & companion management *(included in Standard builds; excluded in `-PexcludeDolphy=true` Lite builds)*. |

### Labs - Advanced System Tools

The Labs catalog houses **60 built-in system-level tools** (plus downloadable Labs Store & custom shell plugins) organized cleanly across **9 categories**:

#### 📱 App Management (8 Tools)
| Feature | Description |
| --- | --- |
| **App Ops** | Granular control over hidden app permissions, runtime op gates, and background privileges. |
| **Firewall** | Network-level app firewall blocking Wi-Fi and mobile data per application without consuming a VPN slot. |
| **Autostart** | Restrict applications from waking up or starting background services automatically at device boot. |
| **Hiding Modes** | Hide Developer Options, USB/Wireless Debugging, Accessibility services, Private DNS, and VPN states from detection. |
| **Force Dark Mode** | System-wide forced dark theme across third-party applications, even without native dark theme support. |
| **Universal Debloater (UAD)** | Community safety-ranked package debloater with safety ratings, explanations, and 1-tap restore. |
| **App Freezer** | Instantly freeze and suspend background applications to reclaim RAM and halt battery drain. |
| **Active App Monitor** | Live inspector for running apps, services, PIDs, memory (RSS/PSS), and CPU usage with force-stop controls. |

#### 🔋 Device & Power (6 Tools)
| Feature | Description |
| --- | --- |
| **Battery Center** | Hardware-backed battery health (SoH / design vs. full capacity), charging stats, cycles, and battery guard tools. |
| **Power Menu** | Privileged reboot to System, Recovery, Bootloader/Fastboot, Safe Mode, or instant power off. |
| **Pocket Mode** | Proximity-based accidental touch and pocket lock protection. |
| **Game Boost & Optimize** | System-level performance tuning, refresh rate, animation scaling, touch/DNS/Vulkan tweaks, and heat alerts. |
| **Enforce Doze (Deep Sleep)** | Force immediate aggressive Doze deep sleep mode whenever the screen turns off. |
| **Caffeinate** | Keep device screen awake with a tile and persistent notification for reading or navigation. |

#### 🌐 Network & Connectivity (7 Tools)
| Feature | Description |
| --- | --- |
| **Ghost Network Controller (Beta)** | Telephony, SIM presets, scheduling, and network diagnostics controller. |
| **Private DNS** | Switch between encrypted DNS providers (Cloudflare, AdGuard, Quad9, Google, NextDNS, Custom) with auto-revert timers. |
| **Wi-Fi Passwords** | View, copy, and export saved Wi-Fi network credentials directly via privileged shell. |
| **Carrier Tethering** | Bypass carrier entitlement checks and restrictions on Wi-Fi hotspot and USB tethering. |
| **SignalLock** | Band/cell/PLMN lock, EARFCN/ARFCN/PCI inspection, 4G LTE / 5G NR / VoLTE / VoWiFi radio & modem console. |
| **Location Simulation (Beta)** | Mock GPS location picker (OpenStreetMap), route simulation, and saved coordinate presets. |
| **ShizuWall Firewall** | Advanced firewall interface featuring an integrated tracker & telemetry scanner, iptables rules, and socket monitor. |

#### 🔊 Audio & Media (9 Tools)
| Feature | Description |
| --- | --- |
| **SoundMaster** | Per-app audio focus, volume routing mixer, and equalizer controls. |
| **Audio Stream Master** | Independent fine-grained volume sliders for Media, Ring, Alarm, Call, Voice, and System audio streams. |
| **Mixed Audio** | Multi-app concurrent audio playback bypass (prevent background apps from pausing when another app plays audio). |
| **Custom Sound** | Customize, import, and restore system sounds (ringtone, notification, alarm, touch, charging, lock/unlock, screenshot). |
| **Custom Haptic** | Vibration pattern editor with custom intensity and waveform controls. |
| **Volume Booster** | Stream loudness DSP booster with presets and history. |
| **Bass Booster** | Subwoofer-style low-frequency equalizer (`31Hz`, `62Hz`, `125Hz`) with presets. |
| **Call Recorder (Beta)** | Built-in local audio recording and optional call-state auto-recording using Android `MediaRecorder`. |
| **Universal Picture-in-Picture (Beta)** | Force any unsupported app into Picture-in-Picture (PiP) mode using virtual display projection. |

#### 🎨 Display & Personalization (8 Tools)
| Feature | Description |
| --- | --- |
| **Display Tweaker** | Override display resolution, modify screen density (DPI), and force custom refresh rates. |
| **Per-App Screen Rotation** | Force portrait, landscape, or auto-orientation on a per-application basis. |
| **Theme Patcher** | System-level accent colors, font styling, and UI theme modifications. |
| **Theme Settings** | Material You dynamic color and in-app theme customization. |
| **Wallpaper Labs** | Experimental wallpaper engine with palette extraction, parallax, blur, and live video wallpaper tools. |
| **Wallpaper Studio** | HD/4K wallpaper browser, collections, editor, and switcher (powered by WallYou integration). |
| **SystemUI Tuner** | Customize status bar icon visibility, battery icon styles, clock seconds, and immersive navigation. |
| **Quick Settings Tiles** | Interactive manager and setup suite for custom Quick Settings tiles (Private DNS, USB Debugging, Auto-Revert, etc.). |

#### 🛡️ Privacy & Security (4 Tools)
| Feature | Description |
| --- | --- |
| **Permissions Manager** | Overview and revocation/granting of elevated permissions across all installed packages. |
| **Screen Security & DRM** | Bypass `FLAG_SECURE` restrictions to allow screenshots and screen recording in protected apps. |
| **Root & Privilege Check** | Built-in environment inspector (`dfroot`) for Shizuku UID and available `su` binaries. |
| **Stealth Mode** | Anti-detection measures to prevent target apps from detecting Shizuku, root, or debugging state. |

#### 🤖 Automation & Smart Controls (7 Tools)
| Feature | Description |
| --- | --- |
| **Auto DND (Zen Mode)** | Automated Do Not Disturb rules based on foreground app focus, custom schedules, and triggers. |
| **Advanced Gestures** | Back tap, camera twist, flip-to-DND, and shake-for-torch gesture triggers. |
| **Activities Launcher** | Inspect and launch exported, unexported, or hidden Android activities and intents. |
| **Intents** | Fire custom explicit or implicit system intents, broadcast receivers, and services. |
| **Shut Up** | Quick-mute notifications and audio for noisy or distracting apps. |
| **Multi-Device Shizuku** | Remote ADB wireless pairing and management across multiple devices. |
| **Plus Suite & Experimental (Beta)** | Experimental startup, root compatibility, and Omni Plus suite toggles. |

#### 🛠️ Developer & Diagnostics (9 Tools)
| Feature | Description |
| --- | --- |
| **Shell** | Interactive privileged command-line terminal with real-time streaming output. |
| **LocalShell** | Standalone local shell interface for raw ADB commands and intent shell scripts. |
| **Terminal Apps** | Quick switcher and launcher for external terminal emulators. |
| **Log Viewer** | Real-time system logcat viewer with tag, package, level filtering, and export capabilities. |
| **Device Info** | Comprehensive hardware, kernel, battery health, thermal sensors, and SoC dashboard. |
| **Files** | Privileged filesystem browser with read/write access to protected `/data` and app directories. |
| **App Installer Pro** | Privileged package installer supporting APK, APKS, APKM, XAPK split bundles, and bulk ZIP installs. |
| **AI Settings Assistant** | Natural-language settings search and help powered by on-device Gemini Nano / embeddings. |
| **Dolphy Hardware Lab** | Clean-room BLE inspector, NFC tag reader, IR Remote Lab (USB IR / IRDB), Network/mDNS tools, and Dolphy plugins *(Standard builds only)*. |

#### 🧩 Plugins & Extensions (2 Built-in + Store & Custom Plugins)
| Feature | Description |
| --- | --- |
| **Labs Store** | Browse, audit, and install downloadable Labs plugins directly into the Labs catalog. |
| **More Applications (Shizuku Store)** | Discover and install community open-source apps built for Shizuku. |

### Modules System

OmniShizuku features a powerful, extensible module system inspired by Magisk/KernelSU modules but designed for Shizuku-based mods:

- **Module Catalog** - Browse community modules from a curated GitHub-based catalog with search, filtering, and sorting.
- **Module Discovery** - Automatic discovery of modules from GitHub repositories tagged with `shevery-modules` or official sources.
- **One-Tap Installation** - Download, verify, and install modules directly from the app with progress tracking.
- **Module Manager** - Enable, disable, update, and remove installed modules with ease.
- **WebUI Support** - Many modules include web-based configuration interfaces accessible from within the app.
- **Module Scripts** - Execute install, uninstall, service, and boot scripts with proper logging and error handling.
- **Update Checker** - Automatic update detection for installed modules from their GitHub releases.
- **Safe Installation** - Validation of module structure, props, and scripts before installation.
- **Cross-Platform UI** - Optimized module screens for phones, tablets, TVs, and Wear OS.

### Call Recording

Built-in support for local audio recording and optional call-state auto-recording using standard Android `MediaRecorder`:

- **MediaRecorder Pipeline** - Supports M4A (AAC), 3GP (AMR), and MP4 (AAC) local recording.
- **Foreground Service** - Persistent recording foreground service (`microphone` type) with live notifications.
- **Call State Auto-Recording** - Optional automatic start/stop via `PhoneStateReceiver` with incoming/outgoing/contact filters.
- **Recording Management** - View, play, and delete recordings with an intuitive UI.
- **Permission Handling** - Runtime permission checks for microphone, phone state, contacts, and notifications.

### AI & Developer Features

- **AI Manager** - Integrated AI capabilities with support for multiple providers (configurable in settings).
- **Developer Options** - Advanced developer tools, debugging utilities, and experimental features.
- **Bug Report System** - Built-in bug reporting with logs, device info, and crash reports.
- **Labs Reapply** - Reapply persistent lab modifications after updates or reboots.
- **Device Info Dashboard** - Comprehensive device information with detailed hardware, software, and system properties.
- **Log Viewer** - Real-time logcat viewer with filtering and search capabilities.

### UI/UX Enhancements

- **Material 3 Expressive Design** - Latest Material Design with dynamic color theming (Material You) support.
- **Multi-Form Factor Support** - Optimized for phones, tablets, foldables, Android TV, and Wear OS.
- **Dark Mode & AMOLED Black** - Full dark theme support with pure black option for AMOLED displays.
- **Smooth Animations** - Polished transitions, lazy motion blur optimization, and fluid interactions.
- **Adaptive Layouts** - Responsive UI that adapts to screen sizes and orientations.
- **Localization** - Extensive multi-language support (English, Hindi, Spanish, French, Chinese, Russian, Japanese, Arabic, Kazakh, and more).
- **Accessibility** - Wireless ADB Auto-PIN with accessibility service support (opt-in only).
- **Performance Optimized** - Lazy loading, bounded data fetching, timeout safeguards, and efficient memory usage.
- **Crash Resilience** - Defensive binder access, uncaught exception handling, and graceful degradation on OEM-specific issues.

---

## 📊 Feature Comparison with Other Shizuku Forks

| Feature | **OmniShizuku** | **Shizuku (Original)** | **Shizuku Next** | **Xhizuku** | **Shevery** | **ShizukuPlus** | **Stellar** |
| --- | :------------: | :--------------------: | :------------: | :--------: | :--------: | :------------: | :--------: |
| **Base Functionality** | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ |
| **Wireless ADB / TCP Mode** | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ |
| **Root Support** | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ |
| **Dhizuku Support** | ✅ | ❌ | ❌ | ❌ | ✅ | ✅ | ❌ |
| **Autostart** | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ |
| **Module System** | ✅ | ❌ | ❌ | ✅ | ✅ | ❌ | ❌ |
| **Labs Advanced Tools (60 Tools)** | ✅ | ❌ | Partial | Partial | Partial | ❌ | Partial |
| **App Debloater (UAD)** | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| **App Freezer** | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| **Firewall (Zero-VPN)** | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| **Quick Settings Tiles Suite (18 tiles)** | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| **ShizuWall Native Firewall** | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| **Tracker & Telemetry Scanner** | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| **Caffeinate Screen Stay-Awake** | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| **Private DNS Auto-Revert & Cycles** | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| **Root & Privilege Check** | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| **WallYou Dynamic Wallpapers** | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| **Universal Picture-in-Picture** | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| **Display Tweaker** | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| **Call Recording** | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| **Theme Patcher** | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| **Built-in Terminal** | ✅ | ❌ | ✅ | ❌ | ✅ | ❌ | ✅ |
| **AI Integration** | ✅ | ❌ | ❌ | ❌ | ✅ | ❌ | ❌ |
| **Material 3 Expressive** | ✅ | ❌ | Material 3 | Material 3 | Material 3 | ❌ | ❌ |
| **TV/Wear OS Support** | ✅ | Partial | Partial | Partial | ❌ | ❌ | ❌ |
| **Onboarding Flow** | ✅ | ❌ | ❌ | ✅ | ❌ | ❌ | ❌ |
| **Stealth Features** | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| **Wireless ADB Auto-PIN** | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| **License** | GPL-3.0 | Apache-2.0 | Apache-2.0 | Apache-2.0 | Apache-2.0 | Apache-2.0 | MPL-2.0 |

*Comparison is based on publicly available features at the time of writing. Features may change over time.*

---

## 📱 System Requirements

| Component | Requirement |
| --- | --- |
| **Android Version** | Android 5.0 (Lollipop) API 21 or higher |
| **Architecture** | arm64-v8a, armeabi-v7a, x86, x86_64 |
| **Shizuku** | Shizuku service must be running (via Wireless Debugging, ADB over USB, or Root) |
| **Permissions** | Shizuku permission grant required for most features |
| **Storage** | ~50-80 MB for installation (varies by features) |
| **Optional** | Accessibility service for Wireless ADB Auto-PIN feature |

---

## 📥 Installation

### From GitHub Releases (Recommended)

1. Go to the [Releases page](https://github.com/krishna3163/OmniShizuku/releases)
2. Download the latest `manager-debug.apk` or `manager-release.apk`
3. Install the APK on your Android device
4. Follow the setup process

### Via ADB

```bash
adb install -r OmniShizuku.apk
```

### Important Notes

- **Default build (`com.krishna.omnishizuku`):** Uses a different package identity from official Shizuku (`moe.shizuku.privileged.api`). Most apps that use the standard Shizuku API work with OmniShizuku without installing separate Shizuku, while apps that hardcode the `moe.shizuku.privileged.api` package name (such as **Hex Installer**, `project.vivid.hex.bodhi`) may not detect the default build.
- **Shizuku-compatible build (`-PshizukuCompat=true`):** Builds OmniShizuku with `applicationId "moe.shizuku.privileged.api"` as a drop-in replacement for official Shizuku. You must uninstall official Shizuku (or Shizuku-Next) first before installing it. See [Shizuku-Compatible Build (`-PshizukuCompat=true`)](#shizuku-compatible-build--pshizukucompattrue) below.
- **Installing alongside stock Shizuku:** Because default OmniShizuku still shares certain permission names and provider authorities with stock Shizuku, installing both side by side without modification can fail with Android package conflicts. See the community workaround in [docs/side-by-side-patch.md](docs/side-by-side-patch.md).
- Some features require specific Android versions or device capabilities.
- For call recording features, additional permissions may be required depending on Android version.

---

## 🚀 Getting Started

1. **Install OmniShizuku** - Download and install the APK
2. **Setup Shizuku** - Start Shizuku service via Wireless Debugging (Android 11+) or ADB/Root
3. **Grant Permission** - Open OmniShizuku and grant Shizuku permission when prompted
4. **Explore** - Navigate through Home, Apps, Modules, Labs, and Settings tabs
5. **Customize** - Head to Essentials Hub or Labs to enable features you need
6. **Stay Safe** - Read feature descriptions before applying system-level changes

**For Wireless Debugging (Android 11+):**
- Go to `Settings > Developer Options > Wireless debugging` and pair with OmniShizuku or Shizuku

**For ADB (via PC):**
```bash
adb shell sh /storage/emulated/0/Android/data/moe.shizuku.privileged.api/start.sh
```
*(Or use the appropriate start command for your setup)*

---

## 🔨 Building from Source

### Prerequisites

- [Android Studio](https://developer.android.com/studio) (latest stable) or [Android SDK](https://developer.android.com/studio#command-tools)
- [JDK 17](https://adoptium.net/) or higher
- [Git](https://git-scm.com/)
- Gradle (wrapper included)

### Clone and Build

```bash
# Clone the repository
git clone https://github.com/krishna3163/OmniShizuku.git
cd OmniShizuku

# Build debug APK
./gradlew :manager:assembleDebug

# Build release APK (requires signing configuration)
./gradlew :manager:assembleRelease

# Install to connected device
./gradlew :manager:installDebug
```

The debug APK will be located at: `manager/build/outputs/apk/debug/manager-debug.apk`

### Shizuku-Compatible Build (`-PshizukuCompat=true`)

Some third-party apps — including **Hex Installer** (`project.vivid.hex.bodhi`) — explicitly look for the official Shizuku package identity (`moe.shizuku.privileged.api`) rather than discovering alternate forks. OmniShizuku provides an opt-in Gradle property (`-PshizukuCompat=true`, added in PR #885) to build a drop-in variant with that package identity without modifying default builds or CI tasks.

```bash
# Build Shizuku-compatible release APK (requires signing configuration)
./gradlew :manager:assembleRelease -PshizukuCompat=true
```

#### Default vs. Compatible Build

| Property | Default build | Shizuku-compatible build (`-PshizukuCompat=true`) |
| --- | --- | --- |
| **`applicationId`** | `com.krishna.omnishizuku` | `moe.shizuku.privileged.api` |
| **`BuildConfig.SHIZUKU_COMPAT_BUILD`** | `false` | `true` |
| **API v23 permission** | `com.krishna.omnishizuku.permission.API_V23` | `moe.shizuku.privileged.api.permission.API_V23` |
| **Copied APK name (`out/apk/`)** | `omnishizuku-<versionPrefix>-<buildType>.apk` | `omnishizuku-<versionPrefix>-shizukuCompat-<buildType>.apk` |
| **Official Shizuku installed?** | Different `applicationId`; see [side-by-side patch](docs/side-by-side-patch.md) if Android reports permission/provider conflicts | **Must uninstall** official Shizuku / Shizuku-Next (or any app using `moe.shizuku.privileged.api`) first |

*Note: `copyDebugManagerApk` and `copyReleaseManagerApk` in `manager/build.gradle` copy the generated APK into `out/apk/` and add the `-shizukuCompat` tag only when `-PshizukuCompat=true` is passed.*

#### FAQ & Troubleshooting

- **Do I need to install separate Shizuku after installing OmniShizuku?**
  Usually no. Most apps using the Shizuku API work with OmniShizuku alone. You only need the `-PshizukuCompat=true` build (or stock Shizuku via the [side-by-side patch](docs/side-by-side-patch.md)) for apps that explicitly check for `moe.shizuku.privileged.api`.
- **Does `-PshizukuCompat=true` guarantee compatibility with every app?**
  No. It only switches `applicationId` and `${applicationId}.permission.API_V23` references (via `manager/build.gradle` and `manager/src/main/AndroidManifest.xml`). Apps that enforce signing-certificate checks, specific upstream versions, or OEM/Android-version restrictions may still fail or behave differently.
- **Do I have to uninstall the default OmniShizuku build before installing the compatible build?**
  No, they have different package IDs (`com.krishna.omnishizuku` vs. `moe.shizuku.privileged.api`), so they do not replace each other in place. However, you **must** uninstall official Shizuku or Shizuku-Next before installing the `-shizukuCompat` APK (and avoid running both OmniShizuku variants simultaneously, as permission/provider names can still collide).
- **`INSTALL_FAILED_UPDATE_INCOMPATIBLE` when installing the compatible build:**
  An app with package ID `moe.shizuku.privileged.api` is already installed with a different signing key. Uninstall the existing official Shizuku / Shizuku-Next (or previously installed differently-signed compat build) first, then install the new APK.
- **`INSTALL_FAILED_DUPLICATE_PERMISSION` or `INSTALL_FAILED_CONFLICTING_PROVIDER`:**
  This occurs when two builds share Shizuku permission names or provider authorities (such as installing default OmniShizuku alongside stock Shizuku). Either switch to the single `-shizukuCompat` drop-in build, or follow [docs/side-by-side-patch.md](docs/side-by-side-patch.md) if you specifically need both installed.
- **App (e.g., Hex Installer) still does not detect OmniShizuku:**
  1. Confirm the installed APK filename includes `-shizukuCompat` and its package name is `moe.shizuku.privileged.api` (for example via `adb shell pm list packages moe.shizuku.privileged.api`).
  2. Verify the OmniShizuku service is running and that you granted Shizuku permission to the target app.
  3. Confirm no other Shizuku fork is competing on the device.

### Build Requirements

- `compileSdk`: 36
- `minSdk`: 21
- `targetSdk`: 36
- Kotlin with Jetpack Compose
- R8/ProGuard for release builds

---

## 🔐 Architecture & Security

### Security Measures

- **Defensive Programming** - Null-safe binder access, try-catch blocks around critical operations, and graceful fallbacks
- **Permission Scoping** - Minimal permission usage with runtime permission requests where necessary
- **Secure IPC** - AIDL interfaces for inter-process communication with proper service binding
- **No Telemetry** - No analytics, tracking, or data collection
- **Open Source** - Fully transparent, auditable codebase
- **Reversible Changes** - Most modifications can be undone through the app
- **Validation** - Module validation, package verification, and safe installation practices
- **OEM Compatibility** - Special handling for Realme, OPPO, Xiaomi, OnePlus and other OEMs with aggressive battery optimization

### Architecture Highlights

- **MVVM Pattern** - Clean separation of concerns with ViewModels and UI state
- **Jetpack Compose** - Modern declarative UI framework
- **Kotlin Coroutines** - Asynchronous operations with proper lifecycle handling
- **Room/Preferences** - Local data persistence
- **Hilt/Dagger** - Dependency injection (where applicable)
- **Modular Design** - Feature modules for better organization and maintainability

---

## 🔑 Permissions Explained

| Permission | Purpose | Required For |
| --- | --- | --- |
| `QUERY_ALL_PACKAGES` | List and manage installed apps | App Ops, Debloater, Freezer, Modules |
| `READ_EXTERNAL_STORAGE` / `MANAGE_EXTERNAL_STORAGE` | File access | File Explorer, APK installation |
| `POST_NOTIFICATIONS` | Show notifications | Services, Caffeinate, Recording |
| `FOREGROUND_SERVICE` | Run background services | Call recording, ShizuWall, Caffeinate |
| `READ_PHONE_STATE`, `RECORD_AUDIO` | Call detection and recording | Call Recorder |
| `BIND_ACCESSIBILITY_SERVICE` | Auto-fill Wireless ADB PIN | Wireless ADB Auto-PIN (opt-in) |
| `PACKAGE_USAGE_STATS` | Usage data access | Some optimization features |
| `REQUEST_INSTALL_PACKAGES` | Install APKs | Package Installer Pro |
| `SYSTEM_ALERT_WINDOW` | Overlay display | Universal PiP, Screen Overlays |

*Most permissions are only requested when needed for specific features.*

---

## 🤝 Contributing

Contributions are welcome! Whether it's bug reports, feature requests, documentation improvements, or code contributions.

### How to Contribute

1. **Fork** the repository
2. **Create** a feature branch (`git checkout -b feature/AmazingFeature`)
3. **Commit** your changes (`git commit -m 'Add some AmazingFeature'`)
4. **Push** to the branch (`git push origin feature/AmazingFeature`)
5. **Open** a Pull Request

### Guidelines

- Follow existing code style and conventions
- Write clear commit messages
- Test your changes thoroughly
- Update documentation if needed
- For major features, open an issue first to discuss

See [CONTRIBUTING.md](CONTRIBUTING.md) for contribution rules, [MCP Agent Fixer Guide](docs/mcp-agent-fixer.md) for automated AI issue/build-fix workflows via `.mcp.json`, and [Labs Guide](docs/labs-guide.md) for adding new Labs services.

---

## 🙏 Credits & Acknowledgments

### Core Projects & Forks

- **[RikkaApps/Shizuku](https://github.com/RikkaApps/Shizuku)** - The original project that made all of this possible (Apache-2.0, `api/` MIT). Huge thanks to Rikka and all contributors.
- **[thedjchi/Shizuku](https://github.com/thedjchi/Shizuku)** & **[rushiranpise/Shizuku-Next](https://github.com/rushiranpise/Shizuku-Next)** - Upstream Shizuku fork enhancements and Android compatibility (Apache-2.0).
- **[HmnDev-Tech/shevery](https://github.com/HmnDev-Tech/shevery)** - Upstream base fork architecture, Compose UI foundations, and module system (Apache-2.0).
- **[Dhizuku](https://github.com/iamr0s/Dhizuku)** - Device Owner architecture and API sharing integration (GPL-3.0).

### Communities & Inspirations

- **[Universal Android Debloater (UAD / UAD-NG)](https://github.com/Universal-Debloater-Alliance/universal-android-debloater-next-generation)** (origin [0x192](https://github.com/0x192/universal-android-debloater)) - Safety rankings and bundled debloat database (GPL-3.0)
- **[LSPosed](https://github.com/LSPosed/LSPosed)** - Inspiration for module system concepts
- **[Magisk](https://github.com/topjohnwu/Magisk)** - Module system architecture inspiration
- **[KernelSU](https://github.com/tiann/KernelSU)** - Modern root solution inspiration
- **[AxManager](https://github.com/fahrez182/AxManager)** & **[shizuku-modules](https://github.com/rushiranpise/shizuku-modules)** - Community module catalog ecosystem (`AxManager` Apache-2.0)

### Module Developers & Integrations

- **[legendsayantan/ShizuTools](https://github.com/legendsayantan/ShizuTools)** - MixedAudio, SoundMaster, LookBack, ThemePatcher, UniversalPiP, Freeze, Debloater, and IntentShell components (GPL-3.0)
- **[Akylas/EnforceDoze](https://github.com/Akylas/EnforceDoze)** (forked from [ForceDoze](https://github.com/theblixguy/ForceDoze)) - Aggressive Doze service, motion sensor control, and power-saving tunables (GPL-3.0)
- **[RBN-Apps/Quick-Tile-Settings](https://github.com/RBN-Apps/Quick-Tile-Settings)** - Quick Settings tiles, USB Debugging / Private DNS auto-revert, shortcuts, and quick action dialogs (GPL-3.0)
- **[AhmetCanArslan/ShizuWall](https://github.com/AhmetCanArslan/ShizuWall)** - Native firewall controls and DEX tracker scanner (GPL-3.0), using a trimmed offline copy of the **[Exodus Privacy](https://exodus-privacy.eu.org/)** database (ODbL v1.0 / DbCL v1.0)
- **[unvoiddd/Dolphy-App](https://github.com/unvoiddd/Dolphy-App)** - Dolphy module integration (GPL-3.0; Flipper-IRDB CC0-1.0)
- **[sameerasw/essentials](https://github.com/sameerasw/essentials)** - Device utilities, watermark engine, and Caffeinate components (MIT)
- **[protonpony/Shizuku-Keeper](https://github.com/protonpony/Shizuku-Keeper)** - Autostart on boot via Wireless Debugging (MIT)
- **[DP-Hridayan/aShellYou](https://github.com/DP-Hridayan/aShellYou)** - Parts of Comput UI (GPL-3.0)
- **[kerneldroid/Nightzuku](https://github.com/kerneldroid/Nightzuku)** - UI patterns & module catalog inspiration (Apache-2.0)
- **[timschneeb/ShizuStore](https://github.com/timschneeb/ShizuStore)** - Listed companion Shizuku app store & UX inspiration (GPL-3.0-or-later)
- **[you-apps/WallYou](https://github.com/you-apps/WallYou)** - External companion app offered in the Labs Store catalog (GPL-3.0; no bundled code)
- **[DFRoot Clean-Room Check](LICENSE)** - Upstream GPL-2.0 DFRoot native exploit code was removed in `#105`; `dfroot/` contains only a clean-room GPL-3.0 privilege environment inspector

### Special Thanks

A heartfelt thank you to:

- **The Shizuku Community** - For continuous support, feedback, and testing
- **All Contributors** - Everyone who has reported bugs, suggested features, submitted PRs, or helped improve OmniShizuku
- **Translators** - For making OmniShizuku accessible in multiple languages
- **Beta Testers** - For helping catch bugs and ensuring stability
- **OEM Community** - For sharing device-specific workarounds and fixes

### Why Choose OmniShizuku?

OmniShizuku stands apart by combining the power of Shizuku with a comprehensive suite of practical tools in one beautifully designed app. Instead of juggling multiple apps for debloating, tweaking, optimizing, and managing your device, OmniShizuku brings everything together with a cohesive experience. Whether you're a casual user looking to disable bloatware or a power user seeking deep system customization, OmniShizuku provides the tools you need with safety, reversibility, and ease of use at its core.

---

## 📄 License

This project is licensed under the **GNU General Public License v3.0 (GPL-3.0)**. See the [LICENSE](LICENSE) file for the full license text and [NOTICE](NOTICE) for third-party copyright and license attributions.

```
Copyright (C) 2024-2026 krishna3163 and contributors

This program is free software: you can redistribute it and/or modify
it under the terms of the GNU General Public License as published by
the Free Software Foundation, either version 3 of the License, or
(at your option) any later version.

This program is distributed in the hope that it will be useful,
but WITHOUT ANY WARRANTY; without even the implied warranty of
MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
GNU General Public License for more details.

You should have received a copy of the GNU General Public License
along with this program.  If not, see <https://www.gnu.org/licenses/>.
```

---

## 💬 Support

- **GitHub Issues**: [Report bugs or request features](https://github.com/krishna3163/OmniShizuku/issues)
- **GitHub Discussions**: [Ask questions and share ideas](https://github.com/krishna3163/OmniShizuku/discussions)
- **Documentation**: Check the README in your preferred language
- **Source Code**: [github.com/krishna3163/OmniShizuku](https://github.com/krishna3163/OmniShizuku)

---

<div align="center">

**Made with ❤️ by [krishna3163](https://github.com/krishna3163) and the amazing OmniShizuku community**

*If you find OmniShizuku useful, please consider giving it a ⭐ on GitHub!*

</div>

---

## 📺 Video Tutorials

New to OmniShizuku? Watch either tutorial below to get an overview of the app and learn how to explore its features.

<p align="center">
  <a href="https://www.youtube.com/watch?v=952NPUiB8SI">
    <img src="https://img.youtube.com/vi/952NPUiB8SI/maxresdefault.jpg" alt="OmniShizuku Video Tutorial 1" width="700">
  </a>
</p>
<p align="center">
  🎬 <a href="https://www.youtube.com/watch?v=952NPUiB8SI"><strong>Watch Tutorial 1 on YouTube</strong></a>
</p>

<p align="center">
  <a href="https://www.youtube.com/watch?v=zBR8wUf7wDk">
    <img src="https://img.youtube.com/vi/zBR8wUf7wDk/maxresdefault.jpg" alt="OmniShizuku Video Tutorial 2" width="700">
  </a>
</p>
<p align="center">
  🎬 <a href="https://www.youtube.com/watch?v=zBR8wUf7wDk"><strong>Watch Tutorial 2 on YouTube</strong></a>
</p>

---

## ⭐ Star History

<a href="https://www.star-history.com/#krishna3163/OmniShizuku&Date">
 <picture>
   <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/svg?repos=krishna3163/OmniShizuku&type=Date&theme=dark" />
   <source media="(prefers-color-scheme: light)" srcset="https://api.star-history.com/svg?repos=krishna3163/OmniShizuku&type=Date" />
   <img alt="Star History Chart" src="https://api.star-history.com/svg?repos=krishna3163/OmniShizuku&type=Date" />
 </picture>
</a>
