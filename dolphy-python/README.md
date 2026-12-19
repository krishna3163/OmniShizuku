# `:dolphy-python` — Isolated Chaquopy 17.2.0 Compatibility Spike

This module isolates the Chaquopy CPython 3.11 build configuration from
`:manager` so OmniShizuku's root AGP (`9.5.3`), Gradle (`9.8.2`), and Kotlin
(`2.4.21`) versions do **not** need to be downgraded.

## Status

- **NOT enabled by default** in `settings.gradle` to protect existing CI builds
  and APK sizes.
- Chaquopy `17.2.0` officially documents support for **AGP `9.0`–`9.4`**, while
  OmniShizuku currently uses **AGP `9.5.3`**.
- To run a compatibility spike without modifying `:manager`:
  1. Temporarily include `:dolphy-python` in `settings.gradle`.
  2. Copy upstream `app/src/main/python/dolphy_runtime.py` from
     `cameleonnbss/dolphy-enhanced` (`0d1ebd6caf9a21042fb037ca51d916a495ec9a3d`)
     into `dolphy-python/src/main/python/dolphy_runtime.py` with a GPL-3.0 header.
  3. Run `./gradlew :dolphy-python:assembleDebug --no-daemon` on CI or a local
     Android SDK host.
  4. Only wire `:dolphy-python` into `:manager` after Chaquopy passes build and
     on-device Python execution verification.
