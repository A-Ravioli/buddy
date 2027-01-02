package buddy.android.surface.creature.stage

import buddy.android.surface.creature.brain.Rect
import kotlin.math.hypot
import kotlin.math.max

/**
 * What the body picks up from the phone around it. [voice] is how loud the person is, 0..1;
 * [tilt] is how far to lean to stay upright when the phone is tipped, in degrees.
 */
data class Senses(val voice: Float = 0f, val tilt: Float = 0f) {
    companion object {
        val NONE = Senses()
    }
}

/**
 * The give in him: he leans out towards a finger near him, dents under one on him, and wobbles
 * back when it goes. [reach] and [dent] are for `Body.pullX`/`pullY` and `dentX`/`dentY`, in
 * shares of his radius. Pure and time-stepped like the rest of him.
 */
class SoftBody {
    /** A point on a spring. */
    class Spring {
        var x = 0f
            private set
        var y = 0f
            private set
        private var vx = 0f
        private var vy = 0f
        val moving: Boolean get() = hypot(x, y) > 1e-3f || hypot(vx, vy) > 1e-2f

        fun step(h: Float, tx: Float, ty: Float) {
            vx += (STIFF * (tx - x) - DAMP * vx) * h
            vy += (STIFF * (ty - y) - DAMP * vy) * h
            x += vx * h
            y += vy * h
        }

        fun rest() { x = 0f; y = 0f; vx = 0f; vy = 0f }
    }

    val reach = Spring()
    val dent = Spring()

    val moving: Boolean get() = reach.moving || dent.moving

    /** [finger] is where the touch is, if there is one; he is at ([cx], [cy]) with radius [r]. */
    fun step(dtMs: Float, finger: Rect?, cx: Float, cy: Float, r: Float) {
        var ux = 0f
        var uy = 0f
        var out = 0f
        var into = 0f
        if (finger != null && r > 0f) {
            val dx = (finger.centerX - cx) / r
            val dy = (finger.centerY - cy) / r
            val d = max(hypot(dx, dy), 1e-3f)
            ux = dx / d
            uy = dy / d
            // On him, he gives way; near him, he reaches; further off he has only his eyes for it.
            if (d < 1f) into = DENT * d else out = REACH * max(0f, 1f - (d - 1f) / FAR)
        }
        var left = dtMs.coerceIn(0f, 100f)
        while (left > 0f) {
            val h = minOf(left, 8f) / 1000f
            left -= 8f
            reach.step(h, ux * out, uy * out)
            dent.step(h, ux * into, uy * into)
        }
        if (finger == null && !moving) { reach.rest(); dent.rest() }
    }

    private companion object {
        const val DENT = 0.17f
        const val REACH = 0.16f
        /** How many radii out he stops reaching. */
        const val FAR = 2.2f
        const val STIFF = 260f
        const val DAMP = 11f
    }
}
