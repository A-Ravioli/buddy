package buddy.android.surface.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import buddy.android.surface.creature.Mood
import buddy.android.surface.creature.stage.creatureAttention
import buddy.android.surface.creature.stage.creatureComposer
import buddy.android.surface.kit.Icon
import buddy.android.surface.kit.IconButton
import buddy.android.surface.kit.IconMark
import buddy.android.surface.kit.VoiceBars
import buddy.android.surface.kit.floating
import buddy.android.surface.theme.LocalPalette
import buddy.android.surface.theme.Type
import kotlin.math.roundToInt

/**
 * Talking to him: one floating pill. Type and he watches the words arrive; use the
 * microphone, or hold buddy himself, and he listens.
 */
@Composable
fun Composer(
    mood: Mood,
    prefill: String,
    onPrefillConsumed: () -> Unit,
    onSend: (String) -> Unit,
    onHoldStart: () -> Unit = {},
    onHoldEnd: () -> Unit = {},
) {
    val p = LocalPalette.current
    var text by remember { mutableStateOf("") }
    var caretX by remember { mutableFloatStateOf(0f) }
    val listening = mood == Mood.LISTENING
    LaunchedEffect(prefill) {
        if (prefill.isNotEmpty()) {
            text = prefill
            onPrefillConsumed()
        }
    }
    fun send() {
        if (text.isBlank()) return
        onSend(text.trim())
        text = ""
    }

    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 16.dp)
            .creatureComposer()
            .floating(RoundedCornerShape(30.dp), lift = 18.dp)
            .height(60.dp)
            .padding(start = 22.dp, end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (listening) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    VoiceBars(active = true, bars = 9, height = 22.dp)
                    BasicText("Listening", style = Type.body.copy(color = p.muted))
                }
            } else {
                if (text.isEmpty()) BasicText("Ask buddy anything", style = Type.body.copy(color = p.dim))
                BasicTextField(
                    value = text,
                    onValueChange = { text = it },
                    textStyle = Type.body.copy(color = p.text),
                    cursorBrush = SolidColor(p.accent),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { send() }),
                    onTextLayout = { caretX = it.getCursorRect(it.layoutInput.text.length).left },
                    modifier = Modifier.fillMaxWidth(),
                )
                // The end of the words, for him to look at.
                Box(Modifier.offset { IntOffset(caretX.roundToInt(), 0) }.size(2.dp, 20.dp).creatureAttention(on = text.isNotEmpty()))
            }
        }
        AnimatedContent(
            targetState = text.isNotBlank() && !listening,
            transitionSpec = {
                (scaleIn(spring(0.55f, 500f), initialScale = 0.5f) + fadeIn()) togetherWith (scaleOut(targetScale = 0.5f) + fadeOut())
            },
            label = "send",
        ) { sendable ->
            if (sendable) {
                IconButton(Icon.SEND, "Send", background = p.action, color = p.onAction, onClick = ::send)
            } else {
                MicButton(listening, onHoldStart, onHoldEnd)
            }
        }
    }
}

/** Hold it and he listens until you let go; tap it and he listens until you stop, or tap again. */
@Composable
private fun MicButton(listening: Boolean, onHoldStart: () -> Unit, onHoldEnd: () -> Unit) {
    val p = LocalPalette.current
    val start by rememberUpdatedState(onHoldStart)
    val end by rememberUpdatedState(onHoldEnd)
    val already by rememberUpdatedState(listening)
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(if (listening) p.accent else p.quiet)
            .semantics { contentDescription = if (listening) "Stop listening" else "Talk to buddy" }
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    if (already) {
                        if (tryAwaitRelease()) end()
                        return@detectTapGestures
                    }
                    val from = System.nanoTime()
                    start()
                    var tapped = false
                    try {
                        tapped = tryAwaitRelease() && System.nanoTime() - from < TAP_NS
                    } finally {
                        if (!tapped) end()
                    }
                })
            },
        contentAlignment = Alignment.Center,
    ) { IconMark(Icon.MIC, if (listening) p.onAccent else p.text) }
}

/** A press shorter than this is a tap. */
private const val TAP_NS = 350_000_000L
