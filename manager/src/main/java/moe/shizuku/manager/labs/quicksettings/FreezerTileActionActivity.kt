package moe.shizuku.manager.labs.quicksettings

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import moe.shizuku.manager.MainActivity
import moe.shizuku.manager.home.HomeActivity
import moe.shizuku.manager.labs.common.LabOperationResult
import moe.shizuku.manager.labs.freezer.FreezerRepository
import moe.shizuku.manager.security.AuthManager
import moe.shizuku.manager.security.SecuritySettings
import rikka.shizuku.Shizuku
import kotlin.coroutines.resume

/** An intent that opens OmniShizuku on one Labs screen. */
internal fun labsScreenIntent(context: Context, detail: String): Intent =
    Intent(context, MainActivity::class.java)
        .putExtra(HomeActivity.EXTRA_OPEN_DETAIL, detail)
        .setAction("moe.shizuku.manager.OPEN_$detail")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

/**
 * Runs what a freezer Quick Settings tile asks for: asks which group when needed, waits for the
 * Shizuku binder, and reports the result. A Freezer PIN, biometric or app-open lock sends the
 * user to the Freezer screen instead.
 */
class FreezerTileActionActivity : ComponentActivity() {

    private var started = false

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_STARTED, started)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Recreated while the group chooser was open: show it again, but never repeat an operation.
        if (savedInstanceState?.getBoolean(KEY_STARTED) == true) return finish()

        if (isLocked()) {
            toast("Unlock in App Freezer to continue")
            startActivity(labsScreenIntent(this, "FREEZER"))
            return finish()
        }

        val state = FreezerRepository.loadState(this)
        when (intent?.action) {
            ACTION_DEFROST_ALL -> run(state.managedFrozenPackages, freeze = false, name = "All")
            ACTION_FREEZE_GROUP, ACTION_DEFROST_GROUP -> chooseGroup(intent?.action == ACTION_FREEZE_GROUP)
            else -> finish()
        }
    }

    private fun chooseGroup(freeze: Boolean) {
        val state = FreezerRepository.loadState(this)
        val choices = state.customGroups.map { it.name to it.packages }.toMutableList()
        if (state.favorites.isNotEmpty()) choices.add("Favorites" to state.favorites)

        when (choices.size) {
            0 -> {
                toast("No groups yet. Create one in App Freezer.")
                startActivity(labsScreenIntent(this, "FREEZER"))
                finish()
            }
            1 -> run(choices[0].second, freeze, choices[0].first)
            else -> {
                val labels = choices.map { "${it.first} (${it.second.size})" }.toTypedArray()
                AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle(if (freeze) "Freeze which group?" else "Defrost which group?")
                    .setItems(labels) { _, index -> run(choices[index].second, freeze, choices[index].first) }
                    .setOnCancelListener { finish() }
                    .show()
            }
        }
    }

    private fun run(packages: Set<String>, freeze: Boolean, name: String) {
        started = true
        val app = applicationContext
        // Not tied to the activity: a long group must finish even if the user leaves.
        operationScope.launch {
            val message = if (packages.isEmpty()) {
                "$name: nothing to do"
            } else {
                awaitShizuku()
                var done = 0
                var failed = 0
                var locked = 0
                // Freezing again would overwrite the state that "Restore previous state" relies on.
                val alreadyFrozen = if (freeze) {
                    FreezerRepository.loadInstalledApps(app).filter { it.isFrozen }.map { it.packageName }.toSet()
                } else {
                    emptySet()
                }
                for (pkg in packages) {
                    if (pkg in alreadyFrozen) continue
                    if (FreezerRepository.requiresFreezerScreen(app, pkg)) {
                        locked++
                        continue
                    }
                    val result = if (freeze) {
                        FreezerRepository.freezePackage(app, pkg)
                    } else {
                        FreezerRepository.defrostPackage(app, pkg)
                    }
                    if (result is LabOperationResult.Success) done++ else failed++
                }
                buildString {
                    append(name).append(": ").append(if (freeze) "froze " else "defrosted ").append(done)
                    if (failed > 0) append(", ").append(failed).append(" failed")
                    if (locked > 0) append(", ").append(locked).append(" need confirmation in App Freezer")
                }
            }
            withContext(Dispatchers.Main) {
                Toast.makeText(app, message, Toast.LENGTH_LONG).show()
                finish()
            }
        }
    }

    /** A tile may have just started the process; give Shizuku a moment to hand over its binder. */
    private suspend fun awaitShizuku() {
        if (runCatching { Shizuku.pingBinder() }.getOrDefault(false)) return
        withTimeoutOrNull(BINDER_TIMEOUT_MS) {
            suspendCancellableCoroutine { continuation ->
                val listener = object : Shizuku.OnBinderReceivedListener {
                    override fun onBinderReceived() {
                        Shizuku.removeBinderReceivedListener(this)
                        if (continuation.isActive) continuation.resume(Unit)
                    }
                }
                continuation.invokeOnCancellation { Shizuku.removeBinderReceivedListener(listener) }
                Shizuku.addBinderReceivedListenerSticky(listener)
            }
        }
    }

    private fun isLocked(): Boolean {
        val security = runCatching { FreezerRepository.loadState(this).securityConfig }.getOrNull() ?: return true
        val appOpenLocked = SecuritySettings.isActionProtected(SecuritySettings.ProtectedAction.APP_OPEN) &&
            !AuthManager.isAppOpenSessionValid()
        return appOpenLocked || security.pinEnabled || security.biometricEnabled
    }

    private fun toast(message: String) {
        Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        const val ACTION_FREEZE_GROUP = "moe.shizuku.manager.tile.FREEZE_GROUP"
        const val ACTION_DEFROST_GROUP = "moe.shizuku.manager.tile.DEFROST_GROUP"
        const val ACTION_DEFROST_ALL = "moe.shizuku.manager.tile.DEFROST_ALL"
        private const val KEY_STARTED = "started"
        private const val BINDER_TIMEOUT_MS = 5000L
        private val operationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
