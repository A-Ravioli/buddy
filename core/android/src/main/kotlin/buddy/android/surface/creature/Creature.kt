package buddy.android.surface.creature

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import buddy.android.surface.creature.rig.Expression
import buddy.android.surface.creature.rig.Pose
import buddy.android.surface.creature.rig.PoseAnimator
import buddy.android.surface.creature.rig.RigLayout
import buddy.android.surface.creature.rig.blinked
import buddy.android.surface.creature.rig.breathing
import buddy.android.surface.creature.rig.expression
import buddy.android.surface.creature.rig.isReaction
import buddy.android.surface.creature.rig.pose
import buddy.android.surface.theme.LocalPalette
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * buddy in one of its eight state moods. Same signature as before the rig; it now draws
 * [mood]'s [Expression] through [PoseAnimator] and [drawPose].
 *
 * Reacts in about a quarter second and settles in about half. At rest it breathes and
 * blinks; WORKING lets its gaze drift and NEEDS_YOU bobs.
 *
 * @param body draw the body; false draws the face alone (the chin under the screen, or the
 *   wake-up sequence where the whole screen is the body).
 */
@Composable
fun Creature(
    mood: Mood,
    modifier: Modifier = Modifier,
    gaze: Gaze = Gaze.AHEAD,
    size: Dp = 52.dp,
    color: Color = LocalPalette.current.bot,
    eyeColor: Color = LocalPalette.current.eye,
    body: Boolean = true,
    glow: Boolean = false,
    grain: Boolean = false,
    onTap: (() -> Unit)? = null,
) = Creature(
    expression = mood.expression(),
    modifier = modifier,
    gaze = gaze,
    size = size,
    color = color,
    eyeColor = eyeColor,
    body = body,
    glow = glow,
    grain = grain,
    onTap = onTap,
)

/**
 * buddy showing any of the sixteen expressions. Changes to a reaction use the quick
 * react curve, changes to a state the slower settle; nothing here decays a reaction back
 * to a state, which is the caller's (the stage's) job.
 */
@Composable
fun Creature(
    expression: Expression,
    modifier: Modifier = Modifier,
    gaze: Gaze = Gaze.AHEAD,
    size: Dp = 52.dp,
    color: Color = LocalPalette.current.bot,
    eyeColor: Color = LocalPalette.current.eye,
    body: Boolean = true,
    glow: Boolean = false,
    grain: Boolean = false,
    onTap: (() -> Unit)? = null,
) {
    val target = expression.pose.gazing(gaze)
    val animator = remember { PoseAnimator(target) }
    var frame by remember { mutableStateOf(target) }
    var clock by remember { mutableLongStateOf(0L) }

    LaunchedEffect(target) { animator.animateTo(target, react = expression.isReaction) }
    LaunchedEffect(Unit) {
        var last = -1L
        while (true) {
            withFrameMillis { now ->
                val dt = if (last < 0L) 0L else now - last
                last = now
                clock += dt
                frame = animator.step(dt.toFloat())
            }
        }
    }

    val blinks = remember { Blinks() }
    val glowAmount by animateFloatAsState(if (glow) expression.glow else 0f, tween(400), label = "glow")
    val pose = ambient(frame, expression, clock, blinks)
    val bob = if (expression == Expression.NEEDS_YOU) -1.2f * (0.5f + 0.5f * sin(clock / 700.0 * PI).toFloat()) else 0f
    val listening = expression == Expression.LISTENING
    val ring = (clock % RING_MS) / RING_MS.toFloat()

    val tap = if (onTap != null) {
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onTap,
        )
    } else Modifier

    Box(modifier.size(size).then(tap)) {
        Canvas(Modifier.size(size)) {
            val u = this.size.minDimension / RigLayout.UNITS
            val centre = Offset(this.size.width / 2f, this.size.height / 2f)
            if (glowAmount > 0f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(color.copy(alpha = glowAmount), color.copy(alpha = 0f)),
                        center = centre,
                        radius = 32f * u,
                    ),
                    radius = 32f * u,
                    center = centre,
                )
            }
            if (listening) {
                val r = RigLayout.BODY_RADIUS * u * (1f + 0.6f * ring)
                drawCircle(color.copy(alpha = 0.5f * (1f - ring)), radius = r, center = centre)
            }
            translate(top = bob * u) {
                drawPose(pose, color, eyeColor, grain = grain, body = body)
            }
        }
    }
}

/**
 * The lowest level: [pose] drawn as given, no animation, no blink. The stage drives this
 * with its own clock.
 */
@Composable
fun CreatureCanvas(
    pose: Pose,
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
    color: Color = LocalPalette.current.bot,
    eyeColor: Color = LocalPalette.current.eye,
    body: Boolean = true,
    grain: Boolean = false,
) {
    Canvas(modifier.size(size)) { drawPose(pose, color, eyeColor, grain = grain, body = body) }
}

/** [Gaze] as rig gaze, added to whatever the pose already looks at. */
fun Pose.gazing(gaze: Gaze): Pose {
    val (x, y) = when (gaze) {
        Gaze.AHEAD -> return this
        Gaze.UP -> 0f to -1f
        Gaze.DOWN -> 0f to 1f
        Gaze.LEFT -> -1f to 0f
        Gaze.RIGHT -> 1f to 0f
    }
    return copy(gazeX = (gazeX + x).coerceIn(-1f, 1f), gazeY = (gazeY + y).coerceIn(-1f, 1f))
}

/** How much the glow behind the face shows: the state's [Mood.glow], a soft one for reactions. */
private val Expression.glow: Float
    get() = if (isReaction) 0.3f else Mood.entries[ordinal].glow

private const val RING_MS = 1600L
private const val BREATH_MS = 3200L
private const val SLEEP_BREATH_MS = 5000L
private const val BLINK_MS = 160L

/** A blink every three to six seconds, as a lid amount at a given clock. */
private class Blinks {
    private val random = Random(System.nanoTime())
    private var next = -1L

    fun lid(clock: Long): Float {
        if (next < 0L) next = clock + random.nextLong(3000L, 6000L)
        val t = (clock - next).toFloat() / BLINK_MS
        if (t < 0f) return 0f
        if (t >= 1f) {
            next = clock + random.nextLong(3000L, 6000L)
            return 0f
        }
        return 0.92f * (1f - kotlin.math.abs(t * 2f - 1f))
    }
}

/** Breath, blink and the WORKING drift on top of the animated pose. */
private fun ambient(pose: Pose, expression: Expression, clock: Long, blinks: Blinks): Pose {
    val asleep = expression == Expression.ASLEEP
    val period = if (asleep) SLEEP_BREATH_MS else BREATH_MS
    var p = pose.breathing((clock % period) / period.toFloat())
    if (!asleep) p = p.blinked(blinks.lid(clock))
    if (expression == Expression.WORKING) {
        val drift = 0.25f * sin(clock / 1200.0 * PI).toFloat()
        p = p.copy(gazeX = (p.gazeX + drift).coerceIn(-1f, 1f))
    }
    return p
}
