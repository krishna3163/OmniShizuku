package moe.shizuku.manager.pip

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.constraintlayout.widget.ConstraintLayout
import com.google.android.material.card.MaterialCardView
import moe.shizuku.manager.R
import moe.shizuku.manager.utils.newShellProcess
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

private object PipShellRunner {
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "pip-shell-runner").apply { isDaemon = true }
    }
    private val cleanupExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "pip-shell-cleanup").apply { isDaemon = true }
    }
    private val errExecutor = Executors.newCachedThreadPool { runnable ->
        Thread(runnable, "pip-shell-stderr").apply { isDaemon = true }
    }

    interface CommandResultListener {
        fun onCommandResult(output: String, done: Boolean) {}
        fun onCommandError(error: String) {}
    }

    fun command(
        command: String,
        listener: CommandResultListener,
        priorityCleanup: Boolean = false
    ) {
        val targetExecutor = if (priorityCleanup) cleanupExecutor else executor
        targetExecutor.execute {
            var process: Process? = null
            try {
                process = newShellProcess(command)
                if (process == null) {
                    listener.onCommandError("Shizuku binder is null")
                    return@execute
                }
                val currentProcess = process
                val errFuture = errExecutor.submit<String> {
                    BufferedReader(InputStreamReader(currentProcess.errorStream)).use { err ->
                        buildString {
                            var line: String?
                            while (err.readLine().also { line = it } != null) {
                                append(line).append('\n')
                            }
                        }
                    }
                }
                val output = BufferedReader(InputStreamReader(currentProcess.inputStream)).use { reader ->
                    buildString {
                        var line: String?
                        while (reader.readLine().also { line = it } != null) {
                            append(line).append('\n')
                        }
                    }
                }
                val errordata = errFuture.get(15L, TimeUnit.SECONDS)
                if (!currentProcess.waitFor(15L, TimeUnit.SECONDS)) {
                    currentProcess.destroyForcibly()
                    listener.onCommandError("Command timed out")
                    return@execute
                }
                if (currentProcess.exitValue() != 0 && errordata.isNotBlank()) {
                    listener.onCommandError(errordata)
                } else {
                    listener.onCommandResult(output, true)
                }
            } catch (e: Exception) {
                listener.onCommandError(e.message ?: "No Shizuku")
            } finally {
                runCatching { process?.destroy() }
            }
        }
    }
}

class PipStarterActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        intent.getStringExtra("package").let { pkg ->
            if (pkg == null) {
                showing = true
                setContentView(R.layout.activity_pip_starter)
                val controls = listOf<MaterialCardView>(
                    findViewById(R.id.skipPrev),
                    findViewById(R.id.rewind),
                    findViewById(R.id.playPause),
                    findViewById(R.id.forward),
                    findViewById(R.id.skipNext)
                )
                val keys = listOf(
                    arrayOf(KeyEvent.KEYCODE_MEDIA_PREVIOUS),
                    arrayOf(KeyEvent.KEYCODE_MEDIA_REWIND, KeyEvent.KEYCODE_DPAD_LEFT),
                    arrayOf(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE),
                    arrayOf(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, KeyEvent.KEYCODE_DPAD_RIGHT),
                    arrayOf(KeyEvent.KEYCODE_MEDIA_NEXT)
                )
                getExternalDisplayId { display ->
                    Handler(mainLooper).post {
                        controls.forEachIndexed { index, materialCardView ->
                            materialCardView.setOnClickListener {
                                keys[index].forEach { key ->
                                    PipShellRunner.command(
                                        "input -d $display keyevent $key",
                                        object : PipShellRunner.CommandResultListener {
                                            override fun onCommandError(error: String) {
                                                Log.w("PipStarterActivity", error)
                                            }
                                        }
                                    )
                                    interacted()
                                }
                            }
                        }
                    }
                }
                val extraBtns = listOf<MaterialCardView>(
                    findViewById(R.id.adSkipButton),
                    findViewById(R.id.fullScreenButton)
                )
                extraBtns[0].setOnClickListener {
                    interacted()
                    val metrics = getWindowParams()
                    getExternalDisplayId {
                        PipShellRunner.command(
                            "input -d $it tap ${(metrics.first * 0.95).toInt()} ${(metrics.second * 0.86).toInt()}",
                            object : PipShellRunner.CommandResultListener {
                                override fun onCommandError(error: String) {
                                    Log.w("PipStarterActivity", error)
                                }
                            }
                        )
                    }
                }
                extraBtns[1].setOnClickListener {
                    disablePip()
                    interacted()
                }
                findViewById<ConstraintLayout>(R.id.main).setOnClickListener { finish() }
                setupAutoHide()
            } else {
                try {
                    startActivity(packageManager.getLaunchIntentForPackage(pkg))
                    playVideo()
                } catch (e: Exception) {
                    Log.w("PipStarterActivity", "Failed to launch PiP package", e)
                }
                finish()
            }
        }
    }

    private val autoHideHandler = Handler(Looper.getMainLooper())
    private val autoHideRunnable = object : Runnable {
        override fun run() {
            if (isFinishing || isDestroyed) return
            if (lastInteractionAt >= 0 && lastInteractionAt + hideTimerInterval < System.currentTimeMillis()) {
                finish()
            } else {
                autoHideHandler.postDelayed(this, hideTimerInterval)
            }
        }
    }

    private fun setupAutoHide() {
        autoHideHandler.removeCallbacks(autoHideRunnable)
        autoHideHandler.postDelayed(autoHideRunnable, hideTimerInterval)
    }

    override fun onDestroy() {
        autoHideHandler.removeCallbacks(autoHideRunnable)
        showing = false
        super.onDestroy()
    }

    companion object {
        private val mainHandler = Handler(Looper.getMainLooper())
        var showing = false
        private const val hideTimerInterval = 3000L
        var lastInteractionAt = 0L
        var interacted = { lastInteractionAt = System.currentTimeMillis() }

        fun Context.getWindowParams(): Pair<Int, Int> {
            val metrics = resources.displayMetrics
            return Pair(
                metrics.widthPixels,
                ((metrics.widthPixels / (metrics.heightPixels.toFloat() / metrics.widthPixels)) + 100).toInt()
            )
        }

        fun getExternalDisplayId(callback: (Int) -> Unit) {
            PipShellRunner.command(
                "dumpsys display | grep 'Display [0-9][0-9]*'",
                object : PipShellRunner.CommandResultListener {
                    override fun onCommandResult(output: String, done: Boolean) {
                        if (done) {
                            callback(
                                Regex("""Display\s+(\d+)""").findAll(output)
                                    .mapNotNull { it.groupValues[1].toIntOrNull() }
                                    .filter { it != 0 }
                                    .maxOrNull() ?: 0
                            )
                        }
                    }

                    override fun onCommandError(error: String) {
                        disablePip()
                    }
                }
            )
        }

        fun Context.handlePip(delayMs: Long = 300L) {
            PipShellRunner.command(
                "settings get global overlay_display_devices",
                object : PipShellRunner.CommandResultListener {
                    override fun onCommandResult(output: String, done: Boolean) {
                        if (done) {
                            if (output.trim().contains("null", true) || output.isBlank()) {
                                enablePip(delayMs)
                            } else {
                                PipShellRunner.command(
                                    "am start -n $packageName/${PipStarterActivity::class.java.canonicalName} --display 0",
                                    object : PipShellRunner.CommandResultListener {
                                        override fun onCommandError(error: String) {
                                            disablePip()
                                        }
                                    }
                                )
                            }
                        }
                    }

                    override fun onCommandError(error: String) {
                        mainHandler.post {
                            Toast.makeText(
                                this@handlePip,
                                "Start Shizuku first to toggle UniversalPip",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            )
        }

        fun Context.enablePip(delayMs: Long = 1500L) {
            mainHandler.postDelayed({
                PipShellRunner.command(
                    "dumpsys window displays | grep -E 'mCurrentFocus'",
                    object : PipShellRunner.CommandResultListener {
                        override fun onCommandResult(output: String, done: Boolean) {
                            if (done) {
                                val pkg = Regex("""u\d+\s+([A-Za-z0-9_.]+)/""")
                                    .find(output)
                                    ?.groupValues
                                    ?.getOrNull(1)
                                if (pkg == null || pkg == packageName) {
                                    mainHandler.post {
                                        Toast.makeText(
                                            this@enablePip,
                                            "Open another app first (or use the PiP notification) to launch it in PiP",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                    return
                                }
                                val metrics = getWindowParams()
                                PipShellRunner.command(
                                    "settings put global overlay_display_devices ${metrics.first}x${metrics.second}/240",
                                    object : PipShellRunner.CommandResultListener {
                                        override fun onCommandResult(output: String, done: Boolean) {
                                            if (done) {
                                                mainHandler.postDelayed({
                                                    getExternalDisplayId { newDisplayId ->
                                                        val cmd = "am start -n $packageName/${PipStarterActivity::class.java.canonicalName} --es package $pkg --display $newDisplayId"
                                                        PipShellRunner.command(cmd, object : PipShellRunner.CommandResultListener {
                                                            override fun onCommandError(error: String) {
                                                                disablePip()
                                                            }
                                                        })
                                                    }
                                                }, 500L)
                                            }
                                        }

                                        override fun onCommandError(error: String) {
                                            disablePip()
                                        }
                                    }
                                )
                            }
                        }
                    }
                )
            }, delayMs)
        }

        fun disablePip() {
            PipShellRunner.command(
                "settings put global overlay_display_devices null",
                object : PipShellRunner.CommandResultListener {
                    override fun onCommandResult(output: String, done: Boolean) {
                        playVideo()
                    }
                },
                priorityCleanup = true
            )
        }

        fun playVideo() {
            mainHandler.postDelayed({
                PipShellRunner.command(
                    "input keyevent ${KeyEvent.KEYCODE_MEDIA_PLAY}",
                    object : PipShellRunner.CommandResultListener {}
                )
            }, 1500L)
        }
    }
}
