package moe.shizuku.manager.debloater

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.manager.module.ModuleCatalog
import org.json.JSONObject
import java.io.File

enum class DebloatRiskLevel(val label: String, val rank: Int) {
    SAFE("Safe", 0),
    MODERATE("Moderate", 1),
    ADVANCED("Advanced", 2),
    CRITICAL("Critical", 3)
}

enum class UadSafety(val label: String, val rank: Int, val riskLevel: DebloatRiskLevel) {
    RECOMMENDED("Recommended", 0, DebloatRiskLevel.SAFE),
    ADVANCED("Advanced", 1, DebloatRiskLevel.MODERATE),
    EXPERT("Expert", 2, DebloatRiskLevel.ADVANCED),
    UNSAFE("Unsafe", 3, DebloatRiskLevel.CRITICAL),
    UNLISTED("Unlisted", 4, DebloatRiskLevel.MODERATE);

    companion object {
        fun fromRaw(raw: String?): UadSafety = when (raw?.trim()?.lowercase()) {
            "recommended" -> RECOMMENDED
            "advanced" -> ADVANCED
            "expert" -> EXPERT
            "unsafe" -> UNSAFE
            else -> UNLISTED
        }
    }
}

data class UadEntry(
    val id: String,
    val list: String,
    val description: String,
    val removal: UadSafety,
    val dependencies: List<String> = emptyList(),
    val neededBy: List<String> = emptyList()
)

object UadDatabase {

    private const val UAD_NG_JSON_URL =
        "https://raw.githubusercontent.com/Universal-Debloater-Alliance/universal-android-debloater-next-generation/main/resources/assets/uad_lists.json"
    private const val CACHE_FILE_NAME = "uad_lists_cache.json"

    @Volatile
    private var cachedMap: Map<String, UadEntry>? = null

    fun getDatabase(context: Context): Map<String, UadEntry> {
        cachedMap?.let { return it }
        val cacheFile = File(context.filesDir, CACHE_FILE_NAME)
        val parsed = if (cacheFile.isFile) {
            runCatching { parseUadJson(cacheFile.readText()) }.getOrNull()
        } else null
        val merged = if (!parsed.isNullOrEmpty()) {
            builtInEntries + parsed
        } else {
            builtInEntries
        }
        cachedMap = merged
        return merged
    }

    fun hasSyncedDatabase(context: Context): Boolean =
        File(context.filesDir, CACHE_FILE_NAME).isFile

    private val ESSENTIAL_PROTECTED_PACKAGES = setOf(
        "android",
        "com.android.systemui",
        "com.android.settings",
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.providers.telephony",
        "com.android.providers.contacts",
        "com.android.providers.settings",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.inputmethod.latin",
        "com.krishna.omnishizuku",
        "moe.shizuku.privileged.api"
    )

    fun isEssentialProtected(packageName: String, safety: UadSafety = UadSafety.UNLISTED): Boolean =
        safety == UadSafety.UNSAFE || packageName in ESSENTIAL_PROTECTED_PACKAGES

    fun exportListJson(packages: List<String>, name: String = "OmniShizuku Debloat List"): String {
        val root = JSONObject()
        root.put("name", name)
        root.put("exportedAtMs", System.currentTimeMillis())
        val arr = org.json.JSONArray()
        packages.distinct().sorted().forEach { arr.put(it) }
        root.put("packages", arr)
        return root.toString(2)
    }

    fun importListJson(raw: String): List<String> = runCatching {
        val trimmed = raw.trim()
        if (trimmed.startsWith("[")) {
            val arr = org.json.JSONArray(trimmed)
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { p -> p.isNotBlank() } }
        } else {
            val obj = JSONObject(trimmed)
            val arr = obj.optJSONArray("packages") ?: return emptyList()
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { p -> p.isNotBlank() } }
        }
    }.getOrDefault(emptyList())

    suspend fun syncOnlineDatabase(
        context: Context,
        onProgress: (Float?) -> Unit = {}
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val jsonText = ModuleCatalog.streamWithProgress(
                url = UAD_NG_JSON_URL,
                onProgress = { read, total ->
                    onProgress(if (total > 0) (read.toFloat() / total).coerceIn(0f, 1f) else null)
                }
            ) { input, _ ->
                input.bufferedReader().readText()
            }
            val parsed = parseUadJson(jsonText)
            require(parsed.isNotEmpty()) { "Downloaded UAD database was empty." }
            File(context.filesDir, CACHE_FILE_NAME).writeText(jsonText)
            val merged = builtInEntries + parsed
            cachedMap = merged
            merged.size
        }
    }

    internal fun parseUadJson(jsonText: String): Map<String, UadEntry> {
        val root = JSONObject(jsonText)
        val result = HashMap<String, UadEntry>(root.length())
        val keys = root.keys()
        while (keys.hasNext()) {
            val pkg = keys.next()
            val obj = root.optJSONObject(pkg) ?: continue
            val list = obj.optString("list", "Misc").ifBlank { "Misc" }
            val desc = obj.optString("description", "").trim()
            val removal = UadSafety.fromRaw(obj.optString("removal"))
            val deps = buildList {
                val arr = obj.optJSONArray("dependencies")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        arr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
            }
            val neededBy = buildList {
                val arr = obj.optJSONArray("neededBy")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        arr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
            }
            result[pkg] = UadEntry(
                id = pkg,
                list = list,
                description = desc,
                removal = removal,
                dependencies = deps,
                neededBy = neededBy
            )
        }
        return result
    }

    private fun entry(
        id: String,
        list: String,
        removal: UadSafety,
        description: String
    ) = id to UadEntry(id = id, list = list, description = description, removal = removal)

    /**
     * Built-in offline UAD-NG classification fallback so Debloater works immediately
     * without requiring any external plugin APK or internet connection.
     */
    private val builtInEntries: Map<String, UadEntry> = mapOf(
        // Google
        entry("com.google.android.apps.tachyon", "Google", UadSafety.RECOMMENDED, "Google Meet / Duo video calling app."),
        entry("com.google.android.videos", "Google", UadSafety.RECOMMENDED, "Google TV / Play Movies & TV."),
        entry("com.google.android.apps.youtube.music", "Google", UadSafety.RECOMMENDED, "YouTube Music streaming client."),
        entry("com.google.android.youtube", "Google", UadSafety.RECOMMENDED, "YouTube official client."),
        entry("com.google.android.apps.docs", "Google", UadSafety.RECOMMENDED, "Google Drive cloud storage client."),
        entry("com.google.android.apps.docs.editors.docs", "Google", UadSafety.RECOMMENDED, "Google Docs editor."),
        entry("com.google.android.apps.docs.editors.sheets", "Google", UadSafety.RECOMMENDED, "Google Sheets editor."),
        entry("com.google.android.apps.docs.editors.slides", "Google", UadSafety.RECOMMENDED, "Google Slides editor."),
        entry("com.google.android.apps.magazines", "Google", UadSafety.RECOMMENDED, "Google News aggregator."),
        entry("com.google.android.apps.podcasts", "Google", UadSafety.RECOMMENDED, "Google Podcasts."),
        entry("com.google.android.apps.subscriptions.red", "Google", UadSafety.RECOMMENDED, "Google One subscription manager."),
        entry("com.google.android.apps.wellbeing", "Google", UadSafety.RECOMMENDED, "Digital Wellbeing usage tracker."),
        entry("com.google.android.feedback", "Google", UadSafety.RECOMMENDED, "Google crash/feedback reporter."),
        entry("com.google.android.marvin.talkback", "Google", UadSafety.RECOMMENDED, "Android Accessibility Suite / TalkBack."),
        entry("com.google.android.printservice.recommendation", "Google", UadSafety.RECOMMENDED, "Print service recommendation plugin."),
        entry("com.google.android.projection.gearhead", "Google", UadSafety.RECOMMENDED, "Android Auto."),
        entry("com.google.android.apps.turbo", "Google", UadSafety.RECOMMENDED, "Device Health Services (adaptive battery/brightness)."),
        entry("com.google.android.apps.googleassistant", "Google", UadSafety.RECOMMENDED, "Google Assistant launcher shortcut."),
        entry("com.google.android.gm", "Google", UadSafety.RECOMMENDED, "Gmail email client."),
        entry("com.google.android.apps.maps", "Google", UadSafety.RECOMMENDED, "Google Maps."),
        entry("com.google.android.apps.photos", "Google", UadSafety.RECOMMENDED, "Google Photos gallery & cloud backup."),
        entry("com.google.android.calendar", "Google", UadSafety.RECOMMENDED, "Google Calendar."),
        entry("com.google.android.keep", "Google", UadSafety.RECOMMENDED, "Google Keep notes."),
        entry("com.google.android.apps.nbu.files", "Google", UadSafety.RECOMMENDED, "Files by Google."),
        entry("com.google.ar.core", "Google", UadSafety.RECOMMENDED, "Google Play Services for AR."),
        entry("com.google.android.as", "Google", UadSafety.ADVANCED, "Android System Intelligence (Live Caption, Smart Text Selection)."),
        entry("com.google.android.as.oss", "Google", UadSafety.ADVANCED, "Private Compute Services."),
        entry("com.google.android.googlequicksearchbox", "Google", UadSafety.ADVANCED, "Google App (Search, Assistant, Discover feed)."),
        entry("com.google.android.tts", "Google", UadSafety.ADVANCED, "Speech Recognition & Synthesis from Google."),
        entry("com.google.android.gms.location.history", "Google", UadSafety.RECOMMENDED, "Google Location History."),
        entry("com.google.android.onetimeinitializer", "Google", UadSafety.RECOMMENDED, "One-time Google setup initializer."),
        entry("com.google.android.partnersetup", "Google", UadSafety.RECOMMENDED, "Google Partner Setup."),
        entry("com.android.vending", "Google", UadSafety.EXPERT, "Google Play Store. Removing breaks Play Store app updates and in-app purchases."),
        entry("com.google.android.gms", "Google", UadSafety.UNSAFE, "Google Play Services. Removing breaks most Google and third-party apps relying on GMS."),
        entry("com.google.android.gsf", "Google", UadSafety.UNSAFE, "Google Services Framework. Required by Play Services and Play Store."),

        // Meta / Microsoft / Third-party OEM Preloads
        entry("com.facebook.katana", "Misc", UadSafety.RECOMMENDED, "Facebook preloaded app."),
        entry("com.facebook.system", "Misc", UadSafety.RECOMMENDED, "Meta App Installer background service."),
        entry("com.facebook.appmanager", "Misc", UadSafety.RECOMMENDED, "Meta App Manager background updater."),
        entry("com.facebook.services", "Misc", UadSafety.RECOMMENDED, "Meta Services background telemetry/helper."),
        entry("com.instagram.android", "Misc", UadSafety.RECOMMENDED, "Instagram preloaded app."),
        entry("com.microsoft.appmanager", "Misc", UadSafety.RECOMMENDED, "Link to Windows / Your Phone Companion."),
        entry("com.microsoft.skydrive", "Misc", UadSafety.RECOMMENDED, "Microsoft OneDrive preloaded app."),
        entry("com.microsoft.office.officehubrow", "Misc", UadSafety.RECOMMENDED, "Microsoft Office preloaded app."),
        entry("com.linkedin.android", "Misc", UadSafety.RECOMMENDED, "LinkedIn preloaded app."),
        entry("com.netflix.mediaclient", "Misc", UadSafety.RECOMMENDED, "Netflix preloaded app."),
        entry("com.netflix.partner.activation", "Misc", UadSafety.RECOMMENDED, "Netflix Partner Activation service."),
        entry("com.spotify.music", "Misc", UadSafety.RECOMMENDED, "Spotify preloaded app."),
        entry("com.zhiliaoapp.musically", "Misc", UadSafety.RECOMMENDED, "TikTok preloaded app."),

        // AOSP
        entry("com.android.bips", "AOSP", UadSafety.RECOMMENDED, "Built-in Print Service."),
        entry("com.android.bookmarkprovider", "AOSP", UadSafety.RECOMMENDED, "Browser bookmark provider."),
        entry("com.android.calllogbackup", "AOSP", UadSafety.RECOMMENDED, "AOSP call log backup."),
        entry("com.android.cellbroadcastreceiver", "AOSP", UadSafety.EXPERT, "Emergency wireless alerts receiver."),
        entry("com.android.dreams.basic", "AOSP", UadSafety.RECOMMENDED, "Basic Daydream screensaver."),
        entry("com.android.dreams.phototable", "AOSP", UadSafety.RECOMMENDED, "Photo Table screensaver."),
        entry("com.android.egg", "AOSP", UadSafety.RECOMMENDED, "Android Easter Egg."),
        entry("com.android.hotwordenrollment.okgoogle", "AOSP", UadSafety.RECOMMENDED, "OK Google hotword enrollment."),
        entry("com.android.hotwordenrollment.xgoogle", "AOSP", UadSafety.RECOMMENDED, "Google Assistant hotword enrollment."),
        entry("com.android.printspooler", "AOSP", UadSafety.RECOMMENDED, "Android Print Spooler."),
        entry("com.android.stk", "AOSP", UadSafety.ADVANCED, "SIM Toolkit."),
        entry("com.android.traceur", "AOSP", UadSafety.RECOMMENDED, "System Tracing developer tool."),
        entry("com.android.wallpaper.livepicker", "AOSP", UadSafety.RECOMMENDED, "Live Wallpaper picker."),
        entry("com.android.systemui", "AOSP", UadSafety.UNSAFE, "Android System UI (status bar, lockscreen, recents). Never remove."),
        entry("com.android.settings", "AOSP", UadSafety.UNSAFE, "Android Settings app. Never remove."),

        // Samsung
        entry("com.samsung.android.bixby.agent", "Oem", UadSafety.RECOMMENDED, "Bixby Voice assistant."),
        entry("com.samsung.android.bixby.wakeup", "Oem", UadSafety.RECOMMENDED, "Bixby Voice wake-up."),
        entry("com.samsung.android.app.spage", "Oem", UadSafety.RECOMMENDED, "Samsung Free / Bixby Home."),
        entry("com.samsung.android.ardrawing", "Oem", UadSafety.RECOMMENDED, "Samsung AR Doodle."),
        entry("com.samsung.android.aremoji", "Oem", UadSafety.RECOMMENDED, "Samsung AR Emoji."),
        entry("com.samsung.android.game.gamehome", "Oem", UadSafety.RECOMMENDED, "Samsung Gaming Hub / Game Launcher."),
        entry("com.samsung.android.game.gametools", "Oem", UadSafety.RECOMMENDED, "Samsung Game Booster."),
        entry("com.samsung.android.kidsinstaller", "Oem", UadSafety.RECOMMENDED, "Samsung Kids."),
        entry("com.samsung.android.mdx", "Oem", UadSafety.RECOMMENDED, "Link to Windows Service."),
        entry("com.samsung.android.scloud", "Oem", UadSafety.RECOMMENDED, "Samsung Cloud."),
        entry("com.samsung.android.app.tips", "Oem", UadSafety.RECOMMENDED, "Samsung Tips."),
        entry("com.sec.android.app.sbrowser", "Oem", UadSafety.RECOMMENDED, "Samsung Internet Browser."),
        entry("com.samsung.android.oneconnect", "Oem", UadSafety.RECOMMENDED, "Samsung SmartThings."),
        entry("com.samsung.android.samsungpass", "Oem", UadSafety.ADVANCED, "Samsung Pass autofill."),
        entry("com.samsung.android.spay", "Oem", UadSafety.ADVANCED, "Samsung Wallet / Pay."),
        entry("com.sec.android.app.samsungapps", "Oem", UadSafety.ADVANCED, "Galaxy Store."),
        entry("com.samsung.android.knox.analytics.uploader", "Oem", UadSafety.RECOMMENDED, "Samsung Knox Analytics Uploader."),

        // Xiaomi / MIUI / HyperOS
        entry("com.miui.analytics", "Oem", UadSafety.RECOMMENDED, "MIUI / HyperOS Analytics telemetry."),
        entry("com.miui.msa.global", "Oem", UadSafety.RECOMMENDED, "MIUI System Ads (MSA)."),
        entry("com.xiaomi.mipicks", "Oem", UadSafety.RECOMMENDED, "GetApps (Xiaomi App Store)."),
        entry("com.miui.daemon", "Oem", UadSafety.RECOMMENDED, "MIUI Daemon telemetry collector."),
        entry("com.miui.bugreport", "Oem", UadSafety.RECOMMENDED, "MIUI Feedback / Bug Report."),
        entry("com.miui.cloudbackup", "Oem", UadSafety.RECOMMENDED, "Xiaomi Cloud Backup."),
        entry("com.miui.cloudservice", "Oem", UadSafety.ADVANCED, "Xiaomi Cloud."),
        entry("com.miui.hybrid", "Oem", UadSafety.RECOMMENDED, "Quick Apps."),
        entry("com.miui.player", "Oem", UadSafety.RECOMMENDED, "Mi Music."),
        entry("com.miui.videoplayer", "Oem", UadSafety.RECOMMENDED, "Mi Video."),
        entry("com.miui.yellowpage", "Oem", UadSafety.RECOMMENDED, "MIUI Yellow Pages."),
        entry("com.xiaomi.glgm", "Oem", UadSafety.RECOMMENDED, "Xiaomi Games."),
        entry("com.xiaomi.joyose", "Oem", UadSafety.ADVANCED, "Xiaomi Joyose (game/step telemetry)."),
        entry("com.xiaomi.payment", "Oem", UadSafety.RECOMMENDED, "Mi Pay."),
        entry("com.mi.globalbrowser", "Oem", UadSafety.RECOMMENDED, "Mi Browser."),
        entry("com.miui.securitycenter", "Oem", UadSafety.UNSAFE, "MIUI Security Center. Removing can cause bootloops on MIUI/HyperOS."),

        // OPPO / ColorOS / OnePlus / Realme
        entry("com.coloros.gamespace", "Oem", UadSafety.RECOMMENDED, "ColorOS / Realme Game Space."),
        entry("com.oplus.games", "Oem", UadSafety.RECOMMENDED, "OPlus Games / Game Assistant."),
        entry("com.heytap.browser", "Oem", UadSafety.RECOMMENDED, "HeyTap / OPPO Internet Browser."),
        entry("com.heytap.cloud", "Oem", UadSafety.RECOMMENDED, "HeyTap Cloud."),
        entry("com.heytap.market", "Oem", UadSafety.RECOMMENDED, "App Market (OPPO / Realme)."),
        entry("com.heytap.music", "Oem", UadSafety.RECOMMENDED, "HeyTap Music."),
        entry("com.heytap.themestore", "Oem", UadSafety.RECOMMENDED, "Theme Store."),
        entry("com.oppo.quicksearchbox", "Oem", UadSafety.RECOMMENDED, "OPPO Global Search."),
        entry("com.oplus.apprecover", "Oem", UadSafety.RECOMMENDED, "App Recover."),
        entry("com.oplus.crashbox", "Oem", UadSafety.RECOMMENDED, "OPlus CrashBox telemetry."),
        entry("com.oplus.logkit", "Oem", UadSafety.RECOMMENDED, "OPlus LogKit."),
        entry("com.oplus.onet", "Oem", UadSafety.RECOMMENDED, "OPlus OneTouch."),
        entry("com.finshell.fin", "Oem", UadSafety.RECOMMENDED, "FinShell Pay bloatware."),
        entry("com.coloros.weather2", "Oem", UadSafety.RECOMMENDED, "ColorOS Weather."),
        entry("com.oplus.ota", "Oem", UadSafety.EXPERT, "ColorOS / OxygenOS OTA Updater."),

        // Vivo / iQOO
        entry("com.vivo.browser", "Oem", UadSafety.RECOMMENDED, "Vivo Browser."),
        entry("com.vivo.appstore", "Oem", UadSafety.RECOMMENDED, "Vivo V-Appstore."),
        entry("com.vivo.game", "Oem", UadSafety.RECOMMENDED, "Vivo Game Center."),
        entry("com.vivo.easyshare", "Oem", UadSafety.RECOMMENDED, "Vivo EasyShare."),
        entry("com.vivo.weather", "Oem", UadSafety.RECOMMENDED, "Vivo Weather."),
        entry("com.bbk.theme", "Oem", UadSafety.RECOMMENDED, "Vivo iTheme."),
        entry("com.vivo.daemonService", "Oem", UadSafety.RECOMMENDED, "Vivo Daemon telemetry service.")
    )
}
