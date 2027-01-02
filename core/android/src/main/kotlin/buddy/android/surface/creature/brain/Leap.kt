package buddy.android.surface.creature.brain

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * One jump from where he is to where he is going, with a body in it: his eyes go first, he
 * gathers himself, he flies in an arc, he lands. Short ones are over before you have noticed;
 * long ones are worth watching. The brain reads [crouch] and the speed for the squash and
 * stretch, and lands him.
 *
 * Where he is going can move while he is in the air (a list settling, him changing size), and
 * he still comes down on it.
 */
class Leap private constructor(
    private val fromX: Float,
    private val fromY: Float,
    private val lift: Float,
    private val side: Float,
    private val lookMs: Float,
    private val crouchMs: Float,
    private val airMs: Float,
) {
    enum class Phase { LOOK, CROUCH, AIR, LANDED }

    private var ms = 0f
    var x = fromX
        private set
    var y = fromY
        private set
    var vx = 0f
        private set
    var vy = 0f
        private set

    val phase: Phase
        get() = when {
            ms < lookMs -> Phase.LOOK
            ms < lookMs + crouchMs -> Phase.CROUCH
            ms < lookMs + crouchMs + airMs -> Phase.AIR
            else -> Phase.LANDED
        }

    /** How far down he has gathered himself, 0 to 1. */
    val crouch: Float get() = if (phase == Phase.CROUCH) ((ms - lookMs) / crouchMs).let { it * (2f - it) } else 0f

    fun step(hMs: Float, toX: Float, toY: Float) {
        ms += hMs
        if (phase == Phase.LOOK || phase == Phase.CROUCH) return
        val t = ((ms - lookMs - crouchMs) / airMs).coerceIn(0f, 1f)
        // Mostly the even pace of something thrown, with a little of the ease of something alive.
        val u = 0.65f * t + 0.35f * t * t * (3f - 2f * t)
        val dx = toX - fromX
        val dy = toY - fromY
        val d = hypot(dx, dy)
        // The arc bows upward; going more or less straight up or down, it bows to the
        // side he was given. A hop is only ever up.
        var nx = 0f
        var ny = -1f
        if (side != 0f && d > 1f) {
            nx = dy / d; ny = -dx / d
            val flip = if (abs(ny) > 0.35f) ny > 0f else nx * side < 0f
            if (flip) { nx = -nx; ny = -ny }
        }
        val bow = 4f * t * (1f - t) * lift
        val px = x
        val py = y
        x = fromX + dx * u + nx * bow
        y = fromY + dy * u + ny * bow
        vx = (x - px) / (hMs / 1000f)
        vy = (y - py) / (hMs / 1000f)
    }

    companion object {
        /** To ([toX], [toY]). [span] is the height of the screen; [side] is -1 or 1, which way to bow; [running] skips the wind-up. */
        fun to(fromX: Float, fromY: Float, toX: Float, toY: Float, r: Float, span: Float, side: Float, running: Boolean = false): Leap {
            val d = hypot(toX - fromX, toY - fromY)
            val far = (d / span).coerceIn(0f, 1f)
            return Leap(
                fromX, fromY,
                lift = (d * 0.2f).coerceIn(r * 0.3f, span * 0.13f),
                side = side,
                lookMs = if (running) 0f else 40f + 70f * far,
                crouchMs = if (running) 0f else 70f + 60f * far,
                airMs = 210f + 330f * sqrt(far),
            )
        }

        /** Up and down on the spot, [lift] high. */
        fun hop(x: Float, y: Float, lift: Float, r: Float): Leap =
            Leap(x, y, lift, side = 0f, lookMs = 0f, crouchMs = 90f, airMs = 200f + 170f * sqrt((lift / r).coerceIn(0f, 1f)))
    }
}
