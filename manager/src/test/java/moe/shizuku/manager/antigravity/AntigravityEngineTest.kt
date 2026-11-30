package moe.shizuku.manager.antigravity

import moe.shizuku.manager.ui.antigravity.AntigravityEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class AntigravityEngineTest {

    private fun engine(width: Float = 1080f, height: Float = 1920f, count: Int = 6): AntigravityEngine =
        AntigravityEngine().apply {
            setBounds(width, height)
            populate(count, radiusPx = 60f, random = Random(7))
        }

    @Test
    fun `bodies never leave the window`() {
        val engine = engine()
        repeat(600) { engine.step(1f / 60f) }

        engine.bodies.forEach { body ->
            assertTrue("x below left edge: ${body.x}", body.x - body.radius >= -0.5f)
            assertTrue("x beyond right edge: ${body.x}", body.x + body.radius <= 1080f + 0.5f)
            assertTrue("y above top edge: ${body.y}", body.y - body.radius >= -0.5f)
            assertTrue("y beyond bottom edge: ${body.y}", body.y + body.radius <= 1920f + 0.5f)
        }
    }

    @Test
    fun `a long frame is sub-stepped instead of tunnelling`() {
        val engine = engine()
        // A frame that size happens after a stall; without sub-stepping everything would be
        // flung far outside the window in one step.
        repeat(20) { engine.step(10f) }

        engine.bodies.forEach { body ->
            assertTrue(body.x.isFinite() && body.y.isFinite())
            assertTrue(body.x >= body.radius - 0.5f && body.x <= 1080f - body.radius + 0.5f)
            assertTrue(body.y >= body.radius - 0.5f && body.y <= 1920f - body.radius + 0.5f)
        }
    }

    @Test
    fun `a throw is capped and slows down in still air`() {
        val engine = engine()
        val body = engine.bodies.first()
        assertEquals(0, engine.startDrag(body.x, body.y))
        engine.dragTo(body.x + 100f, body.y + 100f)
        engine.endDrag(vx = 50_000f, vy = 0f)

        assertTrue("throw was not capped", body.vx <= AntigravityEngine.MAX_THROW)
        val afterThrow = body.speed

        repeat(240) { engine.step(1f / 60f) }
        assertTrue("drag did not slow the throw", body.speed < afterThrow)
    }

    @Test
    fun `overlapping bodies separate`() {
        val engine = engine(count = 2)
        val a = engine.bodies[0]
        val b = engine.bodies[1]
        b.x = a.x
        b.y = a.y

        engine.step(1f / 60f)

        val distance = kotlin.math.hypot(b.x - a.x, b.y - a.y)
        assertTrue("bodies still overlap: $distance", distance >= a.radius + b.radius - 0.5f)
    }

    @Test
    fun `speed never exceeds the cap`() {
        val engine = engine(count = 8)
        repeat(300) { engine.step(1f / 60f) }
        engine.bodies.forEach { body ->
            assertTrue("speed ${body.speed} above cap", body.speed <= AntigravityEngine.MAX_SPEED + 1f)
        }
    }
}
