package moe.shizuku.plugin.shizutools

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import moe.shizuku.plugin.core.OmniPluginTheme
import moe.shizuku.plugin.core.ShizukuPermissionGate
import moe.shizuku.plugin.shizutools.audio.AudioMasterScreen
import moe.shizuku.plugin.shizutools.audio.MixedAudioScreen
import moe.shizuku.plugin.shizutools.audio.SoundMasterScreen
import moe.shizuku.plugin.shizutools.freeze.FreezerScreen
import moe.shizuku.plugin.shizutools.lookback.LookbackActivity
import moe.shizuku.plugin.shizutools.themepatcher.ThemePatcherScreen

private enum class ShizuToolTab(val key: String, val label: String) {
    AUDIO_MASTER("audio_master", "Audio Master"),
    MIXED_AUDIO("mixed_audio", "Mixed Audio"),
    SOUND_MASTER("sound_master", "SoundMaster"),
    FREEZER("freezer", "App Freezer"),
    THEME_PATCHER("theme_patcher", "ThemePatcher"),
    LOOKBACK("lookback", "LookBack")
}

class ShizuToolsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val initialKey = intent?.getStringExtra("moe.shizuku.plugin.extra.FEATURE")
            ?: intent?.getStringExtra("feature")
        val initialTab = ShizuToolTab.entries.firstOrNull { it.key == initialKey } ?: ShizuToolTab.AUDIO_MASTER

        setContent {
            OmniPluginTheme {
                ShizukuPermissionGate(
                    pluginName = "ShizuTools Suite",
                    requirePermission = true
                ) {
                    ShizuToolsHub(initialTab = initialTab, onExit = { finish() })
                }
            }
        }
    }
}

@Composable
private fun ShizuToolsHub(
    initialTab: ShizuToolTab,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    var selected by rememberSaveable { mutableStateOf(initialTab) }

    Scaffold { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ShizuToolTab.entries.forEach { tab ->
                    FilterChip(
                        selected = selected == tab,
                        onClick = { selected = tab },
                        label = { Text(tab.label) }
                    )
                }
            }

            when (selected) {
                ShizuToolTab.AUDIO_MASTER -> AudioMasterScreen(bottomPadding = 0.dp, onBack = onExit)
                ShizuToolTab.MIXED_AUDIO -> MixedAudioScreen(bottomPadding = 0.dp, onBack = onExit)
                ShizuToolTab.SOUND_MASTER -> SoundMasterScreen(bottomPadding = 0.dp, onBack = onExit)
                ShizuToolTab.FREEZER -> FreezerScreen(bottomPadding = 0.dp, onBack = onExit)
                ShizuToolTab.THEME_PATCHER -> ThemePatcherScreen(bottomPadding = 0.dp, onBack = onExit)
                ShizuToolTab.LOOKBACK -> {
                    ElevatedCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("LookBack (App Downgrade)", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Install older APK versions without uninstalling app data via pm install -r -d.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Button(
                                onClick = { context.startActivity(Intent(context, LookbackActivity::class.java)) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Open LookBack Installer")
                            }
                        }
                    }
                }
            }
        }
    }
}
