package moe.shizuku.manager.module

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AxPluginRuntimeTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Before
    fun setUp() {
        AxPluginDiagnostics.clear()
    }

    @Test
    fun parseModulePropHandlesAxManagerAndGameScaleMetadata() {
        val raw = """
            id=gamescale
            name=GameScale
            version=v3.2.1
            versionCode=321
            author=Claude IA
            description=Rootless per-game resolution and GPU driver manager for Android
            axeronPlugin=19100
            minSdk=31
            webui=webroot
        """.trimIndent()

        val prop = ModuleProp.parse(raw)
        assertNotNull(prop)
        prop!!
        assertEquals("gamescale", prop.id)
        assertEquals("GameScale", prop.name)
        assertEquals("v3.2.1", prop.version)
        assertEquals(321L, prop.versionCode)
        assertEquals(19100L, prop.axeronPlugin)
        assertEquals(31, prop.minSdk)
        assertEquals("webroot", prop.webUi)
        assertFalse(prop.usesShellBridge)
    }

    @Test
    fun parseModulePropRejectsInvalidIdsAndMissingName() {
        assertNull(ModuleProp.parse("id=../escape\nname=Bad"))
        assertNull(ModuleProp.parse("id=123starts_with_digit\nname=Bad"))
        assertNull(ModuleProp.parse("id=valid_id\nname="))
    }

    @Test
    fun originValidationAllowsVirtualAndLocalWebRootAndBlocksTraversalAndExternalSites() {
        val modDir = tempFolder.newFolder("gamescale")
        val webRoot = File(modDir, "webroot").apply { mkdirs() }
        File(webRoot, "index.html").writeText("<html></html>")
        File(webRoot, "assets").mkdirs()
        File(webRoot, "assets/app.js").writeText("console.log('ok');")

        assertTrue(AxBridgeProtocol.isOriginAllowed("https://module.local/index.html", webRoot))
        assertTrue(AxBridgeProtocol.isOriginAllowed("ax://plugin.local/index.html", webRoot))
        assertTrue(AxBridgeProtocol.isOriginAllowed("https://mui.kernelsu.org/assets/app.js", webRoot))
        assertTrue(AxBridgeProtocol.isOriginAllowed("https://module.local/internal/insets.css", webRoot))
        assertTrue(AxBridgeProtocol.isOriginAllowed(File(webRoot, "index.html").toURI().toString(), webRoot))

        assertFalse(AxBridgeProtocol.isOriginAllowed("https://evil.example.com/index.html", webRoot))
        assertFalse(AxBridgeProtocol.isOriginAllowed("https://module.local/../module.prop", webRoot))
        assertFalse(AxBridgeProtocol.isOriginAllowed(File(modDir, "module.prop").toURI().toString(), webRoot))
        assertFalse(AxBridgeProtocol.isOriginAllowed("", webRoot))
        assertFalse(AxBridgeProtocol.isOriginAllowed("https://module.local/index.html", null))
    }

    @Test
    fun environmentIncludesAxeronVariablesAndPluginBinPath() {
        val env = AxBridgeProtocol.buildEnvironmentMap(
            moduleId = "gamescale",
            moduleDir = "/data/user/0/moe.shizuku.privileged.api/files/adb_modules/gamescale",
            accessMode = ModuleSettings.AccessMode.FULL,
            trusted = true,
            backgroundAllowed = false,
            arch = "arm64-v8a",
            extraEnv = mapOf("GAMESCALE_MODE" to "performance"),
            axeronLibDir = "/data/user/0/moe.shizuku.privileged.api/lib/arm64"
        )

        assertEquals("true", env["AXERON"])
        assertEquals(AxBridgeProtocol.AXERON_SERVER_VERSION.toString(), env["AXERONVER"])
        assertNull(env["AXERONVERCODE"])
        assertEquals("gamescale", env["AXERON_PLUGIN"])
        assertEquals("axeron", env["HOSTNAME"])
        assertEquals("true", env["KSU"])
        assertEquals(AxBridgeProtocol.SHELL_AXERON_DIR, env["AXERONDIR"])
        assertTrue(env["AXERONBIN"]!!.endsWith("/bin"))
        assertTrue(env["AXERONXBIN"]!!.endsWith("/xbin"))
        assertTrue(env["AXERONLIB"]!!.contains("lib"))
        assertNotNull(env["TMPDIR"])
        assertEquals("performance", env["GAMESCALE_MODE"])
        assertTrue(env["PATH"]!!.startsWith("/data/user/0/moe.shizuku.privileged.api/files/adb_modules/gamescale/system/bin:"))
    }

    @Test
    fun execFormattingMatchesBothAxeronJsonAndKsuPlainTextContracts() {
        val axJson = JSONObject(
            AxBridgeProtocol.formatAxeronExecResult(
                ok = true,
                exitCode = 0,
                stdout = "120.00 Hz",
                stderr = "",
                timedOut = false
            )
        )
        assertTrue(axJson.getBoolean("ok"))
        assertEquals(0, axJson.getInt("errno"))
        assertEquals(0, axJson.getInt("exitCode"))
        assertEquals("120.00 Hz", axJson.getString("stdout"))
        assertFalse(axJson.getBoolean("timedOut"))

        assertEquals("120.00 Hz", AxBridgeProtocol.formatKsuExecOutput("120.00 Hz", ""))
        assertEquals("line1\nwarn", AxBridgeProtocol.formatKsuExecOutput("line1", "warn"))
        assertEquals("err", AxBridgeProtocol.formatKsuExecOutput("", "err"))
    }

    @Test
    fun spawnArgsAndShellQuotingEscapeSpecialCharactersSafely() {
        val args = AxBridgeProtocol.parseArgsJson("""["-c", "dumpsys display | head -n 5", "it's"]""")
        assertEquals(listOf("-c", "dumpsys display | head -n 5", "it's"), args)

        val cmd = AxBridgeProtocol.buildSpawnShellCommand("sh", args)
        assertEquals("sh '-c' 'dumpsys display | head -n 5' 'it'\"'\"'s'", cmd)
    }

    @Test(expected = IllegalArgumentException::class)
    fun parseExecOptionsRejectsInvalidEnvKey() {
        AxBridgeProtocol.parseExecOptions("""{"env": {"BAD-KEY": "1"}}""")
    }

    @Test
    fun parseExecOptionsClampsTimeoutAndReadsCwd() {
        val opts = AxBridgeProtocol.parseExecOptions("""{"timeoutSeconds": 9999, "cwd": "scripts"}""")
        assertEquals(AxBridgeProtocol.MAX_SCRIPT_SECONDS, opts.timeoutSeconds)
        assertEquals("scripts", opts.cwd)
    }

    @Test
    fun moduleInfoJsonExposesAxManagerAndPermissionFields() {
        val dir = tempFolder.newFolder("gamescale_mod")
        val webRoot = File(dir, "webroot").apply { mkdirs() }
        val module = AdbModule(
            id = "gamescale",
            name = "GameScale",
            version = "v3.2.1",
            versionCode = 321L,
            author = "Claude IA",
            description = "AxManager gaming optimizer",
            directory = dir,
            banner = null,
            webRoot = webRoot,
            declaresShellBridge = false,
            actionScript = null,
            serviceScript = null,
            logsDir = File(dir, "logs"),
            sizeBytes = 73400L,
            enabled = true,
            axeronPlugin = 19100L,
            minSdk = 31
        )

        val info = JSONObject(
            AxBridgeProtocol.buildModuleInfoJsonExplicit(
                module = module,
                mode = ModuleSettings.AccessMode.FULL,
                trusted = true,
                backgroundAllowed = false,
                isAxManager = true,
                webBridgeAllowed = true,
                connectionState = AxPluginConnectionState.CONNECTED
            )
        )

        assertTrue(info.getBoolean("ok"))
        assertEquals("gamescale", info.getString("id"))
        assertTrue(info.getBoolean("isAxManagerPlugin"))
        assertEquals(19100L, info.getLong("axeronPlugin"))
        assertEquals("CONNECTED", info.getString("connectionState"))
        assertTrue(info.getJSONObject("permissions").getBoolean("webBridge"))
    }

    @Test
    fun diagnosticsRecordsAllCategoriesAndRedactsSecrets() {
        AxPluginErrorCategory.entries.forEach { category ->
            AxPluginDiagnostics.record(
                pluginId = "gamescale",
                operation = "test_${category.name.lowercase()}",
                category = category,
                message = "Failure with token=supersecret123"
            )
        }

        val events = AxPluginDiagnostics.recentEvents(pluginId = "gamescale", limit = 20)
        assertEquals(AxPluginErrorCategory.entries.size, events.size)
        events.forEach { ev ->
            assertFalse(ev.message.contains("supersecret123"))
            assertTrue(ev.message.contains("[REDACTED]"))
        }
    }

    @Test
    fun esModuleHelpersContainExecSpawnAndPackageApis() {
        val js = AxBridgeProtocol.buildKernelsuEsModule()
        assertTrue(js.contains("export function exec("))
        assertTrue(js.contains("export function spawn("))
        assertTrue(js.contains("export function listPackages("))
        assertTrue(js.contains("export function getPackagesInfo("))
        assertTrue(js.contains("export function moduleInfo("))
    }

    @Test
    fun axManagerPluginDoesNotBypassSafeModeOrTrust() {
        val dir = tempFolder.newFolder("ax_plugin_safe")
        val webRoot = File(dir, "webroot").apply { mkdirs() }
        val module = AdbModule(
            id = "ax_hyperboost",
            name = "AX HyperBoost",
            version = "2.1",
            versionCode = 210L,
            author = "Willy Gailo",
            description = "AxManager performance plugin",
            directory = dir,
            banner = null,
            webRoot = webRoot,
            declaresShellBridge = false,
            actionScript = File(dir, "action.sh"),
            serviceScript = File(dir, "service.sh"),
            logsDir = File(dir, "logs"),
            sizeBytes = 1024L,
            enabled = true,
            axeronPlugin = 10400L
        )

        val info = JSONObject(
            AxBridgeProtocol.buildModuleInfoJson(
                module = module,
                mode = ModuleSettings.AccessMode.SAFE,
                trusted = false,
                backgroundAllowed = false,
                isAxManager = true,
                connectionState = AxPluginConnectionState.CONNECTED
            )
        )

        val perms = info.getJSONObject("permissions")
        assertFalse(perms.getBoolean("action"))
        assertFalse(perms.getBoolean("service"))
        assertFalse(perms.getBoolean("webBridge"))
        assertFalse(perms.getBoolean("webNetwork"))
        assertFalse(perms.getBoolean("webDownload"))

        assertFalse(ModuleWebUi.canUseShellBridge(module, ModuleAccessMode.SAFE, trusted = false))
        assertFalse(ModuleWebUi.canRunService(module, ModuleAccessMode.SAFE, backgroundAllowed = false))
        val webUiInfo = JSONObject(
            ModuleWebUi.moduleInfoJson(module, ModuleAccessMode.SAFE, trusted = false, backgroundAllowed = false)
        )
        assertFalse(webUiInfo.getJSONObject("permissions").getBoolean("webBridge"))
        assertFalse(webUiInfo.getJSONObject("permissions").getBoolean("webNetwork"))
        assertFalse(webUiInfo.getJSONObject("permissions").getBoolean("webDownload"))
    }

    @Test
    fun strictAxPluginValidationRejectsInvalidIdsAndUnsupportedVersions() {
        assertTrue(AxBridgeProtocol.isValidAxPluginId("CrimsonFlux"))
        assertTrue(AxBridgeProtocol.isValidAxPluginId("gamescale_v2.0"))
        assertFalse(AxBridgeProtocol.isValidAxPluginId("1bad"))
        assertFalse(AxBridgeProtocol.isValidAxPluginId("Bad Plugin"))
        assertFalse(AxBridgeProtocol.isValidAxPluginId("../escape"))

        val validProp = ModuleProp.parse("id=CrimsonFlux\nname=CrimsonFlux\naxeronPlugin=19100")
        assertNotNull(validProp)
        assertTrue(validProp!!.isAxManagerPlugin)
        assertTrue(AxBridgeProtocol.validateAxPlugin(validProp) is AxBridgeProtocol.AxPluginValidationResult.Compatible)

        val tooNewProp = ModuleProp.parse("id=FuturePlugin\nname=Future\naxeronPlugin=999999")
        assertNotNull(tooNewProp)
        assertTrue(AxBridgeProtocol.validateAxPlugin(tooNewProp!!) is AxBridgeProtocol.AxPluginValidationResult.Incompatible)

        val regularMagiskProp = ModuleProp.parse("id=magisk_only\nname=MagiskMod")
        assertNotNull(regularMagiskProp)
        assertFalse(regularMagiskProp!!.isAxManagerPlugin)
        assertTrue(AxBridgeProtocol.validateAxPlugin(regularMagiskProp) is AxBridgeProtocol.AxPluginValidationResult.Incompatible)
    }

    @Test
    fun forgedAxeronMetadataDoesNotGrantElevatedPermissions() {
        val dir = tempFolder.newFolder("forged_ax")
        val webRoot = File(dir, "webroot").apply { mkdirs() }
        val forged = AdbModule(
            id = "ax_fake_module",
            name = "Fake Axeron",
            version = "1.0",
            versionCode = 1L,
            author = "Untrusted",
            description = "Pretends to be AxManager plugin",
            directory = dir,
            banner = null,
            webRoot = webRoot,
            declaresShellBridge = true,
            actionScript = File(dir, "action.sh"),
            serviceScript = File(dir, "service.sh"),
            logsDir = File(dir, "logs"),
            sizeBytes = 512L,
            enabled = true,
            axeronPlugin = 30000L
        )
        assertFalse(ModuleWebUi.canUseShellBridge(forged, ModuleAccessMode.SAFE, trusted = false))
        assertFalse(ModuleWebUi.canRunService(forged, ModuleAccessMode.SAFE, backgroundAllowed = true))
        val info = JSONObject(
            ModuleWebUi.moduleInfoJson(forged, ModuleAccessMode.SAFE, trusted = false, backgroundAllowed = false)
        )
        assertFalse(info.getJSONObject("permissions").getBoolean("webBridge"))
        assertFalse(info.getJSONObject("permissions").getBoolean("webNetwork"))
        assertFalse(info.getJSONObject("permissions").getBoolean("webDownload"))
    }

    @Test
    fun safeProcessCwdAndWrapCommandPreventPrivateAppDirChdir() {
        val privateDir = "/data/user/0/com.krishna.omnishizuku/files/adb_modules/CrimsonFlux"
        assertTrue(AxBridgeProtocol.isPrivateAppStoragePath(privateDir))
        assertTrue(AxBridgeProtocol.isPrivateAppStoragePath("/data/data/com.krishna.omnishizuku/files/x"))
        assertFalse(AxBridgeProtocol.isPrivateAppStoragePath("/data/local/tmp/omnishizuku_ax_runtime/CrimsonFlux"))

        assertEquals(
            AxBridgeProtocol.SAFE_PROCESS_CWD,
            AxBridgeProtocol.resolveSafeProcessCwd(privateDir, null)
        )
        assertEquals(
            "/data/local/tmp/omnishizuku_ax_runtime/CrimsonFlux",
            AxBridgeProtocol.resolveSafeProcessCwd(privateDir, "/data/local/tmp/omnishizuku_ax_runtime/CrimsonFlux")
        )
        val wrapped = AxBridgeProtocol.wrapCommandWithCwd("cfx status", "/data/local/tmp/omnishizuku_ax_runtime/CrimsonFlux")
        assertTrue(wrapped.contains("cd '/data/local/tmp/omnishizuku_ax_runtime/CrimsonFlux'"))
        assertTrue(wrapped.contains("cfx status"))
    }

    @Test
    fun axeronEsModuleAndCspHeaderPresent() {
        val axJs = AxBridgeProtocol.buildAxeronEsModule()
        assertTrue(axJs.contains("exec"))
        assertTrue(axJs.contains("spawn"))
        assertTrue(AxBridgeProtocol.CSP_HEADER_VALUE.contains("frame-src"))
        assertTrue(AxBridgeProtocol.CSP_HEADER_VALUE.contains("form-action"))
    }

    @Test
    fun capabilityProfileDistinguishesShizukuShellAndRootModes() {
        val shell = AxBridgeProtocol.capabilityProfileFor(AxBridgeProtocol.ExecutionMode.SHIZUKU_SHELL)
        assertFalse(shell.supportsRootOnlyPlugins)
        assertFalse(shell.supportsSystemProp)
        assertFalse(shell.supportsOverlayMounts)
        assertFalse(shell.supportsPostFsData)
        assertEquals(AxBridgeProtocol.SHELL_AXERON_DIR, shell.axeronDir)

        val root = AxBridgeProtocol.capabilityProfileFor(AxBridgeProtocol.ExecutionMode.ROOT)
        assertTrue(root.supportsRootOnlyPlugins)
        assertTrue(root.supportsSystemProp)
        assertFalse(root.supportsOverlayMounts)
        assertTrue(root.supportsPostFsData)
        assertEquals(AxBridgeProtocol.ROOT_AXERON_DIR, root.axeronDir)
    }

    @Test
    fun esModuleBridgeDetectsAxManagerGlobal() {
        val js = AxBridgeProtocol.buildKernelsuEsModule()
        assertTrue(js.contains("window.AxManager"))
        assertTrue(js.contains("window.AXManager"))
        assertTrue(js.contains("window.Axeron"))
        assertTrue(js.contains("window.ksu"))
    }

    @Test
    fun sanitizeModuleIdAndParseModulePropHandleRealAxPluginQuirks() {
        assertEquals("Akuri_Booster", AdbModuleManager.sanitizeModuleId("Akuri Booster"))
        assertEquals("Asukaaa_Gaming.Anti_Overheat", AdbModuleManager.sanitizeModuleId("Asukaaa Gaming.Anti Overheat"))
        assertEquals("Z_GEN_tweaks", AdbModuleManager.sanitizeModuleId("ZØGEN_tweaks"))
        assertEquals("gamescale", AdbModuleManager.sanitizeModuleId("gamescale"))

        val props = AdbModuleManager.parseModuleProp(
            "id=TestPlugin\nName=Test\nVersionCode=42\nAxeronPlugin=14500\nWebUI=webroot"
        )
        assertEquals("42", props["versioncode"])
        assertEquals("14500", props["axeronplugin"])
        assertEquals("webroot", props["webui"])
    }
}
