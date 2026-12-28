package buddy.android.surface.onboarding

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import buddy.android.surface.kit.DomainMark
import buddy.android.surface.kit.Icon
import buddy.android.surface.kit.IconMark
import buddy.android.surface.kit.PillButton
import buddy.android.surface.kit.VoiceBars
import buddy.android.surface.kit.floating
import buddy.android.surface.setup.Network
import buddy.android.surface.setup.WifiState
import buddy.android.surface.theme.LocalPalette
import buddy.android.surface.theme.SurfaceDomain
import buddy.android.surface.theme.Type

/** What the featured elements need from the run. */
data class FeatureContext(
    val voiceCount: Int,
    val people: Int,
    val quietHours: String,
    val readingDone: Boolean,
    val onReadingDone: () -> Unit,
    // What is actually on the phone, read rather than illustrated.
    val accounts: List<String> = emptyList(),
    val messaging: List<String> = emptyList(),
    val appCount: Int = 0,
    val onAddAccount: () -> Unit = {},
    val onMoveSim: () -> Unit = {},
    // First-run setup. Only the two setup steps read these.
    val networks: List<Network> = emptyList(),
    val wifiState: WifiState = WifiState.Off,
    val onJoin: (ssid: String, password: String?) -> Unit = { _, _ -> },
    val pin: String = "",
    val pinConfirming: Boolean = false,
    val pinMismatch: Boolean = false,
    val onPinKey: (Char) -> Unit = {},
    val onPinDelete: () -> Unit = {},
)

/** The one thing a step shows, kept small so the phrase stays the point. */
@Composable
fun FeatureView(feature: Feature, ctx: FeatureContext) {
    val p = LocalPalette.current
    val voiceCount = ctx.voiceCount
    when (feature) {
        Feature.Wifi -> WifiPicker(ctx.networks, ctx.wifiState, ctx.onJoin)
        Feature.Pin -> PinPad(ctx.pin, ctx.pinConfirming, ctx.pinMismatch, ctx.onPinKey, ctx.onPinDelete)

        // The two things no app can do for anyone. buddy opens the framework's own flow
        // and waits; everything else about moving in, he does by reading the phone.
        Feature.OldPhone -> Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth(),
        ) {
            PillButton("Move my number over", primary = true, onClick = ctx.onMoveSim)
            PillButton("Sign in to an account", primary = false, onClick = ctx.onAddAccount)
        }

        Feature.People -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf("S", "P", "M").forEach { initial ->
                Box(Modifier.size(60.dp).floating(CircleShape), contentAlignment = Alignment.Center) {
                    BasicText(initial, style = Type.cta.copy(color = p.text))
                }
            }
            BasicText(if (ctx.people > 3) "+${ctx.people - 3}" else "", style = Type.bodyMuted.copy(color = p.muted))
        }

        Feature.Accounts -> if (ctx.accounts.isEmpty()) {
            FeatureRows(listOf("No accounts yet" to false))
        } else {
            FeatureRows(ctx.accounts.take(4).map { it to true })
        }

        Feature.Messages -> if (ctx.messaging.isEmpty()) {
            FeatureRows(listOf("Messages" to true))
        } else {
            FeatureRows(ctx.messaging.take(4).map { it to true })
        }

        Feature.MoneyCap -> Row(verticalAlignment = Alignment.Bottom) {
            BasicText("£60", style = Type.number.copy(color = p.text))
            BasicText(" a day", style = Type.body.copy(color = p.muted), modifier = Modifier.padding(bottom = 8.dp))
        }

        // The real count: they are all still installed, which is the point of the step.
        Feature.Apps -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // The companions, with the middle left for buddy: he stands in front of them.
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                (SurfaceDomain.entries.take(4) + null + SurfaceDomain.entries.drop(4)).chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        row.forEach { d -> if (d != null) DomainMark(d, size = 68.dp) else Spacer(Modifier.size(68.dp)) }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            if (ctx.appCount > 0) {
                BasicText("all ${ctx.appCount} of them", style = Type.small.copy(color = p.dim))
            }
        }

        Feature.Voice -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BasicText("“Hey buddy, it's me.”", style = Type.quote.copy(color = p.muted, textAlign = TextAlign.Center))
            VoiceBars(active = voiceCount < 3)
            BasicText("${voiceCount.coerceAtMost(3)} of 3", style = Type.small.copy(color = p.dim))
        }

        Feature.Trust -> Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            TrustOption("Start careful", "I draft, you approve. I file email on my own. Nothing irreversible without you.", recommended = true)
            TrustOption("Let me act", "Reversible things straight away, shown in the brief. Money and strangers still wait for you.", recommended = false)
        }

        Feature.QuietHours -> BasicText(ctx.quietHours, style = Type.number.copy(color = p.text))

        Feature.OffLimits -> Row(
            Modifier.floating(RoundedCornerShape(24.dp)).padding(horizontal = 22.dp, vertical = 15.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText("Bedroom", style = Type.body.copy(color = p.text))
            BasicText("·", style = Type.body.copy(color = p.dim))
            BasicText("Doctor's", style = Type.body.copy(color = p.text))
        }

        Feature.BriefTimes -> Row(horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.Bottom) {
            BasicText("08:00", style = Type.number.copy(color = p.text))
            BasicText("18:30", style = Type.number.copy(color = p.muted))
        }

        Feature.Undo -> Row(
            Modifier.fillMaxWidth().floating(RoundedCornerShape(24.dp)).padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                BasicText("Archived 23 emails", style = Type.body.copy(color = p.text))
                BasicText("Receipts and newsletters you never open.", style = Type.small.copy(color = p.muted))
            }
            Box(Modifier.size(44.dp).clip(CircleShape).background(p.quiet), contentAlignment = Alignment.Center) { IconMark(Icon.UNDO, p.text, size = 20.dp) }
        }

        Feature.Reading -> ReadingRing(done = ctx.readingDone, onDone = ctx.onReadingDone)
    }
}

@Composable
private fun FeatureRows(rows: List<Pair<String, Boolean>>) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().floating(RoundedCornerShape(24.dp))) {
        rows.forEachIndexed { i, (name, here) ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicText(name, style = Type.body.copy(color = p.text), modifier = Modifier.weight(1f))
                if (here) IconMark(Icon.CHECK, p.accent, size = 20.dp, weight = 2.6f)
            }
            if (i < rows.lastIndex) Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
        }
    }
}

@Composable
private fun TrustOption(title: String, body: String, recommended: Boolean) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .floating(shape)
            .then(if (recommended) Modifier.border(2.dp, p.action, shape) else Modifier)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BasicText(title, style = Type.cta.copy(color = p.text))
        BasicText(body, style = Type.bodyMuted.copy(color = p.muted))
    }
}

/** Creeps to 90% while the bootstrap runs, then completes when it is done. */
@Composable
private fun ReadingRing(done: Boolean, onDone: () -> Unit) {
    val p = LocalPalette.current
    val progress = remember { Animatable(0f) }
    LaunchedEffect(done) {
        if (!done) {
            progress.animateTo(0.9f, tween(20_000, easing = LinearEasing))
        } else {
            progress.animateTo(1f, tween(600))
            onDone()
        }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Canvas(Modifier.size(150.dp)) {
            val stroke = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
            val inset = 9.dp.toPx()
            drawArc(p.line, 0f, 360f, false, Offset(inset, inset), Size(size.width - 2 * inset, size.height - 2 * inset), style = stroke)
            drawArc(p.accent, -90f, 360f * progress.value, false, Offset(inset, inset), Size(size.width - 2 * inset, size.height - 2 * inset), style = stroke)
        }
        Spacer(Modifier.height(4.dp))
    }
}
