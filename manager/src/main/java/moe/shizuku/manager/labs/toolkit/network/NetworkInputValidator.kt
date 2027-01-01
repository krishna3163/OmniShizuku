package moe.shizuku.manager.labs.toolkit.network

/**
 * Pure-Kotlin input validation for hostnames, IP literals (including scoped IPv6), and TCP ports.
 */
object NetworkInputValidator {

    const val MIN_PORT = 1
    const val MAX_PORT = 65_535
    const val MAX_HOST_LENGTH = 253

    private val HOST_CHARS_REGEX = Regex("^[A-Za-z0-9.:-]+$")
    private val SCOPE_ID_REGEX = Regex("^[A-Za-z0-9._-]+$")
    private val PORT_DIGITS_REGEX = Regex("^[0-9]{1,5}$")

    fun validateHost(input: String): Result<String> {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Host cannot be empty."))
        }
        if (trimmed.length > MAX_HOST_LENGTH) {
            return Result.failure(IllegalArgumentException("Host exceeds $MAX_HOST_LENGTH characters."))
        }
        val scopeIndex = trimmed.indexOf('%')
        if (scopeIndex >= 0) {
            if (trimmed.indexOf('%', scopeIndex + 1) >= 0) {
                return Result.failure(IllegalArgumentException("Host contains multiple '%' scope separators."))
            }
            val addressPart = trimmed.substring(0, scopeIndex)
            val scopePart = trimmed.substring(scopeIndex + 1)
            if (addressPart.isEmpty() || !addressPart.contains(':')) {
                return Result.failure(IllegalArgumentException("Interface scope '%' is only valid on IPv6 addresses."))
            }
            if (!HOST_CHARS_REGEX.matches(addressPart)) {
                return Result.failure(IllegalArgumentException("IPv6 address contains unsupported characters."))
            }
            if (!SCOPE_ID_REGEX.matches(scopePart)) {
                return Result.failure(IllegalArgumentException("IPv6 scope ID is empty or contains unsupported characters."))
            }
            return Result.success(trimmed)
        }
        if (!HOST_CHARS_REGEX.matches(trimmed)) {
            return Result.failure(IllegalArgumentException("Host contains unsupported characters."))
        }
        if (trimmed.startsWith("-") || trimmed.endsWith("-")) {
            return Result.failure(IllegalArgumentException("Host cannot start or end with '-'."))
        }
        return Result.success(trimmed)
    }

    fun validatePort(input: String): Result<Int> {
        val trimmed = input.trim()
        if (!PORT_DIGITS_REGEX.matches(trimmed)) {
            return Result.failure(IllegalArgumentException("Enter a numeric TCP port (1–65535)."))
        }
        val port = trimmed.toInt()
        if (port !in MIN_PORT..MAX_PORT) {
            return Result.failure(IllegalArgumentException("Port must be between $MIN_PORT and $MAX_PORT."))
        }
        return Result.success(port)
    }
}
