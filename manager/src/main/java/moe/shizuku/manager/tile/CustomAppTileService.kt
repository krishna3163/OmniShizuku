package moe.shizuku.manager.tile

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import androidx.annotation.RequiresApi
import moe.shizuku.manager.MainActivity
import moe.shizuku.manager.R

data class CustomAppTileConfig(
    val slot: Int,
    val packageName: String? = null,
    val appLabel: String? = null
)

data class LaunchableAppInfo(
    val packageName: String,
    val label: String
)

object CustomAppTileManager {
    private const val PREFS_NAME = "custom_app_tiles"
    const val SLOT_COUNT = 4

    fun getConfig(context: Context, slot: Int): CustomAppTileConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val pkg = prefs.getString("slot_${slot}_pkg", null)?.takeIf { it.isNotBlank() }
        val label = prefs.getString("slot_${slot}_label", null)?.takeIf { it.isNotBlank() }
        return CustomAppTileConfig(slot = slot, packageName = pkg, appLabel = label)
    }

    fun setConfig(context: Context, slot: Int, packageName: String, appLabel: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString("slot_${slot}_pkg", packageName)
            .putString("slot_${slot}_label", appLabel)
            .apply()
        requestTileRefresh(context, slot)
    }

    fun clearConfig(context: Context, slot: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .remove("slot_${slot}_pkg")
            .remove("slot_${slot}_label")
            .apply()
        requestTileRefresh(context, slot)
    }

    fun serviceClassNameForSlot(slot: Int): String = when (slot) {
        1 -> CustomAppTile1Service::class.java.name
        2 -> CustomAppTile2Service::class.java.name
        3 -> CustomAppTile3Service::class.java.name
        4 -> CustomAppTile4Service::class.java.name
        else -> CustomAppTile1Service::class.java.name
    }

    fun requestTileRefresh(context: Context, slot: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            runCatching {
                val component = android.content.ComponentName(context.packageName, serviceClassNameForSlot(slot))
                TileService.requestListeningState(context, component)
            }
        }
    }

    fun loadLaunchableApps(context: Context): List<LaunchableAppInfo> {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = pm.queryIntentActivities(mainIntent, 0)
        return resolved
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                val label = runCatching { info.loadLabel(pm).toString() }.getOrDefault(pkg)
                LaunchableAppInfo(packageName = pkg, label = label)
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    internal fun drawableToIcon(drawable: Drawable): Icon {
        val width = drawable.intrinsicWidth.coerceIn(48, 128)
        val height = drawable.intrinsicHeight.coerceIn(48, 128)
        val bitmap = if (drawable is BitmapDrawable && drawable.bitmap != null) {
            drawable.bitmap
        } else {
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bmp ->
                val canvas = Canvas(bmp)
                drawable.setBounds(0, 0, canvas.width, canvas.height)
                drawable.draw(canvas)
            }
        }
        return Icon.createWithBitmap(bitmap)
    }
}

@RequiresApi(Build.VERSION_CODES.N)
abstract class BaseCustomAppTileService(private val slot: Int) : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        syncTile()
    }

    override fun onTileAdded() {
        super.onTileAdded()
        syncTile()
    }

    override fun onClick() {
        super.onClick()
        val cfg = CustomAppTileManager.getConfig(this, slot)
        val pkg = cfg.packageName
        if (pkg.isNullOrBlank()) {
            Toast.makeText(this, "Pick an app for Custom App $slot in Quick Settings Tiles", Toast.LENGTH_SHORT).show()
            openCustomAppSetup()
            return
        }
        val launchIntent = packageManager.getLaunchIntentForPackage(pkg)
        if (launchIntent == null) {
            Toast.makeText(this, "App not found ($pkg). Please select another app.", Toast.LENGTH_SHORT).show()
            openCustomAppSetup()
            return
        }
        if (!ActionTileUtils.collapseAndStart(this, launchIntent)) {
            openCustomAppSetup()
        }
    }

    private fun openCustomAppSetup() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        ActionTileUtils.collapseAndStart(this, intent)
    }

    private fun syncTile() {
        val tile = qsTile ?: return
        val cfg = CustomAppTileManager.getConfig(this, slot)
        val pkg = cfg.packageName
        if (pkg.isNullOrBlank()) {
            tile.state = Tile.STATE_INACTIVE
            tile.label = "Custom App $slot"
            tile.icon = Icon.createWithResource(this, R.drawable.ic_tile_custom_app)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = "Tap to assign"
            }
        } else {
            val appInfo = runCatching { packageManager.getApplicationInfo(pkg, 0) }.getOrNull()
            val resolvedLabel = cfg.appLabel
                ?: appInfo?.let { runCatching { packageManager.getApplicationLabel(it).toString() }.getOrNull() }
                ?: pkg
            tile.state = Tile.STATE_INACTIVE
            tile.label = resolvedLabel
            tile.icon = runCatching {
                val drawable = packageManager.getApplicationIcon(pkg)
                CustomAppTileManager.drawableToIcon(drawable)
            }.getOrElse {
                Icon.createWithResource(this, R.drawable.ic_tile_custom_app)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = "Launch app"
            }
        }
        tile.updateTile()
    }
}

@RequiresApi(Build.VERSION_CODES.N)
class CustomAppTile1Service : BaseCustomAppTileService(1)

@RequiresApi(Build.VERSION_CODES.N)
class CustomAppTile2Service : BaseCustomAppTileService(2)

@RequiresApi(Build.VERSION_CODES.N)
class CustomAppTile3Service : BaseCustomAppTileService(3)

@RequiresApi(Build.VERSION_CODES.N)
class CustomAppTile4Service : BaseCustomAppTileService(4)
