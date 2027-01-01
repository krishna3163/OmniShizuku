package moe.shizuku.manager.settings

import android.app.NotificationManager
import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Assignment
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import moe.shizuku.manager.R
import moe.shizuku.manager.receiver.ShizukuReceiverStarter
import moe.shizuku.manager.ui.compose.ShizukuExpressiveTheme
import moe.shizuku.manager.utils.AppLocale
import moe.shizuku.manager.utils.CustomTabsHelper
import moe.shizuku.manager.utils.DiagnosticBundleExporter
import moe.shizuku.manager.utils.launchBugReportByGmail
import moe.shizuku.manager.utils.launchBugReportByTelegram
import moe.shizuku.manager.utils.shareAppLog
import moe.shizuku.manager.ui.components.actions.OmniOutlinedButton
import moe.shizuku.manager.ui.components.actions.OmniPrimaryButton
import moe.shizuku.manager.ui.components.actions.OmniTextButton

class BugReportDialogActivity : AppCompatActivity() {

    /** The dialog is shown from the settings screen, so it has to speak the same language. */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ShizukuExpressiveTheme {
                BugReportDialogScreen(
                    onCancel = {
                        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                        nm.cancel(ShizukuReceiverStarter.NOTIFICATION_ID)
                        finish()
                    },
                    onDismiss = {
                        finish()
                    }
                )
            }
        }
    }
}

private const val LATEST_RELEASE_URL = "https://github.com/krishna3163/OmniShizuku/releases/latest"
private const val WIKI_URL = "https://github.com/thedjchi/Shizuku/wiki#troubleshooting"
private const val ISSUES_URL = "https://github.com/krishna3163/OmniShizuku/issues"
private const val ISSUES_NEW_URL = "https://github.com/krishna3163/OmniShizuku/issues/new/choose"
private const val DEFAULT_DETAILS = "Bug report sent from OmniShizuku BugReportDialog"

@Composable
private fun BugReportDialogScreen(
    onCancel: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var detailsInput by remember { mutableStateOf("") }
    var isSharingLog by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .widthIn(max = 460.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_report_bug),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )

                // Card 1: Pre-check
                BugReportSectionCard(
                    icon = Icons.Rounded.CheckCircle,
                    title = "Pre-check"
                ) {
                    val latestLinkText = buildAnnotatedString {
                        append("• Check that you are using the ")
                        withLink(
                            LinkAnnotation.Clickable(
                                tag = "latest_version",
                                styles = TextLinkStyles(
                                    style = SpanStyle(
                                        color = MaterialTheme.colorScheme.primary,
                                        textDecoration = TextDecoration.Underline
                                    )
                                ),
                                linkInteractionListener = {
                                    CustomTabsHelper.launchUrlOrCopy(context, LATEST_RELEASE_URL)
                                }
                            )
                        ) {
                            append("[latest version]")
                        }
                    }
                    Text(
                        text = latestLinkText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    val wikiLinkText = buildAnnotatedString {
                        append("• Read the ")
                        withLink(
                            LinkAnnotation.Clickable(
                                tag = "wiki",
                                styles = TextLinkStyles(
                                    style = SpanStyle(
                                        color = MaterialTheme.colorScheme.primary,
                                        textDecoration = TextDecoration.Underline
                                    )
                                ),
                                linkInteractionListener = {
                                    CustomTabsHelper.launchUrlOrCopy(context, WIKI_URL)
                                }
                            )
                        ) {
                            append("[wiki]")
                        }
                        append(" for steps")
                    }
                    Text(
                        text = wikiLinkText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Card 2: Search and Verify
                BugReportSectionCard(
                    icon = Icons.Rounded.Search,
                    title = "Search and Verify"
                ) {
                    val issuesLinkText = buildAnnotatedString {
                        append("• ")
                        withLink(
                            LinkAnnotation.Clickable(
                                tag = "existing_issues",
                                styles = TextLinkStyles(
                                    style = SpanStyle(
                                        color = MaterialTheme.colorScheme.primary,
                                        textDecoration = TextDecoration.Underline
                                    )
                                ),
                                linkInteractionListener = {
                                    CustomTabsHelper.launchUrlOrCopy(context, ISSUES_URL)
                                }
                            )
                        ) {
                            append("[Search existing issues]")
                        }
                        append(" for this bug")
                    }
                    Text(
                        text = issuesLinkText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Card 3: Submit a New Bug Report
                BugReportSectionCard(
                    icon = Icons.Outlined.Assignment,
                    title = "Submit a New Bug Report"
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val bullets = listOf(
                            "• Submit details:",
                            "• GitHub",
                            "• Gmail",
                            "• Telegram"
                        )
                        bullets.forEach { line ->
                            Text(
                                text = line,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = detailsInput,
                            onValueChange = { detailsInput = it },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            placeholder = {
                                Text(
                                    text = "Details (optional)",
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                focusedBorderColor = MaterialTheme.colorScheme.primary
                            )
                        )

                        OutlinedButton(
                            onClick = {
                                if (!isSharingLog) {
                                    isSharingLog = true
                                    scope.launch {
                                        val ok = shareAppLog(context)
                                        isSharingLog = false
                                        if (!ok) {
                                            Toast.makeText(
                                                context,
                                                R.string.log_share_failed,
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                }
                            },
                            enabled = !isSharingLog,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text(
                                text = "Share/Attach Log",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                // Action pill buttons: GitHub (green), Gmail (red), Telegram (blue)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val reportDetails = detailsInput.trim().ifEmpty { DEFAULT_DETAILS }

                    Button(
                        onClick = {
                            CustomTabsHelper.launchUrlOrCopy(context, ISSUES_NEW_URL)
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF2E7D32),
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = GitHubIcon,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "GitHub",
                            fontSize = 13.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Button(
                        onClick = {
                            launchBugReportByGmail(
                                context = context,
                                details = reportDetails
                            )
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFB73A2B),
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Mail,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Gmail",
                            fontSize = 13.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Button(
                        onClick = {
                            launchBugReportByTelegram(
                                context = context,
                                details = reportDetails
                            )
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF1F78B4),
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Telegram",
                            fontSize = 13.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                var isExportingBundle by remember { mutableStateOf(false) }

                Spacer(modifier = Modifier.height(10.dp))

                OmniOutlinedButton(
                    onClick = {
                        if (!isExportingBundle) {
                            isExportingBundle = true
                            scope.launch {
                                val res = DiagnosticBundleExporter.exportAndShare(
                                    context,
                                    detailsInput.trim().ifEmpty { DEFAULT_DETAILS }
                                )
                                isExportingBundle = false
                                res.onFailure { err ->
                                    Toast.makeText(
                                        context,
                                        "Export failed: ${err.message ?: "unknown error"}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isExportingBundle
                ) {
                    Text(
                        text = if (isExportingBundle) "Building Diagnostic ZIP..." else "Export Diagnostic Bundle (.zip)"
                    )
                }

                // Bottom Cancel button
                OmniTextButton(
                    onClick = onCancel,
                    modifier = Modifier.align(Alignment.Start)
                ) {
                    Text(
                        text = stringResource(android.R.string.cancel),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun BugReportSectionCard(
    icon: ImageVector,
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            content()
        }
    }
}

private val GitHubIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "GitHub",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            fill = SolidColor(Color.White),
            pathFillType = PathFillType.EvenOdd
        ) {
            moveTo(12f, 2f)
            curveTo(6.475f, 2f, 2f, 6.475f, 2f, 12f)
            curveTo(2f, 16.425f, 4.8625f, 20.1625f, 8.8375f, 21.4875f)
            curveTo(9.3375f, 21.575f, 9.525f, 21.275f, 9.525f, 21.0125f)
            curveTo(9.525f, 20.775f, 9.5125f, 19.9875f, 9.5125f, 19.15f)
            curveTo(7f, 19.6125f, 6.35f, 18.5375f, 6.15f, 17.975f)
            curveTo(6.0375f, 17.6875f, 5.55f, 16.8f, 5.125f, 16.5625f)
            curveTo(4.775f, 16.375f, 4.275f, 15.9125f, 5.1125f, 15.9f)
            curveTo(5.9f, 15.8875f, 6.4625f, 16.625f, 6.65f, 16.925f)
            curveTo(7.55f, 18.4375f, 8.9875f, 18.0125f, 9.5625f, 17.75f)
            curveTo(9.65f, 17.1f, 9.9125f, 16.6625f, 10.2f, 16.4125f)
            curveTo(7.975f, 16.1625f, 5.65f, 15.3f, 5.65f, 11.475f)
            curveTo(5.65f, 10.3875f, 6.0375f, 9.4875f, 6.675f, 8.7875f)
            curveTo(6.575f, 8.5375f, 6.225f, 7.5125f, 6.775f, 6.1375f)
            curveTo(6.775f, 6.1375f, 7.6125f, 5.875f, 9.525f, 7.1625f)
            curveTo(10.325f, 6.9375f, 11.175f, 6.825f, 12.025f, 6.825f)
            curveTo(12.875f, 6.825f, 13.725f, 6.9375f, 14.525f, 7.1625f)
            curveTo(16.4375f, 5.8625f, 17.275f, 6.1375f, 17.275f, 6.1375f)
            curveTo(17.825f, 7.5125f, 17.475f, 8.5375f, 17.375f, 8.7875f)
            curveTo(18.0125f, 9.4875f, 18.4f, 10.375f, 18.4f, 11.475f)
            curveTo(18.4f, 15.3125f, 16.0625f, 16.1625f, 13.8375f, 16.4125f)
            curveTo(14.2f, 16.725f, 14.5125f, 17.325f, 14.5125f, 18.2625f)
            curveTo(14.5125f, 19.6f, 14.5f, 20.675f, 14.5f, 21.0125f)
            curveTo(14.5f, 21.275f, 14.6875f, 21.5875f, 15.1875f, 21.4875f)
            curveTo(19.1375f, 20.1625f, 22f, 16.4125f, 22f, 12f)
            curveTo(22f, 6.475f, 17.525f, 2f, 12f, 2f)
            close()
        }
    }.build()
}
