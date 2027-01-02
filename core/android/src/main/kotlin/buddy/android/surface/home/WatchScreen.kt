package buddy.android.surface.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import buddy.android.automation.Using
import buddy.android.surface.creature.brain.Cue
import buddy.android.surface.creature.stage.LocalCreatureLife
import buddy.android.surface.creature.stage.creatureHome
import buddy.android.surface.kit.Aura
import buddy.android.surface.kit.Icon
import buddy.android.surface.kit.IconButton
import buddy.android.surface.kit.IconMark
import buddy.android.surface.kit.floating
import buddy.android.surface.kit.pressable
import buddy.android.surface.theme.LocalPalette
import buddy.android.surface.theme.Type
import buddy.automation.PilotStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How wide the background screen is for its height, before there is a frame to say. */
private const val ASPECT = 720f / 1337f

/**
 * How much of the foot of the screen is for watching with rather than watching, above the
 * navigation bar. The background screen is made to fit what is left (see BackgroundScreen), so
 * nothing in the app is behind the buttons.
 */
val WATCH_FOOT = 148.dp

/** He is at it in the background: what in, live and tiny, and the button to watch. */
@Composable
fun WatchChip(using: Using, frame: ImageBitmap?, onWatch: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.pressable(label = "Watch buddy use ${using.app ?: "the phone"}", onClick = onWatch)
            .floating(RoundedCornerShape(24.dp)).padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(28.dp, 48.dp).clip(RoundedCornerShape(8.dp)).background(p.quiet)) {
            if (frame != null) Image(frame, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        BasicText(using.app ?: "Your phone", style = Type.button.copy(color = p.text))
        Row(
            Modifier.height(48.dp).clip(RoundedCornerShape(18.dp)).background(p.action).padding(start = 13.dp, end = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconMark(Icon.WATCH, p.onAction, size = 20.dp)
            BasicText("Watch", style = Type.button.copy(color = p.onAction))
        }
    }
}

/**
 * Him using the phone, as it happens, and the phone is what you see: the app he is in, edge to
 * edge, live off the background screen, with him small in it at the thing he is about to touch.
 * His light runs round the glass for as long as he has hold of it ([Aura]), and deepens at the
 * foot, where you can say something, take it off him, stop him, or leave him to it.
 *
 * @param corner the radius of the screen's own corners, for the light to follow.
 */
@Composable
fun WatchScreen(
    using: Using,
    frame: ImageBitmap?,
    actions: HomeActions,
    listening: Boolean = false,
    corner: Dp = 44.dp,
) {
    val p = LocalPalette.current
    val now = using.now
    val still = LocalCreatureLife.current?.still == true
    var typing by remember { mutableStateOf(false) }
    val asking = now.status == PilotStatus.ASKING
    // His light comes up from the foot as the app comes forward.
    val on = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { on.animateTo(1f, tween(620, easing = LinearOutSlowInEasing)) }
    val flare = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val energy by animateFloatAsState(if (listening) 2f else if (asking) 0.55f else 1f, tween(500), label = "energy")
    var foot by remember { mutableIntStateOf(0) }

    Box(Modifier.fillMaxSize().background(p.background)) {
        Column(Modifier.fillMaxSize().graphicsLayer { alpha = (on.value * 3f).coerceAtMost(1f); scaleX = 0.94f + 0.06f * on.value; scaleY = scaleX }) {
            // The app's own colour carries on up behind the clock.
            Box(Modifier.fillMaxWidth().background(frame?.let(::topColor) ?: p.background).statusBarsPadding())
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                val aspect = frame?.let { it.width.toFloat() / it.height } ?: ASPECT
                Window(
                    frame, now.pointerX, now.pointerY, now.taps,
                    Modifier.aspectRatio(aspect, matchHeightConstraintsFirst = maxWidth / maxHeight > aspect),
                ) { scope.launch { flare.snapTo(1f); flare.animateTo(0f, tween(700)) } }
            }
            Spacer(Modifier.navigationBarsPadding().height(WATCH_FOOT))
        }
        Aura(
            p.aura, p.background, corner, with(LocalDensity.current) { foot.toDp() }, Modifier.fillMaxSize(),
            spread = { on.value }, energy = energy, flare = { flare.value }, still = still,
        )
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().onSizeChanged { foot = it.height }
                .navigationBarsPadding().imePadding().heightIn(min = WATCH_FOOT)
                .graphicsLayer { alpha = (on.value * 2f - 1f).coerceIn(0f, 1f); translationY = (1f - on.value) * 24.dp.toPx() },
            verticalArrangement = Arrangement.Bottom,
        ) {
            if (typing) {
                Composer("", {}, actions.onSend, onClose = { typing = false })
                return@Column
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 26.dp, end = 18.dp).heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    // What he wants to do is never cut short: it is what you are saying yes to.
                    BasicText(
                        when (now.status) {
                            PilotStatus.ASKING -> now.question ?: "Go ahead?"
                            PilotStatus.HANDED -> "All yours. Shall I carry on?"
                            else -> now.say.ifBlank { "Having a look" }
                        },
                        style = Type.header.copy(color = p.text),
                        maxLines = if (asking) 6 else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (now.status == PilotStatus.ACTING) BasicText(using.app ?: "Opening an app", style = Type.small.copy(color = p.muted), maxLines = 1)
                }
                IconButton(Icon.KEYBOARD, "Type to buddy", background = Color.Transparent) { typing = true }
                IconButton(Icon.DOWN, "Leave him to it", background = Color.Transparent) { actions.onWatch(false) }
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 8.dp, bottom = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // What the yes says is what the app's own button says, not his account of it.
                val (left, right) = when (now.status) {
                    PilotStatus.ASKING -> Choice("Don't") { actions.onAnswer(false) } to Choice(now.button?.take(28) ?: "Go ahead", true) { actions.onAnswer(true) }
                    PilotStatus.HANDED -> Choice("I've done it", onClick = actions.onStop) to Choice("Carry on", true, actions.onCarryOn)
                    else -> Choice("Take over", onClick = actions.onTakeOver) to Choice("Stop", onClick = actions.onStop)
                }
                FootButton(left, Modifier.weight(1f))
                MicButton(listening, actions.onHoldStart, actions.onHoldEnd, size = 60.dp)
                FootButton(right, Modifier.weight(1f))
            }
        }
    }
}

private class Choice(val label: String, val primary: Boolean = false, val onClick: () -> Unit)

/** A button on his light: solid, so it reads whatever is moving about underneath. */
@Composable
private fun FootButton(choice: Choice, modifier: Modifier) {
    val p = LocalPalette.current
    Box(
        modifier.pressable(onClick = choice.onClick).height(56.dp).clip(RoundedCornerShape(22.dp))
            .background(if (choice.primary) p.action else p.card).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { BasicText(choice.label, style = Type.button.copy(color = if (choice.primary) p.onAction else p.text), maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

/** The colour along the very top of what he is looking at. */
internal fun topColor(frame: ImageBitmap): Color = frame.toPixelMap(frame.width / 2, 1, 1, 1)[0, 0]

/** He is on it well before this; if something holds him up, the ripple goes without him. */
private const val LANDS_WITHIN_MS = 900

/** The app itself, with a ripple where he taps and a place for him to stand. */
@Composable
private fun Window(frame: ImageBitmap?, x: Float?, y: Float?, taps: Int, modifier: Modifier, onPress: () -> Unit) {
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
            onPress()
            ripple.snapTo(0f)
            ripple.animateTo(1f, tween(650, easing = LinearOutSlowInEasing))
        }
    }
    BoxWithConstraints(modifier) {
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
