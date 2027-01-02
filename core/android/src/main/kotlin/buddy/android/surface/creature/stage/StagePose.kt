package buddy.android.surface.creature.stage

import buddy.android.surface.creature.brain.CreatureFrame
import buddy.android.surface.creature.rig.Easing
import buddy.android.surface.creature.rig.Expression
import buddy.android.surface.creature.rig.Pose
import buddy.android.surface.creature.rig.blinked
import buddy.android.surface.creature.rig.breathing
import kotlin.math.abs
import kotlin.math.max
import kotlin.random.Random

/**
 * The stage's last step before painting, pure so it can be tested: the animated expression
 * pose with the frame's body (squash, lean), gaze and [spin] on top, what he feels ([soft], [senses]), then breath and blink.
 */
fun stagePose(
    animated: Pose, frame: CreatureFrame, clockMs: Long, lid: Float, spin: Float = 0f,
    soft: SoftBody? = null, senses: Senses = Senses.NONE,
): Pose =
    animated.copy(
        body = animated.body.copy(
            // His voice is his whole body: he swells with yours as you talk.
            squashX = animated.body.squashX * frame.squashX * (1f + 0.05f * senses.voice),
            squashY = animated.body.squashY * frame.squashY * (1f + 0.07f * senses.voice),
            lean = animated.body.lean + frame.lean + senses.tilt,
            wobble = 0.05f * senses.voice,
            pullX = soft?.reach?.x ?: 0f,
            pullY = soft?.reach?.y ?: 0f,
            dentX = soft?.dent?.x ?: 0f,
            dentY = soft?.dent?.y ?: 0f,
        ),
        gazeX = (animated.gazeX + frame.gazeX).coerceIn(-1f, 1f),
        gazeY = (animated.gazeY + frame.gazeY).coerceIn(-1f, 1f),
    )
        .alive(frame.expression, clockMs, max(lid, frame.lid), spin)

/**
 * What never stops, on top of any pose: breath, blinks, the turning body and, at work, eyes
 * that scan the job from side to side.
 */
fun Pose.alive(expression: Expression, clockMs: Long, lid: Float, spin: Float = 0f): Pose {
    val asleep = expression == Expression.ASLEEP
    val period = if (asleep) SLEEP_BREATH_MS else BREATH_MS
    var p = breathing((clockMs % period) / period.toFloat())
    p = p.copy(body = p.body.copy(wobble = p.body.wobble + if (asleep) 0.006f else 0.014f, phase = clockMs / 1000f))
    if (!asleep && lid > 0f) p = p.blinked(lid)
    if (spin != 0f) p = p.copy(body = p.body.copy(spin = p.body.spin + spin))
    if (expression == Expression.WORKING) {
        // Along the line, then a quicker flick back: reading, not swaying.
        val t = (clockMs % SCAN_MS) / SCAN_MS.toFloat()
        val along = if (t < 0.75f) t / 0.75f else 1f - (t - 0.75f) / 0.25f
        p = p.copy(gazeX = (p.gazeX + SCAN * (2f * Easing.inOutCubic(along) - 1f)).coerceIn(-1f, 1f))
    }
    return p
}

/** A blink every three to six seconds, now and then a double one, as a lid amount at a given clock. */
class Blinker(seed: Long = 0L) {
    private val random = Random(seed)
    private var next = -1L
    private var doubled = false

    /** True while a blink is showing, so the stage keeps full frame rate for it. */
    fun blinking(clockMs: Long): Boolean = next >= 0L && clockMs >= next && clockMs < next + BLINK_MS

    fun lid(clockMs: Long): Float {
        if (next < 0L) next = clockMs + random.nextLong(3000L, 6000L)
        val t = (clockMs - next).toFloat() / BLINK_MS
        if (t < 0f) return 0f
        if (t >= 1f) {
            val twice = !doubled && random.nextFloat() < DOUBLE_CHANCE
            doubled = twice
            next = clockMs + if (twice) DOUBLE_GAP_MS else random.nextLong(3000L, 6000L)
            return 0f
        }
        return 1f - abs(t * 2f - 1f)
    }

    /** Blink at [clockMs] rather than waiting for the next one. */
    fun now(clockMs: Long) {
        next = clockMs
    }

    /** Milliseconds until the next blink starts (0 while one is showing). */
    fun untilNext(clockMs: Long): Long = if (next < 0L) 0L else (next - clockMs).coerceAtLeast(0L)
}

const val BREATH_MS = 3200L
const val SLEEP_BREATH_MS = 5000L
const val BLINK_MS = 170L
private const val DOUBLE_CHANCE = 0.2f
private const val DOUBLE_GAP_MS = 90L
/** One pass of the eyes across the work, and how far they go. */
private const val SCAN_MS = 1800L
private const val SCAN = 0.5f
