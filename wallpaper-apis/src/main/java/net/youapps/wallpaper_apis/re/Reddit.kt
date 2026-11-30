package net.youapps.wallpaper_apis.re

import okhttp3.ResponseBody
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.Path
import retrofit2.http.Query

interface Reddit {
    @Headers("User-Agent: android:com.krishna.omnishizuku:v1.0 (by /u/omnishizuku)")
    @GET("r/{subreddit}/{sort}.rss")
    suspend fun getRedditData(
        @Path("subreddit") subreddit: String,
        @Path("sort") sort: String,
        @Query("t") time: String? = null,
        @Query("after") after: String? = null
    ): ResponseBody
}
