// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.ghostnetwork

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import moe.shizuku.manager.R

/**
 * Home screen widget to view and toggle Ghost Mode.
 */
class GhostNetworkWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    companion object {
        fun updateAll(context: Context) {
            val mgr = AppWidgetManager.getInstance(context) ?: return
            val ids = mgr.getAppWidgetIds(ComponentName(context, GhostNetworkWidgetProvider::class.java))
            for (id in ids) {
                updateWidget(context, mgr, id)
            }
        }

        private fun updateWidget(context: Context, mgr: AppWidgetManager, appWidgetId: Int) {
            val isOn = GhostShellEngine.getIsOn(context)
            val views = RemoteViews(context.packageName, R.layout.widget_ghost_network).apply {
                setTextViewText(R.id.ghost_widget_status, if (isOn) "Unreachable" else "Reachable")
                setTextViewText(R.id.ghost_widget_subtitle, if (isOn) "Tap to turn off" else "Tap to go invisible")
                val toggleIntent = Intent(context, GhostAutomationReceiver::class.java).apply {
                    action = GhostBackgroundController.ACTION_WIDGET_TOGGLE
                }
                val pi = PendingIntent.getBroadcast(
                    context,
                    appWidgetId,
                    toggleIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                setOnClickPendingIntent(R.id.ghost_widget_root, pi)
            }
            mgr.updateAppWidget(appWidgetId, views)
        }
    }
}
