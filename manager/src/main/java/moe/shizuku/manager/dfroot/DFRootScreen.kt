package moe.shizuku.manager.dfroot

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.*
import moe.shizuku.manager.ui.theme.LocalAmoledTheme
import moe.shizuku.manager.ui.theme.OmniTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DFRootScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    val isSamsung = remember {
        val m = Build.MANUFACTURER.lowercase(Locale.ROOT)
        val b = Build.BRAND.lowercase(Locale.ROOT)
        m.contains("samsung") || b.contains("samsung")
    }

    var suManagers by remember { mutableStateOf<List<SuManagerEntry>>(emptyList()) }
    var selectedSuManager by remember { mutableStateOf<String?>(null) }
    var expanded by remember { mutableStateOf(false) }
    var isRunning by remember { mutableStateOf(false) }
    var output by remember { mutableStateOf("") }
    var isAlreadyHooked by remember { mutableStateOf(false) }

    val prefs = remember { context.createDeviceProtectedStorageContext().getSharedPreferences("dfroot", Context.MODE_PRIVATE) }

    val openUrl = { url: String ->
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "Could not open browser: $e", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            val hooked = File("/dev/df").exists()
            val pm = context.packageManager
            val entries = mutableListOf<SuManagerEntry>()
            for (ai in pm.getInstalledApplications(0)) {
                if ((ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0) continue
                if (!hasKsud(ai)) continue
                entries.add(SuManagerEntry(ai.packageName, pm.getApplicationLabel(ai).toString(), pm.getApplicationIcon(ai)))
            }
            entries.sortBy { it.label.lowercase() }
            withContext(Dispatchers.Main) {
                isAlreadyHooked = hooked
                suManagers = entries
                val saved = prefs.getString("su_manager", null)
                selectedSuManager = saved
                if (saved != null && entries.none { it.packageName == saved }) {
                    prefs.edit().remove("su_manager").apply()
                    selectedSuManager = null
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Column { Text("DFRoot"); Text("Diagnostics and supported integration only. Requires explicit user action and compatibility checks.", style = OmniTokens.bodySmall(), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) } },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Navigate up")
                    }
                },
                windowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scrollState)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(cardBorderModifier()),
                shape = OmniTokens.shapeMedium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("About", style = OmniTokens.labelLarge(), fontWeight = FontWeight.SemiBold)
                    Text(
                        "DFRoot exploits CVE-2026-43284 (DirtyFrag) — a kernel page cache write primitive — to load a custom kernel module without requiring an unlocked bootloader. It is intentionally designed to be SU Manager agnostic and works with any KernelSU-compatible SU manager.",
                        style = OmniTokens.bodyMedium()
                    )
                    Text(
                        "This is GPL-2.0 licensed software. Source code and attribution preserved.",
                        style = OmniTokens.captionStyle(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Device-tailored SU Manager Download card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(cardBorderModifier()),
                shape = OmniTokens.shapeMedium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Security,
                            contentDescription = "SU Manager security",
                            tint = OmniTokens.brandPrimary()
                        )
                        Text(
                            "Install a SU Manager",
                            style = OmniTokens.labelLarge(),
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Text(
                        if (isSamsung) {
                            "To obtain root access on a Samsung device, install the KernelSU manager below:"
                        } else {
                            "To obtain root access, install one of these KernelSU-compatible SU managers:"
                        },
                        style = OmniTokens.bodyMedium(),
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Surface(
                        shape = OmniTokens.shapeMedium,
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isSamsung) {
                                "Detected Device: Samsung (${Build.MODEL})"
                            } else {
                                "Detected Device: ${Build.MANUFACTURER.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }} (${Build.MODEL})"
                            },
                            style = OmniTokens.labelMedium(),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }

                    if (isSamsung) {
                        SuManagerDownloadItem(
                            name = "diabl0w's KernelSU",
                            description = "KernelSU build tailored specifically for Samsung kernels & Knox",
                            url = "https://github.com/diabl0w/KernelSU/releases/latest",
                            onDownload = { openUrl("https://github.com/diabl0w/KernelSU/releases/latest") }
                        )
                    } else {
                        SuManagerDownloadItem(
                            name = "KernelSU",
                            description = "Official KernelSU manager app by tiann",
                            url = "https://github.com/tiann/KernelSU/releases/latest",
                            onDownload = { openUrl("https://github.com/tiann/KernelSU/releases/latest") }
                        )
                        SuManagerDownloadItem(
                            name = "KernelSU-Next",
                            description = "Next-generation KernelSU manager with extended features",
                            url = "https://github.com/KernelSU-Next/KernelSU-Next/releases/latest",
                            onDownload = { openUrl("https://github.com/KernelSU-Next/KernelSU-Next/releases/latest") }
                        )
                        SuManagerDownloadItem(
                            name = "KowSU",
                            description = "KernelSU fork by KOWX712 with custom patchset",
                            url = "https://github.com/KOWX712/KernelSU/releases/latest",
                            onDownload = { openUrl("https://github.com/KOWX712/KernelSU/releases/latest") }
                        )
                    }
                }
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(cardBorderModifier()),
                shape = OmniTokens.shapeMedium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("SU Manager Selection", style = OmniTokens.labelLarge(), fontWeight = FontWeight.SemiBold)
                    ExposedDropdownMenuBox(
                        expanded = expanded,
                        onExpandedChange = { expanded = !expanded }
                    ) {
                        OutlinedTextField(
                            value = suManagers.find { it.packageName == selectedSuManager }?.label ?: "Select a SU Manager",
                            onValueChange = {},
                            readOnly = true,
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                            modifier = Modifier
                                .menuAnchor()
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false }
                        ) {
                            suManagers.forEach { manager ->
                                DropdownMenuItem(
                                    text = { Text(manager.label) },
                                    onClick = {
                                        selectedSuManager = manager.packageName
                                        prefs.edit().putString("su_manager", manager.packageName).apply()
                                        expanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(cardBorderModifier()),
                shape = OmniTokens.shapeMedium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Status", style = OmniTokens.labelLarge(), fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (isAlreadyHooked) Icons.Outlined.CheckCircle else Icons.Outlined.Warning,
                            contentDescription = if (isAlreadyHooked) "Already hooked" else "Not hooked",
                            tint = if (isAlreadyHooked) OmniTokens.brandPrimary() else MaterialTheme.colorScheme.error
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(if (isAlreadyHooked) "Already hooked (/dev/df exists)" else "Not hooked", style = OmniTokens.bodyMedium())
                    }
                    Button(
                        onClick = {
                            val manager = selectedSuManager
                            if (manager == null || isRunning || isAlreadyHooked) return@Button
                            isRunning = true
                            output = ""
                            scope.launch(Dispatchers.IO) {
                                var resultCode = -1
                                try {
                                    resultCode = DFRootExploit.run(context, object : DFRootExploit.Reporter {
                                        override fun report(msg: String) {
                                            scope.launch(Dispatchers.Main) {
                                                output += msg
                                            }
                                        }
                                    }, manager)
                                } catch (e: Exception) {
                                    scope.launch(Dispatchers.Main) {
                                        output += "\nException: $e\n"
                                    }
                                    resultCode = -1
                                }
                                withContext(Dispatchers.Main) {
                                    isRunning = false
                                    val msg = when (resultCode) {
                                        0 -> "SUCCESS"
                                        1 -> "Error - ksud nonzero exit"
                                        2 -> "Error - check logcat & dmesg"
                                        else -> "Error - failed to patch files"
                                    }
                                    Toast.makeText(context, "DFRoot: $msg", Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        enabled = selectedSuManager != null && !isRunning && !isAlreadyHooked,
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        if (isRunning) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(if (isRunning) "Running..." else "Run Exploit", style = OmniTokens.labelLarge())
                    }
                }
            }

            if (output.isNotEmpty()) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(cardBorderModifier()),
                    shape = OmniTokens.shapeMedium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Log", style = OmniTokens.labelLarge(), fontWeight = FontWeight.SemiBold)
                        Text(
                            output,
                            style = OmniTokens.terminalTypography(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(cardBorderModifier()),
                shape = OmniTokens.shapeMedium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Notes", style = OmniTokens.labelLarge(), fontWeight = FontWeight.SemiBold)
                    Text(
                        "• Requires a vulnerable kernel (DirtyFrag CVE-2026-43284)\n• Works with KernelSU, KernelSU-Next, and compatible SU managers\n• libksud.so must be present in selected manager\n• Developer Options 'Log buffer size' must not be set to Off\n• This feature is optional and does not affect other OmniShizuku functionality",
                        style = OmniTokens.bodySmall(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun cardBorderModifier() = Modifier.then(
    if (LocalAmoledTheme.current) {
        Modifier.border(
            width = OmniTokens.hairlineWidth,
            color = OmniTokens.hairlineColor(),
            shape = OmniTokens.shapeMedium
        )
    } else {
        Modifier
    }
)

data class SuManagerEntry(
    val packageName: String,
    val label: String,
    val icon: android.graphics.drawable.Drawable?
)

private fun hasKsud(app: ApplicationInfo): Boolean {
    return app.nativeLibraryDir != null && File(app.nativeLibraryDir, "libksud.so").exists()
}

@Composable
private fun SuManagerDownloadItem(
    name: String,
    description: String,
    url: String,
    onDownload: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(cardBorderModifier()),
        shape = OmniTokens.shapeMedium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = name,
                    style = OmniTokens.labelLarge(),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = description,
                    style = OmniTokens.bodySmall(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(10.dp))
            FilledTonalButton(
                onClick = onDownload,
                shape = OmniTokens.shapeLarge,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = "Open $name release page",
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Get", fontWeight = FontWeight.SemiBold, style = OmniTokens.labelLarge())
            }
        }
    }
}
