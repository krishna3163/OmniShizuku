package moe.shizuku.manager.feature.custom

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.util.UUID

/** What tapping a user-added Labs row does. */
@Serializable
enum class CustomLabAction {
    /** Launches an installed package by name. */
    APP,

    /** Opens a URL in whatever app handles it. */
    URL,

    /** Runs a shell command through the active Shizuku/root shell. */
    SHELL
}

/**
 * One service the user added to the Labs list themselves.
 *
 * The built-in catalogue lives in code because each entry needs a screen behind it. This is the
 * other kind of entry: a name, a line about what it is, and something to run - which is all a
 * shortcut to a system service needs.
 */
@Serializable
data class CustomLabEntry(
    val id: String,
    val label: String,
    val description: String = "",
    val action: CustomLabAction = CustomLabAction.APP,
    val target: String
)

/**
 * Stores the user's own Labs entries in a preferences file of their own.
 *
 * Kept apart from `labs_preferences` so clearing the list can never touch the list/grid choice or
 * the banner dismissal, and so a corrupted entry list only costs the entries.
 */
object CustomLabStore {

    private const val PREFS_NAME = "custom_labs"
    private const val ENTRIES_KEY = "entries"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val serializer = ListSerializer(CustomLabEntry.serializer())

    fun load(context: Context): List<CustomLabEntry> {
        val raw = prefs(context).getString(ENTRIES_KEY, null) ?: return emptyList()
        return runCatching { json.decodeFromString(serializer, raw) }.getOrDefault(emptyList())
    }

    fun save(context: Context, entries: List<CustomLabEntry>) {
        prefs(context).edit()
            .putString(ENTRIES_KEY, json.encodeToString(serializer, entries))
            .apply()
    }

    fun add(context: Context, entry: CustomLabEntry): List<CustomLabEntry> {
        val updated = load(context).filterNot { it.id == entry.id } + entry
        save(context, updated)
        return updated
    }

    fun remove(context: Context, id: String): List<CustomLabEntry> {
        val updated = load(context).filterNot { it.id == id }
        save(context, updated)
        return updated
    }

    fun newId(): String = UUID.randomUUID().toString()

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
