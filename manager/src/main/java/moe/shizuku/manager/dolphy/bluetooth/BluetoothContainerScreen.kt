package moe.shizuku.manager.dolphy.bluetooth

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import moe.shizuku.manager.dolphy.viewmodel.DolphySection
import androidx.compose.foundation.layout.fillMaxWidth

@Composable
fun BluetoothContainerScreen(
    onNavigateToSection: (DolphySection) -> Unit,
    onBackPress: () -> Unit
) {
    MaterialTheme {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)
            ) {
                Text("Bluetooth Tools", fontSize = 24.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                
                FeatureCard("BLE Spam", "Spam BLE advertisements", DolphySection.BLUETOOTH, onNavigateToSection)
                FeatureCard("WhisperPair", "Apple continuity spoofing", DolphySection.BLUETOOTH, onNavigateToSection)
                FeatureCard("Bond Spam", "Bluetooth bonding spam", DolphySection.BLUETOOTH, onNavigateToSection)
                FeatureCard("Audio Stress", "Bluetooth audio stress test", DolphySection.BLUETOOTH, onNavigateToSection)
                FeatureCard("Scanner", "BLE device scanner", DolphySection.BLUETOOTH, onNavigateToSection)
            }
        }
    }
}

@Composable
fun FeatureCard(
    title: String,
    description: String,
    section: DolphySection,
    onNavigate: (DolphySection) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        onClick = { onNavigate(section) }
    ) {
        androidx.compose.foundation.layout.Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(title, fontSize = 18.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
            androidx.compose.foundation.layout.Spacer(modifier = Modifier.padding(top = 4.dp))
            Text(description, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}