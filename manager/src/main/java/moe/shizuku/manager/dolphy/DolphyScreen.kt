package moe.shizuku.manager.dolphy

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.viewmodel.compose.viewModel
import moe.shizuku.manager.ui.theme.ShizukuTheme

@Composable
fun DolphyScreen(onBackPress: () -> Unit) {
    val viewModel: DolphyMainViewModel = viewModel()
    
    ShizukuTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                DolphyNavHost(viewModel, onBackPress)
            }
        }
    }
}