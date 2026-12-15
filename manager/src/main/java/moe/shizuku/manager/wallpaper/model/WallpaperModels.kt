package moe.shizuku.manager.wallpaper.model

import androidx.compose.ui.graphics.Color
import kotlinx.serialization.Serializable
import net.youapps.wallpaper_apis.Wallpaper
import java.util.Locale

enum class WallpaperOrientation {
    ALL,
    PORTRAIT,
    LANDSCAPE,
    SQUARE
}

enum class WallpaperSortBy(val label: String) {
    LATEST("Latest"),
    POPULAR("Popular"),
    DOWNLOADS("Downloads"),
    NAME("Name")
}

enum class WallpaperResolutionFilter(val label: String, val minPixels: Int) {
    ANY("Any", 0),
    HD("HD (720p+)", 720),
    FHD("Full HD (1080p+)", 1080),
    QHD("2K (1440p+)", 1440),
    UHD_4K("4K (2160p+)", 2160)
}

enum class WallpaperQuality(val label: String, val maxWidth: Int?) {
    ORIGINAL("Original", null),
    HD("HD (1280px)", 1280),
    FULL_HD("Full HD (1920px)", 1920),
    QHD_2K("2K (2560px)", 2560),
    UHD_4K("4K (3840px)", 3840)
}

enum class WallpaperTargetScreen(val label: String) {
    HOME("Home Screen"),
    LOCK("Lock Screen"),
    BOTH("Home & Lock")
}

enum class WallpaperFitMode(val label: String) {
    FILL("Fill Screen"),
    FIT("Fit Center")
}

@Serializable
data class WallpaperItem(
    val id: String,
    val imgSrc: String,
    val thumbUrl: String = imgSrc,
    val title: String = "Untitled Wallpaper",
    val url: String? = null,
    val author: String? = null,
    val category: String? = null,
    val resolution: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val fileSize: Long? = null,
    val format: String? = null,
    val sourceKey: String = "unknown",
    val sourceName: String = "Wallpaper",
    val creationDate: String? = null,
    val description: String? = null,
    val tags: List<String> = emptyList(),
    val dominantColorArgb: Int? = null,
    val localPath: String? = null,
    val isFavorite: Boolean = false,
    val isDownloaded: Boolean = false,
    val isLocalImport: Boolean = false,
    val viewedAt: Long = 0L,
    val appliedAt: Long = 0L,
    val downloadCount: Int = 0
) {
    val previewUrl: String
        get() = localPath ?: thumbUrl.ifBlank { imgSrc }

    val orientation: WallpaperOrientation
        get() {
            val w = width ?: parsedDimensions?.first
            val h = height ?: parsedDimensions?.second
            if (w == null || h == null || w <= 0 || h <= 0) return WallpaperOrientation.PORTRAIT
            return when {
                w == h -> WallpaperOrientation.SQUARE
                w > h -> WallpaperOrientation.LANDSCAPE
                else -> WallpaperOrientation.PORTRAIT
            }
        }

    val parsedDimensions: Pair<Int, Int>?
        get() {
            val raw = resolution ?: return null
            val match = Regex("(\\d{2,5})\\s*[xX×]\\s*(\\d{2,5})").find(raw) ?: return null
            val w = match.groupValues[1].toIntOrNull() ?: return null
            val h = match.groupValues[2].toIntOrNull() ?: return null
            return w to h
        }

    val inferredFormat: String
        get() {
            if (!format.isNullOrBlank()) return format.uppercase(Locale.ROOT)
            val candidate = (localPath ?: imgSrc).substringBefore('?').lowercase(Locale.ROOT)
            return when {
                candidate.endsWith(".png") -> "PNG"
                candidate.endsWith(".webp") -> "WEBP"
                candidate.endsWith(".gif") -> "GIF"
                candidate.endsWith(".mp4") -> "MP4"
                else -> "JPG"
            }
        }

    val aspectRatioLabel: String
        get() {
            val dims = (width to height).takeIf { it.first != null && it.second != null }
                ?: parsedDimensions
                ?: return "Auto"
            val w = dims.first ?: return "Auto"
            val h = dims.second ?: return "Auto"
            if (w <= 0 || h <= 0) return "Auto"
            val gcd = gcd(w, h)
            return "${w / gcd}:${h / gcd}"
        }

    companion object {
        fun fromApi(
            apiWallpaper: Wallpaper,
            sourceKey: String,
            sourceName: String
        ): WallpaperItem {
            val src = apiWallpaper.imgSrc
            val stableId = "${sourceKey}_${src.hashCode().toUInt().toString(16)}"
            val parsed = parseResolutionString(apiWallpaper.resolution)
            return WallpaperItem(
                id = stableId,
                imgSrc = src,
                thumbUrl = apiWallpaper.preview.ifBlank { src },
                title = apiWallpaper.title?.takeIf { it.isNotBlank() }
                    ?: "$sourceName Wallpaper",
                url = apiWallpaper.url,
                author = apiWallpaper.author?.takeIf { it.isNotBlank() },
                category = apiWallpaper.category?.takeIf { it.isNotBlank() },
                resolution = apiWallpaper.resolution?.takeIf { it.isNotBlank() },
                width = parsed?.first,
                height = parsed?.second,
                fileSize = apiWallpaper.fileSize,
                sourceKey = sourceKey,
                sourceName = sourceName,
                creationDate = apiWallpaper.creationDate,
                description = apiWallpaper.description,
                tags = apiWallpaper.category
                    ?.split(",", "/", " ")
                    ?.map { it.trim() }
                    ?.filter { it.length > 2 }
                    .orEmpty()
            )
        }

        private fun parseResolutionString(resolution: String?): Pair<Int, Int>? {
            if (resolution.isNullOrBlank()) return null
            val match = Regex("(\\d{2,5})\\s*[xX×]\\s*(\\d{2,5})").find(resolution) ?: return null
            val w = match.groupValues[1].toIntOrNull() ?: return null
            val h = match.groupValues[2].toIntOrNull() ?: return null
            return w to h
        }

        private fun gcd(a: Int, b: Int): Int {
            var x = a
            var y = b
            while (y != 0) {
                val t = y
                y = x % y
                x = t
            }
            return if (x == 0) 1 else x
        }
    }
}

data class WallpaperSourceDescriptor(
    val key: String,
    val name: String,
    val baseUrl: String,
    val supportsTags: Boolean,
    val requiresCommunityName: Boolean,
    val availableFilters: Map<String, List<String>>,
    val defaultCommunity: String? = null,
    val isDailySource: Boolean = false
)

data class WallpaperFilterState(
    val query: String = "",
    val sourceKey: String = "wallhaven",
    val category: String = "All",
    val orientation: WallpaperOrientation = WallpaperOrientation.ALL,
    val minResolution: WallpaperResolutionFilter = WallpaperResolutionFilter.ANY,
    val formatFilter: String = "All",
    val maxFileSizeMb: Int? = null,
    val colorTone: String = "All",
    val sortBy: WallpaperSortBy = WallpaperSortBy.LATEST
) {
    val activeFilterCount: Int
        get() {
            var count = 0
            if (category != "All") count++
            if (orientation != WallpaperOrientation.ALL) count++
            if (minResolution != WallpaperResolutionFilter.ANY) count++
            if (formatFilter != "All") count++
            if (maxFileSizeMb != null) count++
            if (colorTone != "All") count++
            if (sortBy != WallpaperSortBy.LATEST) count++
            return count
        }

    fun matches(item: WallpaperItem): Boolean {
        if (query.isNotBlank()) {
            val q = query.trim().lowercase(Locale.ROOT)
            val hay = buildString {
                append(item.title).append(' ')
                append(item.category.orEmpty()).append(' ')
                append(item.author.orEmpty()).append(' ')
                append(item.sourceName).append(' ')
                append(item.tags.joinToString(" "))
            }.lowercase(Locale.ROOT)
            if (q !in hay) return false
        }
        if (category != "All") {
            val catLower = category.lowercase(Locale.ROOT)
            val itemHay = "${item.title} ${item.category.orEmpty()} ${item.tags.joinToString(" ")}".lowercase(Locale.ROOT)
            if (catLower !in itemHay && item.category?.equals(category, ignoreCase = true) != true) {
                return false
            }
        }
        if (orientation != WallpaperOrientation.ALL && item.orientation != orientation) {
            return false
        }
        if (minResolution != WallpaperResolutionFilter.ANY) {
            val dims = item.parsedDimensions ?: (item.width to item.height).takeIf { it.first != null && it.second != null }
            if (dims != null) {
                val maxSide = maxOf(dims.first ?: 0, dims.second ?: 0)
                val minSide = minOf(dims.first ?: 0, dims.second ?: 0)
                if (minSide < minResolution.minPixels && maxSide < minResolution.minPixels) {
                    return false
                }
            }
        }
        if (formatFilter != "All" && !item.inferredFormat.equals(formatFilter, ignoreCase = true)) {
            return false
        }
        if (maxFileSizeMb != null && item.fileSize != null) {
            if (item.fileSize > maxFileSizeMb * 1024L * 1024L) return false
        }
        return true
    }

    fun applyTo(items: List<WallpaperItem>): List<WallpaperItem> {
        val filtered = items.filter { matches(it) }
        return when (sortBy) {
            WallpaperSortBy.LATEST -> filtered
            WallpaperSortBy.POPULAR -> filtered.sortedByDescending { (if (it.isFavorite) 10 else 0) + it.downloadCount }
            WallpaperSortBy.DOWNLOADS -> filtered.sortedByDescending { it.downloadCount }
            WallpaperSortBy.NAME -> filtered.sortedBy { it.title.lowercase(Locale.ROOT) }
        }
    }
}

data class WallpaperEditorState(
    val rotationDegrees: Int = 0,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val brightness: Float = 0f,       // -1f..1f
    val contrast: Float = 1f,         // 0.5f..2f
    val saturation: Float = 1f,       // 0f..2f
    val hue: Float = 0f,              // -180f..180f
    val sharpness: Float = 0f,        // 0f..1f
    val blurRadius: Float = 0f,       // 0f..25f
    val grayscale: Boolean = false,
    val sepia: Boolean = false,
    val vignette: Float = 0f,         // 0f..1f
    val overlayColorArgb: Int? = null,
    val overlayAlpha: Float = 0f,     // 0f..0.7f
    val parallaxDepth: Float = 0f     // 0f..1f
) {
    val isModified: Boolean
        get() = this != WallpaperEditorState()
}

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class WallpaperDownloadItem(
    val id: String,
    val wallpaper: WallpaperItem,
    val quality: WallpaperQuality = WallpaperQuality.ORIGINAL,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val progress: Float = 0f,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = -1L,
    val localPath: String? = null,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

enum class ExperimentSupportStatus(val label: String) {
    SUPPORTED("Supported"),
    EXPERIMENTAL("Experimental"),
    UNSUPPORTED("Unsupported")
}

data class WallpaperLabExperiment(
    val id: String,
    val title: String,
    val description: String,
    val status: ExperimentSupportStatus,
    val enabled: Boolean,
    val availabilityReason: String
)

data class WallpaperLabConfig(
    val dynamicPaletteEnabled: Boolean = true,
    val parallaxMotionEnabled: Boolean = true,
    val renderEffectBlurEnabled: Boolean = true,
    val homeLockOverlayEnabled: Boolean = true,
    val liveMediaPreviewEnabled: Boolean = true,
    val parallaxIntensity: Float = 0.55f,
    val blurPreviewRadius: Float = 12f
)

data class WallpaperCompatibilityInfo(
    val androidVersion: String,
    val sdkInt: Int,
    val wallpaperSupported: Boolean,
    val setWallpaperAllowed: Boolean,
    val lockScreenSupported: Boolean,
    val dynamicColorSupported: Boolean,
    val renderEffectSupported: Boolean,
    val liveWallpaperSupported: Boolean,
    val rotationSensorAvailable: Boolean,
    val wallpaperApisArtifact: String,
    val wallpaperApisVersion: String,
    val wallpaperApisAvailable: Boolean
)

enum class WallpaperThemeMode(val label: String) {
    SYSTEM("System Default"),
    LIGHT("Light"),
    DARK("Dark")
}

data class WallpaperSettings(
    val themeMode: WallpaperThemeMode = WallpaperThemeMode.SYSTEM,
    val dynamicColors: Boolean = true,
    val gridColumns: Int = 2,
    val animationsEnabled: Boolean = true,
    val dataSaver: Boolean = false,
    val defaultQuality: WallpaperQuality = WallpaperQuality.ORIGINAL,
    val autoRotateEnabled: Boolean = false,
    val autoRotateIntervalHours: Int = 24,
    val autoRotateTarget: WallpaperTargetScreen = WallpaperTargetScreen.BOTH,
    val autoRotateSourceKey: String = "bing",
    val autoRotateCategory: String = "All",
    val autoRotateWifiOnly: Boolean = true,
    val autoRotateBatterySafe: Boolean = true,
    val timeOfDayAware: Boolean = false,
    val dailyNotification: Boolean = false,
    val downloadNotifications: Boolean = true,
    val autoChangeNotifications: Boolean = true
)

data class WallpaperCollection(
    val id: Long = 0L,
    val name: String,
    val description: String = "",
    val itemIds: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis()
)

data class WallpaperPalette(
    val dominant: Color,
    val vibrant: Color?,
    val muted: Color?,
    val darkVibrant: Color?,
    val lightVibrant: Color?
)

val BUILTIN_WALLPAPER_CATEGORIES = listOf(
    "All",
    "Nature",
    "AMOLED",
    "Anime",
    "Abstract",
    "Minimal",
    "Cars",
    "Space",
    "Gaming",
    "Technology",
    "Architecture",
    "Animals",
    "Mountains",
    "Ocean",
    "City",
    "Gradient",
    "Material You"
)
