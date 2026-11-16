package buddy.android.surface.creature.stage

import buddy.android.surface.creature.brain.CreatureFrame
import buddy.android.surface.creature.rig.Expression
import buddy.android.surface.creature.rig.Pose
import buddy.android.surface.creature.rig.blinked
import buddy.android.surface.creature.rig.breathing
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/**
 * The stage's last step before painting, pure so it can be tested: the animated expression
 * pose with the frame's body (squash, lean) and gaze on top, then breath and blink.
 */
fun stagePose(animated: Pose, frame: CreatureFrame, clockMs: Long, lid: Float): Pose {
    val asleep = frame.expression == Expression.ASLEEP
    val period = if (asleep) SLEEP_BREATH_MS else BREATH_MS
    var p = animated.copy(
        body = animated.body.copy(
            squashX = animated.body.squashX * frame.squashX,
            squashY = animated.body.squashY * frame.squashY,
            lean = animated.body.lean + frame.lean,
        ),
        gazeX = (animated.gazeX + frame.gazeX).coerceIn(-1f, 1f),
        gazeY = (animated.gazeY + frame.gazeY).coerceIn(-1f, 1f),
    )
    p = p.breathing((clockMs % period) / period.toFloat())
    if (!asleep && lid > 0f) p = p.blinked(lid)
    if (frame.expression == Expression.WORKING) {
        val drift = 0.25f * sin(clockMs / 1200.0 * PI).toFloat()
        p = p.copy(gazeX = (p.gazeX + drift).coerceIn(-1f, 1f))
    }
    return p
}

/** A blink every three to six seconds, as a lid amount at a given clock. */
class Blinker(seed: Long = 0L) {
    private val random = Random(seed)
    private var next = -1L

    /** True while a blink is showing, so the stage keeps full frame rate for it. */
    fun blinking(clockMs: Long): Boolean = next >= 0L && clockMs >= next && clockMs < next + BLINK_MS

    fun lid(clockMs: Long): Float {
        if (next < 0L) next = clockMs + random.nextLong(3000L, 6000L)
        val t = (clockMs - next).toFloat() / BLINK_MS
        if (t < 0f) return 0f
        if (t >= 1f) {
            next = clockMs + random.nextLong(3000L, 6000L)
            return 0f
        }
        return 0.92f * (1f - abs(t * 2f - 1f))
    }

    /** Milliseconds until the next blink starts (0 while one is showing). */
    fun untilNext(clockMs: Long): Long = if (next < 0L) 0L else (next - clockMs).coerceAtLeast(0L)
}

const val BREATH_MS = 3200L
const val SLEEP_BREATH_MS = 5000L
const val BLINK_MS = 160L
