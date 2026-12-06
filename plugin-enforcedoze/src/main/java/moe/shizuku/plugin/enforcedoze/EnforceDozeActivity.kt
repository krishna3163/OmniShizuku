package moe.shizuku.plugin.enforcedoze

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.unit.dp
import moe.shizuku.plugin.core.OmniPluginTheme
import moe.shizuku.plugin.core.ShizukuPermissionGate

class EnforceDozeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            OmniPluginTheme {
                ShizukuPermissionGate(
                    pluginName = "EnforceDoze",
                    requirePermission = true
                ) {
                    DozeScreen(
                        bottomPadding = 0.dp,
                        onBack = { finish() }
                    )
                }
            }
        }
    }
}
