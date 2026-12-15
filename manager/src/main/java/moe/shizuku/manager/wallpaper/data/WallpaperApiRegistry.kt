package moe.shizuku.manager.wallpaper.data

import moe.shizuku.manager.wallpaper.model.WallpaperItem
import moe.shizuku.manager.wallpaper.model.WallpaperSourceDescriptor
import net.youapps.wallpaper_apis.WallpaperApi
import net.youapps.wallpaper_apis.bi.BingApi
import net.youapps.wallpaper_apis.im.ImgthApi
import net.youapps.wallpaper_apis.le.LemmyApi
import net.youapps.wallpaper_apis.na.NasaPotdApi
import net.youapps.wallpaper_apis.ow.OwallsApi
import net.youapps.wallpaper_apis.pb.PixabayApi
import net.youapps.wallpaper_apis.ps.PicsumApi
import net.youapps.wallpaper_apis.px.GooglePixelApi
import net.youapps.wallpaper_apis.re.RedditApi
import net.youapps.wallpaper_apis.sp.MicrosoftSpotlightApi
import net.youapps.wallpaper_apis.us.UnsplashApi
import net.youapps.wallpaper_apis.wc.WallpaperCaveApi
import net.youapps.wallpaper_apis.wh.WallhavenApi
import net.youapps.wallpaper_apis.wi.WikipediaPotdApi
import net.youapps.wallpaper_apis.ze.ZedgeApi

/**
 * Real registry backed by Maven Central artifact `io.github.you-apps:wallpaper-apis:17.1`.
 */
object WallpaperApiRegistry {

    const val ARTIFACT_GROUP = "io.github.you-apps"
    const val ARTIFACT_ID = "wallpaper-apis"
    const val ARTIFACT_VERSION = "17.1"
    const val MAVEN_CENTRAL_URL = "https://repo1.maven.org/maven2/io/github/you-apps/wallpaper-apis/"

    data class Entry(
        val key: String,
        val defaultCommunity: String? = null,
        val isDailySource: Boolean = false,
        val factory: () -> WallpaperApi
    )

    private val entries: List<Entry> = listOf(
        Entry("wallhaven") { WallhavenApi() },
        Entry("unsplash") { UnsplashApi() },
        Entry("pixabay") { PixabayApi() },
        Entry("bing", isDailySource = true) { BingApi() },
        Entry("pixel") { GooglePixelApi() },
        Entry("spotlight", isDailySource = true) { MicrosoftSpotlightApi() },
        Entry("nasa", isDailySource = true) { NasaPotdApi() },
        Entry("wikipedia", isDailySource = true) { WikipediaPotdApi() },
        Entry("picsum") { PicsumApi() },
        Entry("owalls") { OwallsApi() },
        Entry("wallpapercave") { WallpaperCaveApi() },
        Entry("zedge") { ZedgeApi() },
        Entry("imgth") { ImgthApi() },
        Entry("reddit", defaultCommunity = "wallpapers") { RedditApi() },
        Entry("lemmy", defaultCommunity = "wallpapers@lemmy.world") { LemmyApi() }
    )

    val descriptors: List<WallpaperSourceDescriptor> by lazy {
        entries.map { entry ->
            val api = entry.factory()
            WallpaperSourceDescriptor(
                key = entry.key,
                name = api.name,
                baseUrl = api.baseUrl,
                supportsTags = api.supportsTags,
                requiresCommunityName = api.requiresCommunityName,
                availableFilters = api.availableFilters,
                defaultCommunity = entry.defaultCommunity,
                isDailySource = entry.isDailySource
            )
        }
    }

    fun isLibraryAvailable(): Boolean = runCatching {
        WallhavenApi().name.isNotBlank()
    }.getOrDefault(false)

    fun createApi(
        sourceKey: String,
        filters: Map<String, String> = emptyMap(),
        tags: List<String> = emptyList(),
        communityName: String? = null
    ): WallpaperApi {
        val entry = entries.firstOrNull { it.key == sourceKey } ?: entries.first()
        val api = entry.factory()
        if (filters.isNotEmpty() && api.availableFilters.isNotEmpty()) {
            val validFilters = api.availableFilters.mapValues { (key, allowed) ->
                val requested = filters[key]
                if (requested != null && requested in allowed) requested else allowed.first()
            }
            api.selectedFilters = validFilters
        }
        if (api.supportsTags && tags.isNotEmpty()) {
            api.selectedTags = tags
        }
        if (api.requiresCommunityName) {
            api.communityName = communityName?.takeIf { it.isNotBlank() } ?: entry.defaultCommunity
        }
        return api
    }

    suspend fun fetchWallpapers(
        sourceKey: String,
        page: Int,
        filters: Map<String, String> = emptyMap(),
        tags: List<String> = emptyList(),
        communityName: String? = null
    ): Result<List<WallpaperItem>> = runCatching {
        val api = createApi(sourceKey, filters, tags, communityName)
        val raw = api.getWallpapers(page.coerceAtLeast(1))
        raw.filter { it.imgSrc.isNotBlank() }.map {
            WallpaperItem.fromApi(it, sourceKey = sourceKey, sourceName = api.name)
        }
    }

    suspend fun fetchRandomWallpaperUrl(
        sourceKey: String,
        filters: Map<String, String> = emptyMap(),
        tags: List<String> = emptyList()
    ): Result<String?> = runCatching {
        val api = createApi(sourceKey, filters, tags)
        api.getRandomWallpaperUrl()
    }
}
