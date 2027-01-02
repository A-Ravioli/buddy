package buddy.android.surface.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import buddy.android.automation.Using
import buddy.android.surface.creature.brain.Cue
import buddy.android.surface.creature.stage.LocalCreatureLife
import buddy.android.surface.creature.stage.creatureHome
import buddy.android.surface.kit.Icon
import buddy.android.surface.kit.IconButton
import buddy.android.surface.kit.PillButton
import buddy.android.surface.kit.floating
import buddy.android.surface.kit.pressable
import buddy.android.surface.theme.LocalPalette
import buddy.android.surface.theme.Type
import buddy.automation.PilotStatus
import kotlinx.coroutines.delay

/** How wide the background screen is for its height, before there is a frame to say. */
private const val ASPECT = 720f / 1560f

/** The way in to watching: the app he is in, live and tiny. */
@Composable
fun WatchChip(using: Using, frame: ImageBitmap?, onWatch: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.pressable(label = "Watch buddy use ${using.app ?: "the phone"}", onClick = onWatch)
            .floating(RoundedCornerShape(20.dp)).padding(start = 8.dp, end = 18.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(28.dp, 52.dp).clip(RoundedCornerShape(8.dp)).background(p.quiet)) {
            if (frame != null) Image(frame, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Column {
            BasicText(using.app ?: "Your phone", style = Type.button.copy(color = p.text))
            BasicText("Watch", style = Type.small.copy(color = p.muted))
        }
    }
}

/**
 * Him using an app, as it happens. The app is the background screen's own pixels; he is in it,
 * small, at the thing he is about to touch. Talk to him and he changes course. Take it off him
 * and it comes to your own screen exactly as it is.
 */
@Composable
fun WatchScreen(using: Using, frame: ImageBitmap?, actions: HomeActions, modifier: Modifier) {
    val p = LocalPalette.current
    val now = using.now
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 12.dp, bottom = 12.dp).heightIn(min = 52.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                BasicText(
                    when (now.status) {
                        PilotStatus.ASKING -> now.question ?: "Go ahead?"
                        PilotStatus.HANDED -> "All yours. Shall I carry on?"
                        else -> now.say.ifBlank { "Having a look" }
                    },
                    style = Type.header.copy(color = p.text),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                if (now.status == PilotStatus.ACTING) BasicText(using.app ?: "Opening an app", style = Type.small.copy(color = p.muted))
            }
            IconButton(Icon.CLOSE, "Stop watching", size = 44.dp) { actions.onWatch(false) }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            val aspect = frame?.let { it.width.toFloat() / it.height } ?: ASPECT
            Window(frame, now.pointerX, now.pointerY, now.taps, Modifier.aspectRatio(aspect, matchHeightConstraintsFirst = maxWidth / maxHeight > aspect))
        }
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            when (now.status) {
                PilotStatus.ASKING -> {
                    // What the button says is what the app's own button says, not his account of it.
                    PillButton(now.button?.take(28) ?: "Go ahead", primary = true, modifier = Modifier.weight(1f)) { actions.onAnswer(true) }
                    PillButton("Don't", primary = false, modifier = Modifier.weight(1f)) { actions.onAnswer(false) }
                }
                PilotStatus.HANDED -> {
                    PillButton("Carry on", primary = true, modifier = Modifier.weight(1f), onClick = actions.onCarryOn)
                    PillButton("I've done it", primary = false, modifier = Modifier.weight(1f), onClick = actions.onStop)
                }
                else -> {
                    PillButton("Take over", primary = false, modifier = Modifier.weight(1f), onClick = actions.onTakeOver)
                    PillButton("Stop", primary = false, modifier = Modifier.weight(1f), onClick = actions.onStop)
                }
            }
        }
    }
}

/** He is on it well before this; if something holds him up, the ripple goes without him. */
private const val LANDS_WITHIN_MS = 900

/** The app itself, with a ripple where he taps and a place for him to stand. */
@Composable
private fun Window(frame: ImageBitmap?, x: Float?, y: Float?, taps: Int, modifier: Modifier) {
    val p = LocalPalette.current
    val ripple = remember { Animatable(1f) }
    val life = LocalCreatureLife.current
    LaunchedEffect(taps) {
        if (taps > 0) {
            // He is what presses it, so it gives when he lands on it.
            if (life != null && !life.still) {
                val before = life.landings
                life.cue(Cue.STOMP)
                for (wait in 0 until LANDS_WITHIN_MS step 16) {
                    if (life.landings != before) break
                    delay(16L)
                }
            }
            ripple.snapTo(0f)
            ripple.animateTo(1f, tween(650, easing = LinearOutSlowInEasing))
        }
    }
    val shape = RoundedCornerShape(30.dp)
    BoxWithConstraints(modifier.floating(shape)) {
        if (frame != null) {
            Image(frame, "The app buddy is using", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        } else {
            BasicText("Opening…", style = Type.body.copy(color = p.dim, textAlign = TextAlign.Center), modifier = Modifier.align(Alignment.Center))
        }
        val px = x ?: 0.5f
        val py = y ?: 0.5f
        Canvas(Modifier.fillMaxSize()) {
            val t = ripple.value
            if (t < 1f) {
                val at = Offset(size.width * px, size.height * py)
                drawCircle(p.accent.copy(alpha = 0.35f * (1f - t)), radius = 34.dp.toPx() * (0.3f + 0.7f * t), center = at)
                drawCircle(p.accent.copy(alpha = 1f - t), radius = 34.dp.toPx() * (0.3f + 0.7f * t), center = at, style = Stroke(2.dp.toPx()))
            }
        }
        // Just below and right of the spot, like a hand, so what he is touching can be seen.
        Box(Modifier.offset(maxWidth * px + 14.dp, maxHeight * py + 12.dp).size(28.dp).creatureHome())
    }
}
