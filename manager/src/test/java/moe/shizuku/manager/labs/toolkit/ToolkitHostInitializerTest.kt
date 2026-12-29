package moe.shizuku.manager.labs.toolkit

import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import moe.shizuku.manager.dolphy.viewmodel.DolphySection
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolkitHostInitializerTest {

    @After
    fun tearDown() {
        ToolkitHostInitializer.resetForTesting()
    }

    @Test
    fun ensureInitialized_isIdempotentWhenReady() {
        var invocations = 0
        val first = ToolkitHostInitializer.ensureInitialized {
            invocations += 1
            7
        }
        val second = ToolkitHostInitializer.ensureInitialized {
            invocations += 1
            99
        }

        assertEquals(ToolkitInitState.Ready(7), first)
        assertEquals(ToolkitInitState.Ready(7), second)
        assertEquals(1, invocations)
    }

    @Test
    fun ensureInitialized_runsLoaderOnceUnderConcurrency() {
        val loaderStarted = CountDownLatch(1)
        val allowFinish = CountDownLatch(1)
        val invocations = AtomicInteger(0)

        val firstThread = Thread {
            ToolkitHostInitializer.ensureInitialized {
                invocations.incrementAndGet()
                loaderStarted.countDown()
                allowFinish.await()
                7
            }
        }
        firstThread.start()
        loaderStarted.await()

        val concurrentState = ToolkitHostInitializer.ensureInitialized {
            invocations.incrementAndGet()
            99
        }
        assertEquals(ToolkitInitState.Initializing, concurrentState)

        allowFinish.countDown()
        firstThread.join()

        assertEquals(ToolkitInitState.Ready(7), ToolkitHostInitializer.state.value)
        assertEquals(1, invocations.get())
    }

    @Test
    fun ensureInitialized_exposesFailureAndAllowsRetry() {
        val failed = ToolkitHostInitializer.ensureInitialized {
            error("catalog boom")
        }
        assertTrue(failed is ToolkitInitState.Failed)
        assertEquals("catalog boom", (failed as ToolkitInitState.Failed).reason)

        val recovered = ToolkitHostInitializer.ensureInitialized {
            ToolkitCatalog.entries.size
        }
        assertEquals(ToolkitInitState.Ready(ToolkitCatalog.entries.size), recovered)
    }

    @Test
    fun catalog_hasUniqueIdsAndFiltersByCategoryAndQuery() {
        val ids = ToolkitCatalog.entries.map { it.id }
        assertEquals(ids.size, ids.toSet().size)

        val wireless = ToolkitCatalog.filter(ToolkitCategory.WIRELESS, "")
        assertTrue(wireless.isNotEmpty())
        assertTrue(wireless.all { it.category == ToolkitCategory.WIRELESS })

        val qrMatches = ToolkitCatalog.filter(ToolkitCategory.ALL, "QR")
        assertEquals(listOf("qr_payload_builder"), qrMatches.map { it.id })
    }

    @Test
    fun navigationAdapter_mapsDolphySectionsToToolkitCategories() {
        assertEquals(ToolkitCategory.WIRELESS, ToolkitNavigationAdapter.mapSectionToCategory(DolphySection.BLUETOOTH))
        assertEquals(ToolkitCategory.INFRARED, ToolkitNavigationAdapter.mapSectionToCategory(DolphySection.IR))
        assertEquals(ToolkitCategory.NFC_AND_HID, ToolkitNavigationAdapter.mapSectionToCategory(DolphySection.NFC))
        assertEquals(ToolkitCategory.NETWORK, ToolkitNavigationAdapter.mapSectionToCategory(DolphySection.NETWORK))
        assertEquals(ToolkitCategory.UTILITIES, ToolkitNavigationAdapter.mapSectionToCategory(DolphySection.QR))
        assertEquals(ToolkitCategory.ALL, ToolkitNavigationAdapter.mapSectionToCategory(null))
    }
}
