package moe.shizuku.manager.ai.provider

import android.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import moe.shizuku.manager.ShizukuSettings
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Android Keystore-backed AES/GCM encryption store for user-configured API keys.
 *
 * Security guarantee:
 * - Never falls back to plaintext SharedPreferences storage if encryption fails.
 * - Never logs, prints, or exposes decrypted keys in summaries or diagnostics.
 */
object AISecureKeyStore {
    private const val PREF_PREFIX = "omni_ai_secret_v1_"
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "OmniShizukuAiProviderKeyV1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    private fun prefs() = ShizukuSettings.getPreferences()

    @Synchronized
    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null)
        if (existing is SecretKey) return existing
        val gen = KeyGenerator.getInstance(
            android.security.keystore.KeyProperties.KEY_ALGORITHM_AES,
            KEYSTORE_PROVIDER,
        )
        val spec = android.security.keystore.KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            android.security.keystore.KeyProperties.PURPOSE_ENCRYPT or
                android.security.keystore.KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        gen.init(spec)
        return gen.generateKey()
    }

    fun saveApiKey(providerId: String, plainKey: String): Result<Unit> = runCatching {
        val cleaned = plainKey.trim()
        if (cleaned.isEmpty()) {
            deleteApiKey(providerId)
            return@runCatching
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ct = cipher.doFinal(cleaned.toByteArray(Charsets.UTF_8))
        val encoded = Base64.encodeToString(iv, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(ct, Base64.NO_WRAP)
        prefs().edit().putString(PREF_PREFIX + providerId, encoded).apply()
    }

    fun getApiKey(providerId: String): String {
        val raw = prefs().getString(PREF_PREFIX + providerId, null) ?: return ""
        val parts = raw.split(":", limit = 2)
        if (parts.size != 2) return ""
        return runCatching {
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ct = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        }.getOrDefault("")
    }

    fun hasApiKey(providerId: String): Boolean =
        !prefs().getString(PREF_PREFIX + providerId, null).isNullOrBlank()

    fun deleteApiKey(providerId: String) {
        prefs().edit().remove(PREF_PREFIX + providerId).apply()
    }

    fun maskKey(key: String): String {
        val trimmed = key.trim()
        if (trimmed.isEmpty()) return "Not configured"
        if (trimmed.length <= 8) return "••••" + trimmed.takeLast(2)
        return trimmed.take(4) + "••••••" + trimmed.takeLast(4)
    }
}

@Serializable
data class OmniAIPreferences(
    val aiEnabled: Boolean = true,
    val defaultProviderId: String? = null,
    val defaultModel: String = "",
    val streamingEnabled: Boolean = true,
    val maxResponseTokens: Int = 1024,
    val temperature: Float = 0.2f,
    val autoErrorDiagnosisEnabled: Boolean = true,
    val confirmBeforeSuggestedFixes: Boolean = true,
    val wifiOnlyDiagnosticUploads: Boolean = true,
    val cloudAiPrivacyConsent: Boolean = false,
    val diagnosticRetentionDays: Int = 14,
)

object AIPreferencesStore {
    private const val KEY_PREFS = "omni_ai_global_prefs_v1"
    private const val KEY_CONFIGS = "omni_ai_provider_configs_v1"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun prefs() = ShizukuSettings.getPreferences()

    fun loadPreferences(): OmniAIPreferences {
        val raw = prefs().getString(KEY_PREFS, null) ?: return OmniAIPreferences()
        return runCatching { json.decodeFromString<OmniAIPreferences>(raw) }
            .getOrDefault(OmniAIPreferences())
    }

    fun savePreferences(value: OmniAIPreferences) {
        val clamped = value.copy(
            maxResponseTokens = value.maxResponseTokens.coerceIn(128, 16_384),
            temperature = value.temperature.coerceIn(0f, 2f),
            diagnosticRetentionDays = value.diagnosticRetentionDays.coerceIn(1, 365),
        )
        prefs().edit().putString(KEY_PREFS, json.encodeToString(clamped)).apply()
    }

    fun loadConfigs(): List<AIProviderConfig> {
        val raw = prefs().getString(KEY_CONFIGS, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<AIProviderConfig>>(raw) }
            .getOrDefault(emptyList())
    }

    fun saveConfigs(configs: List<AIProviderConfig>) {
        prefs().edit().putString(KEY_CONFIGS, json.encodeToString(configs)).apply()
    }

    fun createConfig(
        type: AIProviderType,
        displayName: String = type.displayName,
        baseUrl: String = type.defaultBaseUrl,
        selectedModel: String = "",
    ): AIProviderConfig = AIProviderConfig(
        id = UUID.randomUUID().toString(),
        type = type,
        displayName = displayName.trim().ifBlank { type.displayName },
        baseUrl = baseUrl.trim(),
        selectedModel = selectedModel.trim(),
        authFormat = type.defaultAuthFormat,
        requestFormat = type.defaultRequestFormat,
    )
}
