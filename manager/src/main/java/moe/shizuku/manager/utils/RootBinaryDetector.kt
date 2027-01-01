package moe.shizuku.manager.utils

import java.io.File

/**
 * Detects `su` binaries across standard, Magisk/Product/SystemExt, KernelSU, APatch,
 * and `PATH` locations (addressing devices like Nothing/Android 15+ where `su` lives
 * under `/product/bin/su` instead of `/system/bin/su` or `/sbin/su`).
 */
object RootBinaryDetector {

    private val KNOWN_SU_PATHS = listOf(
        "/system/bin/su",
        "/system/xbin/su",
        "/sbin/su",
        "/su/bin/su",
        "/product/bin/su",
        "/system_ext/bin/su",
        "/vendor/bin/su",
        "/odm/bin/su",
        "/debug_ramdisk/su",
        "/apex/com.android.runtime/bin/su",
        "/data/adb/ksu/bin/su",
        "/data/adb/ap/bin/su"
    )

    fun findSuBinaryPaths(
        pathEnv: String? = System.getenv("PATH"),
        existsCheck: (String) -> Boolean = { File(it).exists() }
    ): List<String> {
        val candidates = LinkedHashSet<String>(KNOWN_SU_PATHS.size + 8)
        candidates.addAll(KNOWN_SU_PATHS)
        if (!pathEnv.isNullOrBlank()) {
            pathEnv.split(File.pathSeparatorChar)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .forEach { dir ->
                    val normalized = dir.trimEnd('/', '\\')
                    candidates.add("$normalized/su")
                }
        }
        return candidates.filter(existsCheck)
    }

    fun isSuBinaryPresent(): Boolean {
        if (findSuBinaryPaths().isNotEmpty()) return true
        return runCatching {
            val process = ProcessBuilder("sh", "-c", "command -v su")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText().trim() }
            val exitCode = process.waitFor()
            exitCode == 0 && output.isNotEmpty()
        }.getOrDefault(false)
    }
}
