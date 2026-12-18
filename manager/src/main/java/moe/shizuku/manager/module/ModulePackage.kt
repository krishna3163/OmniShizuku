package moe.shizuku.manager.module

import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

/** Why a module zip was refused, in the words the screen shows. */
enum class ModuleInstallProblem {
    /** No `module.prop` at the root, or an id in it that could not be a directory name. */
    NOT_A_MODULE,

    /** An entry named an absolute path or climbed out of the module with `..`. */
    UNSAFE_PATH,

    /** More entries than a module can have. */
    TOO_MANY_ENTRIES,

    /** More bytes than a module may unpack to. */
    TOO_LARGE,

    /** A script bigger than a script can be. */
    SCRIPT_TOO_LARGE,

    /** Declared `axeronPlugin` version is missing, non-numeric, or newer than the host supports. */
    INCOMPATIBLE_AXPLUGIN
}

class ModuleInstallException(val problem: ModuleInstallProblem, detail: String? = null) :
    Exception(detail ?: problem.name)

/**
 * Single source of truth for module/plugin archive validation limits and transactional install.
 *
 * Shared by [AdbModuleManager] and direct archive installers so limits and safety checks cannot drift.
 */
object ModulePackage {

    /** The most entries a module zip may have. */
    const val MAX_ENTRIES = 1024

    /** The most a module may unpack to (64 MB). */
    const val MAX_TOTAL_BYTES = 64L * 1024 * 1024

    /** The most a single shell script inside a module may weigh (512 KB). */
    const val MAX_SCRIPT_BYTES = 512L * 1024

    /**
     * Whether [name] may be unpacked to.
     *
     * Only relative names that stay strictly inside the target directory are allowed.
     */
    fun isSafeEntry(name: String): Boolean {
        if (name.isEmpty()) return false
        if (name.startsWith("/") || name.startsWith("\\")) return false
        if (name.contains('\u0000')) return false
        // Windows-style absolute names and drive letters.
        if (name.length >= 2 && name[1] == ':') return false

        return name.split('/', '\\').none { it == ".." }
    }

    /** Whether a directory entry of this name is a script, which has its own size limit. */
    fun isScript(name: String): Boolean = name.endsWith(".sh", ignoreCase = true)

    private const val STAGING = ".installing"
    private const val BACKUP = ".backup"

    /**
     * Transactionally installs the module in [zip] under [root].
     *
     * If [requireAxPlugin] is true, the archive must contain a valid `axeronPlugin=<int>`
     * compatible with [AxBridgeProtocol.AXERON_SERVER_VERSION]. Existing installations are
     * preserved in a backup directory until the new staged installation is verified.
     */
    fun install(
        root: File,
        zip: InputStream,
        requireAxPlugin: Boolean = false
    ): AdbModule {
        root.mkdirs()

        val staging = File(root, STAGING)
        staging.deleteRecursively()
        staging.mkdirs()

        var backup: File? = null
        var installed: File? = null
        var movedToInstalled = false

        try {
            val prop = extract(zip, staging)

            if (requireAxPlugin) {
                when (val validation = AxBridgeProtocol.validateAxPlugin(prop)) {
                    is AxBridgeProtocol.AxPluginValidationResult.Incompatible -> {
                        throw ModuleInstallException(
                            ModuleInstallProblem.INCOMPATIBLE_AXPLUGIN,
                            validation.reason
                        )
                    }
                    is AxBridgeProtocol.AxPluginValidationResult.Compatible -> Unit
                }
            }

            val target = File(root, prop.id)
            installed = target
            if (target.exists()) {
                val backupDir = File(root, ".${prop.id}$BACKUP")
                backupDir.deleteRecursively()
                if (!target.renameTo(backupDir)) {
                    throw ModuleInstallException(ModuleInstallProblem.NOT_A_MODULE, "Unable to back up existing module.")
                }
                backup = backupDir
            }

            if (!staging.renameTo(target)) {
                throw ModuleInstallException(ModuleInstallProblem.NOT_A_MODULE, "Unable to move staged module into place.")
            }
            movedToInstalled = true

            val module = AdbModuleManager.readModule(target)
                ?: throw ModuleInstallException(ModuleInstallProblem.NOT_A_MODULE, "Installed module is unreadable.")

            backup?.deleteRecursively()
            return module
        } catch (e: Throwable) {
            staging.deleteRecursively()
            if (movedToInstalled) {
                installed?.deleteRecursively()
            }
            if (backup != null && installed != null && !installed.exists()) {
                backup.renameTo(installed)
            }
            throw e
        }
    }

    private fun extract(zip: InputStream, dest: File): ModuleProp {
        var entries = 0
        var total = 0L
        var propText: String? = null
        val destCanonical = dest.canonicalPath

        ZipInputStream(zip.buffered()).use { stream ->
            while (true) {
                val entry = stream.nextEntry ?: break

                if (!isSafeEntry(entry.name)) {
                    throw ModuleInstallException(ModuleInstallProblem.UNSAFE_PATH, "Unsafe ZIP entry: ${entry.name}")
                }

                if (++entries > MAX_ENTRIES) {
                    throw ModuleInstallException(ModuleInstallProblem.TOO_MANY_ENTRIES)
                }

                val target = File(dest, entry.name)
                val targetCanonical = target.canonicalPath
                if (targetCanonical != destCanonical && !targetCanonical.startsWith(destCanonical + File.separator)) {
                    throw ModuleInstallException(ModuleInstallProblem.UNSAFE_PATH, "ZIP entry escapes target: ${entry.name}")
                }

                if (entry.isDirectory) {
                    target.mkdirs()
                    continue
                }

                target.parentFile?.mkdirs()

                val limit = if (isScript(entry.name)) MAX_SCRIPT_BYTES else Long.MAX_VALUE
                var written = 0L
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = stream.read(buffer)
                        if (read <= 0) break

                        written += read
                        total += read

                        if (written > limit) {
                            throw ModuleInstallException(ModuleInstallProblem.SCRIPT_TOO_LARGE, "Script too large: ${entry.name}")
                        }
                        if (total > MAX_TOTAL_BYTES) {
                            throw ModuleInstallException(ModuleInstallProblem.TOO_LARGE)
                        }

                        output.write(buffer, 0, read)
                    }
                }

                if (entry.name == ModuleProp.FILE_NAME) {
                    propText = target.readText()
                }
            }
        }

        return propText?.let { ModuleProp.parse(it) }
            ?: throw ModuleInstallException(ModuleInstallProblem.NOT_A_MODULE)
    }
}
