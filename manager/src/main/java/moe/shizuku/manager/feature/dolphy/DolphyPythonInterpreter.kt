package moe.shizuku.manager.feature.dolphy

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.zip.Deflater
import java.util.Timer
import java.util.TimerTask
import java.util.zip.Inflater
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * In-process Python-subset interpreter for `.dolphyplugin` files.
 *
 * Parses and executes `class X(BasePlugin)` definitions, `on_plugin_load`,
 * `screen_main(self, ui, api, state)`, `ui.*` node builders, `self.api.*` device/system
 * bridges, and interactive callbacks (`on_click`, `on_change`, `on_select`).
 */
class DolphyPythonInterpreter(
    private val context: Context,
    private val plugin: DolphyInstalledPlugin,
    private val bridge: DolphyDeviceBridge,
    private val prefs: SharedPreferences,
    private val onRefreshRequested: () -> Unit = {}
) {
    sealed class PyVal {
        data object NoneVal : PyVal()
        data class BoolVal(val v: Boolean) : PyVal()
        data class IntVal(val v: Long) : PyVal()
        data class FloatVal(val v: Double) : PyVal()
        data class StrVal(val v: String) : PyVal()
        data class ListVal(val items: MutableList<PyVal>) : PyVal()
        data class DictVal(val map: MutableMap<String, PyVal>) : PyVal()
        data class ObjectVal(
            val className: String,
            val attrs: MutableMap<String, PyVal> = linkedMapOf(),
            val nativeTag: Any? = null
        ) : PyVal()
        data class FuncVal(
            val name: String,
            val params: List<Pair<String, Expr?>>,
            val body: List<Stmt>,
            val closure: Env,
            val boundSelf: PyVal? = null
        ) : PyVal()
        data class NativeFunc(
            val name: String,
            val fn: (List<PyVal>, Map<String, PyVal>) -> PyVal
        ) : PyVal()
        data class UiNodeVal(val node: DolphyUiNode) : PyVal()
    }

    class Env(val parent: Env? = null) {
        val vars = linkedMapOf<String, PyVal>()
        fun get(name: String): PyVal? = vars[name] ?: parent?.get(name)
        fun set(name: String, v: PyVal) {
            vars[name] = v
        }
        fun assign(name: String, v: PyVal) {
            var cur: Env? = this
            while (cur != null) {
                if (cur.vars.containsKey(name)) {
                    cur.vars[name] = v
                    return
                }
                cur = cur.parent
            }
            vars[name] = v
        }
    }

    sealed class Stmt {
        data class ExprStmt(val expr: Expr) : Stmt()
        data class Assign(val target: AssignTarget, val op: String, val value: Expr) : Stmt()
        data class Return(val value: Expr?) : Stmt()
        data object Break : Stmt()
        data object Continue : Stmt()
        data object Pass : Stmt()
        data class If(val branches: List<Pair<Expr, List<Stmt>>>, val elseBody: List<Stmt>) : Stmt()
        data class For(val target: String, val iter: Expr, val body: List<Stmt>) : Stmt()
        data class While(val cond: Expr, val body: List<Stmt>) : Stmt()
        data class Try(val tryBody: List<Stmt>, val exceptVar: String?, val exceptBody: List<Stmt>, val finallyBody: List<Stmt>) : Stmt()
        data class FuncDef(val name: String, val params: List<Pair<String, Expr?>>, val body: List<Stmt>) : Stmt()
        data class ClassDef(val name: String, val bases: List<String>, val body: List<Stmt>) : Stmt()
    }

    sealed class AssignTarget {
        data class Var(val name: String) : AssignTarget()
        data class Attr(val obj: Expr, val attr: String) : AssignTarget()
        data class Index(val obj: Expr, val index: Expr) : AssignTarget()
    }

    sealed class Expr {
        data class Lit(val v: PyVal) : Expr()
        data class FString(val raw: String) : Expr()
        data class Var(val name: String) : Expr()
        data class ListExpr(val items: List<Expr>) : Expr()
        data class DictExpr(val pairs: List<Pair<Expr, Expr>>) : Expr()
        data class Unary(val op: String, val right: Expr) : Expr()
        data class Binary(val op: String, val left: Expr, val right: Expr) : Expr()
        data class Ternary(val cond: Expr, val ifTrue: Expr, val ifFalse: Expr) : Expr()
        data class Attr(val obj: Expr, val name: String) : Expr()
        data class Index(val obj: Expr, val idx: Expr) : Expr()
        data class Slice(val obj: Expr, val start: Expr?, val end: Expr?) : Expr()
        data class Call(val callee: Expr, val args: List<Pair<String?, Expr>>) : Expr()
        data class Lambda(val params: List<String>, val body: Expr) : Expr()
    }

    private class ReturnSignal(val value: PyVal) : RuntimeException()
    private class BreakSignal : RuntimeException()
    private class ContinueSignal : RuntimeException()
    private class PyRuntimeException(message: String) : RuntimeException(message)

    private val globalEnv = Env()
    private val callbacks = linkedMapOf<String, PyVal>()
    private var callbackSeq = 0
    private var stepBudget = 25_000
    private var pluginInstance: PyVal.ObjectVal? = null
    private var screenMethodName: String = "screen_main"
    private val stateDict = PyVal.DictVal(linkedMapOf())
    private val registeredModules = mutableListOf<Map<String, String>>()
    private var initialized = false
    private var lastToast: String? = null
    private var loadError: String? = null
    private val dexLoader = DolphyDexLoader(context, plugin.manifest.id)
    private val activeTimers = mutableListOf<Timer>()
    private val registeredServices = linkedMapOf<String, PyVal>()
    private val registeredHooks = linkedMapOf<String, PyVal>()
    private val registeredBleModes = linkedMapOf<String, PyVal>()
    private val registeredAssetPacks = linkedMapOf<String, PyVal>()
    private val registeredActions = linkedMapOf<String, PyVal>()

    fun ensureLoaded(sourceCode: String) {
        if (initialized) return
        initialized = true
        installBuiltins()
        val stmts = parseBlock(preprocessLines(sourceCode), 0).first
        stepBudget = 25_000
        execBlock(stmts, globalEnv)

        // Instantiate the first class inheriting from BasePlugin or having screen_main/on_plugin_load
        for ((_, v) in globalEnv.vars) {
            if (v is PyVal.ObjectVal && v.nativeTag == "CLASS_DEF") {
                val hasPluginMethod = v.attrs.containsKey("screen_main") || v.attrs.containsKey("on_plugin_load")
                if (hasPluginMethod) {
                    val inst = instantiateClass(v, emptyList(), emptyMap())
                    pluginInstance = inst
                    val onLoad = inst.attrs["on_plugin_load"]
                    if (onLoad is PyVal.FuncVal) {
                        runCatching { callCallable(onLoad.copy(boundSelf = inst), emptyList(), emptyMap()) }
                            .onFailure { err ->
                                val msg = "on_plugin_load failed: ${err.message ?: err.javaClass.simpleName}"
                                loadError = msg
                                DolphyAuditLogStore.log(context, plugin.manifest.id, "LOAD_ERROR", msg, isError = true)
                            }
                    }
                    break
                }
            }
        }
    }

    fun unload() {
        synchronized(activeTimers) {
            activeTimers.forEach { runCatching { it.cancel() } }
            activeTimers.clear()
        }
        val inst = pluginInstance
        val onUnload = inst?.attrs?.get("on_plugin_unload")
        if (onUnload is PyVal.FuncVal && inst != null) {
            runCatching { callCallable(onUnload.copy(boundSelf = inst), emptyList(), emptyMap()) }
        }
        bridge.stopAllBleScans()
        dexLoader.close()
        callbacks.clear()
    }

    fun render(sourceCode: String): DolphyExecutionResult {
        ensureLoaded(sourceCode)
        loadError?.let { err ->
            return DolphyExecutionResult(
                uiRoot = DolphyUiNode.CardNode(
                    title = "${plugin.manifest.name} — Load Error",
                    children = listOf(DolphyUiNode.TextNode(err, isMonospace = true))
                ),
                error = err
            )
        }
        callbacks.clear()
        callbackSeq = 0
        stepBudget = 25_000

        val inst = pluginInstance ?: return DolphyExecutionResult(
            uiRoot = DolphyUiNode.CardNode(
                title = plugin.manifest.name,
                children = listOf(DolphyUiNode.TextNode("No BasePlugin class found in plugin source."))
            )
        )

        val uiObj = buildUiObject()
        val apiObj = buildApiObject()
        val screenFn = inst.attrs[screenMethodName] ?: inst.attrs["screen_main"]
        val rootNode = if (screenFn is PyVal.FuncVal) {
            val res = callCallable(
                screenFn.copy(boundSelf = inst),
                listOf(uiObj, apiObj, stateDict),
                emptyMap()
            )
            toUiNode(res)
        } else {
            DolphyUiNode.CardNode(
                title = plugin.manifest.name,
                children = listOf(DolphyUiNode.TextNode("Plugin loaded (${registeredModules.size} module(s)), no screen_main defined."))
            )
        }

        return DolphyExecutionResult(
            uiRoot = rootNode,
            statusNote = lastToast
        )
    }

    fun invokeAction(actionId: String, value: String?) {
        stepBudget = 25_000
        if (value != null) {
            stateDict.map[actionId] = PyVal.StrVal(value)
        }
        val cb = callbacks[actionId] ?: return
        val args = when {
            value == null -> emptyList()
            actionId.startsWith("sw_") -> listOf(PyVal.BoolVal(value.equals("true", ignoreCase = true)))
            actionId.startsWith("dd_") -> listOf(PyVal.IntVal(value.toLongOrNull() ?: 0L))
            actionId.startsWith("sl_") -> listOf(PyVal.FloatVal(value.toDoubleOrNull() ?: 0.0))
            else -> listOf(PyVal.StrVal(value))
        }
        runCatching {
            callCallable(cb, args, emptyMap())
        }.onFailure {
            lastToast = "Action error: ${it.message}"
        }
    }

    private fun installBuiltins() {
        fun fn(name: String, block: (List<PyVal>, Map<String, PyVal>) -> PyVal) {
            globalEnv.set(name, PyVal.NativeFunc(name, block))
        }
        fn("len") { a, _ ->
            val v = a.firstOrNull() ?: PyVal.NoneVal
            PyVal.IntVal(
                when (v) {
                    is PyVal.StrVal -> v.v.length.toLong()
                    is PyVal.ListVal -> v.items.size.toLong()
                    is PyVal.DictVal -> v.map.size.toLong()
                    else -> 0L
                }
            )
        }
        fn("str") { a, _ -> PyVal.StrVal(pyToString(a.firstOrNull() ?: PyVal.NoneVal)) }
        fn("int") { a, _ ->
            val v = a.firstOrNull()
            val base = (a.getOrNull(1) as? PyVal.IntVal)?.v?.toInt() ?: 10
            val res = when (v) {
                is PyVal.IntVal -> v.v
                is PyVal.FloatVal -> v.v.toLong()
                is PyVal.BoolVal -> if (v.v) 1L else 0L
                is PyVal.StrVal -> v.v.trim().toLongOrNull(base) ?: 0L
                else -> 0L
            }
            PyVal.IntVal(res)
        }
        fn("float") { a, _ ->
            val res = when (val v = a.firstOrNull()) {
                is PyVal.FloatVal -> v.v
                is PyVal.IntVal -> v.v.toDouble()
                is PyVal.StrVal -> v.v.trim().toDoubleOrNull() ?: 0.0
                else -> 0.0
            }
            PyVal.FloatVal(res)
        }
        fn("bool") { a, _ -> PyVal.BoolVal(isTruthy(a.firstOrNull() ?: PyVal.NoneVal)) }
        fn("list") { a, _ ->
            val v = a.firstOrNull()
            when (v) {
                is PyVal.ListVal -> PyVal.ListVal(v.items.toMutableList())
                is PyVal.StrVal -> PyVal.ListVal(v.v.map { PyVal.StrVal(it.toString()) }.toMutableList())
                is PyVal.DictVal -> PyVal.ListVal(v.map.keys.map { PyVal.StrVal(it) }.toMutableList())
                else -> PyVal.ListVal(mutableListOf())
            }
        }
        fn("dict") { _, kw -> PyVal.DictVal(kw.toMutableMap()) }
        fn("tuple") { a, _ ->
            val v = a.firstOrNull()
            if (v is PyVal.ListVal) PyVal.ListVal(v.items.toMutableList()) else PyVal.ListVal(mutableListOf())
        }
        fn("set") { a, _ ->
            val v = a.firstOrNull()
            if (v is PyVal.ListVal) PyVal.ListVal(v.items.distinctBy { pyToString(it) }.toMutableList())
            else PyVal.ListVal(mutableListOf())
        }
        fn("range") { a, _ ->
            val start: Long
            val end: Long
            val step: Long
            when (a.size) {
                1 -> { start = 0; end = toLong(a[0]); step = 1 }
                2 -> { start = toLong(a[0]); end = toLong(a[1]); step = 1 }
                else -> { start = toLong(a[0]); end = toLong(a[1]); step = toLong(a[2]).let { if (it == 0L) 1L else it } }
            }
            val list = mutableListOf<PyVal>()
            var cur = start
            var count = 0
            while ((if (step > 0) cur < end else cur > end) && count < 2000) {
                list += PyVal.IntVal(cur)
                cur += step
                count++
            }
            PyVal.ListVal(list)
        }
        fn("enumerate") { a, _ ->
            val items = (a.firstOrNull() as? PyVal.ListVal)?.items ?: emptyList()
            val start = (a.getOrNull(1) as? PyVal.IntVal)?.v ?: 0L
            PyVal.ListVal(items.mapIndexed { idx, v -> PyVal.ListVal(mutableListOf(PyVal.IntVal(start + idx), v)) }.toMutableList())
        }
        fn("min") { a, _ ->
            val items = if (a.size == 1 && a[0] is PyVal.ListVal) (a[0] as PyVal.ListVal).items else a
            items.minByOrNull { toDouble(it) } ?: PyVal.NoneVal
        }
        fn("max") { a, _ ->
            val items = if (a.size == 1 && a[0] is PyVal.ListVal) (a[0] as PyVal.ListVal).items else a
            items.maxByOrNull { toDouble(it) } ?: PyVal.NoneVal
        }
        fn("sum") { a, _ ->
            val items = (a.firstOrNull() as? PyVal.ListVal)?.items ?: emptyList()
            PyVal.FloatVal(items.sumOf { toDouble(it) })
        }
        fn("abs") { a, _ ->
            when (val v = a.firstOrNull()) {
                is PyVal.IntVal -> PyVal.IntVal(abs(v.v))
                is PyVal.FloatVal -> PyVal.FloatVal(abs(v.v))
                else -> PyVal.IntVal(0)
            }
        }
        fn("round") { a, _ ->
            val d = toDouble(a.firstOrNull() ?: PyVal.IntVal(0))
            PyVal.IntVal(d.roundToInt().toLong())
        }
        fn("sorted") { a, kw ->
            val items = (a.firstOrNull() as? PyVal.ListVal)?.items?.toMutableList() ?: mutableListOf()
            val keyFn = kw["key"]
            val rev = isTruthy(kw["reverse"] ?: PyVal.BoolVal(false))
            items.sortWith { left, right ->
                val kl = if (keyFn != null && keyFn !is PyVal.NoneVal) callCallable(keyFn, listOf(left), emptyMap()) else left
                val kr = if (keyFn != null && keyFn !is PyVal.NoneVal) callCallable(keyFn, listOf(right), emptyMap()) else right
                if ((kl is PyVal.IntVal || kl is PyVal.FloatVal) && (kr is PyVal.IntVal || kr is PyVal.FloatVal)) {
                    toDouble(kl).compareTo(toDouble(kr))
                } else {
                    pyToString(kl).compareTo(pyToString(kr))
                }
            }
            if (rev) items.reverse()
            PyVal.ListVal(items)
        }
        fn("any") { a, _ ->
            val items = (a.firstOrNull() as? PyVal.ListVal)?.items ?: emptyList()
            PyVal.BoolVal(items.any { isTruthy(it) })
        }
        fn("all") { a, _ ->
            val items = (a.firstOrNull() as? PyVal.ListVal)?.items ?: emptyList()
            PyVal.BoolVal(items.all { isTruthy(it) })
        }
        fn("chr") { a, _ -> PyVal.StrVal(toLong(a.firstOrNull() ?: PyVal.IntVal(65)).toInt().toChar().toString()) }
        fn("ord") { a, _ -> PyVal.IntVal((pyToString(a.firstOrNull() ?: PyVal.StrVal("A")).firstOrNull()?.code ?: 0).toLong()) }
        fn("hex") { a, _ -> PyVal.StrVal("0x" + toLong(a.firstOrNull() ?: PyVal.IntVal(0)).toString(16)) }
        fn("isinstance") { a, _ -> PyVal.BoolVal(a.isNotEmpty()) }
        fn("hasattr") { a, _ ->
            val obj = a.getOrNull(0) as? PyVal.ObjectVal
            val name = pyToString(a.getOrNull(1) ?: PyVal.NoneVal)
            PyVal.BoolVal(obj?.attrs?.containsKey(name) == true)
        }
        fn("getattr") { a, _ ->
            val obj = a.getOrNull(0) as? PyVal.ObjectVal
            val name = pyToString(a.getOrNull(1) ?: PyVal.NoneVal)
            obj?.attrs?.get(name) ?: a.getOrNull(2) ?: PyVal.NoneVal
        }
        fn("setattr") { a, _ ->
            val obj = a.getOrNull(0) as? PyVal.ObjectVal
            val name = pyToString(a.getOrNull(1) ?: PyVal.NoneVal)
            val v = a.getOrNull(2) ?: PyVal.NoneVal
            if (obj != null) obj.attrs[name] = v
            PyVal.NoneVal
        }
        fn("print") { _, _ -> PyVal.NoneVal }
        fn("Exception") { a, _ -> PyVal.StrVal(pyToString(a.firstOrNull() ?: PyVal.StrVal("Error"))) }

        // Standard modules
        val jsonMod = PyVal.ObjectVal("module:json")
        jsonMod.attrs["loads"] = PyVal.NativeFunc("loads") { a, _ -> jsonStringToPy(pyToString(a.firstOrNull() ?: PyVal.StrVal("{}"))) }
        jsonMod.attrs["dumps"] = PyVal.NativeFunc("dumps") { a, _ -> PyVal.StrVal(pyToJsonString(a.firstOrNull() ?: PyVal.NoneVal)) }
        globalEnv.set("json", jsonMod)

        val timeMod = PyVal.ObjectVal("module:time")
        timeMod.attrs["time"] = PyVal.NativeFunc("time") { _, _ -> PyVal.FloatVal(System.currentTimeMillis() / 1000.0) }
        timeMod.attrs["monotonic"] = PyVal.NativeFunc("monotonic") { _, _ -> PyVal.FloatVal(System.nanoTime() / 1_000_000_000.0) }
        timeMod.attrs["sleep"] = PyVal.NativeFunc("sleep") { _, _ -> PyVal.NoneVal }
        globalEnv.set("time", timeMod)

        val threadingMod = PyVal.ObjectVal("module:threading")
        threadingMod.attrs["Timer"] = PyVal.NativeFunc("Timer") { a, _ ->
            val delaySec = toDouble(a.getOrNull(0) ?: PyVal.FloatVal(0.1)).coerceIn(0.05, 30.0)
            val cb = a.getOrNull(1)
            val timerObj = PyVal.ObjectVal("threading.Timer")
            var backing: Timer? = null
            timerObj.attrs["daemon"] = PyVal.BoolVal(true)
            timerObj.attrs["start"] = PyVal.NativeFunc("start") { _, _ ->
                if (cb != null) {
                    val t = Timer("dolphy-plugin-timer", true)
                    backing = t
                    synchronized(activeTimers) { activeTimers += t }
                    t.schedule(object : TimerTask() {
                        override fun run() {
                            runCatching {
                                stepBudget = 25_000
                                callCallable(cb, emptyList(), emptyMap())
                            }
                        }
                    }, (delaySec * 1000.0).toLong())
                }
                PyVal.NoneVal
            }
            timerObj.attrs["cancel"] = PyVal.NativeFunc("cancel") { _, _ ->
                backing?.cancel()
                PyVal.NoneVal
            }
            timerObj
        }
        globalEnv.set("threading", threadingMod)

        val b64Mod = PyVal.ObjectVal("module:base64")
        b64Mod.attrs["b64decode"] = PyVal.NativeFunc("b64decode") { a, _ ->
            val s = pyToString(a.firstOrNull() ?: PyVal.StrVal(""))
            val bytes = runCatching { Base64.decode(s, Base64.DEFAULT) }.getOrDefault(ByteArray(0))
            PyVal.StrVal(bytes.toString(Charsets.ISO_8859_1))
        }
        b64Mod.attrs["b64encode"] = PyVal.NativeFunc("b64encode") { a, _ ->
            val s = pyToString(a.firstOrNull() ?: PyVal.StrVal(""))
            PyVal.StrVal(Base64.encodeToString(s.toByteArray(Charsets.UTF_8), Base64.NO_WRAP))
        }
        globalEnv.set("base64", b64Mod)

        val zlibMod = PyVal.ObjectVal("module:zlib")
        zlibMod.attrs["decompress"] = PyVal.NativeFunc("decompress") { a, _ ->
            val s = pyToString(a.firstOrNull() ?: PyVal.StrVal(""))
            val raw = s.toByteArray(Charsets.ISO_8859_1)
            val text = runCatching {
                val inf = Inflater()
                inf.setInput(raw)
                val out = ByteArrayOutputStream()
                val buf = ByteArray(1024)
                while (!inf.finished()) {
                    val n = inf.inflate(buf)
                    if (n == 0) break
                    out.write(buf, 0, n)
                }
                inf.end()
                out.toString("UTF-8")
            }.getOrDefault("")
            PyVal.StrVal(text)
        }
        zlibMod.attrs["compress"] = PyVal.NativeFunc("compress") { a, _ ->
            val raw = pyToString(a.firstOrNull() ?: PyVal.StrVal("")).toByteArray(Charsets.UTF_8)
            val def = Deflater()
            def.setInput(raw)
            def.finish()
            val out = ByteArrayOutputStream()
            val buf = ByteArray(1024)
            while (!def.finished()) {
                val n = def.deflate(buf)
                out.write(buf, 0, n)
            }
            def.end()
            PyVal.StrVal(out.toByteArray().toString(Charsets.ISO_8859_1))
        }
        globalEnv.set("zlib", zlibMod)

        // Built-in BasePlugin base class
        val basePlugin = PyVal.ObjectVal("BasePlugin", nativeTag = "CLASS_DEF")
        basePlugin.attrs["add_module"] = PyVal.NativeFunc("add_module") { a, kw ->
            val entry = linkedMapOf<String, String>()
            a.getOrNull(0)?.let { entry["title"] = pyToString(it) }
            a.getOrNull(1)?.let { entry["description"] = pyToString(it) }
            a.getOrNull(2)?.let { entry["icon"] = pyToString(it) }
            a.getOrNull(3)?.let { entry["screen"] = pyToString(it) }
            a.getOrNull(4)?.let { entry["section"] = pyToString(it) }
            a.getOrNull(5)?.let { entry["order"] = pyToString(it) }
            kw.forEach { (k, v) -> entry[k] = pyToString(v) }
            registeredModules += entry
            PyVal.NoneVal
        }
        basePlugin.attrs["navigate"] = PyVal.NativeFunc("navigate") { a, _ ->
            val screen = pyToString(a.firstOrNull() ?: PyVal.StrVal("main")).removePrefix("screen_")
            screenMethodName = "screen_$screen"
            onRefreshRequested()
            PyVal.NoneVal
        }
        basePlugin.attrs["load_dex_base64"] = PyVal.NativeFunc("load_dex_base64") { a, _ ->
            val alias = pyToString(a.getOrNull(0) ?: PyVal.StrVal(""))
            val data = pyToString(a.getOrNull(1) ?: PyVal.StrVal(""))
            val sha = a.getOrNull(2)?.takeIf { it !is PyVal.NoneVal }?.let { pyToString(it) }
            PyVal.BoolVal(dexLoader.loadDexBase64(alias, data, sha))
        }
        basePlugin.attrs["new_dex_instance"] = PyVal.NativeFunc("new_dex_instance") { a, _ ->
            val alias = pyToString(a.getOrNull(0) ?: PyVal.StrVal(""))
            val className = pyToString(a.getOrNull(1) ?: PyVal.StrVal(""))
            val extra = if (a.size > 2) a.drop(2).map { pyToJavaArg(it) }.toTypedArray() else emptyArray()
            val handle = dexLoader.newInstance(alias, className, *extra)
            PyVal.ObjectVal("dex:$className", nativeTag = handle)
        }
        basePlugin.attrs["invoke_java"] = PyVal.NativeFunc("invoke_java") { a, _ ->
            val obj = a.getOrNull(0) as? PyVal.ObjectVal
            val handle = obj?.nativeTag as? Int ?: throw PyRuntimeException("Invalid DEX instance passed to invoke_java")
            val methodName = pyToString(a.getOrNull(1) ?: PyVal.StrVal(""))
            val extra = if (a.size > 2) a.drop(2).map { pyToJavaArg(it) }.toTypedArray() else emptyArray()
            val out = dexLoader.invoke(handle, methodName, *extra)
            javaToPy(out)
        }
        basePlugin.attrs["register_ble_mode"] = PyVal.NativeFunc("register_ble_mode") { a, kw ->
            val id = pyToString(kw["id"] ?: a.getOrNull(0) ?: PyVal.StrVal("custom"))
            registeredBleModes[id] = kw["handler"] ?: a.getOrNull(1) ?: PyVal.NoneVal
            PyVal.NoneVal
        }
        basePlugin.attrs["register_asset_pack"] = PyVal.NativeFunc("register_asset_pack") { a, kw ->
            val id = pyToString(kw["id"] ?: a.getOrNull(0) ?: PyVal.StrVal("pack"))
            registeredAssetPacks[id] = kw["data"] ?: a.getOrNull(1) ?: PyVal.NoneVal
            PyVal.NoneVal
        }
        basePlugin.attrs["register_hook"] = PyVal.NativeFunc("register_hook") { a, kw ->
            val pattern = pyToString(kw["pattern"] ?: a.getOrNull(0) ?: PyVal.StrVal("*"))
            registeredHooks[pattern] = kw["handler"] ?: a.getOrNull(1) ?: PyVal.NoneVal
            PyVal.NoneVal
        }
        basePlugin.attrs["register_service"] = PyVal.NativeFunc("register_service") { a, kw ->
            val name = pyToString(kw["name"] ?: a.getOrNull(0) ?: PyVal.StrVal(""))
            registeredServices[name] = kw["handler"] ?: a.getOrNull(1) ?: PyVal.NoneVal
            PyVal.NoneVal
        }
        basePlugin.attrs["register_action"] = PyVal.NativeFunc("register_action") { a, kw ->
            val name = pyToString(kw["id"] ?: a.getOrNull(0) ?: PyVal.StrVal(""))
            registeredActions[name] = kw["handler"] ?: a.getOrNull(1) ?: PyVal.NoneVal
            PyVal.NoneVal
        }
        basePlugin.attrs["call_service"] = PyVal.NativeFunc("call_service") { a, _ ->
            val name = pyToString(a.getOrNull(0) ?: PyVal.StrVal(""))
            val handler = registeredServices[name]
            if (handler != null) callCallable(handler, a.drop(1), emptyMap()) else PyVal.NoneVal
        }
        basePlugin.attrs["get_setting"] = PyVal.NativeFunc("get_setting") { a, _ ->
            val key = pyToString(a.getOrNull(0) ?: PyVal.StrVal(""))
            val def = a.getOrNull(1) ?: PyVal.NoneVal
            val stored = prefs.getString("setting_$key", null) ?: return@NativeFunc def
            when (def) {
                is PyVal.BoolVal -> PyVal.BoolVal(stored.toBooleanStrictOrNull() ?: def.v)
                is PyVal.IntVal -> PyVal.IntVal(stored.toLongOrNull() ?: def.v)
                is PyVal.FloatVal -> PyVal.FloatVal(stored.toDoubleOrNull() ?: def.v)
                else -> PyVal.StrVal(stored)
            }
        }
        basePlugin.attrs["set_setting"] = PyVal.NativeFunc("set_setting") { a, _ ->
            val key = pyToString(a.getOrNull(0) ?: PyVal.StrVal(""))
            val v = pyToString(a.getOrNull(1) ?: PyVal.StrVal(""))
            prefs.edit().putString("setting_$key", v).apply()
            PyVal.NoneVal
        }
        basePlugin.attrs["toast"] = PyVal.NativeFunc("toast") { a, _ ->
            val msg = pyToString(a.firstOrNull() ?: PyVal.StrVal(""))
            lastToast = msg
            Handler(Looper.getMainLooper()).post {
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
            PyVal.NoneVal
        }
        basePlugin.attrs["refresh"] = PyVal.NativeFunc("refresh") { _, _ -> onRefreshRequested(); PyVal.NoneVal }
        basePlugin.attrs["api"] = buildApiObject()
        globalEnv.set("BasePlugin", basePlugin)
    }

    private fun buildApiObject(): PyVal.ObjectVal {
        val deviceObj = PyVal.ObjectVal("DeviceBridge")
        deviceObj.attrs["nfcCapabilitiesJson"] = PyVal.NativeFunc("nfcCapabilitiesJson") { _, _ -> PyVal.StrVal(bridge.nfcCapabilitiesJson()) }
        deviceObj.attrs["wifiIsEnabled"] = PyVal.NativeFunc("wifiIsEnabled") { _, _ -> PyVal.BoolVal(bridge.wifiIsEnabled()) }
        deviceObj.attrs["wifiScanResultsJson"] = PyVal.NativeFunc("wifiScanResultsJson") { a, _ ->
            val limit = (a.getOrNull(0)?.let { toLong(it).toInt() }) ?: 50
            val minRssi = (a.getOrNull(1)?.let { toLong(it).toInt() }) ?: -100
            PyVal.StrVal(bridge.wifiScanResultsJson(limit, minRssi))
        }
        deviceObj.attrs["wifiConnectionInfoJson"] = PyVal.NativeFunc("wifiConnectionInfoJson") { _, _ -> PyVal.StrVal(bridge.wifiConnectionInfoJson()) }
        deviceObj.attrs["wifiStartScan"] = PyVal.NativeFunc("wifiStartScan") { a, _ ->
            val ignore = a.firstOrNull()?.let { isTruthy(it) } ?: true
            PyVal.BoolVal(bridge.wifiStartScan(ignore))
        }
        deviceObj.attrs["wifiIs5GHzBandSupported"] = PyVal.NativeFunc("wifiIs5GHzBandSupported") { _, _ -> PyVal.BoolVal(bridge.wifiIs5GHzBandSupported()) }
        deviceObj.attrs["wifiOpenSettings"] = PyVal.NativeFunc("wifiOpenSettings") { _, _ -> PyVal.BoolVal(bridge.wifiOpenSettings()) }
        deviceObj.attrs["btCapabilitiesJson"] = PyVal.NativeFunc("btCapabilitiesJson") { _, _ -> PyVal.StrVal(bridge.btCapabilitiesJson()) }
        deviceObj.attrs["btIsEnabled"] = PyVal.NativeFunc("btIsEnabled") { _, _ -> PyVal.BoolVal(bridge.btIsEnabled()) }
        deviceObj.attrs["btLeScannerAvailable"] = PyVal.NativeFunc("btLeScannerAvailable") { _, _ -> PyVal.BoolVal(bridge.btLeScannerAvailable()) }
        deviceObj.attrs["btLeAdvertiserAvailable"] = PyVal.NativeFunc("btLeAdvertiserAvailable") { _, _ -> PyVal.BoolVal(bridge.btIsEnabled()) }
        deviceObj.attrs["locationIsEnabled"] = PyVal.NativeFunc("locationIsEnabled") { _, _ -> PyVal.BoolVal(bridge.locationIsEnabled()) }
        deviceObj.attrs["irHasEmitter"] = PyVal.NativeFunc("irHasEmitter") { _, _ -> PyVal.BoolVal(bridge.irHasEmitter()) }
        deviceObj.attrs["hasFeature"] = PyVal.NativeFunc("hasFeature") { a, _ -> PyVal.BoolVal(bridge.hasFeature(pyToString(a.firstOrNull() ?: PyVal.StrVal("")))) }
        deviceObj.attrs["hasCamera"] = PyVal.NativeFunc("hasCamera") { _, _ -> PyVal.BoolVal(bridge.hasCamera()) }
        deviceObj.attrs["rootAvailable"] = PyVal.NativeFunc("rootAvailable") { _, _ -> PyVal.BoolVal(bridge.rootAvailable()) }
        deviceObj.attrs["shizukuAvailable"] = PyVal.NativeFunc("shizukuAvailable") { _, _ -> PyVal.BoolVal(bridge.shizukuAvailable()) }
        deviceObj.attrs["shizukuHasPermission"] = PyVal.NativeFunc("shizukuHasPermission") { _, _ -> PyVal.BoolVal(bridge.shizukuAvailable()) }
        deviceObj.attrs["deviceInfoJson"] = PyVal.NativeFunc("deviceInfoJson") { _, _ -> PyVal.StrVal(bridge.deviceInfoJson()) }
        deviceObj.attrs["pluginFilesDir"] = PyVal.NativeFunc("pluginFilesDir") { _, _ -> PyVal.StrVal(context.filesDir.absolutePath) }

        val api = PyVal.ObjectVal("DolphyApi")
        api.attrs["getDevice"] = PyVal.NativeFunc("getDevice") { _, _ -> deviceObj }
        api.attrs["getAndroid"] = PyVal.NativeFunc("getAndroid") { _, _ -> deviceObj }
        deviceObj.attrs["wifiIsEnabled"]?.let { api.attrs["wifiIsEnabled"] = it }
        deviceObj.attrs["wifiScanResultsJson"]?.let { api.attrs["wifiScanResultsJson"] = it }
        deviceObj.attrs["pluginFilesDir"]?.let { api.attrs["pluginFilesDir"] = it }
        api.attrs["toast"] = PyVal.NativeFunc("toast") { a, _ ->
            val msg = pyToString(a.firstOrNull() ?: PyVal.StrVal(""))
            lastToast = msg
            Handler(Looper.getMainLooper()).post { Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
            PyVal.NoneVal
        }
        api.attrs["copyToClipboard"] = PyVal.NativeFunc("copyToClipboard") { a, _ ->
            val text = pyToString(a.firstOrNull() ?: PyVal.StrVal(""))
            Handler(Looper.getMainLooper()).post {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("Dolphy", text))
            }
            lastToast = "Copied to clipboard"
            PyVal.NoneVal
        }
        api.attrs["refresh"] = PyVal.NativeFunc("refresh") { _, _ -> onRefreshRequested(); PyVal.NoneVal }
        api.attrs["bleStartScan"] = PyVal.NativeFunc("bleStartScan") { a, _ ->
            val scanId = pyToString(a.getOrNull(0) ?: PyVal.StrVal(plugin.manifest.id))
            val cb = a.getOrNull(1)
            val maxResults = a.getOrNull(3)?.let { toLong(it).toInt() } ?: 128
            val started = bridge.bleStartScan(scanId, { payload ->
                if (cb != null) {
                    runCatching {
                        stepBudget = 25_000
                        callCallable(cb, listOf(PyVal.StrVal(payload)), emptyMap())
                    }
                }
            }, maxResults)
            PyVal.BoolVal(started)
        }
        api.attrs["bleStopScan"] = PyVal.NativeFunc("bleStopScan") { a, _ ->
            val scanId = pyToString(a.getOrNull(0) ?: PyVal.StrVal(plugin.manifest.id))
            bridge.bleStopScan(scanId)
            PyVal.NoneVal
        }
        api.attrs["registerSettings"] = PyVal.NativeFunc("registerSettings") { _, _ -> PyVal.NoneVal }
        api.attrs["shellExec"] = PyVal.NativeFunc("shellExec") { a, _ ->
            PyVal.StrVal(bridge.executePrivilegedShell("shell", pyToString(a.firstOrNull() ?: PyVal.StrVal(""))))
        }
        api.attrs["shizukuExec"] = PyVal.NativeFunc("shizukuExec") { a, _ ->
            PyVal.StrVal(bridge.executePrivilegedShell("shizuku", pyToString(a.firstOrNull() ?: PyVal.StrVal(""))))
        }
        api.attrs["rootExec"] = PyVal.NativeFunc("rootExec") { a, _ ->
            PyVal.StrVal(bridge.executePrivilegedShell("root", pyToString(a.firstOrNull() ?: PyVal.StrVal(""))))
        }
        api.attrs["smartExec"] = PyVal.NativeFunc("smartExec") { a, _ ->
            val cmd = pyToString(a.firstOrNull() ?: PyVal.StrVal(""))
            val mode = when {
                bridge.rootAvailable() -> "root"
                bridge.shizukuAvailable() -> "shizuku"
                else -> "shell"
            }
            PyVal.StrVal(bridge.executePrivilegedShell(mode, cmd))
        }
        return api
    }

    private fun runSafeShell(cmd: String): String {
        val trimmed = cmd.trim()
        if (trimmed.isEmpty()) return ""
        return runCatching {
            val proc = ProcessBuilder("sh", "-c", trimmed)
                .redirectErrorStream(true)
                .start()
            val out = proc.inputStream.bufferedReader().readText()
            proc.waitFor()
            out.take(4096)
        }.getOrElse { "Error: ${it.message}" }
    }

    private fun registerCallback(cb: PyVal?, prefix: String): String {
        val id = "${prefix}_${++callbackSeq}"
        if (cb != null) {
            callbacks[id] = cb
        }
        return id
    }

    private fun buildUiObject(): PyVal.ObjectVal {
        val ui = PyVal.ObjectVal("UiBuilder")

        fun extractChildren(raw: PyVal?): List<DolphyUiNode> {
            return when (raw) {
                is PyVal.ListVal -> raw.items.mapNotNull { toUiNodeOrNull(it) }
                is PyVal.UiNodeVal -> listOf(raw.node)
                else -> emptyList()
            }
        }

        ui.attrs["scaffold"] = PyVal.NativeFunc("scaffold") { a, kw ->
            val title = pyToString(kw["title"] ?: a.getOrNull(0) ?: PyVal.StrVal(plugin.manifest.name))
            val contentVal = kw["content"] ?: a.getOrNull(1)
            val contentNode = contentVal?.let { toUiNode(it) } ?: DolphyUiNode.TextNode("")
            val actions = (kw["actions"] as? PyVal.ListVal)?.items?.mapNotNull { toUiNodeOrNull(it) }.orEmpty()
            val nodes = buildList {
                if (actions.isNotEmpty()) add(DolphyUiNode.RowNode(actions))
                add(contentNode)
            }
            PyVal.UiNodeVal(DolphyUiNode.CardNode(title = title, children = nodes))
        }

        ui.attrs["column"] = PyVal.NativeFunc("column") { a, kw ->
            val children = extractChildren(kw["children"] ?: a.firstOrNull())
            PyVal.UiNodeVal(DolphyUiNode.ColumnNode(children))
        }
        ui.attrs["column"]?.let {
            ui.attrs["lazy_column"] = it
            ui.attrs["segmented_list"] = it
        }

        ui.attrs["row"] = PyVal.NativeFunc("row") { a, kw ->
            val children = extractChildren(kw["children"] ?: a.firstOrNull())
            PyVal.UiNodeVal(DolphyUiNode.RowNode(children))
        }
        ui.attrs["row"]?.let {
            ui.attrs["lazy_row"] = it
            ui.attrs["button_group"] = it
        }

        ui.attrs["card"] = PyVal.NativeFunc("card") { a, kw ->
            val children = extractChildren(kw["children"] ?: a.firstOrNull())
            val title = kw["title"]?.let { pyToString(it) }
            PyVal.UiNodeVal(DolphyUiNode.CardNode(title = title, children = children))
        }

        ui.attrs["text"] = PyVal.NativeFunc("text") { a, kw ->
            val text = pyToString(kw["text"] ?: a.getOrNull(0) ?: PyVal.StrVal(""))
            val style = pyToString(kw["style"] ?: a.getOrNull(1) ?: PyVal.StrVal("bodyMedium"))
            val isTitle = style.contains("title", ignoreCase = true) || style.contains("headline", ignoreCase = true)
            PyVal.UiNodeVal(DolphyUiNode.TextNode(text = text, isTitle = isTitle))
        }

        ui.attrs["log_panel"] = PyVal.NativeFunc("log_panel") { a, kw ->
            val text = pyToString(kw["text"] ?: a.getOrNull(0) ?: PyVal.StrVal(""))
            val maxH = (kw["max_height"] ?: a.getOrNull(1))?.let { toDouble(it).toInt() } ?: 220
            PyVal.UiNodeVal(DolphyUiNode.LogPanelNode(text = text, maxHeightDp = maxH.coerceIn(80, 480)))
        }

        ui.attrs["button"] = PyVal.NativeFunc("button") { a, kw ->
            val label = pyToString(kw["text"] ?: kw["label"] ?: a.getOrNull(0) ?: PyVal.StrVal("Run"))
            val cb = kw["on_click"] ?: a.getOrNull(1)
            val enabled = isTruthy(kw["enabled"] ?: PyVal.BoolVal(true))
            val id = registerCallback(cb, "btn")
            PyVal.UiNodeVal(DolphyUiNode.ButtonNode(id = id, label = label, enabled = enabled))
        }
        ui.attrs["button"]?.let { ui.attrs["bounce_button"] = it }
        ui.attrs["top_action"] = PyVal.NativeFunc("top_action") { a, kw ->
            val label = pyToString(kw["label"] ?: kw["icon"] ?: a.getOrNull(0) ?: PyVal.StrVal("Action"))
            val cb = kw["on_click"] ?: a.getOrNull(1)
            val id = registerCallback(cb, "top")
            PyVal.UiNodeVal(DolphyUiNode.ButtonNode(id = id, label = label))
        }
        ui.attrs["top_action"]?.let { ui.attrs["icon_button"] = it }

        ui.attrs["switch"] = PyVal.NativeFunc("switch") { a, kw ->
            // Real Dolphy signature: switch(checked=False, on_change=None, title="", subtitle="", enabled=True)
            val firstArgIsLabel = kw["checked"] == null && kw["value"] == null && kw["title"] == null && a.getOrNull(0) is PyVal.StrVal
            val checked = if (firstArgIsLabel) {
                isTruthy(a.getOrNull(1) ?: PyVal.BoolVal(false))
            } else {
                isTruthy(kw["checked"] ?: kw["value"] ?: a.getOrNull(0) ?: PyVal.BoolVal(false))
            }
            val label = pyToString(
                kw["title"] ?: kw["label"]
                    ?: (if (firstArgIsLabel) a.getOrNull(0) else a.getOrNull(2))
                    ?: PyVal.StrVal("Toggle")
            )
            val subtitle = kw["subtitle"]?.let { pyToString(it) }?.takeIf { it.isNotBlank() }
            val enabled = isTruthy(kw["enabled"] ?: PyVal.BoolVal(true))
            val cb = kw["on_change"] ?: kw["on_checked_change"]
                ?: (if (firstArgIsLabel) a.getOrNull(2) else a.getOrNull(1))
            val id = registerCallback(cb, "sw")
            PyVal.UiNodeVal(
                DolphyUiNode.SwitchNode(
                    id = id,
                    label = label,
                    checked = checked,
                    subtitle = subtitle,
                    enabled = enabled
                )
            )
        }
        ui.attrs["switch"]?.let { ui.attrs["checkbox"] = it }

        ui.attrs["slider"] = PyVal.NativeFunc("slider") { a, kw ->
            // Real Dolphy signature: slider(value=0, on_change=None, minimum=0, maximum=100, title="", steps=0)
            val value = toDouble(kw["value"] ?: a.getOrNull(0) ?: PyVal.FloatVal(0.0)).toFloat()
            val cb = kw["on_change"] ?: a.getOrNull(1)
            val minV = toDouble(kw["minimum"] ?: kw["min"] ?: a.getOrNull(2) ?: PyVal.FloatVal(0.0)).toFloat()
            val maxV = toDouble(kw["maximum"] ?: kw["max"] ?: a.getOrNull(3) ?: PyVal.FloatVal(100.0)).toFloat()
            val title = pyToString(kw["title"] ?: kw["label"] ?: a.getOrNull(4) ?: PyVal.StrVal(""))
            val steps = (kw["steps"] ?: a.getOrNull(5))?.let { toDouble(it).toInt() } ?: 0
            val id = registerCallback(cb, "sl")
            PyVal.UiNodeVal(
                DolphyUiNode.SliderNode(
                    id = id,
                    label = title,
                    value = value.coerceIn(minV, maxV),
                    min = minV,
                    max = maxV.coerceAtLeast(minV + 1f),
                    steps = steps.coerceAtLeast(0)
                )
            )
        }

        ui.attrs["text_field"] = PyVal.NativeFunc("text_field") { a, kw ->
            val value = pyToString(kw["value"] ?: a.getOrNull(0) ?: PyVal.StrVal(""))
            val label = pyToString(kw["label"] ?: kw["placeholder"] ?: a.getOrNull(1) ?: PyVal.StrVal("Input"))
            val cb = kw["on_change"] ?: a.getOrNull(2)
            val id = registerCallback(cb, "tf")
            val current = (stateDict.map[id] as? PyVal.StrVal)?.v ?: value
            PyVal.UiNodeVal(DolphyUiNode.TextFieldNode(id = id, label = label, value = current))
        }

        ui.attrs["dropdown"] = PyVal.NativeFunc("dropdown") { a, kw ->
            // Real Dolphy signature: dropdown(options, selected, on_select=None, label="", enabled=True)
            val options = (kw["options"] ?: a.getOrNull(0)) as? PyVal.ListVal
            val optList = options?.items?.map { pyToString(it) }.orEmpty()
            val rawSel = kw["selected"] ?: a.getOrNull(1)
            val selectedIndex = when (rawSel) {
                is PyVal.IntVal -> rawSel.v.toInt().coerceIn(0, (optList.size - 1).coerceAtLeast(0))
                is PyVal.FloatVal -> rawSel.v.toInt().coerceIn(0, (optList.size - 1).coerceAtLeast(0))
                else -> {
                    val s = pyToString(rawSel ?: PyVal.StrVal(""))
                    val idx = optList.indexOf(s)
                    if (idx >= 0) idx else (s.toIntOrNull() ?: 0).coerceIn(0, (optList.size - 1).coerceAtLeast(0))
                }
            }
            val label = pyToString(kw["label"] ?: kw["title"] ?: a.getOrNull(3) ?: PyVal.StrVal("Select"))
            val enabled = isTruthy(kw["enabled"] ?: PyVal.BoolVal(true))
            val cb = kw["on_select"] ?: a.getOrNull(2)
            val id = registerCallback(cb, "dd")
            PyVal.UiNodeVal(
                DolphyUiNode.DropdownNode(
                    id = id,
                    label = label,
                    options = optList,
                    selectedIndex = selectedIndex,
                    enabled = enabled
                )
            )
        }

        ui.attrs["function_row"] = PyVal.NativeFunc("function_row") { a, kw ->
            val title = pyToString(kw["title"] ?: a.getOrNull(0) ?: PyVal.StrVal(""))
            val sub = pyToString(kw["subtitle"] ?: kw["description"] ?: a.getOrNull(1)?.takeIf { it is PyVal.StrVal } ?: PyVal.StrVal(""))
            val cb = kw["on_click"] ?: a.getOrNull(1)?.takeIf { it !is PyVal.StrVal }
            val children = mutableListOf<DolphyUiNode>(
                DolphyUiNode.TextNode(title, isTitle = true)
            )
            if (sub.isNotBlank()) children += DolphyUiNode.TextNode(sub)
            if (cb != null && cb !is PyVal.NoneVal) {
                val id = registerCallback(cb, "fnrow")
                children += DolphyUiNode.ButtonNode(id = id, label = "Open $title")
            }
            PyVal.UiNodeVal(DolphyUiNode.CardNode(children = children))
        }

        ui.attrs["function_row"]?.let { ui.attrs["settings_row"] = it }
        ui.attrs["chip"] = PyVal.NativeFunc("chip") { a, kw ->
            val label = pyToString(kw["text"] ?: kw["label"] ?: a.getOrNull(0) ?: PyVal.StrVal(""))
            val selected = isTruthy(kw["selected"] ?: a.getOrNull(1) ?: PyVal.BoolVal(false))
            val cb = kw["on_click"] ?: a.getOrNull(2)
            if (cb != null && cb !is PyVal.NoneVal) {
                val id = registerCallback(cb, "chip")
                PyVal.UiNodeVal(DolphyUiNode.ButtonNode(id = id, label = if (selected) "✓ $label" else label))
            } else {
                PyVal.UiNodeVal(DolphyUiNode.TextNode(if (selected) "[$label]" else label, isMonospace = true))
            }
        }
        ui.attrs["divider"] = PyVal.NativeFunc("divider") { _, _ -> PyVal.UiNodeVal(DolphyUiNode.DividerNode) }
        ui.attrs["spacer"] = PyVal.NativeFunc("spacer") { _, _ -> PyVal.UiNodeVal(DolphyUiNode.TextNode("")) }
        ui.attrs["spacer"]?.let { ui.attrs["empty"] = it }
        ui.attrs["icon"] = PyVal.NativeFunc("icon") { _, _ -> PyVal.UiNodeVal(DolphyUiNode.TextNode("")) }
        ui.attrs["circular_progress"] = PyVal.NativeFunc("circular_progress") { _, _ -> PyVal.UiNodeVal(DolphyUiNode.ProgressNode("Working...")) }
        ui.attrs["linear_progress"] = PyVal.NativeFunc("linear_progress") { a, kw ->
            val prog = (kw["progress"] ?: a.firstOrNull())?.let { toDouble(it).toFloat() }
            PyVal.UiNodeVal(DolphyUiNode.ProgressNode(progress = prog))
        }
        ui.attrs["linear_progress"]?.let { ui.attrs["wavy_progress"] = it }

        return ui
    }

    private fun pyToJavaArg(v: PyVal): Any? = when (v) {
        is PyVal.NoneVal -> null
        is PyVal.BoolVal -> v.v
        is PyVal.IntVal -> v.v.toInt()
        is PyVal.FloatVal -> v.v
        is PyVal.StrVal -> v.v
        else -> pyToString(v)
    }

    private fun javaToPy(v: Any?): PyVal = when (v) {
        null -> PyVal.NoneVal
        is Boolean -> PyVal.BoolVal(v)
        is Int -> PyVal.IntVal(v.toLong())
        is Long -> PyVal.IntVal(v)
        is Float -> PyVal.FloatVal(v.toDouble())
        is Double -> PyVal.FloatVal(v)
        is String -> PyVal.StrVal(v)
        else -> PyVal.StrVal(v.toString())
    }

    private fun toUiNodeOrNull(v: PyVal): DolphyUiNode? = (v as? PyVal.UiNodeVal)?.node

    private fun toUiNode(v: PyVal): DolphyUiNode = when (v) {
        is PyVal.UiNodeVal -> v.node
        is PyVal.ListVal -> DolphyUiNode.ColumnNode(v.items.mapNotNull { toUiNodeOrNull(it) })
        else -> DolphyUiNode.TextNode(pyToString(v))
    }

    // --- Execution Engine ---

    private fun tick() {
        if (--stepBudget <= 0) throw PyRuntimeException("Execution step limit exceeded")
    }

    private fun execBlock(stmts: List<Stmt>, env: Env) {
        for (s in stmts) {
            tick()
            execStmt(s, env)
        }
    }

    private fun execStmt(stmt: Stmt, env: Env) {
        when (stmt) {
            is Stmt.Pass -> Unit
            is Stmt.Break -> throw BreakSignal()
            is Stmt.Continue -> throw ContinueSignal()
            is Stmt.Return -> throw ReturnSignal(stmt.value?.let { evalExpr(it, env) } ?: PyVal.NoneVal)
            is Stmt.ExprStmt -> evalExpr(stmt.expr, env)
            is Stmt.Assign -> {
                val rhs = evalExpr(stmt.value, env)
                when (val t = stmt.target) {
                    is AssignTarget.Var -> {
                        val cur = env.get(t.name) ?: PyVal.IntVal(0)
                        val next = applyAugAssign(stmt.op, cur, rhs)
                        env.assign(t.name, next)
                    }
                    is AssignTarget.Attr -> {
                        val obj = evalExpr(t.obj, env)
                        if (obj is PyVal.ObjectVal) {
                            val cur = obj.attrs[t.attr] ?: PyVal.IntVal(0)
                            obj.attrs[t.attr] = applyAugAssign(stmt.op, cur, rhs)
                        }
                    }
                    is AssignTarget.Index -> {
                        val obj = evalExpr(t.obj, env)
                        val idx = evalExpr(t.index, env)
                        when (obj) {
                            is PyVal.ListVal -> {
                                val i = toLong(idx).toInt()
                                if (i in obj.items.indices) obj.items[i] = applyAugAssign(stmt.op, obj.items[i], rhs)
                            }
                            is PyVal.DictVal -> {
                                val k = pyToString(idx)
                                obj.map[k] = applyAugAssign(stmt.op, obj.map[k] ?: PyVal.IntVal(0), rhs)
                            }
                            else -> Unit
                        }
                    }
                }
            }
            is Stmt.If -> {
                for ((cond, body) in stmt.branches) {
                    if (isTruthy(evalExpr(cond, env))) {
                        execBlock(body, env)
                        return
                    }
                }
                execBlock(stmt.elseBody, env)
            }
            is Stmt.For -> {
                val iterVal = evalExpr(stmt.iter, env)
                val seq: List<PyVal> = when (iterVal) {
                    is PyVal.ListVal -> iterVal.items.toList()
                    is PyVal.DictVal -> iterVal.map.keys.map { PyVal.StrVal(it) }
                    is PyVal.StrVal -> iterVal.v.map { PyVal.StrVal(it.toString()) }
                    else -> emptyList()
                }
                for (item in seq) {
                    tick()
                    env.set(stmt.target, item)
                    try {
                        execBlock(stmt.body, env)
                    } catch (_: BreakSignal) {
                        break
                    } catch (_: ContinueSignal) {
                        continue
                    }
                }
            }
            is Stmt.While -> {
                var guard = 0
                while (isTruthy(evalExpr(stmt.cond, env)) && guard++ < 2000) {
                    tick()
                    try {
                        execBlock(stmt.body, env)
                    } catch (_: BreakSignal) {
                        break
                    } catch (_: ContinueSignal) {
                        continue
                    }
                }
            }
            is Stmt.Try -> {
                try {
                    execBlock(stmt.tryBody, env)
                } catch (r: ReturnSignal) {
                    execBlock(stmt.finallyBody, env)
                    throw r
                } catch (e: Throwable) {
                    if (stmt.exceptVar != null) {
                        env.set(stmt.exceptVar, PyVal.StrVal(e.message ?: "Error"))
                    }
                    execBlock(stmt.exceptBody, env)
                }
                if (stmt.finallyBody.isNotEmpty()) execBlock(stmt.finallyBody, env)
            }
            is Stmt.FuncDef -> {
                env.set(stmt.name, PyVal.FuncVal(stmt.name, stmt.params, stmt.body, env))
            }
            is Stmt.ClassDef -> {
                val clsEnv = Env(env)
                execBlock(stmt.body, clsEnv)
                val clsObj = PyVal.ObjectVal(stmt.name, nativeTag = "CLASS_DEF")
                for (baseName in stmt.bases) {
                    val base = env.get(baseName)
                    if (base is PyVal.ObjectVal) {
                        clsObj.attrs.putAll(base.attrs)
                    }
                }
                clsObj.attrs.putAll(clsEnv.vars)
                env.set(stmt.name, clsObj)
            }
        }
    }

    private fun instantiateClass(cls: PyVal.ObjectVal, args: List<PyVal>, kw: Map<String, PyVal>): PyVal.ObjectVal {
        val inst = PyVal.ObjectVal(cls.className)
        inst.attrs.putAll(cls.attrs)
        val initFn = inst.attrs["__init__"]
        if (initFn is PyVal.FuncVal) {
            callCallable(initFn.copy(boundSelf = inst), args, kw)
        }
        return inst
    }

    private fun callCallable(callee: PyVal, posArgs: List<PyVal>, kwArgs: Map<String, PyVal>): PyVal {
        tick()
        return when (callee) {
            is PyVal.NativeFunc -> callee.fn(posArgs, kwArgs)
            is PyVal.ObjectVal -> {
                if (callee.nativeTag == "CLASS_DEF") instantiateClass(callee, posArgs, kwArgs)
                else PyVal.NoneVal
            }
            is PyVal.FuncVal -> {
                val fnEnv = Env(callee.closure)
                val allPos = if (callee.boundSelf != null) listOf(callee.boundSelf) + posArgs else posArgs
                callee.params.forEachIndexed { idx, (pName, defExpr) ->
                    val valForParam = when {
                        idx < allPos.size -> allPos[idx]
                        pName in kwArgs -> kwArgs[pName] ?: PyVal.NoneVal
                        defExpr != null -> evalExpr(defExpr, callee.closure)
                        else -> PyVal.NoneVal
                    }
                    fnEnv.set(pName, valForParam)
                }
                try {
                    execBlock(callee.body, fnEnv)
                    PyVal.NoneVal
                } catch (r: ReturnSignal) {
                    r.value
                }
            }
            else -> PyVal.NoneVal
        }
    }

    private fun evalExpr(expr: Expr, env: Env): PyVal {
        tick()
        return when (expr) {
            is Expr.Lit -> expr.v
            is Expr.FString -> evalFString(expr.raw, env)
            is Expr.Var -> env.get(expr.name) ?: PyVal.NoneVal
            is Expr.ListExpr -> PyVal.ListVal(expr.items.map { evalExpr(it, env) }.toMutableList())
            is Expr.DictExpr -> {
                val m = linkedMapOf<String, PyVal>()
                for ((k, v) in expr.pairs) {
                    m[pyToString(evalExpr(k, env))] = evalExpr(v, env)
                }
                PyVal.DictVal(m)
            }
            is Expr.Lambda -> PyVal.FuncVal(
                "<lambda>",
                expr.params.map { it to null },
                listOf(Stmt.Return(expr.body)),
                env
            )
            is Expr.Unary -> {
                val v = evalExpr(expr.right, env)
                when (expr.op) {
                    "not" -> PyVal.BoolVal(!isTruthy(v))
                    "-" -> when (v) {
                        is PyVal.IntVal -> PyVal.IntVal(-v.v)
                        is PyVal.FloatVal -> PyVal.FloatVal(-v.v)
                        else -> PyVal.IntVal(0)
                    }
                    else -> v
                }
            }
            is Expr.Ternary -> if (isTruthy(evalExpr(expr.cond, env))) evalExpr(expr.ifTrue, env) else evalExpr(expr.ifFalse, env)
            is Expr.Binary -> {
                if (expr.op == "and") {
                    val l = evalExpr(expr.left, env)
                    return if (!isTruthy(l)) l else evalExpr(expr.right, env)
                }
                if (expr.op == "or") {
                    val l = evalExpr(expr.left, env)
                    return if (isTruthy(l)) l else evalExpr(expr.right, env)
                }
                val l = evalExpr(expr.left, env)
                val r = evalExpr(expr.right, env)
                evalBinary(expr.op, l, r)
            }
            is Expr.Attr -> {
                val obj = evalExpr(expr.obj, env)
                resolveAttr(obj, expr.name)
            }
            is Expr.Index -> {
                val obj = evalExpr(expr.obj, env)
                val idx = evalExpr(expr.idx, env)
                when (obj) {
                    is PyVal.ListVal -> {
                        var i = toLong(idx).toInt()
                        if (i < 0) i += obj.items.size
                        obj.items.getOrElse(i) { PyVal.NoneVal }
                    }
                    is PyVal.DictVal -> obj.map[pyToString(idx)] ?: PyVal.NoneVal
                    is PyVal.StrVal -> {
                        var i = toLong(idx).toInt()
                        if (i < 0) i += obj.v.length
                        if (i in obj.v.indices) PyVal.StrVal(obj.v[i].toString()) else PyVal.StrVal("")
                    }
                    else -> PyVal.NoneVal
                }
            }
            is Expr.Slice -> {
                val obj = evalExpr(expr.obj, env)
                val len = when (obj) {
                    is PyVal.ListVal -> obj.items.size
                    is PyVal.StrVal -> obj.v.length
                    else -> 0
                }
                var s = expr.start?.let { toLong(evalExpr(it, env)).toInt() } ?: 0
                var e = expr.end?.let { toLong(evalExpr(it, env)).toInt() } ?: len
                if (s < 0) s += len
                if (e < 0) e += len
                s = s.coerceIn(0, len)
                e = e.coerceIn(s, len)
                when (obj) {
                    is PyVal.ListVal -> PyVal.ListVal(obj.items.subList(s, e).toMutableList())
                    is PyVal.StrVal -> PyVal.StrVal(obj.v.substring(s, e))
                    else -> PyVal.NoneVal
                }
            }
            is Expr.Call -> {
                val callee = evalExpr(expr.callee, env)
                val pos = mutableListOf<PyVal>()
                val kw = linkedMapOf<String, PyVal>()
                for ((name, argExpr) in expr.args) {
                    val v = evalExpr(argExpr, env)
                    if (name == null) pos += v else kw[name] = v
                }
                callCallable(callee, pos, kw)
            }
        }
    }

    private fun resolveAttr(obj: PyVal, name: String): PyVal = when (obj) {
        is PyVal.ObjectVal -> {
            val v = obj.attrs[name]
            if (v is PyVal.FuncVal) v.copy(boundSelf = obj) else (v ?: PyVal.NoneVal)
        }
        is PyVal.DictVal -> when (name) {
            "get" -> PyVal.NativeFunc("get") { a, _ ->
                val k = pyToString(a.getOrNull(0) ?: PyVal.StrVal(""))
                obj.map[k] ?: a.getOrNull(1) ?: PyVal.NoneVal
            }
            "keys" -> PyVal.NativeFunc("keys") { _, _ -> PyVal.ListVal(obj.map.keys.map { PyVal.StrVal(it) }.toMutableList()) }
            "values" -> PyVal.NativeFunc("values") { _, _ -> PyVal.ListVal(obj.map.values.toMutableList()) }
            "items" -> PyVal.NativeFunc("items") { _, _ ->
                PyVal.ListVal(obj.map.entries.map { PyVal.ListVal(mutableListOf(PyVal.StrVal(it.key), it.value)) }.toMutableList())
            }
            "update" -> PyVal.NativeFunc("update") { a, _ ->
                val other = a.firstOrNull() as? PyVal.DictVal
                if (other != null) obj.map.putAll(other.map)
                PyVal.NoneVal
            }
            else -> obj.map[name] ?: PyVal.NoneVal
        }
        is PyVal.ListVal -> when (name) {
            "append" -> PyVal.NativeFunc("append") { a, _ -> if (a.isNotEmpty()) obj.items.add(a[0]); PyVal.NoneVal }
            "extend" -> PyVal.NativeFunc("extend") { a, _ ->
                (a.firstOrNull() as? PyVal.ListVal)?.let { obj.items.addAll(it.items) }
                PyVal.NoneVal
            }
            "clear" -> PyVal.NativeFunc("clear") { _, _ -> obj.items.clear(); PyVal.NoneVal }
            else -> PyVal.NoneVal
        }
        is PyVal.StrVal -> when (name) {
            "strip" -> PyVal.NativeFunc("strip") { _, _ -> PyVal.StrVal(obj.v.trim()) }
            "lower" -> PyVal.NativeFunc("lower") { _, _ -> PyVal.StrVal(obj.v.lowercase()) }
            "upper" -> PyVal.NativeFunc("upper") { _, _ -> PyVal.StrVal(obj.v.uppercase()) }
            "split" -> PyVal.NativeFunc("split") { a, _ ->
                val sep = a.firstOrNull()?.let { pyToString(it) }
                val parts = if (sep.isNullOrEmpty()) obj.v.trim().split(Regex("\\s+")) else obj.v.split(sep)
                PyVal.ListVal(parts.map { PyVal.StrVal(it) }.toMutableList())
            }
            "join" -> PyVal.NativeFunc("join") { a, _ ->
                val items = (a.firstOrNull() as? PyVal.ListVal)?.items?.map { pyToString(it) }.orEmpty()
                PyVal.StrVal(items.joinToString(obj.v))
            }
            "replace" -> PyVal.NativeFunc("replace") { a, _ ->
                val old = pyToString(a.getOrNull(0) ?: PyVal.StrVal(""))
                val nw = pyToString(a.getOrNull(1) ?: PyVal.StrVal(""))
                PyVal.StrVal(obj.v.replace(old, nw))
            }
            "startswith" -> PyVal.NativeFunc("startswith") { a, _ -> PyVal.BoolVal(obj.v.startsWith(pyToString(a.firstOrNull() ?: PyVal.StrVal("")))) }
            "endswith" -> PyVal.NativeFunc("endswith") { a, _ -> PyVal.BoolVal(obj.v.endsWith(pyToString(a.firstOrNull() ?: PyVal.StrVal("")))) }
            "splitlines" -> PyVal.NativeFunc("splitlines") { _, _ -> PyVal.ListVal(obj.v.lines().map { PyVal.StrVal(it) }.toMutableList()) }
            "format" -> PyVal.NativeFunc("format") { a, _ ->
                var out = obj.v
                a.forEach { out = out.replaceFirst("{}", pyToString(it)) }
                PyVal.StrVal(out)
            }
            else -> PyVal.NoneVal
        }
        else -> PyVal.NoneVal
    }

    private fun evalFString(raw: String, env: Env): PyVal.StrVal {
        val sb = StringBuilder()
        var i = 0
        while (i < raw.length) {
            if (raw[i] == '{' && i + 1 < raw.length && raw[i + 1] != '{') {
                val end = findMatchingBrace(raw, i)
                if (end > i) {
                    val inner = raw.substring(i + 1, end).substringBefore(':')
                    val v = runCatching { evalExpr(parseExpr(inner), env) }.getOrDefault(PyVal.StrVal(""))
                    sb.append(pyToString(v))
                    i = end + 1
                    continue
                }
            }
            sb.append(raw[i])
            i++
        }
        return PyVal.StrVal(sb.toString())
    }

    private fun findMatchingBrace(s: String, start: Int): Int {
        var depth = 0
        for (i in start until s.length) {
            if (s[i] == '{') depth++
            else if (s[i] == '}') {
                depth--
                if (depth == 0) return i
            }
        }
        return -1
    }

    private fun applyAugAssign(op: String, cur: PyVal, rhs: PyVal): PyVal = when (op) {
        "+=" -> evalBinary("+", cur, rhs)
        "-=" -> evalBinary("-", cur, rhs)
        "*=" -> evalBinary("*", cur, rhs)
        "/=" -> evalBinary("/", cur, rhs)
        else -> rhs
    }

    private fun evalBinary(op: String, l: PyVal, r: PyVal): PyVal = when (op) {
        "+" -> when {
            l is PyVal.StrVal || r is PyVal.StrVal -> PyVal.StrVal(pyToString(l) + pyToString(r))
            l is PyVal.ListVal && r is PyVal.ListVal -> PyVal.ListVal((l.items + r.items).toMutableList())
            l is PyVal.FloatVal || r is PyVal.FloatVal -> PyVal.FloatVal(toDouble(l) + toDouble(r))
            else -> PyVal.IntVal(toLong(l) + toLong(r))
        }
        "-" -> if (l is PyVal.FloatVal || r is PyVal.FloatVal) PyVal.FloatVal(toDouble(l) - toDouble(r)) else PyVal.IntVal(toLong(l) - toLong(r))
        "*" -> when {
            l is PyVal.StrVal && r is PyVal.IntVal -> PyVal.StrVal(l.v.repeat(r.v.toInt().coerceIn(0, 500)))
            l is PyVal.FloatVal || r is PyVal.FloatVal -> PyVal.FloatVal(toDouble(l) * toDouble(r))
            else -> PyVal.IntVal(toLong(l) * toLong(r))
        }
        "/" -> PyVal.FloatVal(toDouble(l) / toDouble(r).let { if (it == 0.0) 1.0 else it })
        "//" -> PyVal.IntVal(toLong(l) / toLong(r).let { if (it == 0L) 1L else it })
        "%" -> PyVal.IntVal(toLong(l) % toLong(r).let { if (it == 0L) 1L else it })
        "==" -> PyVal.BoolVal(pyEquals(l, r))
        "!=" -> PyVal.BoolVal(!pyEquals(l, r))
        "is" -> PyVal.BoolVal(l === r || (l is PyVal.NoneVal && r is PyVal.NoneVal))
        "is not" -> PyVal.BoolVal(!(l is PyVal.NoneVal && r is PyVal.NoneVal))
        "<" -> PyVal.BoolVal(toDouble(l) < toDouble(r))
        "<=" -> PyVal.BoolVal(toDouble(l) <= toDouble(r))
        ">" -> PyVal.BoolVal(toDouble(l) > toDouble(r))
        ">=" -> PyVal.BoolVal(toDouble(l) >= toDouble(r))
        "in" -> PyVal.BoolVal(pyContains(r, l))
        "not in" -> PyVal.BoolVal(!pyContains(r, l))
        else -> PyVal.NoneVal
    }

    private fun pyContains(container: PyVal, item: PyVal): Boolean = when (container) {
        is PyVal.ListVal -> container.items.any { pyEquals(it, item) }
        is PyVal.DictVal -> container.map.containsKey(pyToString(item))
        is PyVal.StrVal -> container.v.contains(pyToString(item))
        else -> false
    }

    private fun pyEquals(a: PyVal, b: PyVal): Boolean = when {
        a is PyVal.NoneVal && b is PyVal.NoneVal -> true
        a is PyVal.BoolVal && b is PyVal.BoolVal -> a.v == b.v
        (a is PyVal.IntVal || a is PyVal.FloatVal) && (b is PyVal.IntVal || b is PyVal.FloatVal) -> toDouble(a) == toDouble(b)
        a is PyVal.StrVal && b is PyVal.StrVal -> a.v == b.v
        else -> a == b
    }

    private fun isTruthy(v: PyVal): Boolean = when (v) {
        is PyVal.NoneVal -> false
        is PyVal.BoolVal -> v.v
        is PyVal.IntVal -> v.v != 0L
        is PyVal.FloatVal -> v.v != 0.0
        is PyVal.StrVal -> v.v.isNotEmpty()
        is PyVal.ListVal -> v.items.isNotEmpty()
        is PyVal.DictVal -> v.map.isNotEmpty()
        else -> true
    }

    private fun toLong(v: PyVal): Long = when (v) {
        is PyVal.IntVal -> v.v
        is PyVal.FloatVal -> v.v.toLong()
        is PyVal.BoolVal -> if (v.v) 1L else 0L
        is PyVal.StrVal -> v.v.trim().toLongOrNull() ?: 0L
        else -> 0L
    }

    private fun toDouble(v: PyVal): Double = when (v) {
        is PyVal.FloatVal -> v.v
        is PyVal.IntVal -> v.v.toDouble()
        is PyVal.BoolVal -> if (v.v) 1.0 else 0.0
        is PyVal.StrVal -> v.v.trim().toDoubleOrNull() ?: 0.0
        else -> 0.0
    }

    private fun pyToString(v: PyVal): String = when (v) {
        is PyVal.NoneVal -> "None"
        is PyVal.BoolVal -> if (v.v) "True" else "False"
        is PyVal.IntVal -> v.v.toString()
        is PyVal.FloatVal -> v.v.toString()
        is PyVal.StrVal -> v.v
        is PyVal.ListVal -> v.items.joinToString(", ", "[", "]") { pyToString(it) }
        is PyVal.DictVal -> v.map.entries.joinToString(", ", "{", "}") { "${it.key}: ${pyToString(it.value)}" }
        is PyVal.ObjectVal -> "<${v.className}>"
        is PyVal.FuncVal -> "<fn ${v.name}>"
        is PyVal.NativeFunc -> "<native ${v.name}>"
        is PyVal.UiNodeVal -> "<UiNode>"
    }

    private fun jsonStringToPy(s: String): PyVal {
        val trimmed = s.trim()
        return runCatching {
            when {
                trimmed.startsWith("{") -> jsonObjToPy(JSONObject(trimmed))
                trimmed.startsWith("[") -> jsonArrToPy(JSONArray(trimmed))
                else -> PyVal.StrVal(trimmed)
            }
        }.getOrElse { PyVal.DictVal(linkedMapOf()) }
    }

    private fun jsonObjToPy(o: JSONObject): PyVal.DictVal {
        val m = linkedMapOf<String, PyVal>()
        for (k in o.keys()) m[k] = jsonAnyToPy(o.get(k))
        return PyVal.DictVal(m)
    }

    private fun jsonArrToPy(a: JSONArray): PyVal.ListVal {
        val l = mutableListOf<PyVal>()
        for (i in 0 until a.length()) l += jsonAnyToPy(a.get(i))
        return PyVal.ListVal(l)
    }

    private fun jsonAnyToPy(v: Any?): PyVal = when (v) {
        null, JSONObject.NULL -> PyVal.NoneVal
        is Boolean -> PyVal.BoolVal(v)
        is Int -> PyVal.IntVal(v.toLong())
        is Long -> PyVal.IntVal(v)
        is Double -> PyVal.FloatVal(v)
        is JSONObject -> jsonObjToPy(v)
        is JSONArray -> jsonArrToPy(v)
        else -> PyVal.StrVal(v.toString())
    }

    private fun pyToJsonString(v: PyVal): String = when (v) {
        is PyVal.NoneVal -> "null"
        is PyVal.BoolVal -> v.v.toString()
        is PyVal.IntVal -> v.v.toString()
        is PyVal.FloatVal -> v.v.toString()
        is PyVal.StrVal -> JSONObject.quote(v.v)
        is PyVal.ListVal -> v.items.joinToString(",", "[", "]") { pyToJsonString(it) }
        is PyVal.DictVal -> v.map.entries.joinToString(",", "{", "}") { "${JSONObject.quote(it.key)}:${pyToJsonString(it.value)}" }
        else -> JSONObject.quote(pyToString(v))
    }

    // --- Preprocessing & Parser ---

    private data class Line(val indent: Int, val text: String)

    private fun preprocessLines(src: String): List<Line> {
        val rawLines = src.lines()
        val out = mutableListOf<Line>()
        var buf = StringBuilder()
        var bufIndent = 0
        var depth = 0
        var inTriple: String? = null

        for (raw in rawLines) {
            val cleaned = if (inTriple == null) stripLineComment(raw) else raw
            val trimmed = cleaned.trim()
            if (inTriple == null && trimmed.isEmpty() && depth == 0) continue

            if (buf.isEmpty()) {
                bufIndent = raw.takeWhile { it == ' ' || it == '\t' }.sumOf { if (it == '\t') 4 else 1 }
                buf.append(trimmed)
            } else {
                buf.append(' ').append(trimmed)
            }

            // Track brackets & triple quotes
            var i = 0
            while (i < trimmed.length) {
                val activeTriple = inTriple
                if (activeTriple != null) {
                    if (trimmed.startsWith(activeTriple, i)) {
                        inTriple = null
                        i += 3
                        continue
                    }
                    i++
                    continue
                }
                val ch = trimmed[i]
                if (trimmed.startsWith("\"\"\"", i) || trimmed.startsWith("'''", i)) {
                    inTriple = trimmed.substring(i, i + 3)
                    i += 3
                    continue
                }
                if (ch == '"' || ch == '\'') {
                    i = skipQuoted(trimmed, i, ch)
                    continue
                }
                when (ch) {
                    '(', '[', '{' -> depth++
                    ')', ']', '}' -> if (depth > 0) depth--
                }
                i++
            }

            if (depth == 0 && inTriple == null) {
                val joined = buf.toString().trim()
                if (joined.isNotEmpty() && !joined.startsWith("@")) {
                    out += Line(bufIndent, joined)
                }
                buf.clear()
            }
        }
        if (buf.isNotEmpty()) {
            out += Line(bufIndent, buf.toString().trim())
        }
        return out
    }

    private fun stripLineComment(line: String): String {
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            if (ch == '"' || ch == '\'') {
                i = skipQuoted(line, i, ch)
                continue
            }
            if (ch == '#') return line.substring(0, i)
            i++
        }
        return line
    }

    private fun skipQuoted(s: String, start: Int, q: Char): Int {
        var i = start + 1
        while (i < s.length) {
            if (s[i] == '\\') { i += 2; continue }
            if (s[i] == q) return i + 1
            i++
        }
        return s.length
    }

    private fun parseBlock(lines: List<Line>, startIdx: Int, minIndent: Int = 0): Pair<List<Stmt>, Int> {
        val stmts = mutableListOf<Stmt>()
        var i = startIdx
        val baseIndent = if (i < lines.size) lines[i].indent else minIndent
        while (i < lines.size) {
            val line = lines[i]
            if (line.indent < baseIndent || line.indent < minIndent) break
            val t = line.text
            when {
                t == "pass" -> { stmts += Stmt.Pass; i++ }
                t == "break" -> { stmts += Stmt.Break; i++ }
                t == "continue" -> { stmts += Stmt.Continue; i++ }
                t.startsWith("import ") || t.startsWith("from ") -> i++
                t == "return" -> { stmts += Stmt.Return(null); i++ }
                t.startsWith("return ") -> { stmts += Stmt.Return(parseExpr(t.removePrefix("return ").trim())); i++ }
                t.startsWith("def ") && t.endsWith(":") -> {
                    val sig = t.removePrefix("def ").dropLast(1).trim()
                    val name = sig.substringBefore('(').trim()
                    val paramsRaw = sig.substringAfter('(').substringBeforeLast(')')
                    val params = parseParams(paramsRaw)
                    val (body, nextI) = if (i + 1 < lines.size && lines[i + 1].indent > line.indent) {
                        parseBlock(lines, i + 1, line.indent + 1)
                    } else emptyList<Stmt>() to (i + 1)
                    stmts += Stmt.FuncDef(name, params, body)
                    i = nextI
                }
                t.startsWith("class ") && t.endsWith(":") -> {
                    val hdr = t.removePrefix("class ").dropLast(1).trim()
                    val name = hdr.substringBefore('(').trim()
                    val bases = if ('(' in hdr) hdr.substringAfter('(').substringBeforeLast(')').split(',').map { it.trim() }.filter { it.isNotEmpty() } else emptyList()
                    val (body, nextI) = if (i + 1 < lines.size && lines[i + 1].indent > line.indent) {
                        parseBlock(lines, i + 1, line.indent + 1)
                    } else emptyList<Stmt>() to (i + 1)
                    stmts += Stmt.ClassDef(name, bases, body)
                    i = nextI
                }
                t.startsWith("if ") && t.endsWith(":") -> {
                    val branches = mutableListOf<Pair<Expr, List<Stmt>>>()
                    var elseBody = emptyList<Stmt>()
                    val cond0 = parseExpr(t.removePrefix("if ").dropLast(1).trim())
                    val (b0, ni0) = parseBlock(lines, i + 1, line.indent + 1)
                    branches += cond0 to b0
                    var cur = ni0
                    while (cur < lines.size && lines[cur].indent == line.indent) {
                        val nt = lines[cur].text
                        if (nt.startsWith("elif ") && nt.endsWith(":")) {
                            val c = parseExpr(nt.removePrefix("elif ").dropLast(1).trim())
                            val (b, ni) = parseBlock(lines, cur + 1, line.indent + 1)
                            branches += c to b
                            cur = ni
                        } else if (nt == "else:") {
                            val (b, ni) = parseBlock(lines, cur + 1, line.indent + 1)
                            elseBody = b
                            cur = ni
                            break
                        } else break
                    }
                    stmts += Stmt.If(branches, elseBody)
                    i = cur
                }
                t.startsWith("for ") && t.endsWith(":") -> {
                    val hdr = t.removePrefix("for ").dropLast(1)
                    val target = hdr.substringBefore(" in ").trim()
                    val iter = parseExpr(hdr.substringAfter(" in ").trim())
                    val (body, nextI) = parseBlock(lines, i + 1, line.indent + 1)
                    stmts += Stmt.For(target, iter, body)
                    i = nextI
                }
                t.startsWith("while ") && t.endsWith(":") -> {
                    val cond = parseExpr(t.removePrefix("while ").dropLast(1).trim())
                    val (body, nextI) = parseBlock(lines, i + 1, line.indent + 1)
                    stmts += Stmt.While(cond, body)
                    i = nextI
                }
                t == "try:" -> {
                    val (tryB, ni0) = parseBlock(lines, i + 1, line.indent + 1)
                    var exceptVar: String? = null
                    var exceptB = emptyList<Stmt>()
                    var finallyB = emptyList<Stmt>()
                    var cur = ni0
                    while (cur < lines.size && lines[cur].indent == line.indent) {
                        val nt = lines[cur].text
                        if (nt.startsWith("except") && nt.endsWith(":")) {
                            if (" as " in nt) exceptVar = nt.substringAfter(" as ").dropLast(1).trim()
                            val (b, ni) = parseBlock(lines, cur + 1, line.indent + 1)
                            exceptB = b
                            cur = ni
                        } else if (nt == "finally:") {
                            val (b, ni) = parseBlock(lines, cur + 1, line.indent + 1)
                            finallyB = b
                            cur = ni
                        } else break
                    }
                    stmts += Stmt.Try(tryB, exceptVar, exceptB, finallyB)
                    i = cur
                }
                else -> {
                    stmts += parseSimpleStmt(t)
                    i++
                }
            }
        }
        return stmts to i
    }

    private fun parseParams(raw: String): List<Pair<String, Expr?>> {
        if (raw.isBlank()) return emptyList()
        return splitTopLevel(raw, ',').mapNotNull { part ->
            val p = part.trim().removePrefix("**").removePrefix("*")
            if (p.isEmpty()) return@mapNotNull null
            val eqIdx = findTopLevel(p, "=")
            if (eqIdx > 0) {
                p.substring(0, eqIdx).trim() to parseExpr(p.substring(eqIdx + 1).trim())
            } else {
                p to null
            }
        }
    }

    private fun parseSimpleStmt(t: String): Stmt {
        for (op in listOf("+=", "-=", "*=", "/=", "=")) {
            val idx = findTopLevel(t, op)
            if (idx > 0) {
                // Make sure '=' is not '==', '!=', '<=', '>='
                if (op == "=" && (t.getOrNull(idx - 1) in listOf('=', '!', '<', '>') || t.getOrNull(idx + 1) == '=')) {
                    continue
                }
                val lhs = parseExpr(t.substring(0, idx).trim())
                val rhs = parseExpr(t.substring(idx + op.length).trim())
                val target = when (lhs) {
                    is Expr.Var -> AssignTarget.Var(lhs.name)
                    is Expr.Attr -> AssignTarget.Attr(lhs.obj, lhs.name)
                    is Expr.Index -> AssignTarget.Index(lhs.obj, lhs.idx)
                    else -> AssignTarget.Var("_")
                }
                return Stmt.Assign(target, op, rhs)
            }
        }
        return Stmt.ExprStmt(parseExpr(t))
    }

    // --- Expression Parser ---

    private fun parseExpr(raw: String): Expr {
        val s = raw.trim()
        if (s.isEmpty()) return Expr.Lit(PyVal.NoneVal)

        if (s.startsWith("lambda ") && ":" in s) {
            val head = s.removePrefix("lambda ").substringBefore(':')
            val body = s.substringAfter(':')
            return Expr.Lambda(head.split(',').map { it.trim() }.filter { it.isNotEmpty() }, parseExpr(body))
        }

        // Ternary: a if cond else b
        val ifIdx = findTopLevelWord(s, "if")
        if (ifIdx > 0) {
            val elseIdx = findTopLevelWord(s, "else", ifIdx + 2)
            if (elseIdx > ifIdx) {
                return Expr.Ternary(
                    cond = parseExpr(s.substring(ifIdx + 2, elseIdx)),
                    ifTrue = parseExpr(s.substring(0, ifIdx)),
                    ifFalse = parseExpr(s.substring(elseIdx + 4))
                )
            }
        }

        for (op in listOf("or", "and")) {
            val idx = findTopLevelWord(s, op)
            if (idx > 0) {
                return Expr.Binary(op, parseExpr(s.substring(0, idx)), parseExpr(s.substring(idx + op.length)))
            }
        }
        if (s.startsWith("not ")) {
            return Expr.Unary("not", parseExpr(s.removePrefix("not ")))
        }
        for (op in listOf("==", "!=", "<=", ">=", "<", ">", " not in ", " in ", " is not ", " is ")) {
            val idx = findTopLevel(s, op)
            if (idx > 0) {
                return Expr.Binary(op.trim(), parseExpr(s.substring(0, idx)), parseExpr(s.substring(idx + op.length)))
            }
        }
        for (op in listOf("+", "-")) {
            val idx = findLastTopLevelAddSub(s, op[0])
            if (idx > 0) {
                return Expr.Binary(op, parseExpr(s.substring(0, idx)), parseExpr(s.substring(idx + 1)))
            }
        }
        for (op in listOf("//", "*", "/", "%")) {
            val idx = findLastTopLevel(s, op)
            if (idx > 0) {
                return Expr.Binary(op, parseExpr(s.substring(0, idx)), parseExpr(s.substring(idx + op.length)))
            }
        }
        if (s.startsWith("-") && s.length > 1) {
            return Expr.Unary("-", parseExpr(s.substring(1)))
        }

        return parsePostfix(s)
    }

    private fun parsePostfix(s: String): Expr {
        // Walk from right to left for (), [], . at top level
        var depth = 0
        var i = s.length - 1
        while (i >= 0) {
            val ch = s[i]
            if (ch == '"' || ch == '\'') {
                // Jump back to start of string? Easier: scan left-to-right to collect top-level postfix positions
                break
            }
            i--
        }
        val splits = scanTopLevelPostfixes(s)
        if (splits.isEmpty()) return parsePrimary(s)
        var cur = parsePrimary(s.substring(0, splits.first().first))
        for ((start, end, kind) in splits) {
            when (kind) {
                '.' -> cur = Expr.Attr(cur, s.substring(start + 1, end).trim())
                '(' -> {
                    val inner = s.substring(start + 1, end - 1)
                    val args = if (inner.isBlank()) emptyList() else splitTopLevel(inner, ',').map { arg ->
                        val eq = findTopLevel(arg, "=")
                        if (eq > 0 && arg.getOrNull(eq + 1) != '=' && arg.getOrNull(eq - 1) !in listOf('!', '<', '>')) {
                            arg.substring(0, eq).trim() to parseExpr(arg.substring(eq + 1))
                        } else {
                            null to parseExpr(arg)
                        }
                    }
                    cur = Expr.Call(cur, args)
                }
                '[' -> {
                    val inner = s.substring(start + 1, end - 1)
                    val colon = findTopLevel(inner, ":")
                    cur = if (colon >= 0) {
                        val a = inner.substring(0, colon).trim().takeIf { it.isNotEmpty() }?.let { parseExpr(it) }
                        val b = inner.substring(colon + 1).trim().takeIf { it.isNotEmpty() }?.let { parseExpr(it) }
                        Expr.Slice(cur, a, b)
                    } else {
                        Expr.Index(cur, parseExpr(inner))
                    }
                }
            }
        }
        return cur
    }

    private fun scanTopLevelPostfixes(s: String): List<Triple<Int, Int, Char>> {
        val result = mutableListOf<Triple<Int, Int, Char>>()
        var i = 0
        var seenPrimary = false
        while (i < s.length) {
            val ch = s[i]
            if (ch == '"' || ch == '\'' || ((ch == 'f' || ch == 'r') && (s.getOrNull(i + 1) == '"' || s.getOrNull(i + 1) == '\''))) {
                val qIdx = if (ch == '"' || ch == '\'') i else i + 1
                val q = s[qIdx]
                i = if (s.startsWith("$q$q$q", qIdx)) {
                    val end = s.indexOf("$q$q$q", qIdx + 3)
                    if (end >= 0) end + 3 else s.length
                } else skipQuoted(s, qIdx, q)
                seenPrimary = true
                continue
            }
            if (!seenPrimary) {
                if (ch == '(' || ch == '[' || ch == '{') {
                    i = matchBracket(s, i)
                    seenPrimary = true
                    continue
                }
                i++
                if (i == s.length || s[i] in listOf('.', '(', '[')) seenPrimary = true
                continue
            }
            when (ch) {
                '(' -> {
                    val end = matchBracket(s, i)
                    result += Triple(i, end, '(')
                    i = end
                }
                '[' -> {
                    val end = matchBracket(s, i)
                    result += Triple(i, end, '[')
                    i = end
                }
                '.' -> {
                    var j = i + 1
                    while (j < s.length && (s[j].isLetterOrDigit() || s[j] == '_')) j++
                    result += Triple(i, j, '.')
                    i = j
                }
                else -> i++
            }
        }
        return result
    }

    private fun matchBracket(s: String, openIdx: Int): Int {
        val open = s[openIdx]
        val close = when (open) { '(' -> ')'; '[' -> ']'; '{' -> '}'; else -> open }
        var depth = 0
        var i = openIdx
        while (i < s.length) {
            val ch = s[i]
            if (ch == '"' || ch == '\'') { i = skipQuoted(s, i, ch); continue }
            if (ch == open) depth++
            else if (ch == close) {
                depth--
                if (depth == 0) return i + 1
            }
            i++
        }
        return s.length
    }

    private fun parsePrimary(raw: String): Expr {
        val s = raw.trim()
        if (s.isEmpty()) return Expr.Lit(PyVal.NoneVal)
        if ((s.startsWith("f\"") && s.endsWith("\"")) || (s.startsWith("f'") && s.endsWith("'"))) {
            return Expr.FString(s.substring(2, s.length - 1))
        }
        if ((s.startsWith("r\"") && s.endsWith("\"")) || (s.startsWith("r'") && s.endsWith("'"))) {
            return Expr.Lit(PyVal.StrVal(s.substring(2, s.length - 1)))
        }
        if ((s.startsWith("\"\"\"") && s.endsWith("\"\"\"")) || (s.startsWith("'''") && s.endsWith("'''"))) {
            return Expr.Lit(PyVal.StrVal(s.substring(3, s.length - 3)))
        }
        if ((s.startsWith("\"") && s.endsWith("\"")) || (s.startsWith("'") && s.endsWith("'"))) {
            return Expr.Lit(PyVal.StrVal(unescapePy(s.substring(1, s.length - 1))))
        }
        if (s.startsWith("(") && s.endsWith(")")) {
            val inner = s.substring(1, s.length - 1)
            val parts = splitTopLevel(inner, ',')
            return if (parts.size > 1) Expr.ListExpr(parts.map { parseExpr(it) }) else parseExpr(inner)
        }
        if (s.startsWith("[") && s.endsWith("]")) {
            val inner = s.substring(1, s.length - 1).trim()
            if (inner.isEmpty()) return Expr.ListExpr(emptyList())
            return Expr.ListExpr(splitTopLevel(inner, ',').map { parseExpr(it) })
        }
        if (s.startsWith("{") && s.endsWith("}")) {
            val inner = s.substring(1, s.length - 1).trim()
            if (inner.isEmpty()) return Expr.DictExpr(emptyList())
            val pairs = splitTopLevel(inner, ',').mapNotNull { entry ->
                val colon = findTopLevel(entry, ":")
                if (colon > 0) parseExpr(entry.substring(0, colon)) to parseExpr(entry.substring(colon + 1)) else null
            }
            return Expr.DictExpr(pairs)
        }
        return when (s) {
            "None" -> Expr.Lit(PyVal.NoneVal)
            "True" -> Expr.Lit(PyVal.BoolVal(true))
            "False" -> Expr.Lit(PyVal.BoolVal(false))
            else -> {
                s.toLongOrNull()?.let { return Expr.Lit(PyVal.IntVal(it)) }
                s.toDoubleOrNull()?.let { return Expr.Lit(PyVal.FloatVal(it)) }
                Expr.Var(s)
            }
        }
    }

    private fun unescapePy(s: String): String = s
        .replace("\\n", "\n")
        .replace("\\t", "\t")
        .replace("\\\"", "\"")
        .replace("\\'", "'")
        .replace("\\\\", "\\")

    private fun splitTopLevel(s: String, sep: Char): List<String> {
        val out = mutableListOf<String>()
        var depth = 0
        var start = 0
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch == '"' || ch == '\'') { i = skipQuoted(s, i, ch); continue }
            when (ch) {
                '(', '[', '{' -> depth++
                ')', ']', '}' -> if (depth > 0) depth--
                sep -> if (depth == 0) {
                    val part = s.substring(start, i).trim()
                    if (part.isNotEmpty()) out += part
                    start = i + 1
                }
            }
            i++
        }
        val tail = s.substring(start).trim()
        if (tail.isNotEmpty()) out += tail
        return out
    }

    private fun findTopLevel(s: String, target: String, from: Int = 0): Int {
        var depth = 0
        var i = from
        while (i <= s.length - target.length) {
            val ch = s[i]
            if (ch == '"' || ch == '\'') { i = skipQuoted(s, i, ch); continue }
            when (ch) {
                '(', '[', '{' -> depth++
                ')', ']', '}' -> if (depth > 0) depth--
            }
            if (depth == 0 && s.startsWith(target, i)) return i
            i++
        }
        return -1
    }

    private fun findTopLevelWord(s: String, word: String, from: Int = 0): Int {
        var depth = 0
        var i = from
        while (i <= s.length - word.length) {
            val ch = s[i]
            if (ch == '"' || ch == '\'') { i = skipQuoted(s, i, ch); continue }
            when (ch) {
                '(', '[', '{' -> depth++
                ')', ']', '}' -> if (depth > 0) depth--
            }
            if (depth == 0 && s.startsWith(word, i)) {
                val beforeOk = i == 0 || !s[i - 1].isLetterOrDigit() && s[i - 1] != '_'
                val afterOk = i + word.length == s.length || !s[i + word.length].isLetterOrDigit() && s[i + word.length] != '_'
                if (beforeOk && afterOk) return i
            }
            i++
        }
        return -1
    }

    private fun findLastTopLevel(s: String, target: String): Int {
        var depth = 0
        var last = -1
        var i = 0
        while (i <= s.length - target.length) {
            val ch = s[i]
            if (ch == '"' || ch == '\'') { i = skipQuoted(s, i, ch); continue }
            when (ch) {
                '(', '[', '{' -> depth++
                ')', ']', '}' -> if (depth > 0) depth--
            }
            if (depth == 0 && s.startsWith(target, i)) last = i
            i++
        }
        return last
    }

    private fun findLastTopLevelAddSub(s: String, op: Char): Int {
        var depth = 0
        var last = -1
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch == '"' || ch == '\'') { i = skipQuoted(s, i, ch); continue }
            when (ch) {
                '(', '[', '{' -> depth++
                ')', ']', '}' -> if (depth > 0) depth--
            }
            if (depth == 0 && ch == op && i > 0) {
                val prev = s.substring(0, i).trimEnd().lastOrNull()
                if (prev != null && prev !in listOf('+', '-', '*', '/', '%', '(', '[', '{', ',', '=', '<', '>', '!', ':')) {
                    last = i
                }
            }
            i++
        }
        return last
    }
}
