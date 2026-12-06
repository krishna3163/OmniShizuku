package moe.shizuku.plugin.core

import android.content.pm.PackageManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku

@Composable
fun OmniPluginTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val scheme = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        if (dark) darkColorScheme() else lightColorScheme()
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

/**
 * Ensures Shizuku binder connectivity and API_V23 runtime permission before rendering plugin UI.
 */
@Composable
fun ShizukuPermissionGate(
    pluginName: String,
    requirePermission: Boolean = true,
    content: @Composable () -> Unit
) {
    var binderAlive by remember { mutableStateOf(Shizuku.pingBinder()) }
    var permissionGranted by remember {
        mutableStateOf(
            if (!requirePermission) true
            else runCatching { Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }
                .getOrDefault(false)
        )
    }

    DisposableEffect(requirePermission) {
        val binderListener = Shizuku.OnBinderReceivedListener {
            binderAlive = true
            permissionGranted = if (!requirePermission) true else {
                runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)
            }
        }
        val deadListener = Shizuku.OnBinderDeadListener {
            binderAlive = false
            permissionGranted = !requirePermission
        }
        val permListener = Shizuku.OnRequestPermissionResultListener { _, grantResult ->
            permissionGranted = grantResult == PackageManager.PERMISSION_GRANTED
        }
        Shizuku.addBinderReceivedListenerSticky(binderListener)
        Shizuku.addBinderDeadListener(deadListener)
        Shizuku.addRequestPermissionResultListener(permListener)
        onDispose {
            Shizuku.removeBinderReceivedListener(binderListener)
            Shizuku.removeBinderDeadListener(deadListener)
            Shizuku.removeRequestPermissionResultListener(permListener)
        }
    }

    if (!requirePermission || (binderAlive && permissionGranted)) {
        content()
        return
    }

    Scaffold { inner ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(pluginName, style = MaterialTheme.typography.titleLarge)
                    Text(
                        if (!binderAlive) {
                            "Shizuku / OmniShizuku service is not running. Start the service in OmniShizuku first, then return here."
                        } else {
                            "Grant Shizuku permission so $pluginName can execute privileged commands."
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Button(
                        onClick = {
                            binderAlive = Shizuku.pingBinder()
                            if (binderAlive) {
                                runCatching { Shizuku.requestPermission(0) }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (!binderAlive) "Retry Shizuku Connection" else "Grant Shizuku Permission")
                    }
                }
            }
        }
    }
}

@Composable
fun ScrollToTopButton(
    listState: LazyListState,
    bottomPadding: Dp = 0.dp,
    modifier: Modifier = Modifier
) {
    val scrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0 }
    }
    val scope = rememberCoroutineScope()

    AnimatedVisibility(
        visible = scrolled,
        modifier = modifier.padding(end = 16.dp, bottom = bottomPadding + 16.dp)
    ) {
        FloatingActionButton(
            onClick = { scope.launch { listState.animateScrollToItem(0) } },
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        ) {
            Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Scroll to top")
        }
    }
}
