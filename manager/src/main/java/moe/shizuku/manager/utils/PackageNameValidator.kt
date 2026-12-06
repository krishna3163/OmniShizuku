package moe.shizuku.manager.utils

/**
 * Validates package names before they are inserted into a privileged shell command.
 *
 * The package grammar and 255-character bound are adapted from ShizukuPlus
 * `InputValidationUtils.isValidPackageName` (thejaustin, Apache-2.0).
 */
internal object PackageNameValidator {

    fun isValid(value: String): Boolean =
        moe.shizuku.common.util.PackageNameValidator.isValid(value)
}
