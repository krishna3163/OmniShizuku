package moe.shizuku.plugin.debloater

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.unit.dp
import moe.shizuku.plugin.core.OmniPluginTheme
import moe.shizuku.plugin.core.ShizukuPermissionGate

class DebloaterActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            OmniPluginTheme {
                ShizukuPermissionGate(
                    pluginName = "Universal Debloater (UAD)",
                    requirePermission = true
                ) {
                    DebloaterScreen(
                        bottomPadding = 0.dp,
                        onBack = { finish() }
                    )
                }
            }
        }
    }
}
