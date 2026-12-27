package buddy.android.surface.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import buddy.android.surface.creature.Mood
import buddy.android.surface.creature.stage.CREATURE_HOME_SIZE
import buddy.android.surface.creature.stage.creatureAnchor
import buddy.android.surface.creature.stage.creatureAvoid
import buddy.android.surface.creature.stage.creatureHome
import buddy.android.surface.kit.DoneBadge
import buddy.android.surface.kit.Icon
import buddy.android.surface.kit.IconButton
import buddy.android.surface.kit.WorkingDots
import buddy.android.surface.kit.Wordmark
import buddy.android.surface.kit.floating
import buddy.android.surface.theme.LocalPalette
import buddy.android.surface.theme.Type

/**
 * The whole app, most of the time. When nothing needs you it is him, large, in the middle of
 * an empty page, with a line under him saying how things stand. When something does, it is a
 * chat where every escalation is a card, and he gets smaller and goes to sit on the one that
 * is waiting (he lives on the stage above; see CreatureStage). Cards needing you are creature
 * anchors under their id; everything with words or buttons is a creature obstacle.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    state: SurfaceState,
    mood: Mood,
    prefill: String,
    onPrefillConsumed: () -> Unit,
    onResolve: (String, Boolean) -> Unit,
    onFix: (String) -> Unit,
    onSend: (String) -> Unit,
    onTimeline: () -> Unit,
    onPlayground: () -> Unit,
    onHoldStart: () -> Unit = {},
    onHoldEnd: () -> Unit = {},
) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize().background(p.background).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 22.dp, end = 16.dp, top = 10.dp, bottom = 10.dp).creatureAvoid(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Wordmark(
                26.sp,
                Modifier.combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                    onLongClick = onPlayground,
                ),
            )
            BasicText(
                state.status,
                style = Type.small.copy(color = p.muted, textAlign = TextAlign.End),
                modifier = Modifier.weight(1f),
            )
            IconButton(Icon.HISTORY, "What buddy did", background = p.card, modifier = Modifier.floating(CircleShape, lift = 6.dp), onClick = onTimeline)
        }

        if (state.quiet) Quiet(state, mood, Modifier.weight(1f)) else Chat(state, mood, onResolve, onFix, Modifier.weight(1f))

        Composer(mood, prefill, onPrefillConsumed, onSend, onHoldStart, onHoldEnd)
    }
}

/** His spot, and under it what he would say if you asked. */
@Composable
private fun Quiet(state: SurfaceState, mood: Mood, modifier: Modifier) {
    val p = LocalPalette.current
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(CREATURE_HOME_SIZE).creatureHome())
        Spacer(Modifier.height(36.dp))
        val now = when {
            state.locked -> Caption.LOCKED
            mood == Mood.WORKING -> Caption.WORKING
            mood == Mood.DONE -> Caption.DONE
            mood == Mood.LISTENING -> Caption.LISTENING
            else -> Caption.REST
        }
        // A fixed height, so he doesn't shift when the words under him change.
        Box(Modifier.heightIn(min = 112.dp).creatureAvoid(), contentAlignment = Alignment.TopCenter) {
            AnimatedContent(
                targetState = now,
                transitionSpec = {
                    (fadeIn(tween(240, delayMillis = 80)) + scaleIn(spring(0.6f, 420f), initialScale = 0.86f)) togetherWith fadeOut(tween(120))
                },
                contentAlignment = Alignment.TopCenter,
                label = "caption",
            ) { caption ->
                when (caption) {
                    Caption.LOCKED -> Status("Unlock me once and I'll wake up.")
                    Caption.LISTENING -> Status("I'm listening")
                    Caption.WORKING -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                        Status("On it")
                        WorkingDots(p.muted, Modifier.padding(bottom = 7.dp))
                    }
                    Caption.DONE -> DoneBadge()
                    Caption.REST -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        BasicText("Nothing needs you", style = Type.display.copy(color = p.text, textAlign = TextAlign.Center))
                        BasicText(
                            buildString {
                                append(if (state.handledToday == 1) "1 thing handled today" else "${state.handledToday} things handled today")
                                if (state.nextUp.isNotEmpty()) append("\nNext up: ${state.nextUp}")
                            },
                            style = Type.body.copy(color = p.muted, textAlign = TextAlign.Center),
                        )
                    }
                }
            }
        }
    }
}

private enum class Caption { REST, LISTENING, WORKING, DONE, LOCKED }

@Composable
private fun Status(text: String) {
    BasicText(text, style = Type.voice.copy(color = LocalPalette.current.muted, textAlign = TextAlign.Center))
}

@Composable
private fun Chat(state: SurfaceState, mood: Mood, onResolve: (String, Boolean) -> Unit, onFix: (String) -> Unit, modifier: Modifier) {
    val p = LocalPalette.current
    val list = rememberLazyListState()
    val working = mood == Mood.WORKING
    // Something was just said, by either of you: follow the conversation down to it.
    val said = state.items.count { it is UserSays || it is BuddySays }
    val talking = state.items.any { it is UserSays }
    LaunchedEffect(said, working) {
        if (talking) list.animateScrollToItem(state.items.size)
    }
    LazyColumn(
        modifier.fillMaxWidth().drawWithContent {
            drawContent()
            // The page runs out under the composer rather than being cut off by it.
            val fade = 28.dp.toPx()
            drawRect(
                Brush.verticalGradient(listOf(p.background.copy(alpha = 0f), p.background), size.height - fade, size.height),
                topLeft = Offset(0f, size.height - fade),
            )
        },
        state = list,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(state.items, key = { it.id }) { item ->
            val tag = if (item.needsYou) Modifier.creatureAnchor(item.id) else Modifier.creatureAvoid()
            Box(tag) { ChatItemView(item, onResolve, onFix) }
        }
        if (working) {
            item(key = "working") {
                Row(Modifier.padding(horizontal = 6.dp).creatureAvoid(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                    Status("On it")
                    WorkingDots(p.muted, Modifier.padding(bottom = 7.dp))
                }
            }
        }
    }
}

@Composable
private fun ChatItemView(item: ChatItem, onResolve: (String, Boolean) -> Unit, onFix: (String) -> Unit) {
    val p = LocalPalette.current
    when (item) {
        is BuddySays -> BasicText(item.text, style = Type.voice.copy(color = p.text), modifier = Modifier.padding(horizontal = 6.dp))
        is UserSays -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            Column(horizontalAlignment = Alignment.End) {
                Box(
                    Modifier
                        .widthIn(max = 300.dp)
                        .clip(RoundedCornerShape(22.dp, 22.dp, 6.dp, 22.dp))
                        .background(p.userBubble)
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                ) { BasicText(item.text, style = Type.body.copy(color = p.onUserBubble)) }
                if (item.viaEarbuds) BasicText("via earbuds", style = Type.chip.copy(color = p.dim), modifier = Modifier.padding(top = 4.dp, end = 4.dp))
            }
        }
        is Decision -> DecisionCard(item) { onResolve(item.id, it) }
        is HandOver -> HandOverCard(item) { onResolve(item.id, it) }
        is SuggestedReply -> SuggestedReplyCard(item) { onResolve(item.id, it) }
        is Hold -> HoldCard(item, onStop = { onResolve(item.id, false) }, onNow = { onResolve(item.id, true) })
        is Recall -> RecallCard(item) { }
        is Handled -> HandledCard(item)
        is Receipt -> ReceiptRow(item) { onFix(item.id) }
        is ComingUp -> ComingUpCard(item)
    }
}
