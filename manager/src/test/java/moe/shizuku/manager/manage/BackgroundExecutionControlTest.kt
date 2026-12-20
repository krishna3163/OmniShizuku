package moe.shizuku.manager.manage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackgroundExecutionControlTest {

    private class FakeGateBackend : GateBackend {
        val bools = mutableMapOf<String, Boolean>()
        val sets = mutableMapOf<String, MutableSet<String>>()
        val strings = mutableMapOf<String, String>()

        override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
            bools[key] ?: defaultValue

        override fun putBoolean(key: String, value: Boolean) {
            bools[key] = value
        }

        override fun getStringSet(key: String): Set<String> =
            sets[key]?.toSet() ?: emptySet()

        override fun putStringSet(key: String, values: Set<String>) {
            sets[key] = values.toMutableSet()
        }

        override fun getString(key: String): String? = strings[key]

        override fun putString(key: String, value: String) {
            strings[key] = value
        }

        override fun remove(key: String) {
            strings.remove(key)
        }
    }

    private class FakeToggleGateway(
        var gateEnabled: Boolean = true,
        val kept: MutableSet<String> = mutableSetOf(),
        val platformBlocked: MutableSet<String> = mutableSetOf(),
        val failingWrites: MutableSet<String> = mutableSetOf()
    ) : LabsToggleGateway {
        var readPlatformCalls = 0
        var writePlatformCalls = 0

        override fun isGateEnabled(featureKey: String): Boolean = gateEnabled

        override fun setGateEnabled(featureKey: String, enabled: Boolean) {
            gateEnabled = enabled
        }

        override fun keptPackages(featureKey: String): Set<String> = kept.toSet()

        override fun setKeptPackages(featureKey: String, packages: Set<String>) {
            kept.clear()
            kept.addAll(packages)
        }

        override fun readPlatformBlocked(featureKey: String): Set<String> {
            readPlatformCalls++
            return platformBlocked.toSet()
        }

        override fun writePlatformBlocked(
            featureKey: String,
            packageName: String,
            blocked: Boolean
        ): Boolean {
            writePlatformCalls++
            if (packageName in failingWrites) return false
            if (blocked) platformBlocked.add(packageName) else platformBlocked.remove(packageName)
            return true
        }
    }

    // 1. Strict AppOps parsing & deny/ignore detection
    @Test
    fun parsesDenyIgnoreAllowAndDefaultModes() {
        assertEquals(OpMode.DENY, PackageTools.parseOpModeOutput("RUN_ANY_IN_BACKGROUND: deny"))
        assertEquals(OpMode.IGNORE, PackageTools.parseOpModeOutput("RUN_ANY_IN_BACKGROUND: ignore; time=+5m"))
        assertEquals(OpMode.ALLOW, PackageTools.parseOpModeOutput("RUN_ANY_IN_BACKGROUND: allow; rejectTime=+1s"))
        assertEquals(OpMode.DEFAULT, PackageTools.parseOpModeOutput("RUN_ANY_IN_BACKGROUND: default"))
        assertEquals(OpMode.DEFAULT, PackageTools.parseOpModeOutput("No operations."))
        assertTrue(PackageTools.isRestrictedOpMode(OpMode.DENY))
        assertTrue(PackageTools.isRestrictedOpMode(OpMode.IGNORE))
        assertFalse(PackageTools.isRestrictedOpMode(OpMode.ALLOW))
        assertFalse(PackageTools.isRestrictedOpMode(OpMode.DEFAULT))
    }

    @Test
    fun malformedAppOpsOutputReturnsNull() {
        assertNull(PackageTools.parseOpModeOutput(null))
        assertNull(PackageTools.parseOpModeOutput(""))
        assertNull(PackageTools.parseOpModeOutput("   \n  "))
        assertNull(PackageTools.parseOpModeOutput("Error: Unknown operation string: RUN_ANY_IN_BACKGROUND"))
        assertNull(PackageTools.parseOpModeOutput("java.lang.SecurityException: denied"))
        assertNull(PackageTools.parseOpModeOutput("RUN_ANY_IN_BACKGROUND: unexpected_mode"))
        assertNull(PackageTools.parseOpModeOutput("No colon header"))
    }

    // 2. Package query headers and uninstalled package filtering
    @Test
    fun parsesQueryOpOutputAndDropsHeadersAndInvalidLines() {
        val output = """
            Uid mode:
            com.example.one
            org.telegram.messenger
            -flag-ignored
            Error: something went wrong
            header line with spaces
            com.example.two
            not_a_package
            trailing:
            com\\evil
        """.trimIndent()
        assertEquals(
            setOf("com.example.one", "org.telegram.messenger", "com.example.two"),
            PackageTools.parseOpDenied(output)
        )
    }

    @Test
    fun filtersOutUninstalledPackages() {
        val restricted = setOf("com.installed.a", "com.removed.b", "com.installed.c")
        val installed = setOf("com.installed.a", "com.installed.c", "com.other.d")
        assertEquals(
            setOf("com.installed.a", "com.installed.c"),
            PackageTools.filterInstalledPackages(restricted, installed)
        )
    }

    // 3. Original-mode capture, restoration, and unknown original mode preservation
    @Test
    fun resolveUnblockNeverResetsUntrackedDenyOrIgnore() {
        assertEquals(OpMode.IGNORE, PackageTools.resolveUnblockTargetMode(OpMode.DENY, OpMode.IGNORE))
        assertEquals(OpMode.DEFAULT, PackageTools.resolveUnblockTargetMode(OpMode.DENY, OpMode.DEFAULT))
        assertEquals(OpMode.ALLOW, PackageTools.resolveUnblockTargetMode(OpMode.DENY, OpMode.ALLOW))
        assertNull(PackageTools.resolveUnblockTargetMode(OpMode.IGNORE, savedOriginalMode = null))
        assertNull(PackageTools.resolveUnblockTargetMode(OpMode.DENY, savedOriginalMode = null))
        assertEquals(OpMode.ALLOW, PackageTools.resolveUnblockTargetMode(OpMode.ALLOW, savedOriginalMode = null))
        assertEquals(OpMode.DEFAULT, PackageTools.resolveUnblockTargetMode(OpMode.DEFAULT, savedOriginalMode = null))
    }

    @Test
    fun applyOpBlockedPreservesOriginalModeAcrossRetriesAndFailedRestores() {
        var platformMode: OpMode? = OpMode.ALLOW
        var saved: OpMode? = null
        var writeSucceeds = true

        // Restrict: captures ALLOW and writes DENY
        val restricted = PackageTools.applyOpBlockedWithModeTracking(
            readMode = { platformMode },
            writeAndVerifyMode = { target ->
                if (!writeSucceeds) return@applyOpBlockedWithModeTracking false
                platformMode = target
                true
            },
            readSavedOriginal = { saved },
            saveOriginal = { saved = it },
            clearOriginal = { saved = null },
            blocked = true
        )
        assertTrue(restricted)
        assertEquals(OpMode.DENY, platformMode)
        assertEquals(OpMode.ALLOW, saved)

        // Retry restrict: MUST NOT overwrite saved ALLOW with current DENY
        val retried = PackageTools.applyOpBlockedWithModeTracking(
            readMode = { platformMode },
            writeAndVerifyMode = { true },
            readSavedOriginal = { saved },
            saveOriginal = { saved = it },
            clearOriginal = { saved = null },
            blocked = true
        )
        assertTrue(retried)
        assertEquals(OpMode.ALLOW, saved)

        // Failed restore: MUST keep saved original mode intact
        writeSucceeds = false
        val failedRestore = PackageTools.applyOpBlockedWithModeTracking(
            readMode = { platformMode },
            writeAndVerifyMode = { false },
            readSavedOriginal = { saved },
            saveOriginal = { saved = it },
            clearOriginal = { saved = null },
            blocked = false
        )
        assertFalse(failedRestore)
        assertEquals(OpMode.ALLOW, saved)
        assertEquals(OpMode.DENY, platformMode)

        // Successful restore: restores ALLOW and clears saved mode
        writeSucceeds = true
        val restored = PackageTools.applyOpBlockedWithModeTracking(
            readMode = { platformMode },
            writeAndVerifyMode = { target ->
                platformMode = target
                true
            },
            readSavedOriginal = { saved },
            saveOriginal = { saved = it },
            clearOriginal = { saved = null },
            blocked = false
        )
        assertTrue(restored)
        assertEquals(OpMode.ALLOW, platformMode)
        assertNull(saved)
    }

    @Test
    fun applyOpBlockedPreservesUntrackedIgnoreAndDeny() {
        var mode: OpMode? = OpMode.IGNORE
        var saved: OpMode? = null
        var writeCalled = false

        val ok = PackageTools.applyOpBlockedWithModeTracking(
            readMode = { mode },
            writeAndVerifyMode = {
                writeCalled = true
                true
            },
            readSavedOriginal = { saved },
            saveOriginal = { saved = it },
            clearOriginal = { saved = null },
            blocked = false
        )
        assertFalse(ok)
        assertFalse(writeCalled)
        assertEquals(OpMode.IGNORE, mode)

        mode = OpMode.DENY
        val denyOk = PackageTools.applyOpBlockedWithModeTracking(
            readMode = { mode },
            writeAndVerifyMode = {
                writeCalled = true
                true
            },
            readSavedOriginal = { saved },
            saveOriginal = { saved = it },
            clearOriginal = { saved = null },
            blocked = false
        )
        assertFalse(denyOk)
        assertFalse(writeCalled)
        assertEquals(OpMode.DENY, mode)
    }

    // 4. BlockedGates persistence, defensive copies & unrelated gate regression
    @Test
    fun blockedGatesPreservesKeysDefensiveCopiesAndUnrelatedFirewallGate() {
        val backend = FakeGateBackend()
        val store = GateStore(backend)

        // Unrelated FIREWALL gate defaults independently
        assertTrue(store.isEnabled("FIREWALL"))
        assertEquals(emptySet<String>(), store.kept("FIREWALL"))

        store.setEnabled("AUTOSTART", false)
        assertFalse(store.isEnabled("AUTOSTART"))
        assertTrue(store.isEnabled("FIREWALL"))
        assertEquals(false, backend.bools["labs_gate_AUTOSTART"])

        val input = mutableSetOf("com.example.a", "com.example.b")
        store.setKept("AUTOSTART", input)
        input.add("com.mutated.c")

        val read = store.kept("AUTOSTART")
        assertEquals(setOf("com.example.a", "com.example.b"), read)
        assertNotSame(input, read)
        assertEquals(setOf("com.example.a", "com.example.b"), backend.sets["labs_kept_AUTOSTART"])

        store.setOriginalMode("AUTOSTART", "com.example.a", "ignore")
        assertEquals("ignore", store.originalMode("AUTOSTART", "com.example.a"))
        store.setOriginalMode("AUTOSTART", "com.example.a", null)
        assertNull(store.originalMode("AUTOSTART", "com.example.a"))
    }

    // 5. Gate pause/resume, toggle failure & master-gate partial failure + retry
    @Test
    fun loadAndToggleRespectPausedGate() {
        val gateway = FakeToggleGateway(
            gateEnabled = false,
            kept = mutableSetOf("com.kept.one"),
            platformBlocked = mutableSetOf("com.platform.only")
        )
        val controller = LabsToggleController(gateway)

        val (gate, blocked) = controller.loadBlocked("AUTOSTART")
        assertFalse(gate)
        assertEquals(setOf("com.kept.one"), blocked)
        assertEquals(0, gateway.readPlatformCalls)

        val (ok, updated) = controller.toggleBlocked("AUTOSTART", "com.kept.two", blocked)
        assertTrue(ok)
        assertEquals(setOf("com.kept.one", "com.kept.two"), updated)
        assertEquals(0, gateway.writePlatformCalls)
        assertEquals(setOf("com.kept.one", "com.kept.two"), gateway.kept)
    }

    @Test
    fun toggleFailureKeepsStateUnchanged() {
        val gateway = FakeToggleGateway(
            gateEnabled = true,
            platformBlocked = mutableSetOf("com.example.existing"),
            failingWrites = mutableSetOf("com.example.fail")
        )
        val controller = LabsToggleController(gateway)

        val (gate, blocked) = controller.loadBlocked("AUTOSTART")
        assertTrue(gate)
        assertEquals(setOf("com.example.existing"), blocked)

        val (ok, unchanged) = controller.toggleBlocked("AUTOSTART", "com.example.fail", blocked)
        assertFalse(ok)
        assertEquals(setOf("com.example.existing"), unchanged)
    }

    @Test
    fun masterGateReEnableStaysPausedOnPartialFailureThenSucceedsOnRetry() {
        val gateway = FakeToggleGateway(
            gateEnabled = false,
            kept = mutableSetOf("com.example.ok", "com.example.fail"),
            failingWrites = mutableSetOf("com.example.fail")
        )
        val controller = LabsToggleController(gateway)

        val partial = controller.setGateEnabled("AUTOSTART", enabled = true, currentBlocked = gateway.kept)
        assertFalse(partial.gateEnabled)
        assertEquals(listOf("com.example.fail"), partial.failedPackages)
        assertEquals(setOf("com.example.ok", "com.example.fail"), gateway.kept)
        assertTrue(partial.errorMessage!!.contains("com.example.fail"))

        // Retry after transient failure resolves
        gateway.failingWrites.clear()
        val retry = controller.setGateEnabled("AUTOSTART", enabled = true, currentBlocked = gateway.kept)
        assertTrue(retry.gateEnabled)
        assertEquals(emptyList<String>(), retry.failedPackages)
        assertEquals(setOf("com.example.ok", "com.example.fail"), retry.blockedPackages)
    }

    @Test
    fun masterGatePauseStaysEnabledOnPartialFailure() {
        val gateway = FakeToggleGateway(
            gateEnabled = true,
            platformBlocked = mutableSetOf("com.example.ok", "com.example.stuck"),
            failingWrites = mutableSetOf("com.example.stuck")
        )
        val controller = LabsToggleController(gateway)

        val result = controller.setGateEnabled(
            "AUTOSTART",
            enabled = false,
            currentBlocked = gateway.platformBlocked.toSet()
        )
        assertTrue(result.gateEnabled)
        assertEquals(listOf("com.example.stuck"), result.failedPackages)
        assertEquals(emptySet<String>(), gateway.kept)
        assertTrue(result.errorMessage!!.contains("com.example.stuck"))
    }

    // 6. Transactional master-gate rollback, interrupted transitions & retry
    @Test
    fun partialEnableWithThreeKeptPackagesRollsBackCleanly() {
        val modeStore = mutableMapOf<String, OpMode>()
        val platformModes = mutableMapOf(
            "com.a" to OpMode.ALLOW,
            "com.b" to OpMode.DEFAULT,
            "com.c" to OpMode.ALLOW
        )
        val failWrite = mutableSetOf("com.c")
        val kept = mutableSetOf("com.a", "com.b", "com.c")
        var gateEnabled = false
        var transition: String? = null

        val gateway = object : LabsToggleGateway {
            override fun isGateEnabled(featureKey: String) = gateEnabled
            override fun setGateEnabled(featureKey: String, enabled: Boolean) { gateEnabled = enabled }
            override fun keptPackages(featureKey: String) = kept.toSet()
            override fun setKeptPackages(featureKey: String, packages: Set<String>) {
                kept.clear(); kept.addAll(packages)
            }
            override fun transitionState(featureKey: String) = transition
            override fun setTransitionState(featureKey: String, state: String?) { transition = state }
            override fun readPlatformBlocked(featureKey: String) =
                platformModes.filterValues { PackageTools.isRestrictedOpMode(it) }.keys.toSet()

            override fun writePlatformBlocked(featureKey: String, packageName: String, blocked: Boolean): Boolean =
                PackageTools.applyOpBlockedWithModeTracking(
                    readMode = { platformModes[packageName] },
                    writeAndVerifyMode = { target ->
                        if (blocked && packageName in failWrite) return@applyOpBlockedWithModeTracking false
                        platformModes[packageName] = target
                        true
                    },
                    readSavedOriginal = { modeStore[packageName] },
                    saveOriginal = { modeStore[packageName] = it },
                    clearOriginal = { modeStore.remove(packageName) },
                    blocked = blocked
                )
        }

        val controller = LabsToggleController(gateway)
        val res = controller.setGateEnabled("AUTOSTART", enabled = true, currentBlocked = kept)

        assertFalse(res.gateEnabled)
        assertFalse(res.partialState)
        assertNull(transition)
        assertEquals(listOf("com.c"), res.failedPackages)
        assertEquals(emptyList<String>(), res.rollbackFailedPackages)
        // Clean rollback restored exact original modes & cleared metadata
        assertEquals(OpMode.ALLOW, platformModes["com.a"])
        assertEquals(OpMode.DEFAULT, platformModes["com.b"])
        assertEquals(OpMode.ALLOW, platformModes["com.c"])
        assertTrue(modeStore.isEmpty())
    }

    @Test
    fun partialEnableWithRollbackFailureMarksPartialStateAndRetainsMetadata() {
        val modeStore = mutableMapOf<String, OpMode>()
        val platformModes = mutableMapOf("com.a" to OpMode.ALLOW, "com.b" to OpMode.ALLOW)
        val failRestrict = mutableSetOf("com.b")
        val failRestore = mutableSetOf("com.a")
        val kept = mutableSetOf("com.a", "com.b")
        var gateEnabled = false
        var transition: String? = null

        val gateway = object : LabsToggleGateway {
            override fun isGateEnabled(featureKey: String) = gateEnabled
            override fun setGateEnabled(featureKey: String, enabled: Boolean) { gateEnabled = enabled }
            override fun keptPackages(featureKey: String) = kept.toSet()
            override fun setKeptPackages(featureKey: String, packages: Set<String>) {
                kept.clear(); kept.addAll(packages)
            }
            override fun transitionState(featureKey: String) = transition
            override fun setTransitionState(featureKey: String, state: String?) { transition = state }
            override fun readPlatformBlocked(featureKey: String) =
                platformModes.filterValues { PackageTools.isRestrictedOpMode(it) }.keys.toSet()

            override fun writePlatformBlocked(featureKey: String, packageName: String, blocked: Boolean): Boolean =
                PackageTools.applyOpBlockedWithModeTracking(
                    readMode = { platformModes[packageName] },
                    writeAndVerifyMode = { target ->
                        if (blocked && packageName in failRestrict) return@applyOpBlockedWithModeTracking false
                        if (!blocked && packageName in failRestore) return@applyOpBlockedWithModeTracking false
                        platformModes[packageName] = target
                        true
                    },
                    readSavedOriginal = { modeStore[packageName] },
                    saveOriginal = { modeStore[packageName] = it },
                    clearOriginal = { modeStore.remove(packageName) },
                    blocked = blocked
                )
        }

        val controller = LabsToggleController(gateway)
        val res = controller.setGateEnabled("AUTOSTART", enabled = true, currentBlocked = kept)

        assertFalse(res.gateEnabled)
        assertTrue(res.partialState)
        assertEquals(LabsToggleController.TRANSITION_PARTIAL, transition)
        assertEquals(listOf("com.b"), res.failedPackages)
        assertEquals(listOf("com.a"), res.rollbackFailedPackages)
        assertEquals(OpMode.ALLOW, modeStore["com.a"])
        assertEquals(OpMode.DENY, platformModes["com.a"])

        // Reload reports the incomplete transition explicitly
        val (loadedGate, _, loadedTransition) = controller.loadBlocked("AUTOSTART")
        assertFalse(loadedGate)
        assertEquals(LabsToggleController.TRANSITION_PARTIAL, loadedTransition)

        // Retry after transient failures resolve completes cleanly without overwriting ALLOW
        failRestrict.clear()
        failRestore.clear()
        val retry = controller.setGateEnabled("AUTOSTART", enabled = true, currentBlocked = kept)
        assertTrue(retry.gateEnabled)
        assertFalse(retry.partialState)
        assertNull(transition)
        assertEquals(OpMode.ALLOW, modeStore["com.a"])
        assertEquals(OpMode.ALLOW, modeStore["com.b"])
    }

    @Test
    fun partialDisableRollsBackRestoredPackagesAndKeepsGateEnabled() {
        val modeStore = mutableMapOf("com.a" to OpMode.ALLOW)
        val platformModes = mutableMapOf("com.a" to OpMode.DENY, "com.b" to OpMode.IGNORE)
        val kept = mutableSetOf<String>()
        var gateEnabled = true
        var transition: String? = null

        val gateway = object : LabsToggleGateway {
            override fun isGateEnabled(featureKey: String) = gateEnabled
            override fun setGateEnabled(featureKey: String, enabled: Boolean) { gateEnabled = enabled }
            override fun keptPackages(featureKey: String) = kept.toSet()
            override fun setKeptPackages(featureKey: String, packages: Set<String>) {
                kept.clear(); kept.addAll(packages)
            }
            override fun transitionState(featureKey: String) = transition
            override fun setTransitionState(featureKey: String, state: String?) { transition = state }
            override fun readPlatformBlocked(featureKey: String) =
                platformModes.filterValues { PackageTools.isRestrictedOpMode(it) }.keys.toSet()

            override fun writePlatformBlocked(featureKey: String, packageName: String, blocked: Boolean): Boolean =
                PackageTools.applyOpBlockedWithModeTracking(
                    readMode = { platformModes[packageName] },
                    writeAndVerifyMode = { target ->
                        platformModes[packageName] = target
                        true
                    },
                    readSavedOriginal = { modeStore[packageName] },
                    saveOriginal = { modeStore[packageName] = it },
                    clearOriginal = { modeStore.remove(packageName) },
                    blocked = blocked
                )
        }

        val controller = LabsToggleController(gateway)
        val res = controller.setGateEnabled(
            "AUTOSTART",
            enabled = false,
            currentBlocked = setOf("com.a", "com.b")
        )

        // com.b has no captured original mode -> fails safely, com.a rolls back to DENY
        assertTrue(res.gateEnabled)
        assertFalse(res.partialState)
        assertNull(transition)
        assertEquals(listOf("com.b"), res.failedPackages)
        assertEquals(emptyList<String>(), res.rollbackFailedPackages)
        assertEquals(OpMode.DENY, platformModes["com.a"])
        assertEquals(OpMode.IGNORE, platformModes["com.b"])
        assertEquals(OpMode.ALLOW, modeStore["com.a"])
        assertTrue(kept.isEmpty())
    }

    @Test
    fun interruptedTransitionSurfacesOnReload() {
        val gateway = FakeToggleGateway(gateEnabled = false, kept = mutableSetOf("com.a", "com.b"))
        val controller = LabsToggleController(object : LabsToggleGateway by gateway {
            override fun transitionState(featureKey: String): String =
                LabsToggleController.TRANSITION_ENABLING
        })
        val (gate, blocked, transition) = controller.loadBlocked("AUTOSTART")
        assertFalse(gate)
        assertEquals(setOf("com.a", "com.b"), blocked)
        assertEquals(LabsToggleController.TRANSITION_ENABLING, transition)
    }

    // 7. Scenario 3 — Uncertain write / read-back failure regression tests (enable & disable)
    private fun uncertainHarness(
        platformModes: MutableMap<String, OpMode>,
        modeStore: MutableMap<String, OpMode>,
        kept: MutableSet<String>,
        gateEnabledInit: Boolean,
        failWrite: MutableSet<Pair<String, Boolean>> = mutableSetOf(),
        failReadback: MutableSet<Pair<String, OpMode>> = mutableSetOf()
    ): Triple<LabsToggleController, () -> Boolean, () -> String?> {
        var gateEnabled = gateEnabledInit
        var transition: String? = null
        val gateway = object : LabsToggleGateway {
            override fun isGateEnabled(featureKey: String) = gateEnabled
            override fun setGateEnabled(featureKey: String, enabled: Boolean) { gateEnabled = enabled }
            override fun keptPackages(featureKey: String) = kept.toSet()
            override fun setKeptPackages(featureKey: String, packages: Set<String>) {
                kept.clear(); kept.addAll(packages)
            }
            override fun transitionState(featureKey: String) = transition
            override fun setTransitionState(featureKey: String, state: String?) { transition = state }
            override fun readPlatformBlocked(featureKey: String) =
                platformModes.filterValues { PackageTools.isRestrictedOpMode(it) }.keys.toSet()
            override fun writePlatformBlocked(featureKey: String, packageName: String, blocked: Boolean): Boolean =
                writePlatformBlockedWithOutcome(featureKey, packageName, blocked) ==
                    PackageTools.OpApplyOutcome.APPLIED

            override fun writePlatformBlockedWithOutcome(
                featureKey: String,
                packageName: String,
                blocked: Boolean
            ): PackageTools.OpApplyOutcome =
                PackageTools.applyOpBlockedWithOutcome(
                    readMode = { platformModes[packageName] },
                    writeAndVerifyMode = { target ->
                        if ((packageName to blocked) in failWrite) {
                            return@applyOpBlockedWithOutcome PackageTools.OpApplyOutcome.FAILED_UNCHANGED
                        }
                        platformModes[packageName] = target
                        if ((packageName to target) in failReadback) {
                            PackageTools.OpApplyOutcome.UNCERTAIN
                        } else {
                            PackageTools.OpApplyOutcome.APPLIED
                        }
                    },
                    readSavedOriginal = { modeStore[packageName] },
                    saveOriginal = { modeStore[packageName] = it },
                    clearOriginal = { modeStore.remove(packageName) },
                    blocked = blocked
                )
        }
        return Triple(LabsToggleController(gateway), { gateEnabled }, { transition })
    }

    @Test
    fun enableWriteLandsButReadbackFailsThenRollbackVerified() {
        val platform = mutableMapOf("com.a" to OpMode.ALLOW, "com.b" to OpMode.ALLOW)
        val saved = mutableMapOf<String, OpMode>()
        val kept = mutableSetOf("com.a", "com.b")
        val failReadback = mutableSetOf("com.b" to OpMode.DENY)
        val (controller, _, transition) = uncertainHarness(platform, saved, kept, false, failReadback = failReadback)

        val res = controller.setGateEnabled("AUTOSTART", enabled = true, currentBlocked = kept)
        assertFalse(res.gateEnabled)
        assertFalse(res.partialState)
        assertNull(transition())
        assertEquals(listOf("com.b"), res.uncertainPackages)
        assertEquals(emptyList<String>(), res.rollbackFailedPackages)
        // Both A and B rolled back & verified to ALLOW; metadata cleared
        assertEquals(OpMode.ALLOW, platform["com.a"])
        assertEquals(OpMode.ALLOW, platform["com.b"])
        assertTrue(saved.isEmpty())
    }

    @Test
    fun enableRollbackReadbackFailsPersistsPartialAndPreservesMetadata() {
        val platform = mutableMapOf("com.a" to OpMode.ALLOW, "com.b" to OpMode.ALLOW)
        val saved = mutableMapOf<String, OpMode>()
        val kept = mutableSetOf("com.a", "com.b")
        val failReadback = mutableSetOf("com.b" to OpMode.DENY, "com.b" to OpMode.ALLOW)
        val (controller, _, transition) = uncertainHarness(platform, saved, kept, false, failReadback = failReadback)

        val res = controller.setGateEnabled("AUTOSTART", enabled = true, currentBlocked = kept)
        assertFalse(res.gateEnabled)
        assertTrue(res.partialState)
        assertEquals(LabsToggleController.TRANSITION_PARTIAL, transition())
        assertEquals(listOf("com.b"), res.uncertainPackages)
        assertEquals(listOf("com.b"), res.rollbackFailedPackages)
        assertEquals(OpMode.ALLOW, saved["com.b"])

        // Retry after read-back recovers restores clean enabled state without overwriting ALLOW
        failReadback.clear()
        val retry = controller.setGateEnabled("AUTOSTART", enabled = true, currentBlocked = kept)
        assertTrue(retry.gateEnabled)
        assertFalse(retry.partialState)
        assertNull(transition())
        assertEquals(OpMode.ALLOW, saved["com.b"])
        assertEquals(OpMode.DENY, platform["com.b"])
    }

    @Test
    fun disableWriteLandsButReadbackFailsAndRollsBackSafely() {
        val platform = mutableMapOf("com.a" to OpMode.DENY, "com.b" to OpMode.DENY)
        val saved = mutableMapOf("com.a" to OpMode.ALLOW, "com.b" to OpMode.DEFAULT)
        val kept = mutableSetOf<String>()
        val failReadback = mutableSetOf("com.b" to OpMode.DEFAULT)
        val (controller, _, transition) = uncertainHarness(platform, saved, kept, true, failReadback = failReadback)

        val res = controller.setGateEnabled("AUTOSTART", enabled = false, currentBlocked = setOf("com.a", "com.b"))
        assertTrue(res.gateEnabled)
        assertFalse(res.partialState)
        assertNull(transition())
        assertEquals(listOf("com.b"), res.uncertainPackages)
        assertEquals(emptyList<String>(), res.rollbackFailedPackages)
        assertEquals(OpMode.DENY, platform["com.a"])
        assertEquals(OpMode.DENY, platform["com.b"])
        assertEquals(OpMode.ALLOW, saved["com.a"])
        assertEquals(OpMode.DEFAULT, saved["com.b"])
    }

    @Test
    fun toggleBlockedWithOutcomeSurfacesUncertainWithoutFlippingUiState() {
        val platform = mutableMapOf("com.a" to OpMode.ALLOW)
        val saved = mutableMapOf<String, OpMode>()
        val kept = mutableSetOf("com.a")
        val failReadback = mutableSetOf("com.a" to OpMode.DENY)
        val (controller, _, _) = uncertainHarness(platform, saved, kept, gateEnabledInit = true, failReadback = failReadback)

        val (outcome, after) = controller.toggleBlockedWithOutcome("AUTOSTART", "com.a", emptySet(), targetBlocked = true)
        assertEquals(PackageTools.OpApplyOutcome.UNCERTAIN, outcome)
        assertEquals(emptySet<String>(), after)
        assertEquals(OpMode.ALLOW, saved["com.a"])

        // Retry succeeds without overwriting saved ALLOW
        failReadback.clear()
        val (retryOutcome, retryAfter) = controller.toggleBlockedWithOutcome("AUTOSTART", "com.a", after, targetBlocked = true)
        assertEquals(PackageTools.OpApplyOutcome.APPLIED, retryOutcome)
        assertEquals(setOf("com.a"), retryAfter)
        assertEquals(OpMode.ALLOW, saved["com.a"])
    }
}
