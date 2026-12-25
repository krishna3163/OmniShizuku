// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.locationsimulation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationSimulationTest {

    @Test
    fun validatesCoordinatesAccurately() {
        assertTrue(SimulatedCoordinate(28.6139, 77.2090).isValid)
        assertFalse(SimulatedCoordinate(91.0, 77.2090).isValid)
        assertFalse(SimulatedCoordinate(28.6139, -181.0).isValid)
        assertFalse(SimulatedCoordinate(Double.NaN, 0.0).isValid)
        assertFalse(SimulatedCoordinate(0.0, 0.0, accuracyMeters = -1f).isValid)
    }

    @Test
    fun computesHaversineDistanceAndBearing() {
        val a = SimulatedCoordinate(28.6139, 77.2090)
        val b = SimulatedCoordinate(28.6239, 77.2090)
        val dist = RouteSimulationEngine.haversineMeters(a, b)
        assertTrue("Expected ~1.11km, got $dist", dist in 1050.0..1180.0)
        val bearing = RouteSimulationEngine.bearingDegrees(a, b)
        assertTrue("Expected northward bearing (~0 deg), got $bearing", bearing < 2f || bearing > 358f)
    }

    @Test
    fun interpolatesMidpointAndCompletionOnRoute() {
        val start = SimulatedCoordinate(28.6000, 77.2000)
        val end = SimulatedCoordinate(28.6100, 77.2000)
        val waypoints = listOf(start, end)
        val total = RouteSimulationEngine.totalDistanceMeters(waypoints)

        val mid = RouteSimulationEngine.sampleAtDistance(waypoints, total / 2.0, 10f)
        assertNotNull(mid)
        assertEquals(28.6050, mid!!.coordinate.latitude, 0.0005)
        assertEquals(0.5f, mid.progress, 0.01f)
        assertFalse(mid.completed)
        assertTrue(mid.remainingSeconds > 0L)

        val done = RouteSimulationEngine.sampleAtDistance(waypoints, total + 100.0, 10f)
        assertNotNull(done)
        assertTrue(done!!.completed)
        assertEquals(1f, done.progress, 0.001f)
        assertEquals(0L, done.remainingSeconds)
    }

    @Test
    fun returnsNullForInvalidWaypoints() {
        assertNull(RouteSimulationEngine.sampleAtDistance(emptyList(), 0.0, 5f))
        assertNull(RouteSimulationEngine.sampleAtDistance(listOf(SimulatedCoordinate(120.0, 0.0)), 0.0, 5f))
    }
}
