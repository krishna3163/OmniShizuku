package moe.shizuku.manager.launchercontext

/**
 * The last touch position, read from `getevent -p`. The kernel keeps the last value of ABS_X and
 * ABS_Y, so one query after a long-press tells where the finger was, without watching input.
 * Accessibility services are not told touch coordinates, so this needs Shizuku or root.
 */
internal object LastTouch {

    private val X = axis("0000")
    private val Y = axis("0001")
    private val MT_X = axis("0035")

    private fun axis(code: String) =
        Regex("""(?<![0-9a-f])$code\s+: value (-?\d+), min (-?\d+), max (-?\d+)""")

    /**
     * The position as fractions (0..1) of the panel in its natural orientation, or null when there
     * is no single touchscreen that reports one.
     */
    fun parse(getevent: String): Pair<Float, Float>? =
        getevent.split("add device").mapNotNull { device ->
            if (!MT_X.containsMatchIn(device)) return@mapNotNull null
            val x = fraction(X.find(device)) ?: return@mapNotNull null
            val y = fraction(Y.find(device)) ?: return@mapNotNull null
            // Both zero is a panel that was never written, not a touch in the corner.
            if (x == 0f && y == 0f) null else x to y
        }.singleOrNull()

    private fun fraction(match: MatchResult?): Float? {
        val (value, min, max) = match?.destructured ?: return null
        val span = max.toFloat() - min.toFloat()
        if (span <= 0f) return null
        return ((value.toFloat() - min.toFloat()) / span).takeIf { it in 0f..1f }
    }

    /** Turns natural-orientation fractions into the fractions of the screen as rotated now (0..3). */
    fun rotate(point: Pair<Float, Float>, rotation: Int): Pair<Float, Float> {
        val (x, y) = point
        return when (rotation) {
            1 -> y to 1f - x
            2 -> 1f - x to 1f - y
            3 -> 1f - y to x
            else -> x to y
        }
    }
}
