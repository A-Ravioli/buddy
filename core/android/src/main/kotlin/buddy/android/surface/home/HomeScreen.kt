package buddy.android.surface.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import buddy.android.automation.Using
import buddy.android.surface.creature.Mood
import buddy.android.surface.creature.brain.Cue
import buddy.android.surface.creature.stage.CREATURE_ASKING_SIZE
import buddy.android.surface.creature.stage.CREATURE_HOME_SIZE
import buddy.android.surface.creature.stage.LocalCreatureLife
import buddy.android.surface.creature.stage.creatureAnchor
import buddy.android.surface.creature.stage.creatureAvoid
import buddy.android.surface.creature.stage.creatureHome
import buddy.android.surface.kit.DoneBadge
import buddy.android.surface.kit.WorkingDots
import buddy.android.surface.theme.LocalPalette
import buddy.android.surface.theme.Type
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** What the home can be asked to do. */
data class HomeActions(
    val onResolve: (String, Boolean) -> Unit = { _, _ -> },
    val onSend: (String) -> Unit = {},
    val onHoldStart: () -> Unit = {},
    val onHoldEnd: () -> Unit = {},
    val onPhone: () -> Unit = {},
    val onWatch: (Boolean) -> Unit = {},
    val onAnswer: (Boolean) -> Unit = {},
    val onStop: () -> Unit = {},
    val onTakeOver: () -> Unit = {},
    val onCarryOn: () -> Unit = {},
    val onPrefillConsumed: () -> Unit = {},
)

/**
 * The phone, most of the time: him. There is no header, no clock of ours, no list; he takes up
 * the screen and it is his. Words come up under him when he has something to say and go again
 * when they have been read.
 *
 * Two things change that. When something needs you he brings it, one at a time, and sits on it
 * ([Asking]). And when he is using an app he gets on with it in the background, and you can watch
 * if you like ([WatchScreen]): the app fills the phone, and he does it in front of you.
 *
 * @param corner the radius of the screen's own corners.
 * @param nudge counts taps on him; each one makes him say how things stand.
 */
@Composable
fun HomeScreen(
    state: SurfaceState,
    mood: Mood,
    using: Using? = null,
    frame: ImageBitmap? = null,
    watching: Boolean = false,
    prefill: String = "",
    nudge: Int = 0,
    actions: HomeActions = HomeActions(),
    corner: Dp = 44.dp,
) {
    val p = LocalPalette.current
    val life = LocalCreatureLife.current
    val send = { words: String ->
        life?.cue(Cue.GULP)
        actions.onSend(words)
    }
    if (using != null && watching) {
        WatchScreen(using, frame, actions.copy(onSend = send), listening = mood == Mood.LISTENING, corner = corner)
        return
    }
    var typing by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(p.background).statusBarsPadding().navigationBarsPadding().imePadding()) {
        val asking = state.asking
        when {
            using == null && asking != null && mood != Mood.LISTENING -> Asking(state, asking, actions, Modifier.weight(1f))
            else -> Alone(state, mood, using, frame, nudge, actions, Modifier.weight(1f))
        }
        Controls(
            listening = mood == Mood.LISTENING,
            typing = typing,
            prefill = prefill,
            onTyping = { typing = it },
            onPrefillConsumed = actions.onPrefillConsumed,
            onSend = send,
            onHoldStart = actions.onHoldStart,
            onHoldEnd = actions.onHoldEnd,
            onPhone = actions.onPhone,
        )
    }
}

/** Just him, and whatever he is saying. */
@Composable
private fun Alone(state: SurfaceState, mood: Mood, using: Using?, frame: ImageBitmap?, nudge: Int, actions: HomeActions, modifier: Modifier) {
    val p = LocalPalette.current
    Column(
        modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(CREATURE_HOME_SIZE).creatureHome())
        Spacer(Modifier.height(30.dp))
        // A fixed height, so he doesn't shift when words come and go.
        Box(Modifier.fillMaxWidth().padding(horizontal = 36.dp).heightIn(min = 128.dp), contentAlignment = Alignment.TopCenter) {
            when {
                state.locked -> Line("Unlock me once and I'll wake up.")
                mood == Mood.LISTENING -> Unit
                mood == Mood.DONE && state.exchange?.reply == null -> DoneBadge()
                using != null -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    Line(using.now.say.ifBlank { "On it" }, dots = true)
                    WatchChip(using, frame) { actions.onWatch(true) }
                }
                mood == Mood.WORKING -> Line(state.exchange?.said.orEmpty(), dots = true)
                else -> Passing(state, nudge)
            }
        }
        Spacer(Modifier.weight(0.7f))
    }
}

/** The last thing he said, or how things stand when he is tapped, for as long as it takes to read. */
@Composable
private fun Passing(state: SurfaceState, nudge: Int) {
    val said = state.exchange?.reply
    var words by remember { mutableStateOf("") }
    var showing by remember { mutableStateOf(false) }
    suspend fun speak(text: String) {
        words = text
        showing = text.isNotEmpty()
        delay(2_600L + 55L * text.length)
        showing = false
    }
    LaunchedEffect(said) { if (!said.isNullOrEmpty()) speak(said) }
    LaunchedEffect(nudge) { if (nudge > 0) speak(state.standing) }
    AnimatedVisibility(
        showing,
        enter = fadeIn(tween(260)) + slideInVertically(spring(0.7f, 380f)) { it / 4 },
        exit = fadeOut(tween(700)),
    ) { Line(words) }
}

/** Something he says. */
@Composable
private fun Line(text: String, dots: Boolean = false) {
    val p = LocalPalette.current
    Column(Modifier.creatureAvoid(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BasicText(text, style = Type.voice.copy(color = if (dots) p.muted else p.text, textAlign = TextAlign.Center))
        if (dots) WorkingDots(p.muted)
    }
}

/**
 * He brings one thing, and sits on it until it is settled. Its edge shows at the foot of the
 * screen; he jumps down onto it, and it comes up with him on top.
 */
@Composable
private fun Asking(state: SurfaceState, item: ChatItem, actions: HomeActions, modifier: Modifier) {
    val p = LocalPalette.current
    val life = LocalCreatureLife.current
    val up = remember(item.id) { Animatable(if (life == null || life.still) 1f else 0f) }
    // Enough to see, and for him to aim at, from the first frame; then a little more.
    val peek = remember(item.id) { Animatable(6f) }
    LaunchedEffect(item.id) { peek.animateTo(PEEK, spring(dampingRatio = 0.6f, stiffness = 380f)) }
    LaunchedEffect(item.id) {
        // If something holds him up it comes without him: it is there to be answered.
        var waited = 0L
        while (up.value < 1f && life != null && life.perched != item.id && waited < FETCH_MS) {
            delay(16L)
            waited += 16L
        }
        up.animateTo(1f, spring(dampingRatio = 0.68f, stiffness = 210f))
    }
    Column(modifier.fillMaxWidth().clipToBounds().padding(horizontal = 16.dp)) {
        Spacer(Modifier.weight(1f))
        val words = state.exchange?.reply ?: state.brief
        if (words.isNotBlank()) {
            BasicText(words, style = Type.voice.copy(color = p.text), modifier = Modifier.padding(horizontal = 12.dp).graphicsLayer { alpha = up.value.coerceIn(0f, 1f) }.creatureAvoid(), maxLines = 6)
        }
        // Room for him to sit on the card without sitting on the words.
        Spacer(Modifier.height(CREATURE_ASKING_SIZE + 14.dp))
        Box(
            Modifier.layout { measurable, constraints ->
                val card = measurable.measure(constraints)
                val down = card.height + FOOT.roundToPx() - peek.value.dp.roundToPx()
                layout(card.width, card.height) { card.place(0, (down * (1f - up.value)).roundToInt()) }
            }.creatureAnchor(item.id),
        ) { AskingCard(item) { actions.onResolve(item.id, it) } }
        val more = state.items.size - 1
        Row(Modifier.fillMaxWidth().height(FOOT).padding(top = 14.dp).graphicsLayer { alpha = (up.value * 6f - 5f).coerceIn(0f, 1f) }, horizontalArrangement = Arrangement.Center) {
            if (more > 0) BasicText(if (more == 1) "Then one more thing" else "Then $more more", style = Type.small.copy(color = p.muted), modifier = Modifier.creatureAvoid())
        }
    }
}

/** The strip under the card, and how much of the card shows before he has fetched it, in dp. */
private val FOOT = 42.dp
private const val PEEK = 30f
private const val FETCH_MS = 1_200L
