package moe.shizuku.manager.pip

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.util.Log
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.constraintlayout.widget.ConstraintLayout
import com.google.android.material.card.MaterialCardView
import moe.shizuku.manager.R
import moe.shizuku.manager.utils.newShellProcess
import java.io.BufferedReader
import java.io.FileInputStream
import java.io.InputStreamReader
import java.util.Timer
import kotlin.concurrent.timerTask

private object PipShellRunner {
    interface CommandResultListener {
        fun onCommandResult(output: String, done: Boolean) {}
        fun onCommandError(error: String) {}
    }

    fun command(command: String, listener: CommandResultListener) {
        Thread {
            try {
                val process = newShellProcess(command)
                if (process == null) {
                    listener.onCommandError("Shizuku binder is null")
                    return@Thread
                }
                val reader = BufferedReader(InputStreamReader(process.inputStream))
                val err = BufferedReader(InputStreamReader(process.errorStream))
                val output = StringBuilder()
                val errordata = StringBuilder()
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    output.append(line).append("\n")
                }
                while (err.readLine().also { line = it } != null) {
                    errordata.append(line).append("\n")
                }
                if (errordata.isNotBlank()) {
                    listener.onCommandError(errordata.toString())
                } else {
                    listener.onCommandResult(output.toString(), true)
                }
                process.waitFor()
            } catch (e: Exception) {
                listener.onCommandError(e.message ?: "No Shizuku")
            }
        }.start()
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

    private fun setupAutoHide() {
        Timer().schedule(timerTask {
            if (lastInteractionAt >= 0 && lastInteractionAt + hideTimerInterval < System.currentTimeMillis()) {
                finish()
                cancel()
            }
        }, hideTimerInterval, hideTimerInterval)
    }

    companion object {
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
                                "\\d+".toRegex().findAll(output)
                                    .filter { it.value != "0" }
                                    .map { it.value.toInt() }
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

        fun Context.handlePip() {
            PipShellRunner.command(
                "settings get global overlay_display_devices",
                object : PipShellRunner.CommandResultListener {
                    override fun onCommandResult(output: String, done: Boolean) {
                        if (done) {
                            if (output.trim().contains("null", true)) {
                                enablePip()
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
                }
            )
        }

        fun Context.enablePip() {
            Timer().schedule(timerTask {
                PipShellRunner.command(
                    "dumpsys window displays | grep -E 'mCurrentFocus'",
                    object : PipShellRunner.CommandResultListener {
                        override fun onCommandResult(output: String, done: Boolean) {
                            if (done) {
                                val parts = output.split(" ")
                                val pkg = parts.getOrNull(4)?.substringBefore('/') ?: return
                                val metrics = getWindowParams()
                                PipShellRunner.command(
                                    "settings put global overlay_display_devices ${metrics.first}x${metrics.second}/240",
                                    object : PipShellRunner.CommandResultListener {
                                        override fun onCommandResult(output: String, done: Boolean) {
                                            if (done) {
                                                Timer().schedule(timerTask {
                                                    getExternalDisplayId { newDisplayId ->
                                                        val cmd = "am start -n $packageName/${PipStarterActivity::class.java.canonicalName} --es package $pkg --display $newDisplayId"
                                                        PipShellRunner.command(cmd, object : PipShellRunner.CommandResultListener {
                                                            override fun onCommandError(error: String) {
                                                                disablePip()
                                                            }
                                                        })
                                                    }
                                                }, 500)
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
            }, 1500)
        }

        fun disablePip() {
            PipShellRunner.command(
                "settings put global overlay_display_devices null",
                object : PipShellRunner.CommandResultListener {
                    override fun onCommandResult(output: String, done: Boolean) {
                        playVideo()
                    }
                }
            )
        }

        fun playVideo() {
            Timer().schedule(timerTask {
                PipShellRunner.command(
                    "input keyevent ${KeyEvent.KEYCODE_MEDIA_PLAY}",
                    object : PipShellRunner.CommandResultListener {}
                )
            }, 1500)
        }
    }
}
