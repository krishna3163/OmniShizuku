package moe.shizuku.manager.labs.toolkit.network

/**
 * Pure-Kotlin input validation for hostnames, IP literals, and TCP port numbers.
 */
object NetworkInputValidator {

    const val MIN_PORT = 1
    const val MAX_PORT = 65_535
    const val MAX_HOST_LENGTH = 253

    private val HOST_CHARS_REGEX = Regex("^[A-Za-z0-9.:-]+$")
    private val PORT_DIGITS_REGEX = Regex("^[0-9]{1,5}$")

    fun validateHost(input: String): Result<String> {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Host cannot be empty."))
        }
        if (trimmed.length > MAX_HOST_LENGTH) {
            return Result.failure(IllegalArgumentException("Host exceeds $MAX_HOST_LENGTH characters."))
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
