# Welcome to the OmniShizuku Wiki!

Welcome to the **OmniShizuku** project documentation hub. OmniShizuku is an enhanced, multi-module Android system management framework built upon Shizuku, incorporating autonomous diagnosis (AGY Shell / Comput Agent), stealth stubbing, advanced ADB module virtualization, Call Recorder modeling, WallYou wallpaper integration, and security-hardened toolchains.

---

## 🗺️ Project Roadmap & Milestones

```mermaid
flowchart LR
    A["v1.0.0 Alpha / Core"] --> B["v1.0.0 Engineering Preview"]
    B --> C["v1.0.0 Release Candidate"]
    C --> D["v1.1.0 Android 17 Readiness & Full Multi-Device Mesh"]
```

| Milestone | Target Status | Key Deliverables |
| :--- | :--- | :--- |
| **v1.0.0-alpha** | **Completed** | Initial core migration, Android Gradle Plugin 9.5+, OpenJDK 21, multi-module consolidation. |
| **v1.0.0-rc** | **Active / Current** | AGY Shell debugging, autonomous bug remediation, Maestro E2E test flows, full SAST/CodeQL/MobSF clean passes. |
| **v1.1.0** | **Upcoming** | Android 17 compatibility validations, advanced kernel module sandboxing, and expanded Tasker automation plugins. |

---

## 📊 Current Project Status

- **Android SDK Target**: API 37 (`Android 16 / VanillaIceCream+`)
- **Minimum Supported SDK**: API 26 (`Android 8.0 Oreo`)
- **Compilation Toolchain**: OpenJDK 21, AGP 9.5.0-rc01, Kotlin 2.4.21, NDK 29.0.14206865, CMake 3.22.1
- **Security & Quality Status**:
  - **CodeQL SAST**: Active & Passing
  - **MobSF Scanner**: Integrated with `.mobsf` rule suppressions
  - **Code Scanning Alerts**: 0 Open
  - **Dependabot Alerts**: 0 Open
  - **Secret Scanning Alerts**: 0 Open
  - **Unit Tests**: 436/436 passing across 46 suites (`:common`, `:database`, `:server`, `:manager`)

---

## 📚 Core Documentation Index

| Topic | Description | Link |
| :--- | :--- | :--- |
| **MCP Agent Fixer** | Local MCP server so any AI agent can diagnose issues/CI errors and open fix PRs | [MCP Agent Fixer](mcp-agent-fixer.md) |
| **Labs Guide** | Add custom "My services" shortcuts or built-in Labs features | [Labs Guide](labs-guide.md) |
| **ADB Modules** | Shizuku ADB module virtualization and APIs | [ADB Modules Guide](adb-modules-guide.md) |
| **Android 17 Compatibility** | Android 16/17 SDK and API compatibility notes | [Android 17 Compatibility](android-17-compatibility.md) |
| **Stealth & Stubs** | Detection evasion and stub components | [Stealth & Stubs](stealth-and-stubs.md) |
| **NightDog Service** | Background monitoring and keep-alive subsystem | [NightDog Overview](nightdog.md) |
| **Tasker Plugin** | Automation integration and intent specifications | [Tasker Plugin Guide](tasker-plugin.md) |
| **Compatibility Matrix** | Device manufacturer (OneUI, HyperOS, ColorOS, Pixel) matrix | [Compatibility Matrix](compatibility-matrix.md) |
| **Security Review** | Threat model, security review, and hardening notes | [Security Review](security-review.md) |
| **Contributing** | Bug reports, PR rules, and local test commands | [Contributing Guide](../CONTRIBUTING.md) |

---

## 🛠️ Quick Start & Build Instructions

### 1. Prerequisites
- **JDK**: OpenJDK 21
- **Android SDK**: Build Tools `37.0.0`, NDK `29.0.14206865`, CMake `3.22.1`

### 2. Building Debug APK
```bash
# Clone the repository
git clone https://github.com/krishna3163/OmniShizuku.git
cd OmniShizuku

# Build manager APK
./gradlew :manager:assembleDebug --no-daemon
```

### 3. Running Test Suites
```bash
# Run all module unit tests
./gradlew :common:testDebugUnitTest :database:testDebugUnitTest :server:testDebugUnitTest :manager:testDebugUnitTest --no-daemon

# Run MCP server unit tests
python -m unittest discover -s tools/mcp/omnishizuku-fixer -v
```
