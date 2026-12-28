package buddy.android.surface.creature.rig

import kotlin.math.ceil
import kotlin.math.exp

/**
 * Turns the body while he works. It speeds up gently, and when the work stops it glides on to
 * the next angle where the shape looks as it did at rest, so he never snaps or stops askew.
 *
 * Pure and time-stepped like [PoseAnimator]; the caller owns the clock.
 */
class Spinner {
    /** Degrees clockwise, 0 at rest. */
    var angle = 0f
        private set
    private var speed = 0f
    private var stopAt = Float.NaN

    /** False once he is back at rest. */
    val turning: Boolean get() = angle != 0f || speed != 0f

    /** Advances by [dtMs]. [on] while he is working; [turn] is the shape's [BodyShape.turn]. */
    fun step(dtMs: Float, on: Boolean, turn: Float = BodyShape.SUN.turn): Float {
        if (!on && !turning) return 0f
        var left = dtMs.coerceIn(0f, MAX_DT_MS)
        while (left > 0f && (on || turning)) {
            val h = minOf(left, SUBSTEP_MS)
            left -= h
            advance(h / 1000f, on, turn)
        }
        return angle
    }

    /** Straight back to rest (reduced motion). */
    fun stop() {
        angle = 0f
        speed = 0f
        stopAt = Float.NaN
    }

    private fun advance(h: Float, on: Boolean, turn: Float) {
        if (on) {
            stopAt = Float.NaN
            speed += (CRUISE - speed) * (1f - exp(-h / SPIN_UP_S))
            angle += speed * h
            if (angle >= 360f) angle -= 360f
            return
        }
        // Far enough on that a critically damped glide can't overshoot it.
        if (stopAt.isNaN()) stopAt = ceil((angle + speed / GLIDE) / turn) * turn
        speed = (speed + (GLIDE * GLIDE * (stopAt - angle) - 2f * GLIDE * speed) * h).coerceIn(0f, MAX_SPEED)
        angle += speed * h
        if (stopAt - angle < 0.3f) stop()
    }

    companion object {
        /** Degrees a second at work: three scallops of the sun go by each second. */
        const val CRUISE = 90f
        const val MAX_SPEED = 170f
        private const val SPIN_UP_S = 0.35f
        private const val GLIDE = 4f
        private const val SUBSTEP_MS = 8f
        private const val MAX_DT_MS = 100f
    }
}
