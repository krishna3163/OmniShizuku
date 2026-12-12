package moe.shizuku.manager.dolphy.ir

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
fun IRHomeScreen(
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
                Text("IR Remotes", fontSize = 24.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                
                FeatureCard("TV Remotes", "Universal TV remote database", DolphySection.IR, onNavigateToSection)
                FeatureCard("Flipper IRDB", "Flipper Zero IR database", DolphySection.IR, onNavigateToSection)
                FeatureCard("IR Storm", "IR flooding/jamming", DolphySection.IR, onNavigateToSection)
                FeatureCard("IR Jammer", "IR signal jammer", DolphySection.IR, onNavigateToSection)
                FeatureCard("Favorites", "Saved IR remotes", DolphySection.IR, onNavigateToSection)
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