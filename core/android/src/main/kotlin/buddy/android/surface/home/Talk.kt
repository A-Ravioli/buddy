package buddy.android.surface.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import buddy.android.surface.creature.stage.creatureAttention
import buddy.android.surface.creature.stage.creatureAvoid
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
 * The foot of the screen: the phone, talking, and typing. Three quiet marks with no bar under
 * them, until you type, when they make way for one pill.
 */
@Composable
fun Controls(
    listening: Boolean,
    typing: Boolean,
    prefill: String,
    onTyping: (Boolean) -> Unit,
    onPrefillConsumed: () -> Unit,
    onSend: (String) -> Unit,
    onHoldStart: () -> Unit,
    onHoldEnd: () -> Unit,
    onPhone: () -> Unit,
) {
    LaunchedEffect(prefill) { if (prefill.isNotEmpty()) onTyping(true) }
    AnimatedContent(
        targetState = typing,
        transitionSpec = {
            (fadeIn(tween(200, delayMillis = 60)) + slideInVertically(spring(0.75f, 420f)) { it / 3 }) togetherWith fadeOut(tween(90))
        },
        contentAlignment = Alignment.BottomCenter,
        label = "controls",
    ) { open ->
        if (open) {
            Composer(prefill, onPrefillConsumed, onSend, onClose = { onTyping(false) })
        } else {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 34.dp, vertical = 18.dp).height(72.dp).creatureAvoid(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(Icon.APPS, "Your phone", size = 52.dp, background = Color.Transparent, color = LocalPalette.current.muted, onClick = onPhone)
                MicButton(listening, onHoldStart, onHoldEnd, Modifier.creatureComposer())
                IconButton(Icon.KEYBOARD, "Type to buddy", size = 52.dp, background = Color.Transparent, color = LocalPalette.current.muted) { onTyping(true) }
            }
        }
    }
}

/** Typing to him. He watches the words arrive. */
@Composable
internal fun Composer(prefill: String, onPrefillConsumed: () -> Unit, onSend: (String) -> Unit, onClose: () -> Unit) {
    val p = LocalPalette.current
    var text by remember { mutableStateOf("") }
    var caretX by remember { mutableFloatStateOf(0f) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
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
        onClose()
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 24.dp)
            .creatureComposer()
            .floating(RoundedCornerShape(33.dp), lift = 18.dp)
            .height(66.dp)
            .padding(start = 24.dp, end = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (text.isEmpty()) BasicText("Ask me for anything", style = Type.body.copy(color = p.dim))
            BasicTextField(
                value = text,
                onValueChange = { text = it },
                textStyle = Type.body.copy(color = p.text),
                cursorBrush = SolidColor(p.accent),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send() }),
                onTextLayout = { caretX = it.getCursorRect(it.layoutInput.text.length).left },
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
            // The end of the words, for him to look at.
            Box(Modifier.offset { IntOffset(caretX.roundToInt(), 0) }.size(2.dp, 20.dp).creatureAttention(on = text.isNotEmpty()))
        }
        AnimatedContent(
            targetState = text.isNotBlank(),
            transitionSpec = { (scaleIn(spring(0.55f, 500f), initialScale = 0.5f) + fadeIn()) togetherWith fadeOut(tween(80)) },
            label = "send",
        ) { sendable ->
            if (sendable) {
                IconButton(Icon.SEND, "Send", size = 46.dp, background = p.action, color = p.onAction, onClick = ::send)
            } else {
                IconButton(Icon.CLOSE, "Stop typing", size = 46.dp, onClick = onClose)
            }
        }
    }
}

/** Hold it and he listens until you let go; tap it and he listens until you stop, or tap again. */
@Composable
internal fun MicButton(listening: Boolean, onHoldStart: () -> Unit, onHoldEnd: () -> Unit, modifier: Modifier = Modifier, size: Dp = 72.dp) {
    val p = LocalPalette.current
    val start by rememberUpdatedState(onHoldStart)
    val end by rememberUpdatedState(onHoldEnd)
    val already by rememberUpdatedState(listening)
    val look = if (listening) Modifier.clip(CircleShape).background(p.accent) else Modifier.floating(CircleShape)
    Box(
        modifier
            .size(size)
            .then(look)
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
    ) {
        if (listening) VoiceBars(active = true, bars = 4, height = 26.dp, color = p.onAccent) else IconMark(Icon.MIC, p.text, size = size * 0.39f)
    }
}

/** A press shorter than this is a tap. */
private const val TAP_NS = 350_000_000L
