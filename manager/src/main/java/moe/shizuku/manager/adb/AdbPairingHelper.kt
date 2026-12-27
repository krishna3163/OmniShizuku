package moe.shizuku.manager.adb

import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.fragment.app.FragmentActivity
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.home.showAccessibilityDialog
import rikka.core.content.asActivity

object AdbPairingHelper {

    @RequiresApi(Build.VERSION_CODES.R)
    @JvmStatic
    fun handlePairing(context: Context) {
        // Offer both automatic code detection (Accessibility Service) and manual pairing on phones & TV.
        context.showAccessibilityDialog()
    }
}
