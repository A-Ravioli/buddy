package buddy.android.surface.onboarding

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import buddy.android.surface.creature.Creature
import buddy.android.surface.creature.CreatureCanvas
import buddy.android.surface.creature.Mood
import buddy.android.surface.creature.rig.Boot
import buddy.android.surface.creature.rig.RigLayout
import buddy.android.surface.creature.rig.lerp
import buddy.android.surface.theme.LocalPalette
import buddy.android.surface.theme.Type
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot

/**
 * The first thing the phone ever shows, on the creature rig. The screen is all buddy: the
 * whole screen is his body. Two eyes appear, shut, as if for the first time, and open
 * ([Boot.SHUT] into [Boot.AWAKE], the same opening the boot animation plays). Then the
 * ground comes in from the edges and leaves him standing in the middle, where the live
 * [Creature] takes over on exactly the frame this ends on, so the hand-off doesn't show.
 *
 * Runs once, about five seconds, then hands over to the flow. It ends centred: the
 * walk-through's first step floats him from here to its own place.
 */
@Composable
fun WakeScreen(onDone: () -> Unit) {
    val palette = LocalPalette.current
    val eyesIn = remember { Animatable(0f) } // the shut strokes appearing
    val eyeScale = remember { Animatable(0.7f) }
    val open = remember { Animatable(0f) } // 0 shut, 1 the resting face
    val radiusFraction = remember { Animatable(1f) } // 1 = covers the screen, 0 = the formed body
    val hi = remember { Animatable(0f) }
    var formed by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay(700)
        launch { eyesIn.animateTo(1f, tween(280)) }
        eyeScale.animateTo(1f, tween(280, easing = FastOutSlowInEasing))
        delay(250)
        launch { open.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) }
        eyeScale.animateTo(1.12f, tween(220, easing = CubicBezierEasing(0.2f, 0.9f, 0.3f, 1.3f)))
        eyeScale.animateTo(1f, tween(200, easing = FastOutSlowInEasing))
        delay(500)
        radiusFraction.animateTo(0f, tween(1300, easing = CubicBezierEasing(0.6f, 0f, 0.2f, 1f)))
        formed = true
        delay(300)
        hi.animateTo(1f, tween(500))
        delay(1000)
        onDone()
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(palette.background)) {
        val density = LocalDensity.current
        val bodyDp = 120.dp
        // The rig's body: radius 19 of the 40-unit face, centred in the face box.
        val bodyRadiusPx = with(density) { bodyDp.toPx() } * (RigLayout.BODY_RADIUS / RigLayout.UNITS)
        val centreY = maxHeight / 2f - 60.dp
        // The circle sits above the middle, so it must reach the far bottom corners.
        val coverPx = with(density) { hypot(maxWidth.toPx() / 2f, (maxHeight - centreY).toPx()) } + 8f
        val faceBox = Modifier
            .align(Alignment.TopCenter)
            .offset(y = centreY - bodyDp / 2)
            .size(bodyDp)

        if (formed) {
            Box(faceBox) {
                Creature(mood = Mood.RESTING, size = bodyDp, color = palette.bot, eyeColor = palette.eye)
            }
        } else {
            Canvas(Modifier.fillMaxSize()) {
                val r = bodyRadiusPx + (coverPx - bodyRadiusPx) * radiusFraction.value
                drawCircle(
                    color = palette.bot,
                    radius = r,
                    center = Offset(size.width / 2f, with(density) { centreY.toPx() }),
                )
            }
            Box(faceBox.scale(eyeScale.value).alpha(eyesIn.value)) {
                CreatureCanvas(
                    pose = lerp(Boot.SHUT, Boot.AWAKE, open.value),
                    size = bodyDp,
                    body = false,
                    color = palette.bot,
                    eyeColor = palette.eye,
                )
            }
        }
        BasicText(
            text = "Hi.",
            style = Type.display.copy(color = palette.text, textAlign = TextAlign.Center),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = centreY + bodyDp / 2 + 28.dp)
                .padding(horizontal = 36.dp)
                .alpha(hi.value),
        )
    }
}
