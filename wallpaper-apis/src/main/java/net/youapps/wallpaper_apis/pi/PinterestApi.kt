package net.youapps.wallpaper_apis.pi

import com.fleeksoft.ksoup.Ksoup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.youapps.wallpaper_apis.RetrofitHelper
import net.youapps.wallpaper_apis.Wallpaper
import net.youapps.wallpaper_apis.WallpaperApi
import okhttp3.Request
import java.net.URLEncoder

/**
 * Fetches public wallpaper pins from Pinterest search pages without requiring an API key.
 */
class PinterestApi : WallpaperApi() {
    override val name: String = "Pinterest"
    override val baseUrl: String = "https://www.pinterest.com"
    override val supportsTags: Boolean = true

    override suspend fun getWallpapers(page: Int): List<Wallpaper> = withContext(Dispatchers.IO) {
        if (page > 1) return@withContext emptyList()
        val query = selectedTags.joinToString(" ").ifBlank { "amoled wallpaper 4k" }
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "$baseUrl/search/pins/?q=$encoded&rs=typed"
        val request = Request.Builder()
            .url(url)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
            )
            .build()

        val html = RetrofitHelper.okHttpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext emptyList()
            resp.body?.string().orEmpty()
        }

        val doc = Ksoup.parse(html)
        val seen = LinkedHashSet<String>()
        val results = mutableListOf<Wallpaper>()

        doc.select("img[src*='pinimg.com']").forEach { img ->
            val src = img.attr("src").trim()
            if (src.isEmpty() || src.contains("75x75") || src.contains("avatars")) return@forEach
            val fullRes = src
                .replace(Regex("/\\d+x\\d*/"), "/originals/")
                .replace("/236x/", "/originals/")
                .replace("/474x/", "/originals/")
                .replace("/564x/", "/originals/")
            if (seen.add(fullRes)) {
                results.add(
                    Wallpaper(
                        imgSrc = fullRes,
                        thumb = src,
                        title = img.attr("alt").ifBlank { query },
                        url = url
                    )
                )
            }
        }
        results
    }
}
