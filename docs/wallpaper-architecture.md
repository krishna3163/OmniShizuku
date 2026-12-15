# OmniShizuku Wallpaper Studio & Wallpaper Labs Architecture

## 1. Overview & Module Structure
The Wallpaper App and **Wallpaper Labs** are integrated directly into the `:manager` module under `moe.shizuku.manager.wallpaper`:

- `model/WallpaperModels.kt` — Core domain models (`WallpaperItem`, `WallpaperSourceDescriptor`, `WallpaperFilterState`, `WallpaperEditorState`, `WallpaperDownloadItem`, `WallpaperLabExperiment`, `WallpaperCompatibilityInfo`, `WallpaperSettings`, `WallpaperCollection`).
- `data/WallpaperApiRegistry.kt` — Wraps `io.github.you-apps:wallpaper-apis:17.1` from Maven Central (`BingApi`, `GooglePixelApi`, `ImgthApi`, `LemmyApi`, `MicrosoftSpotlightApi`, `NasaPotdApi`, `OwallsApi`, `PicsumApi`, `PixabayApi`, `RedditApi`, `UnsplashApi`, `WallpaperCaveApi`, `WallhavenApi`, `WikipediaPotdApi`, `ZedgeApi`).
- `data/WallpaperDatabase.kt` — Room database (`omnishizuku_wallpapers.db`) storing offline cached feeds, favorites, downloads, recently viewed history, applied history, custom collections, and search history.
- `data/WallpaperPreferences.kt` — Jetpack DataStore Preferences (`omnishizuku_wallpaper_prefs`) storing theme/grid/quality/auto-rotation settings and Wallpaper Labs experiment toggles.
- `data/WallpaperRepository.kt` — Repository with retry logic, offline cache fallback, daily/random fetching, collections, and Photo Picker imports.
- `engine/WallpaperApplyManager.kt` — `WallpaperManager` integration for Home (`FLAG_SYSTEM`), Lock (`FLAG_LOCK`), Both, backup/restore, and device compatibility inspection.
- `engine/WallpaperImageProcessor.kt` — Off-main-thread (`Dispatchers.Default`) image processing: rotation, flip, `ColorMatrix` adjustments, stack blur, sharpening, vignette, `Palette` extraction, and Scoped Storage `MediaStore` export.
- `engine/WallpaperDownloadManager.kt` — OkHttp streaming download queue with pause/resume (`Range` headers), cancel, retry, duplicate detection, quality scaling, cache management, low-storage detection, and notifications.
- `worker/WallpaperAutoWorker.kt` — `WorkManager` periodic job for scheduled, category/time-of-day aware, Wi-Fi-only, and battery-safe wallpaper rotation.
- `viewmodel/WallpaperViewModel.kt` — StateFlow-backed `AndroidViewModel`.
- `ui/` — `WallpaperHubScreen.kt`, `WallpaperDetailScreen.kt`, `WallpaperEditorScreen.kt`, `WallpaperLabsScreen.kt`.
- `ui/compose/BounceInteraction.kt` — Global reduced-motion-aware spring bounce modifier and reusable Material 3 pill/chip/button/FAB components.

## 2. Wallpaper API & Dependency Configuration
- **Artifact**: `io.github.you-apps:wallpaper-apis:17.1`
- **Maven Central**: `https://repo1.maven.org/maven2/io/github/you-apps/wallpaper-apis/`
- **Additional Dependencies**: `androidx.datastore:datastore-preferences:1.1.4`, `androidx.palette:palette-ktx:1.0.0`, `io.coil-kt:coil-gif:2.7.0`.
- **R8 / ProGuard**: Keep rules added in `manager/proguard-rules.pro` for `net.youapps.wallpaper_apis.**` and Retrofit service interfaces.

## 3. Android Permissions & Supported Versions
- `android.permission.SET_WALLPAPER` & `android.permission.SET_WALLPAPER_HINTS`
- `android.permission.READ_MEDIA_IMAGES` / `READ_EXTERNAL_STORAGE` (maxSdk 32)
- `android.permission.POST_NOTIFICATIONS` (optional runtime notifications)
- **Supported Android versions**: `minSdk 26` (Android 8.0) through `targetSdk 37` (Android 17 preview). `RenderEffect` blur and system Dynamic Color require Android 12+ (API 31+); CPU stack blur and `Palette` extraction run on older API levels.

## 4. Build & Testing Instructions
```bash
# Debug APK
./gradlew :shell:assembleDebug :stub:assembleDebug :manager:assembleDebug --no-daemon

# Unit Tests
./gradlew :manager:testDebugUnitTest --no-daemon

# Repository Integrity Checks
python3 scripts/test_repo_files_and_features.py
```

## 5. Implementation Checklist
- [x] **Material 3 UI/UX & Global Bounce Effect**: Light/Dark/System/Dynamic Color support, reusable `BounceInteraction` spring physics respecting `ANIMATOR_DURATION_SCALE`, applied across pills, chips, buttons, FABs, cards, and navigation pills.
- [x] **Wallpaper Labs**: Live `io.github.you-apps:wallpaper-apis:17.1` probe across 15 providers, device compatibility inspector, Dynamic Palette Lab, Gyroscope Parallax Lab, GPU `RenderEffect`/Stack Blur Lab, Home/Lock Contrast Lab, Video/GIF Live Wallpaper Lab, and Reset controls.
- [x] **Home & Discovery**: Daily featured, random, infinite scroll pagination, pull-to-refresh, loading/empty/error states, retry.
- [x] **Categories & Collections**: 17 built-in categories + custom Room-backed collections.
- [x] **Search & Filtering**: Search bar, search history, orientation, resolution, format, and sort multi-filters.
- [x] **Wallpaper Preview & Apply**: Immersive pager, pinch-to-zoom/pan, fit/fill, Home/Lock overlays, palette swatches, metadata, Home/Lock/Both apply, previous wallpaper backup/restore.
- [x] **Wallpaper Editor**: Rotate, flip, brightness, contrast, saturation, hue, blur, sharpness, vignette, grayscale, sepia, theme tint, hold-to-compare, MediaStore export, direct apply.
- [x] **Personal Library & Download Manager**: Favorites, Downloads, Recently Viewed, Applied History, Photo Picker import, bulk selection/delete/download, OkHttp pause/resume/cancel/retry queue, duplicate detection, cache management.
- [x] **Automatic Wallpaper Management**: `WorkManager` periodic rotation with interval, target screen, time-of-day, Wi-Fi-only, and battery-safe constraints.
- [ ] **System Live Wallpaper Service (`WallpaperService`)**: In-app video/GIF preview and system `ACTION_LIVE_WALLPAPER_CHOOSER` are implemented; a custom `WallpaperService` engine for rendering arbitrary MP4/GIFs directly as a live wallpaper is planned for a future release.
- [!] **AI Wallpaper Generation / Upscaling**: Not enabled without a configured user AI image-generation endpoint to avoid mandatory paid API dependencies.
