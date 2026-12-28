package buddy.android.surface.onboarding

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import buddy.android.surface.creature.drawPose
import buddy.android.surface.creature.rig.Expression
import buddy.android.surface.creature.rig.pose
import buddy.android.surface.creature.rig.shaped
import buddy.android.surface.creature.stage.alive
import buddy.android.surface.kit.Wordmark
import buddy.android.surface.theme.LocalPalette
import buddy.android.surface.theme.SurfaceDomain
import buddy.android.surface.theme.Type
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The first thing the phone ever shows: [WakeFilm], once, then the walk-through. It ends with
 * him at the first step's place and size, in his resting pose, so the hand-off doesn't show.
 */
@Composable
fun WakeScreen(onDone: () -> Unit) {
    val p = LocalPalette.current
    val done by rememberUpdatedState(onDone)
    var ms by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = -1L
        while (ms < WakeFilm.DURATION_MS) {
            withFrameMillis { now ->
                // A dropped frame slows the film rather than skipping some of it.
                if (last >= 0L) ms += (now - last).coerceAtMost(50L)
                last = now
            }
        }
        done()
    }

    val film = WakeFilm.at(ms)
    var origin by remember { mutableStateOf(Offset.Zero) }
    var slot by remember { mutableStateOf<Rect?>(null) }
    val kin = remember(p) { SurfaceDomain.entries.map(p::kin) }

    // The same box StepStage lays itself out in.
    BoxWithConstraints(
        Modifier.fillMaxSize().background(p.background).statusBarsPadding().navigationBarsPadding()
            .onGloballyPositioned { origin = it.positionInRoot() },
    ) {
        val scale = maxWidth / 390.dp
        Column(
            Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Wordmark((96 * scale).sp, Modifier.alpha(film.words), pose = null) { slot = it }
            BasicText("Someone’s on it.", style = Type.voice.copy(color = p.muted, fontSize = 22.sp), modifier = Modifier.alpha(film.tagline))
        }
        Canvas(Modifier.fillMaxSize()) {
            val place = Place.centre
            val big = place.size.toPx() * scale
            val home = Rect(Offset(size.width * place.x - big / 2f, place.y.toPx() * scale), Size(big, big))

            if (film.family > 0f) {
                kin.forEachIndexed { i, k ->
                    // Each a little behind the last, out from behind him to their place in the ring.
                    val t = overshoot((film.family * 1.7f - i * 0.1f).coerceIn(0f, 1f))
                    val a = (i + 0.5f) * 2f * PI.toFloat() / kin.size - PI.toFloat() / 2f
                    val s = big * 0.42f * t
                    val c = home.center + Offset(cos(a) * size.width * 0.37f, sin(a) * size.width * 0.44f) * t
                    if (s > 1f) at(Rect(c - Offset(s / 2f, s / 2f), Size(s, s))) {
                        val pose = Expression.RESTING.pose.copy(gazeX = -cos(a) * 0.8f, gazeY = -sin(a) * 0.8f)
                        drawPose(pose.shaped(k.shape, eyes = 1.15f).alive(Expression.RESTING, (ms + i * 700).toLong(), 0f), k.skin, p.eye, p.text)
                    }
                }
            }

            val spot = slot?.let { lerp(home, it.translate(-origin), film.name) } ?: home
            val pop = overshoot(film.appear)
            if (pop > 0f) at(spot.scaled(pop)) {
                drawPose(film.pose, p.skin, p.eye.copy(alpha = film.eyes), p.text, arrived = film.skin, under = p.text)
            }
        }
    }
}

private fun Rect.scaled(by: Float): Rect = Rect(center - Offset(width, height) * (by / 2f), Size(width * by, height * by))

private fun DrawScope.at(r: Rect, draw: DrawScope.() -> Unit) = inset(r.left, r.top, size.width - r.right, size.height - r.bottom, draw)

/** Past the end and back: things that pop into place. */
private fun overshoot(t: Float): Float {
    val u = t - 1f
    return if (t <= 0f) 0f else 1f + 2.4f * u * u * u + 1.4f * u * u
}
