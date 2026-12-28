package buddy.android.surface.call

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import buddy.android.surface.creature.Creature
import buddy.android.surface.creature.Mood
import buddy.android.surface.kit.Icon
import buddy.android.surface.kit.IconMark
import buddy.android.surface.kit.floating
import buddy.android.surface.kit.pressable
import buddy.android.surface.theme.LocalPalette
import buddy.android.surface.theme.Type

/**
 * A call, in buddy's language rather than a keypad's. One name, one line saying where the
 * call has got to, and the two or three things a person actually does.
 *
 * buddy holds the dialer role, so this is the only call screen on the phone. It is also
 * the one place the creature is not the point: someone is calling, and the name is what
 * matters. He sits above it, ringing with it, then listening.
 */
@Composable
fun CallScreen(call: CallUi, onAnswer: () -> Unit, onEnd: () -> Unit, onMute: () -> Unit, onSpeaker: () -> Unit) {
    val p = LocalPalette.current
    val ringing = call.phase == Phase.RINGING

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(call.phase) {
        while (call.phase == Phase.ACTIVE) {
            now = System.currentTimeMillis()
            kotlinx.coroutines.delay(1_000)
        }
    }

    Column(
        Modifier.fillMaxSize().background(p.background).statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // The name floats a little above the middle rather than sitting at the top: on a
        // ringing phone it is the only thing being read, and a screen with a hole in the
        // middle of it reads as something still loading.
        Spacer(Modifier.weight(0.85f))
        Creature(
            mood = if (ringing) Mood.NEEDS_YOU else Mood.LISTENING,
            size = 132.dp,
            ripple = ringing,
        )
        Spacer(Modifier.size(36.dp))

        BasicText(
            call.name,
            style = Type.display.copy(color = p.text, textAlign = TextAlign.Center),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.size(10.dp))
        BasicText(
            line(call, now),
            style = Type.body.copy(color = p.muted, textAlign = TextAlign.Center),
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.weight(1f))

        if (call.phase == Phase.ACTIVE || call.phase == Phase.HOLDING) {
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Toggle(if (call.muted) Icon.MIC_OFF else Icon.MIC, "Mute", call.muted, onMute)
                Toggle(Icon.SPEAKER, "Speaker", call.speaker, onSpeaker)
            }
            Spacer(Modifier.size(32.dp))
        }

        Row(
            Modifier.fillMaxWidth().padding(bottom = 48.dp),
            horizontalArrangement = if (ringing) Arrangement.SpaceEvenly else Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (ringing) {
                Big(Icon.HANG_UP, "Decline", HANG_UP, Color.White, onEnd)
                Big(Icon.ANSWER, "Answer", p.action, p.onAction, onAnswer, pulse = true)
            } else {
                Big(Icon.HANG_UP, "End", HANG_UP, Color.White, onEnd)
            }
        }
    }
}

/** Where the call has got to, in words rather than a state name. */
private fun line(call: CallUi, now: Long): String = when (call.phase) {
    Phase.RINGING -> if (call.number != null && call.name != call.number) call.number else "Calling you"
    Phase.DIALING -> "Ringing…"
    Phase.HOLDING -> "On hold"
    Phase.ACTIVE -> CallStore.elapsed(call.connectedAt, now).ifEmpty { "Connected" }
}

/** Red, on this screen only: it is the one button here that ends something. */
private val HANG_UP = Color(0xFFD0403F)

@Composable
private fun Big(icon: Icon, label: String, color: Color, on: Color, onClick: () -> Unit, pulse: Boolean = false) {
    val p = LocalPalette.current
    val breath = if (pulse) {
        val transition = rememberInfiniteTransition(label = "answer")
        transition.animateFloat(
            initialValue = 1f,
            targetValue = 1.07f,
            animationSpec = infiniteRepeatable(tween(800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "answer-size",
        ).value
    } else {
        1f
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.scale(breath).pressable(label = label, onClick = onClick).size(76.dp).clip(CircleShape).background(color),
            contentAlignment = Alignment.Center,
        ) { IconMark(icon, on, size = 34.dp) }
        Spacer(Modifier.size(12.dp))
        BasicText(label, style = Type.small.copy(color = p.muted), modifier = Modifier.clearAndSetSemantics { })
    }
}

@Composable
private fun Toggle(icon: Icon, label: String, on: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        val look = if (on) Modifier.clip(CircleShape).background(p.action) else Modifier.floating(CircleShape, lift = 8.dp)
        Box(
            Modifier.pressable(label = if (on) "$label, on" else "$label, off", onClick = onClick).size(64.dp).then(look),
            contentAlignment = Alignment.Center,
        ) { IconMark(icon, if (on) p.onAction else p.text, size = 26.dp) }
        Spacer(Modifier.size(10.dp))
        BasicText(label, style = Type.small.copy(color = if (on) p.text else p.muted), modifier = Modifier.clearAndSetSemantics { })
    }
}
