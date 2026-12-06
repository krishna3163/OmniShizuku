package moe.shizuku.plugin.shizutools.audio.dialog

import android.app.Dialog
import android.content.Context
import android.os.Handler
import android.view.WindowManager
import android.widget.Button
import android.widget.Toast
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.textfield.TextInputEditText
import moe.shizuku.plugin.shizutools.R
import moe.shizuku.plugin.shizutools.audio.adapters.SimpleAdapter
import moe.shizuku.plugin.shizutools.audio.lib.Logger.Companion.log
import moe.shizuku.plugin.shizutools.audio.lib.Utils
import moe.shizuku.plugin.shizutools.audio.lib.Utils.Companion.loadApps

/**
 * @author legendsayantan
 */
class AppSelectionDialog(context: Context, val onSelection: (String) -> Unit) : Dialog(context) {
    init {
        setContentView(R.layout.dialog_new_slider)
        window?.setBackgroundDrawableResource(android.R.color.transparent)
        window?.setLayout(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT
        )
    }

    override fun show() {
        super.show()
        val list = findViewById<RecyclerView>(R.id.appSelection)
        val search = findViewById<TextInputEditText>(R.id.search)
        val cancelButton = findViewById<Button>(R.id.cancelButton)
        cancelButton?.setOnClickListener { dismiss() }

        val handler = Handler(context.mainLooper)
        Thread {
            loadApps(callback = { packageList ->
                val reloadApps: (String) -> Unit = { filter ->
                    val filteredMap = packageList.map { it to Utils.getAppNameFromPackage(context, it) }
                        .filter { filter.isBlank() || it.second.contains(filter, true) || it.first.contains(filter, true) }
                    val adapter = SimpleAdapter(filteredMap.map { "${it.second} (${it.first})" }) { selectionIndex ->
                        dismiss()
                        onSelection(filteredMap[selectionIndex].first)
                    }
                    Handler(context.mainLooper).post {
                        list.adapter = adapter
                        list.invalidate()
                    }
                }
                reloadApps("")
                search.doAfterTextChanged { reloadApps(it.toString()) }
            }, errorCallback = {
                handler.post {
                    Toast.makeText(context, "Error loading apps : $it", Toast.LENGTH_LONG).show()
                }
                context.log(it)
            })
        }.start()
    }
}
