package com.droid.dolphy

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity

/**
 * Small dialog shown when the USB IR dongle needs attention: denied USB
 * permission, a failed open/handshake, or an unsupported adapter.
 */
class UsbIrDialogActivity : ComponentActivity() {

    companion object {
        private const val EXTRA_KIND = "kind"
        private const val EXTRA_VENDOR = "vendor_id"
        private const val EXTRA_PRODUCT = "product_id"
        private const val EXTRA_DETAIL = "detail"

        private const val KIND_DENIED = "denied"
        private const val KIND_FAILED = "failed"
        private const val KIND_UNSUPPORTED = "unsupported"

        fun intentFor(context: Context, problem: UsbIrProblem): Intent {
            val kind: String
            val detail: String
            when (problem) {
                is UsbIrProblem.PermissionDenied -> {
                    kind = KIND_DENIED
                    detail = ""
                }
                is UsbIrProblem.InitFailed -> {
                    kind = KIND_FAILED
                    detail = problem.detail
                }
                is UsbIrProblem.Unsupported -> {
                    kind = KIND_UNSUPPORTED
                    detail = problem.label
                }
            }
            return Intent(context, UsbIrDialogActivity::class.java)
                .putExtra(EXTRA_KIND, kind)
                .putExtra(EXTRA_VENDOR, problem.vendorId)
                .putExtra(EXTRA_PRODUCT, problem.productId)
                .putExtra(EXTRA_DETAIL, detail)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val kind = intent.getStringExtra(EXTRA_KIND) ?: KIND_FAILED
        val vendorId = intent.getIntExtra(EXTRA_VENDOR, 0)
        val productId = intent.getIntExtra(EXTRA_PRODUCT, 0)
        val detail = intent.getStringExtra(EXTRA_DETAIL) ?: ""
        val idText = "0x%04X:0x%04X".format(vendorId, productId)

        val title: String
        val message: String
        val canRetry: Boolean
        when (kind) {
            KIND_DENIED -> {
                title = getString(R.string.usb_ir_permission_denied_title)
                message = getString(R.string.usb_ir_permission_denied_desc, idText)
                canRetry = true
            }
            KIND_UNSUPPORTED -> {
                title = getString(R.string.usb_ir_unsupported_title)
                message = getString(R.string.usb_ir_unsupported_desc, detail, idText)
                canRetry = false
            }
            else -> {
                title = getString(R.string.usb_ir_failed_title)
                message = getString(R.string.usb_ir_failed_desc, idText, detail)
                canRetry = true
            }
        }

        val builder = AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setNegativeButton(android.R.string.ok) { _, _ -> finish() }
            .setOnCancelListener { finish() }
        if (canRetry) {
            builder.setPositiveButton(R.string.usb_ir_retry) { _, _ ->
                UsbIrManager.retryConnection()
                finish()
            }
        }
        val dialog = builder.create()
        dialog.setOnDismissListener {
            UsbIrManager.dismissProblem()
            if (!isFinishing) finish()
        }
        dialog.show()
    }
}
