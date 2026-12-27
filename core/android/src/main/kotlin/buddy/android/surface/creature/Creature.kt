package buddy.android.surface.creature

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.currentCompositeKeyHash
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import buddy.android.surface.creature.rig.BodyShape
import buddy.android.surface.creature.rig.Expression
import buddy.android.surface.creature.rig.Pose
import buddy.android.surface.creature.rig.PoseAnimator
import buddy.android.surface.creature.rig.Skin
import buddy.android.surface.creature.rig.Spinner
import buddy.android.surface.creature.rig.expression
import buddy.android.surface.creature.rig.isReaction
import buddy.android.surface.creature.rig.pose
import buddy.android.surface.creature.rig.shaped
import buddy.android.surface.creature.stage.Blinker
import buddy.android.surface.creature.stage.alive
import buddy.android.surface.theme.LocalPalette
import kotlinx.coroutines.delay
import kotlin.random.Random

/** buddy in one of his eight state moods, staying where he is put. See the overload below. */
@Composable
fun Creature(
    mood: Mood,
    modifier: Modifier = Modifier,
    gaze: Gaze = Gaze.AHEAD,
    size: Dp = 52.dp,
    ripple: Boolean = mood == Mood.LISTENING,
    onTap: (() -> Unit)? = null,
) = Creature(mood.expression(), modifier, gaze, size, ripple, onTap)

/**
 * buddy showing any of his sixteen expressions, in place. He breathes, blinks, and turns while
 * he works. Changes to a reaction use the quick react curve, changes to a state the slower
 * settle; nothing here decays a reaction back to a state, which is the caller's job.
 *
 * @param ripple rings spreading off his outline: he is listening, or someone is ringing.
 */
@Composable
fun Creature(
    expression: Expression,
    modifier: Modifier = Modifier,
    gaze: Gaze = Gaze.AHEAD,
    size: Dp = 52.dp,
    ripple: Boolean = expression == Expression.LISTENING,
    onTap: (() -> Unit)? = null,
) {
    val palette = LocalPalette.current
    val target = expression.pose.gazing(gaze)
    val working by rememberUpdatedState(expression == Expression.WORKING)
    val animator = remember { PoseAnimator(target) }
    val spinner = remember { Spinner() }
    val seed = currentCompositeKeyHash
    val blinker = remember { Blinker(seed.toLong()) }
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
                spinner.step(dt.toFloat(), on = working)
                frame = animator.step(dt.toFloat())
            }
        }
    }

    val tap = if (onTap != null) {
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onTap,
        )
    } else Modifier

    Box(modifier.size(size).then(tap)) {
        // Everything that moves is read here, in the draw, so a breath costs no recomposition.
        Canvas(Modifier.size(size)) {
            val pose = frame.alive(expression, clock, blinker.lid(clock), spinner.angle)
            if (ripple) drawRipple(pose, palette.ripple, clock)
            drawPose(pose, palette.skin, palette.eye, palette.text)
        }
    }
}

/** Two rings of [color] leaving [pose]'s outline, one behind the other. */
fun DrawScope.drawRipple(pose: Pose, color: Color, clockMs: Long) {
    for (k in 0..1) {
        val t = ((clockMs + k * RIPPLE_MS / 2) % RIPPLE_MS) / RIPPLE_MS.toFloat()
        drawSilhouette(pose, color.copy(alpha = 0.45f * (1f - t) * (1f - t)), scale = 1f + 0.42f * t)
    }
}

/** The lowest level: [pose] drawn as given, no animation, no blink. */
@Composable
fun CreatureCanvas(
    pose: Pose,
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
    skin: Skin = LocalPalette.current.skin,
    eyeColor: Color = LocalPalette.current.eye,
    markColor: Color = LocalPalette.current.text,
) {
    Canvas(modifier.size(size)) { drawPose(pose, skin, eyeColor, markColor) }
}

/**
 * One of buddy's companions: a small creature of its own [shape] and [skin] that stands for a
 * kind of thing he handles. It only blinks and glances, and sleeps between, so a screen full
 * of them costs nothing.
 */
@Composable
fun Companion(shape: BodyShape, skin: Skin, modifier: Modifier = Modifier, size: Dp = 26.dp, eyeColor: Color = LocalPalette.current.eye) {
    val rest = remember(shape) { Expression.RESTING.pose.shaped(shape, eyes = if (size < 40.dp) SMALL_EYES else 1.1f) }
    var pose by remember(shape) { mutableStateOf(rest) }
    // Its own rhythm, by where it is on the screen, so no two move together.
    val seed = currentCompositeKeyHash
    LaunchedEffect(shape) {
        val random = Random(seed)
        val blinker = Blinker(seed.toLong())
        val animator = PoseAnimator(rest)
        var clock = 0L
        while (true) {
            // One little moment every few seconds: look somewhere, or back at you.
            delay(random.nextLong(1800L, 5200L))
            val away = rest.copy(gazeX = GLANCES.random(random), gazeY = GLANCES.random(random) * 0.6f)
            animator.animateTo(if (animator.target == rest) away else rest, react = true)
            var last = -1L
            blinker.now(clock)
            while (!animator.settled || blinker.blinking(clock)) {
                withFrameMillis { now ->
                    val dt = if (last < 0L) 0L else now - last
                    last = now
                    clock += dt
                    pose = animator.step(dt.toFloat()).alive(Expression.RESTING, 0L, blinker.lid(clock))
                }
            }
            pose = animator.current
        }
    }
    Canvas(modifier.size(size)) { drawPose(pose, skin, eyeColor, eyeColor) }
}

/** [Gaze] as rig gaze, added to whatever the pose already looks at. */
fun Pose.gazing(gaze: Gaze): Pose {
    val (x, y) = when (gaze) {
        Gaze.AHEAD -> return this
        Gaze.UP -> 0f to -0.8f
        Gaze.DOWN -> 0f to 0.8f
        Gaze.LEFT -> -0.8f to 0f
        Gaze.RIGHT -> 0.8f to 0f
    }
    return copy(gazeX = (gazeX + x).coerceIn(-1f, 1f), gazeY = (gazeY + y).coerceIn(-1f, 1f))
}

private const val RIPPLE_MS = 2000L
private const val SMALL_EYES = 1.3f
private val GLANCES = listOf(-0.8f, -0.4f, 0f, 0.4f, 0.8f)
