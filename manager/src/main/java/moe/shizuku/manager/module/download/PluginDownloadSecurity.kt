package moe.shizuku.manager.module.download

import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.nio.file.LinkOption

sealed class RedirectResolution {
    data class Follow(val nextUrl: String) : RedirectResolution()
    data class Reject(val reason: String) : RedirectResolution()
}

/**
 * Pure security helpers for AxManager plugin downloads:
 * - HTTPS-only enforcement across every redirect hop
 * - Redirect loop detection and max-hop cap
 * - Canonical directory confinement for download and temporary paths
 */
object PluginDownloadSecurity {

    const val MAX_REDIRECTS = 5

    fun isRedirectStatus(responseCode: Int): Boolean =
        responseCode == HttpURLConnection.HTTP_MOVED_PERM ||
            responseCode == HttpURLConnection.HTTP_MOVED_TEMP ||
            responseCode == HttpURLConnection.HTTP_SEE_OTHER ||
            responseCode == 307 ||
            responseCode == 308

    fun resolveRedirect(
        currentUrl: String,
        locationHeader: String?,
        hopIndex: Int,
        visitedUrls: Set<String>
    ): RedirectResolution {
        if (hopIndex >= MAX_REDIRECTS) {
            return RedirectResolution.Reject("Too many redirects (exceeded limit of $MAX_REDIRECTS).")
        }
        val rawLocation = locationHeader?.trim().orEmpty()
        if (rawLocation.isEmpty()) {
            return RedirectResolution.Reject("Redirect response is missing Location header.")
        }
        val resolved = try {
            URL(URL(currentUrl), rawLocation).toString()
        } catch (_: Exception) {
            return RedirectResolution.Reject("Redirect Location header is malformed: '$rawLocation'.")
        }
        if (!PluginDownloadKeys.isHttpsUrl(resolved)) {
            return RedirectResolution.Reject("Blocked non-HTTPS redirect target: '$resolved'.")
        }
        if (resolved in visitedUrls) {
            return RedirectResolution.Reject("Redirect loop detected while downloading plugin.")
        }
        return RedirectResolution.Follow(resolved)
    }

    /**
     * Returns true only when [candidate]'s canonical path is strictly inside [root]'s canonical
     * directory (never equal to [root] itself and never escaping via `..` or symlinks).
     */
    fun isStrictlyWithinDirectory(root: File, candidate: File): Boolean = runCatching {
        val rootPath = root.canonicalFile.toPath().let {
            if (Files.exists(it)) it.toRealPath() else it.normalize()
        }
        val candidatePath = candidate.toPath().let {
            if (Files.exists(it, LinkOption.NOFOLLOW_LINKS)) it.toRealPath()
            else candidate.canonicalFile.toPath().normalize()
        }
        candidatePath != rootPath && candidatePath.startsWith(rootPath)
    }.getOrDefault(false)
}
