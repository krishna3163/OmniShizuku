package moe.shizuku.manager.labs.freezer

import android.os.Build
import android.os.IBinder
import android.os.PersistableBundle
import android.os.ServiceManager
import rikka.shizuku.ShizukuBinderWrapper

/**
 * Suspends packages through IPackageManager (via Shizuku) so the system "App isn't available"
 * dialog carries an "Unfreeze" button. `pm suspend` cannot attach a button; with this call the
 * button unsuspends the app straight from the dialog (SuspendDialogInfo.BUTTON_ACTION_UNSUSPEND).
 *
 * Needs Android 12+ and a running Shizuku. Callers must fall back to `pm suspend` when this
 * returns false, because hidden-API signatures differ between Android versions.
 */
internal object SuspendDialogApi {

    private const val SHELL_PACKAGE = "com.android.shell"

    /** SuspendDialogInfo.BUTTON_ACTION_UNSUSPEND */
    private const val BUTTON_ACTION_UNSUSPEND = 1

    fun suspendWithUnfreezeButton(packageName: String, unfreezeLabel: String, message: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        return runCatching {
            val info = buildDialogInfo(packageName, unfreezeLabel, message)
            val failed = invoke(arrayOf(packageName), true, info)
            failed.isNullOrEmpty()
        }.getOrDefault(false)
    }

    /**
     * SuspendDialogInfo is a system API, absent from the public SDK, so it is built by reflection.
     * Any failure here makes the caller fall back to `pm suspend`.
     */
    private fun buildDialogInfo(title: String, buttonLabel: String, message: String): Any {
        val builderClass = Class.forName("android.content.pm.SuspendDialogInfo\$Builder")
        val builder = builderClass.getDeclaredConstructor().newInstance()
        builderClass.getMethod("setTitle", String::class.java).invoke(builder, title)
        builderClass.getMethod("setMessage", String::class.java).invoke(builder, message)
        builderClass.getMethod("setNeutralButtonText", String::class.java).invoke(builder, buttonLabel)
        builderClass.getMethod("setNeutralButtonAction", Int::class.javaPrimitiveType)
            .invoke(builder, BUTTON_ACTION_UNSUSPEND)
        return builderClass.getMethod("build").invoke(builder) ?: error("SuspendDialogInfo.Builder.build() returned null")
    }

    /** Returns the packages that could not be (un)suspended, or null if the call returned nothing. */
    private fun invoke(packages: Array<String>, suspended: Boolean, info: Any?): Array<String>? {
        val stub = Class.forName("android.content.pm.IPackageManager\$Stub")
        val binder: IBinder = ShizukuBinderWrapper(ServiceManager.getService("package"))
        val pm = stub.getDeclaredMethod("asInterface", IBinder::class.java).invoke(null, binder) ?: error("IPackageManager.Stub.asInterface() returned null")
        val method = pm.javaClass.methods
            .filter { it.name == "setPackagesSuspendedAsUser" }
            .maxByOrNull { it.parameterTypes.size }
            ?: error("setPackagesSuspendedAsUser not found")
        val types = method.parameterTypes
        // Android 10-14: (String[], boolean, PersistableBundle, PersistableBundle, SuspendDialogInfo, String, int)
        // Android 15+:   (..., SuspendDialogInfo, int flags, String, int suspendingUser, int targetUser)
        val noBundle: PersistableBundle? = null
        val result: Any? = when (types.size) {
            7 -> method.invoke(pm, packages, suspended, noBundle, noBundle, info, SHELL_PACKAGE, 0)
            9 -> method.invoke(pm, packages, suspended, noBundle, noBundle, info, 0, SHELL_PACKAGE, 0, 0)
            else -> error("Unsupported setPackagesSuspendedAsUser signature (${types.size} params)")
        }
        @Suppress("UNCHECKED_CAST")
        return result as? Array<String>
    }
}
