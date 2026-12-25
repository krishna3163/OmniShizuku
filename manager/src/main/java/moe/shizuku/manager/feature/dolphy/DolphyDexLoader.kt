// SPDX-License-Identifier: GPL-3.0-or-later
// Adapted for OmniShizuku from Dolphy Enhanced v3.9-enhanced
// (https://github.com/cameleonnbss/dolphy-enhanced, commit 0d1ebd6c),
// originally based on Dolphy-App (https://github.com/unvoiddd/Dolphy-App).
// See THIRD_PARTY_NOTICES.md and LICENSE for GPL-3.0 terms.
// Modifications: Added in PR #897 for SHA-256 verified DEX loading, permission gating, and cleanup.

package moe.shizuku.manager.feature.dolphy

import android.content.Context
import android.util.Base64
import dalvik.system.DexClassLoader
import java.io.File
import java.lang.reflect.Method
import java.security.MessageDigest

/**
 * Verified in-process DEX loader for `.dolphyplugin` packages that embed bytecode
 * (e.g. `ble_scanner_dex_md3e.dolphyplugin` with `com.dolphy.examples.ble.BleAnalyzer`).
 *
 * Security controls:
 * - Requires the plugin to hold the `dex` permission in [DolphyPermissionManager].
 * - Verifies SHA-256 against the declared digest before writing or loading bytecode.
 * - Marks the materialized DEX file read-only (Android 14+ dynamic code loading requirement).
 * - Isolates each plugin's optimized output directory and releases references on [close].
 */
class DolphyDexLoader(
    private val context: Context,
    private val pluginId: String
) {
    private val loaders = linkedMapOf<String, DexClassLoader>()
    private val instances = linkedMapOf<Int, Any>()
    private var nextHandle = 1

    private fun requireDexPermission() {
        if (!DolphyPermissionManager.isGranted(context, pluginId, "dex")) {
            throw SecurityException("Plugin '$pluginId' does not have 'dex' permission granted.")
        }
    }

    @Synchronized
    fun loadDexBase64(alias: String, base64Data: String, expectedSha256: String?): Boolean {
        requireDexPermission()
        require(alias.isNotBlank()) { "DEX alias must not be blank" }
        val raw = Base64.decode(base64Data.trim(), Base64.DEFAULT)
        if (raw.isEmpty() || raw.size > MAX_DEX_BYTES) {
            throw SecurityException("DEX payload size out of allowed bounds (${raw.size} bytes)")
        }
        val actualSha = computeSha256(raw)
        verifySha256(actualSha, expectedSha256)

        val safePluginId = pluginId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val baseDir = File(context.codeCacheDir, "dolphy_dex/$safePluginId").apply { mkdirs() }
        val optDir = File(baseDir, "opt").apply { mkdirs() }
        val dexFile = File(baseDir, "${alias.replace(Regex("[^a-zA-Z0-9._-]"), "_")}_$actualSha.dex")
        if (!dexFile.canonicalPath.startsWith(baseDir.canonicalPath + File.separator)) {
            throw SecurityException("Rejected DEX path outside plugin cache directory")
        }

        if (!dexFile.exists() || dexFile.length() != raw.size.toLong()) {
            dexFile.writeBytes(raw)
        }
        // Required on Android 14+ (API 34) for dynamic code loading.
        dexFile.setReadOnly()

        loaders[alias] = DexClassLoader(
            dexFile.absolutePath,
            optDir.absolutePath,
            null,
            context.classLoader
        )
        DolphyAuditLogStore.log(
            context,
            pluginId,
            "DEX_LOADED",
            "Loaded DEX '$alias' (sha256=${actualSha.take(12)}…, ${raw.size} bytes)"
        )
        return true
    }

    @Synchronized
    fun newInstance(alias: String, className: String, vararg args: Any?): Int {
        requireDexPermission()
        val loader = loaders[alias]
            ?: throw IllegalStateException("DEX alias '$alias' is not loaded")
        val clazz = loader.loadClass(className)
        val instance = if (args.isEmpty()) {
            clazz.getDeclaredConstructor().newInstance()
        } else {
            val ctor = clazz.declaredConstructors.firstOrNull { it.parameterTypes.size == args.size }
                ?: throw NoSuchMethodException("No constructor on $className accepting ${args.size} argument(s)")
            ctor.newInstance(*args)
        }
        val handle = nextHandle++
        instances[handle] = instance
        return handle
    }

    @Synchronized
    fun invoke(handle: Int, methodName: String, vararg args: Any?): Any? {
        requireDexPermission()
        val target = instances[handle]
            ?: throw IllegalStateException("Invalid DEX object handle: $handle")
        val method = findMethod(target.javaClass, methodName, args)
            ?: throw NoSuchMethodException("Method '$methodName' with ${args.size} arg(s) not found on ${target.javaClass.name}")
        return method.invoke(target, *args)
    }

    @Synchronized
    fun close() {
        instances.clear()
        loaders.clear()
    }

    private fun findMethod(clazz: Class<*>, name: String, args: Array<out Any?>): Method? {
        val candidates = clazz.methods.filter { it.name == name && it.parameterTypes.size == args.size }
        if (candidates.size == 1) return candidates[0]
        return candidates.firstOrNull { m ->
            m.parameterTypes.zip(args).all { (param, arg) ->
                arg == null || param.isAssignableFrom(arg.javaClass) ||
                    (param == String::class.java && arg is CharSequence)
            }
        }
    }

    companion object {
        const val MAX_DEX_BYTES = 16 * 1024 * 1024

        fun computeSha256(bytes: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            return digest.joinToString("") { "%02x".format(it) }
        }

        fun verifySha256(actualSha256: String, expectedSha256: String?) {
            val expected = expectedSha256?.trim()?.lowercase()
            if (expected.isNullOrBlank()) {
                throw SecurityException("DEX SHA-256 digest is required and cannot be blank")
            }
            val actualBytes = actualSha256.trim().lowercase().toByteArray(Charsets.UTF_8)
            val expectedBytes = expected.toByteArray(Charsets.UTF_8)
            if (!MessageDigest.isEqual(actualBytes, expectedBytes)) {
                throw SecurityException(
                    "DEX SHA-256 verification failed: expected ${expected.take(12)}…, got ${actualSha256.take(12)}…"
                )
            }
        }
    }
}
