package moe.shizuku.manager.ui.screen

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.R
import moe.shizuku.manager.authorization.AuthorizationManager
import moe.shizuku.manager.utils.PackageNameValidator

private sealed interface GrantOutcome {
    data object Granted : GrantOutcome
    data object AlreadyGranted : GrantOutcome
    data object NotInstalled : GrantOutcome
    data object NoUid : GrantOutcome
    data object PermissionDenied : GrantOutcome
    data class Failed(val cause: Throwable) : GrantOutcome
}

@Composable
fun AddAuthorizedAppDialog(
    onDismiss: () -> Unit,
    onGranted: (packageName: String) -> Unit,
    onPermissionLimited: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var input by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val packageName = input.trim()
    val valid = PackageNameValidator.isValid(packageName)

    val hintMsg = stringResource(R.string.app_management_package_name_hint)
    val invalidMsg = stringResource(R.string.app_management_invalid_package_name)
    val notInstalledMsg = stringResource(R.string.app_management_package_not_installed, packageName)
    val alreadyMsg = stringResource(R.string.app_management_package_already_granted, packageName)
    val failedMsg = stringResource(R.string.app_management_grant_failed, packageName)
    val limitedMsg = stringResource(R.string.app_management_permission_limited)
    val grantedMsg = stringResource(R.string.app_management_granted_one, packageName)

    val showToast: (String) -> Unit = {
        Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
    }

    fun submit() {
        if (busy || !valid) return
        busy = true
        error = null
        scope.launch {
            val outcome = withContext(Dispatchers.IO) { grantByPackageName(context, packageName) }
            busy = false
            when (outcome) {
                GrantOutcome.Granted -> {
                    showToast(grantedMsg)
                    onGranted(packageName)
                    onDismiss()
                }
                GrantOutcome.AlreadyGranted -> {
                    showToast(alreadyMsg)
                    onGranted(packageName)
                    onDismiss()
                }
                else -> {
                    val message = when (outcome) {
                        GrantOutcome.NotInstalled -> notInstalledMsg
                        GrantOutcome.PermissionDenied -> limitedMsg
                        else -> failedMsg
                    }
                    error = message
                    showToast(message)
                    if (outcome == GrantOutcome.PermissionDenied) onPermissionLimited()
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.app_management_add_authorized_app)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = input,
                    onValueChange = {
                        input = it
                        error = null
                    },
                    singleLine = true,
                    enabled = !busy,
                    isError = error != null,
                    label = { Text(stringResource(R.string.app_management_package_name)) },
                    placeholder = { Text("com.example.app") },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Ascii,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    supportingText = {
                        val hint = error
                            ?: if (packageName.isNotEmpty() && !valid) invalidMsg else hintMsg
                        Text(
                            text = hint,
                            color = if (error != null) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { submit() }, enabled = valid && !busy) {
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Text(stringResource(R.string.app_management_action_grant))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}

private fun grantByPackageName(context: Context, packageName: String): GrantOutcome =
    try {
        val info = context.packageManager.packageInfoOrNull(packageName)
            ?: return GrantOutcome.NotInstalled
        val uid = info.applicationInfo?.uid ?: return GrantOutcome.NoUid
        if (AuthorizationManager.granted(packageName, uid)) {
            GrantOutcome.AlreadyGranted
        } else {
            AuthorizationManager.grant(packageName, uid)
            GrantOutcome.Granted
        }
    } catch (_: SecurityException) {
        GrantOutcome.PermissionDenied
    } catch (t: Throwable) {
        GrantOutcome.Failed(t)
    }

@Suppress("DEPRECATION")
private fun PackageManager.packageInfoOrNull(packageName: String): PackageInfo? =
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0L))
        } else {
            getPackageInfo(packageName, 0)
        }
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }
