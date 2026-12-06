package moe.shizuku.plugin.wallyou

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import moe.shizuku.plugin.core.OmniPluginTheme

class WallYouActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val openSettingsInitially =
            intent?.getStringExtra("moe.shizuku.plugin.extra.FEATURE") == "settings"

        setContent {
            var showSettings by remember { mutableStateOf(openSettingsInitially) }

            BackHandler(enabled = showSettings) {
                showSettings = false
            }

            OmniPluginTheme {
                if (showSettings) {
                    WallYouSettingsScreen(onBack = { showSettings = false })
                } else {
                    WallYouScreen(
                        onBack = { finish() },
                        onOpenSettings = { showSettings = true }
                    )
                }
            }
        }
    }
}
