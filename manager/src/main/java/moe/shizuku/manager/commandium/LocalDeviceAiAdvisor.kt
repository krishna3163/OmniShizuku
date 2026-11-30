package moe.shizuku.manager.commandium

import android.app.ActivityManager
import android.content.Context
import android.os.Build

data class LocalModelRecommendation(
    val id: String,
    val displayName: String,
    val ramRequiredMb: Int,
    val summary: String,
    val isRecommended: Boolean
)

data class DeviceHardwareProfile(
    val totalRamMb: Long,
    val cpuCores: Int,
    val socName: String,
    val primaryAbi: String,
    val is64Bit: Boolean,
    val recommendedModelId: String,
    val compatibleModels: List<LocalModelRecommendation>
)

/**
 * Inspects device RAM, CPU cores, SoC, and ABI to recommend the fastest
 * compatible ultra-light on-device AI model for offline terminal & OmniShizuku tasks.
 */
object LocalDeviceAiAdvisor {

    const val LOCAL_BASE_URL = "local://on-device"

    fun isLocalBaseUrl(url: String): Boolean {
        val trimmed = url.trim().lowercase()
        return trimmed.startsWith("local://") ||
            trimmed.startsWith("http://127.0.0.1") ||
            trimmed.startsWith("http://localhost")
    }

    fun inspect(context: Context): DeviceHardwareProfile {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val totalRamMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(1024L)
        val cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val socName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Build.SOC_MODEL.takeIf { it.isNotBlank() && it != Build.UNKNOWN } ?: Build.HARDWARE
        } else {
            Build.HARDWARE
        }
        val primaryAbi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
        val is64Bit = Build.SUPPORTED_64_BIT_ABIS.isNotEmpty()

        val recommendedId = when {
            !is64Bit || totalRamMb < 4096L -> "smollm2-135m-instruct"
            totalRamMb < 6144L -> "qwen2.5-0.5b-instruct"
            totalRamMb < 8192L -> "llama-3.2-1b-instruct"
            else -> "qwen2.5-1.5b-instruct"
        }

        val models = buildList {
            add(
                LocalModelRecommendation(
                    id = "smollm2-135m-instruct",
                    displayName = "SmolLM2 135M (Q4)",
                    ramRequiredMb = 120,
                    summary = "Ultra-lightweight (~120 MB), fastest on 2-3 GB RAM devices",
                    isRecommended = recommendedId == "smollm2-135m-instruct"
                )
            )
            if (totalRamMb >= 3500L) {
                add(
                    LocalModelRecommendation(
                        id = "qwen2.5-0.5b-instruct",
                        displayName = "Qwen 2.5 0.5B (Q4)",
                        ramRequiredMb = 400,
                        summary = "Fast shell & Android command assistant (~400 MB)",
                        isRecommended = recommendedId == "qwen2.5-0.5b-instruct"
                    )
                )
            }
            if (is64Bit && totalRamMb >= 5500L) {
                add(
                    LocalModelRecommendation(
                        id = "llama-3.2-1b-instruct",
                        displayName = "Llama 3.2 1B (Q4)",
                        ramRequiredMb = 780,
                        summary = "Balanced reasoning & speed (~780 MB)",
                        isRecommended = recommendedId == "llama-3.2-1b-instruct"
                    )
                )
            }
            if (is64Bit && totalRamMb >= 7500L) {
                add(
                    LocalModelRecommendation(
                        id = "qwen2.5-1.5b-instruct",
                        displayName = "Qwen 2.5 1.5B (Q4)",
                        ramRequiredMb = 1150,
                        summary = "Highest offline accuracy for 8 GB+ RAM devices (~1.1 GB)",
                        isRecommended = recommendedId == "qwen2.5-1.5b-instruct"
                    )
                )
            }
        }

        return DeviceHardwareProfile(
            totalRamMb = totalRamMb,
            cpuCores = cpuCores,
            socName = socName,
            primaryAbi = primaryAbi,
            is64Bit = is64Bit,
            recommendedModelId = recommendedId,
            compatibleModels = models
        )
    }

    /**
     * Built-in offline fallback responder when using `local://on-device` and no local
     * Ollama/llama.cpp daemon is listening on localhost.
     */
    fun offlineAssist(modelId: String, userPrompt: String): String {
        val q = userPrompt.lowercase()
        val header = "[On-Device ($modelId) • Offline Assistant]\n"
        return when {
            "freeze" in q || "disable" in q || "suspend" in q -> header +
                "To freeze or disable an app via Shizuku:\n" +
                "• `pm disable-user --user 0 <package>`\n" +
                "• `pm suspend <package>`\n" +
                "• Or open OmniShizuku Labs -> App Freezer for batch scheduling."
            "uninstall" in q || "debloat" in q -> header +
                "To uninstall a system/user package for the current user:\n" +
                "• `pm uninstall --user 0 <package>`\n" +
                "• Restore later with: `cmd package install-existing <package>`"
            "permission" in q || "appops" in q -> header +
                "To grant/revoke permissions or AppOps:\n" +
                "• `pm grant <package> android.permission.<NAME>`\n" +
                "• `appops set <package> <OP> ignore|allow`"
            "dpi" in q || "density" in q || "resolution" in q -> header +
                "To adjust display DPI or resolution:\n" +
                "• `wm density <dpi>` (reset: `wm density reset`)\n" +
                "• `wm size <width>x<height>` (reset: `wm size reset`)"
            "dns" in q -> header +
                "To configure Private DNS:\n" +
                "• `settings put global private_dns_mode hostname`\n" +
                "• `settings put global private_dns_specifier dns.adguard.com`"
            "doze" in q || "battery" in q -> header +
                "To inspect or force Doze mode:\n" +
                "• `dumpsys deviceidle force-idle`\n" +
                "• `dumpsys deviceidle whitelist +<package>`"
            else -> header +
                "No local Ollama (127.0.0.1:11434) or llama.cpp (127.0.0.1:8080) server detected.\n" +
                "Start an on-device OpenAI-compatible server with `$modelId` for full generative responses, " +
                "or ask about Shizuku shell tasks (pm, appops, wm, settings, dumpsys)."
        }
    }
}
