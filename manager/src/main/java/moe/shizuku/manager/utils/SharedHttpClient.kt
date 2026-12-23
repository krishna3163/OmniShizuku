package moe.shizuku.manager.utils

import okhttp3.OkHttpClient

/**
 * Shared application-wide [OkHttpClient] instance so callers reuse connection pools,
 * HTTP/2 sockets, and dispatcher threads instead of spawning per-screen clients.
 */
object SharedHttpClient {
    val instance: OkHttpClient by lazy { OkHttpClient() }
}
