package moe.shizuku.plugin.enforcedoze

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent


class DisableEnforceDozeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        DozePreferences.get(context).edit().putBoolean("enforcedoze_serviceEnabled", false).apply()
        context.stopService(Intent(context, EnforceDozeService::class.java))
    }
}
