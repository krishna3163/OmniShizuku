package moe.shizuku.manager.ui.antigravity

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * One floating body of the antigravity field.
 *
 * Positions and velocities are in pixels and pixels per second, so the engine does not need to
 * know anything about density: the caller hands it radii that are already in pixels.
 */
class AntigravityBody(
    val index: Int,
    val radius: Float,
    var x: Float,
    var y: Float,
    var vx: Float = 0f,
    var vy: Float = 0f
) {
    /** Area-proportional mass, so a big orb shoves a small one the way a big thing does. */
    val mass: Float get() = max(radius * radius, 1f)

    val speed: Float get() = hypot(vx, vy)
}

/**
 * A deterministic zero-gravity simulation.
 *
 * There is no gravity here, which is the feature: the only forces are a slow wandering "air
 * current" that keeps the field alive, and drag, so the bodies drift forever instead of settling
 * into a pile at the bottom. Everything is frame-rate independent - [step] takes the elapsed
 * seconds and sub-divides large frames - so a 120Hz phone and a 60Hz one behave the same.
 *
 * Pure Kotlin on purpose: no Compose, no Android, so the physics can be unit tested and so the
 * drawing loop only has to read the result.
 */
class AntigravityEngine {

    private val mutableBodies = mutableListOf<AntigravityBody>()

    /** The bodies as they are now. Mutated in place by [step]; read it for drawing. */
    val bodies: List<AntigravityBody> get() = mutableBodies

    var width: Float = 0f
        private set
    var height: Float = 0f
        private set

    /** The body being held by a finger, or -1. A held body follows the pointer and has no inertia. */
    var draggedIndex: Int = -1
        private set

    private var elapsed = 0f

    /**
     * The bounds the field lives in. Called again whenever the window changes size - a rotation,
     * a fold, a split-screen resize - and the bodies are pulled back inside it.
     */
    fun setBounds(width: Float, height: Float) {
        this.width = max(width, 0f)
        this.height = max(height, 0f)
        mutableBodies.forEach(::keepInsideBounds)
    }

    /**
     * Creates [count] bodies of the given [radiusPx], placed on a loose spiral around the middle
     * and given a small starting drift, so the field begins already in motion.
     *
     * [random] is a parameter so tests can make a run repeatable.
     */
    fun populate(count: Int, radiusPx: Float, random: Random = Random.Default) {
        mutableBodies.clear()
        draggedIndex = -1
        elapsed = 0f
        if (count <= 0 || width <= 0f || height <= 0f) return
        val radius = radiusPx.coerceAtMost(min(width, height) * 0.22f)
        repeat(count) { index ->
            val angle = (index.toFloat() / count) * TWO_PI
            val distance = min(width, height) * (0.18f + 0.12f * (index % 3))
            val body = AntigravityBody(
                index = index,
                radius = radius,
                x = width / 2f + cos(angle) * distance,
                y = height / 2f + sin(angle) * distance,
                vx = (random.nextFloat() - 0.5f) * 220f,
                vy = (random.nextFloat() - 0.5f) * 220f
            )
            keepInsideBounds(body)
            mutableBodies += body
        }
    }

    /** Takes hold of the body under the pointer, if there is one. Answers its index, or -1. */
    fun startDrag(x: Float, y: Float): Int {
        val hit = mutableBodies.firstOrNull { body ->
            val dx = body.x - x
            val dy = body.y - y
            // A little larger than the orb, because a thumb is not a pixel.
            dx * dx + dy * dy <= (body.radius * 1.15f) * (body.radius * 1.15f)
        } ?: return -1
        draggedIndex = hit.index
        hit.vx = 0f
        hit.vy = 0f
        return hit.index
    }

    /** Moves the held body to the pointer, keeping it inside the window. */
    fun dragTo(x: Float, y: Float) {
        if (draggedIndex < 0) return
        val body = mutableBodies.getOrNull(draggedIndex) ?: return
        body.x = x
        body.y = y
        body.vx = 0f
        body.vy = 0f
        keepInsideBounds(body)
    }

    /** Lets the held body go with whatever velocity the throw had; that is the inertia. */
    fun endDrag(vx: Float = 0f, vy: Float = 0f) {
        if (draggedIndex < 0) return
        val body = mutableBodies.getOrNull(draggedIndex)
        draggedIndex = -1
        if (body == null) return
        body.vx = vx.coerceIn(-MAX_THROW, MAX_THROW)
        body.vy = vy.coerceIn(-MAX_THROW, MAX_THROW)
    }

    /** Advances the simulation by [dtSeconds]. Large frames are split so nothing tunnels. */
    fun step(dtSeconds: Float) {
        if (width <= 0f || height <= 0f || mutableBodies.isEmpty()) return
        var remaining = dtSeconds.coerceIn(0f, MAX_FRAME)
        while (remaining > 0f) {
            val step = min(remaining, MAX_SUB_STEP)
            integrate(step)
            remaining -= step
        }
    }

    private fun integrate(dt: Float) {
        elapsed += dt
        // Frame-rate independent drag: half the speed is lost every ~4 seconds in still air.
        val drag = exp(-DRAG_PER_SECOND * dt)

        for (body in mutableBodies) {
            if (body.index == draggedIndex) continue
            // The wandering current. Two different periods so the field never lines up and
            // marches in one direction; the phase is offset per body so they do not sync.
            val phase = body.index * 1.7f
            body.vx += cos(elapsed * 0.35f + phase) * CURRENT_ACCEL * dt
            body.vy += sin(elapsed * 0.27f + phase * 1.3f) * CURRENT_ACCEL * dt

            body.vx *= drag
            body.vy *= drag

            val speed = body.speed
            if (speed > MAX_SPEED) {
                val scale = MAX_SPEED / speed
                body.vx *= scale
                body.vy *= scale
            }
            body.x += body.vx * dt
            body.y += body.vy * dt
            bounceOffWalls(body)
        }
        resolveCollisions()
        // A collision can push a body through an edge; put it back before anyone draws it.
        mutableBodies.forEach(::keepInsideBounds)
    }

    private fun bounceOffWalls(body: AntigravityBody) {
        val radius = body.radius
        if (body.x - radius < 0f) {
            body.x = radius
            body.vx = abs(body.vx) * RESTITUTION
        } else if (body.x + radius > width) {
            body.x = width - radius
            body.vx = -abs(body.vx) * RESTITUTION
        }
        if (body.y - radius < 0f) {
            body.y = radius
            body.vy = abs(body.vy) * RESTITUTION
        } else if (body.y + radius > height) {
            body.y = height - radius
            body.vy = -abs(body.vy) * RESTITUTION
        }
    }

    private fun resolveCollisions() {
        for (i in mutableBodies.indices) {
            val a = mutableBodies[i]
            for (j in i + 1 until mutableBodies.size) {
                val b = mutableBodies[j]
                val dx = b.x - a.x
                val dy = b.y - a.y
                val touching = a.radius + b.radius
                val distanceSq = dx * dx + dy * dy
                if (distanceSq >= touching * touching) continue

                val distance = sqrt(distanceSq)
                // Exactly on top of each other: no normal exists, so pick one that is stable.
                val nx = if (distance > 0.0001f) dx / distance else 1f
                val ny = if (distance > 0.0001f) dy / distance else 0f
                val overlap = touching - distance

                separate(a, b, nx, ny, overlap)
                exchangeMomentum(a, b, nx, ny)
            }
        }
    }

    /** Pushes overlapping bodies apart, weighted by mass. A held body does not move. */
    private fun separate(a: AntigravityBody, b: AntigravityBody, nx: Float, ny: Float, overlap: Float) {
        val aHeld = a.index == draggedIndex
        val bHeld = b.index == draggedIndex
        if (aHeld && bHeld) return
        val total = a.mass + b.mass
        when {
            aHeld -> {
                b.x += nx * overlap
                b.y += ny * overlap
            }
            bHeld -> {
                a.x -= nx * overlap
                a.y -= ny * overlap
            }
            else -> {
                val aShare = b.mass / total
                val bShare = a.mass / total
                a.x -= nx * overlap * aShare
                a.y -= ny * overlap * aShare
                b.x += nx * overlap * bShare
                b.y += ny * overlap * bShare
            }
        }
    }

    /** A one-dimensional elastic collision along the contact normal. */
    private fun exchangeMomentum(a: AntigravityBody, b: AntigravityBody, nx: Float, ny: Float) {
        val aHeld = a.index == draggedIndex
        val bHeld = b.index == draggedIndex
        if (aHeld && bHeld) return

        val relativeX = b.vx - a.vx
        val relativeY = b.vy - a.vy
        val alongNormal = relativeX * nx + relativeY * ny
        // Already moving apart: resolving again would add energy.
        if (alongNormal > 0f) return

        val impulse = if (aHeld || bHeld) {
            // The held body is effectively infinite mass; the other one bounces off it.
            -(1f + RESTITUTION) * alongNormal
        } else {
            -(1f + RESTITUTION) * alongNormal / (1f / a.mass + 1f / b.mass)
        }
        if (!aHeld) {
            a.vx -= (impulse / a.mass) * nx
            a.vy -= (impulse / a.mass) * ny
        }
        if (!bHeld) {
            b.vx += (impulse / b.mass) * nx
            b.vy += (impulse / b.mass) * ny
        }
    }

    private fun keepInsideBounds(body: AntigravityBody) {
        if (width <= 0f || height <= 0f) return
        // A window smaller than two radii cannot hold the body centred inside its own edges, so
        // clamp the radius itself rather than letting the centre flip between the two walls.
        val radius = min(body.radius, min(width, height) / 2f)
        body.x = body.x.coerceIn(radius, width - radius)
        body.y = body.y.coerceIn(radius, height - radius)
    }

    companion object {
        private const val TWO_PI = (Math.PI * 2).toFloat()

        /** Coefficient of restitution for walls and body-to-body contact. Lightly bouncy. */
        const val RESTITUTION = 0.78f

        /** Fraction of speed lost per second in still air. */
        const val DRAG_PER_SECOND = 0.18f

        /** Acceleration of the slow current that keeps the field wandering. Pixels per second². */
        const val CURRENT_ACCEL = 26f

        /** Hard cap so a fast throw cannot tunnel through the edges. Pixels per second. */
        const val MAX_SPEED = 1600f

        /** The fastest a throw is allowed to leave a finger, in pixels per second. */
        const val MAX_THROW = 2600f

        /** The largest frame the engine will simulate, so a stall does not fling everything. */
        const val MAX_FRAME = 0.05f

        /** Sub-step length: 120Hz physics regardless of the display. */
        const val MAX_SUB_STEP = 1f / 120f
    }
}
