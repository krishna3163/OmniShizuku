package moe.shizuku.manager.dolphy.network

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
fun NetworkDiagnosticHubScreen(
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
                Text("Network Tools", fontSize = 24.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                
                FeatureCard("LAN Scanner", "Scan local network devices", DolphySection.NETWORK, onNavigateToSection)
                FeatureCard("Camera Scanner", "Find IP cameras on network", DolphySection.NETWORK, onNavigateToSection)
                FeatureCard("WiFi Print", "Print via IPP/Network", DolphySection.NETWORK, onNavigateToSection)
                FeatureCard("Smart TV Cast", "Cast to Smart TVs", DolphySection.NETWORK, onNavigateToSection)
                FeatureCard("Diagnostics", "Network diagnostic tools", DolphySection.NETWORK, onNavigateToSection)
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