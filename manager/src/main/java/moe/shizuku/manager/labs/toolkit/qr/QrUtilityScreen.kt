package moe.shizuku.manager.labs.toolkit.qr

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.security.SensitiveClipboard
import moe.shizuku.manager.ui.compose.GlassPillDefaults
import moe.shizuku.manager.ui.compose.GlassPillSurface
import moe.shizuku.manager.ui.compose.SlidingPillTabBar

/**
 * Clean-room Material 3 Expressive offline QR payload builder & validator.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QrUtilityScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val types = remember { QrPayloadType.entries }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val activeType = types.getOrElse(selectedTab) { QrPayloadType.WIFI }

    var ssid by rememberSaveable { mutableStateOf("") }
    var wifiPassword by rememberSaveable { mutableStateOf("") }
    var wifiSecurityName by rememberSaveable { mutableStateOf(WifiSecurityType.WPA.name) }
    var wifiHidden by rememberSaveable { mutableStateOf(false) }

    var fullName by rememberSaveable { mutableStateOf("") }
    var organization by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }

    var urlInput by rememberSaveable { mutableStateOf("https://") }
    var textInput by rememberSaveable { mutableStateOf("") }

    var copiedMessage by remember { mutableStateOf<String?>(null) }

    val wifiSecurity = remember(wifiSecurityName) {
        WifiSecurityType.entries.firstOrNull { it.name == wifiSecurityName } ?: WifiSecurityType.WPA
    }

    val payloadResult = remember(
        activeType,
        ssid,
        wifiPassword,
        wifiSecurity,
        wifiHidden,
        fullName,
        organization,
        phone,
        email,
        urlInput,
        textInput
    ) {
        when (activeType) {
            QrPayloadType.WIFI -> QrPayloadCodec.buildWifiPayload(ssid, wifiPassword, wifiSecurity, wifiHidden)
            QrPayloadType.VCARD -> QrPayloadCodec.buildVCardPayload(fullName, organization, phone, email)
            QrPayloadType.URL -> QrPayloadCodec.buildUrlPayload(urlInput)
            QrPayloadType.TEXT -> QrPayloadCodec.buildTextPayload(textInput)
        }
    }

    val generatedPayload = payloadResult.getOrNull()
    val validationError = payloadResult.exceptionOrNull()?.message

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "QR Utility Studio",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = copiedMessage ?: "Offline structured payload builder",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "tabs") {
                SlidingPillTabBar(
                    tabs = types.map { it.label },
                    selectedIndex = selectedTab,
                    onTabSelected = {
                        selectedTab = it
                        copiedMessage = null
                    },
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                )
            }

            item(key = "form") {
                GlassPillSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    containerColor = GlassPillDefaults.containerColor()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        when (activeType) {
                            QrPayloadType.WIFI -> {
                                OutlinedTextField(
                                    value = ssid,
                                    onValueChange = { ssid = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    label = { Text("Network SSID") }
                                )
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    WifiSecurityType.entries.forEach { security ->
                                        FilterChip(
                                            selected = wifiSecurity == security,
                                            onClick = { wifiSecurityName = security.name },
                                            label = { Text(security.label) }
                                        )
                                    }
                                }
                                if (wifiSecurity != WifiSecurityType.NOPASS) {
                                    OutlinedTextField(
                                        value = wifiPassword,
                                        onValueChange = { wifiPassword = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true,
                                        shape = RoundedCornerShape(16.dp),
                                        label = { Text("Password") }
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Hidden network",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Switch(
                                        checked = wifiHidden,
                                        onCheckedChange = { wifiHidden = it }
                                    )
                                }
                            }
                            QrPayloadType.VCARD -> {
                                OutlinedTextField(
                                    value = fullName,
                                    onValueChange = { fullName = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    label = { Text("Full name") }
                                )
                                OutlinedTextField(
                                    value = organization,
                                    onValueChange = { organization = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    label = { Text("Organization (optional)") }
                                )
                                OutlinedTextField(
                                    value = phone,
                                    onValueChange = { phone = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    label = { Text("Phone (optional)") }
                                )
                                OutlinedTextField(
                                    value = email,
                                    onValueChange = { email = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    label = { Text("Email (optional)") }
                                )
                            }
                            QrPayloadType.URL -> {
                                OutlinedTextField(
                                    value = urlInput,
                                    onValueChange = { urlInput = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    label = { Text("https://example.com") }
                                )
                            }
                            QrPayloadType.TEXT -> {
                                OutlinedTextField(
                                    value = textInput,
                                    onValueChange = { textInput = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    minLines = 3,
                                    maxLines = 6,
                                    shape = RoundedCornerShape(16.dp),
                                    label = { Text("Plain text (max ${QrPayloadCodec.MAX_TEXT_LENGTH} chars)") }
                                )
                            }
                        }
                    }
                }
            }

            if (validationError != null) {
                item(key = "validation_error") {
                    GlassPillSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            text = validationError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            if (generatedPayload != null) {
                item(key = "preview") {
                    GlassPillSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        containerColor = GlassPillDefaults.containerColor()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Payload Preview",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = generatedPayload,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = {
                                        val isCredential =
                                            activeType == QrPayloadType.WIFI &&
                                                wifiSecurity != WifiSecurityType.NOPASS
                                        if (isCredential) {
                                            SensitiveClipboard.put(context, "QR Payload", generatedPayload)
                                            copiedMessage = "Copied securely (auto-clear enabled)"
                                        } else {
                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            clipboard?.setPrimaryClip(ClipData.newPlainText("QR Payload", generatedPayload))
                                            copiedMessage = "Copied payload to clipboard"
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.size(8.dp))
                                    Text("Copy")
                                }
                                OutlinedButton(
                                    onClick = {
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, generatedPayload)
                                        }
                                        context.startActivity(Intent.createChooser(share, "Share QR payload"))
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Share,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.size(8.dp))
                                    Text("Share")
                                }
                            }
                        }
                    }
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
