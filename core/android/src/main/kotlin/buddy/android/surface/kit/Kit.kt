package buddy.android.surface.kit

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import buddy.android.surface.creature.Companion
import buddy.android.surface.creature.stage.CREATURE_SEAT_SIZE
import buddy.android.surface.creature.stage.creatureHome
import buddy.android.surface.theme.LocalPalette
import buddy.android.surface.theme.SurfaceDomain
import buddy.android.surface.theme.Type
import kotlin.math.PI
import kotlin.math.sin

/*
 * The few pieces every screen is built from. Everything is round, white and lifted a little
 * off the paper (outlined rather than lifted in the dark, where a shadow can't show), and
 * everything you can press gives under the finger.
 */

/** Lifts a [shape] off the ground: a wide soft shadow in the light, a hairline in the dark. */
fun Modifier.floating(shape: Shape, lift: Dp = 14.dp): Modifier = composed {
    val p = LocalPalette.current
    if (p.dark) {
        Modifier.clip(shape).background(p.card).border(1.dp, p.line, shape)
    } else {
        Modifier
            .shadow(lift, shape, clip = false, ambientColor = SHADOW, spotColor = SHADOW)
            .clip(shape)
            .background(p.card)
    }
}

private val SHADOW = Color(0xFF6B5F4C).copy(alpha = 0.55f)

/** A button's behaviour with no look of its own: it squashes under the finger and springs back. */
fun Modifier.pressable(enabled: Boolean = true, label: String? = null, onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.95f else 1f, spring(dampingRatio = 0.5f, stiffness = 700f), label = "press")
    Modifier
        .scale(scale)
        .clickable(source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
        .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)
}

/** The one button: black for what buddy recommends, soft grey for the other thing. */
@Composable
fun PillButton(
    label: String,
    primary: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = 48.dp,
    onClick: () -> Unit,
) {
    val p = LocalPalette.current
    val alpha by animateFloatAsState(if (enabled) 1f else 0.35f, label = "enabled")
    Box(
        modifier
            .pressable(enabled, onClick = onClick)
            .alpha(alpha)
            .height(height)
            .clip(RoundedCornerShape(height * 0.38f))
            .background(if (primary) p.action else p.quiet)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(label, style = Type.button.copy(color = if (primary) p.onAction else p.text), maxLines = 1)
    }
}

/** An icon in a circle. [label] is what it does, for anyone who can't see it. */
@Composable
fun IconButton(
    icon: Icon,
    label: String,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    background: Color = LocalPalette.current.quiet,
    color: Color = LocalPalette.current.text,
    onClick: () -> Unit,
) {
    Box(
        modifier.pressable(label = label, onClick = onClick).size(size).clip(CircleShape).background(background),
        contentAlignment = Alignment.Center,
    ) { IconMark(icon, color, size = size * 0.46f) }
}

/** The top of every screen that isn't home: a way back, what this is, and his seat ([seat]), where he comes to sit. */
@Composable
fun ScreenHeader(title: String, onBack: () -> Unit, modifier: Modifier = Modifier, seat: Boolean = true, trailing: @Composable RowScope.() -> Unit = {}) {
    val p = LocalPalette.current
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(Icon.BACK, "Back", background = p.card, modifier = Modifier.floating(CircleShape, lift = 6.dp), onClick = onBack)
        BasicText(title, style = Type.header.copy(color = p.text), modifier = Modifier.weight(1f))
        trailing()
        if (seat) Box(Modifier.size(CREATURE_SEAT_SIZE).creatureHome())
    }
}

/** The companion that stands for [domain], alive. */
@Composable
fun DomainMark(domain: SurfaceDomain, modifier: Modifier = Modifier, size: Dp = 28.dp) {
    val kin = LocalPalette.current.kin(domain)
    Companion(kin.shape, kin.skin, modifier, size)
}

/** It is done: a tick on a disc of buddy's colour. */
@Composable
fun DoneBadge(modifier: Modifier = Modifier, size: Dp = 56.dp) {
    val p = LocalPalette.current
    Box(
        modifier.size(size).shadow(if (p.dark) 0.dp else 14.dp, CircleShape, clip = false, ambientColor = SHADOW, spotColor = SHADOW)
            .clip(CircleShape).background(p.accent),
        contentAlignment = Alignment.Center,
    ) { IconMark(Icon.CHECK, p.onAccent, size = size * 0.6f, weight = 2.8f) }
}

/** Three dots taking turns to hop: something is under way. */
@Composable
fun WorkingDots(color: Color, modifier: Modifier = Modifier) {
    val t by rememberInfiniteTransition(label = "dots")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "phase")
    Canvas(modifier.size(22.dp, 12.dp)) {
        val r = 1.8.dp.toPx()
        for (i in 0..2) {
            val hop = sin((t - i * 0.14f).mod(1f) * 2f * PI.toFloat()).coerceAtLeast(0f)
            drawCircle(color, r, Offset(r + i * (size.width - 2 * r) / 2f, size.height - r - hop * (size.height - 2 * r)))
        }
    }
}

/** What listening looks like: a row of bars rising and falling. */
@Composable
fun VoiceBars(active: Boolean, modifier: Modifier = Modifier, bars: Int = 12, height: Dp = 44.dp, color: Color = LocalPalette.current.accent) {
    val t by rememberInfiniteTransition(label = "voice")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "phase")
    Canvas(modifier.height(height).width(height * bars * 0.22f)) {
        val w = size.width / (bars * 2 - 1)
        for (i in 0 until bars) {
            // Two waves out of step, so no two bars move together.
            val wave = 0.5f + 0.28f * sin(2 * PI * (t + i * 0.17)).toFloat() + 0.22f * sin(2 * PI * (2 * t + i * 0.31)).toFloat()
            val h = (size.height * if (active) 0.2f + 0.8f * wave else 0.2f).coerceAtLeast(w)
            drawRoundRect(color, Offset(i * 2 * w, (size.height - h) / 2f), Size(w, h), CornerRadius(w / 2f))
        }
    }
}
