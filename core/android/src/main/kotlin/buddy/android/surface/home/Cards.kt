package buddy.android.surface.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import buddy.android.surface.kit.DomainMark
import buddy.android.surface.kit.Icon
import buddy.android.surface.kit.IconMark
import buddy.android.surface.kit.PillButton
import buddy.android.surface.kit.floating
import buddy.android.surface.kit.pressable
import buddy.android.surface.theme.LocalPalette
import buddy.android.surface.theme.SurfaceDomain
import buddy.android.surface.theme.Type

@Composable
fun Card(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().floating(RoundedCornerShape(28.dp)).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) { content() }
}

/** Where a card came from: the companion for that kind of thing, and a line. Never an app's screen. */
@Composable
fun Source(domain: SurfaceDomain, text: String) {
    val p = LocalPalette.current
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        DomainMark(domain)
        BasicText(text, style = Type.chip.copy(color = p.muted), modifier = Modifier.weight(1f, fill = false))
    }
}

/** buddy's recommendation, and the other thing. */
@Composable
private fun Choice(accept: String, decline: String, onChoose: (Boolean) -> Unit) {
    Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PillButton(accept, primary = true, modifier = Modifier.weight(1f)) { onChoose(true) }
        PillButton(decline, primary = false, modifier = Modifier.weight(1f)) { onChoose(false) }
    }
}

@Composable
private fun Ask(domain: SurfaceDomain, source: String, title: String, why: String) {
    val p = LocalPalette.current
    Source(domain, source)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BasicText(title, style = Type.cardTitle.copy(color = p.text))
        if (why.isNotBlank()) BasicText(why, style = Type.bodyMuted.copy(color = p.muted))
    }
}

@Composable
fun DecisionCard(item: Decision, onChoose: (accepted: Boolean) -> Unit) = Card {
    Ask(item.domain, item.source, item.title, item.why)
    Choice(item.accept, item.decline, onChoose)
}

/** buddy cannot finish this one. The app is the only place it can be done. */
@Composable
fun HandOverCard(item: HandOver, onChoose: (open: Boolean) -> Unit) = Card {
    Ask(item.domain, item.app, item.title, item.why)
    Choice(item.open, item.later, onChoose)
}

/** Their message, his draft, and one bar to send it from. */
@Composable
fun SuggestedReplyCard(item: SuggestedReply, onChoose: (send: Boolean) -> Unit) {
    val p = LocalPalette.current
    Card {
        Source(item.domain, item.source)
        BasicText(
            item.quote,
            style = Type.quote.copy(color = p.text),
            modifier = Modifier
                .padding(end = 32.dp)
                .clip(RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp))
                .background(p.quiet)
                .padding(horizontal = 15.dp, vertical = 10.dp),
        )
        Row(
            Modifier.align(Alignment.End).padding(start = 32.dp)
                .pressable(label = "Change the reply: ${item.reply}") { onChoose(false) }
                .clip(RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp))
                .background(p.userBubble)
                .padding(horizontal = 15.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(item.reply, style = Type.quote.copy(color = p.onUserBubble), modifier = Modifier.weight(1f, fill = false))
            IconMark(Icon.PENCIL, p.onUserBubble.copy(alpha = 0.6f), size = 16.dp)
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText("Ready to send?", style = Type.cta.copy(color = p.text), modifier = Modifier.weight(1f))
            PillButton("Send", primary = true, modifier = Modifier.widthIn(min = 104.dp)) { onChoose(true) }
        }
    }
}

@Composable
fun HoldCard(item: Hold, onStop: () -> Unit, onNow: () -> Unit) {
    val p = LocalPalette.current
    Card {
        Ask(item.domain, item.source, item.title, item.why)
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(p.quiet)) {
            Box(Modifier.fillMaxWidth(item.fraction.coerceIn(0f, 1f)).height(6.dp).clip(RoundedCornerShape(3.dp)).background(p.accent))
        }
        // It runs by itself; neither button is the one buddy wants pressed.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton(item.stop, primary = false, modifier = Modifier.weight(1f), onClick = onStop)
            PillButton(item.now, primary = false, modifier = Modifier.weight(1f), onClick = onNow)
        }
    }
}

@Composable
fun RecallCard(item: Recall, onAction: (String) -> Unit) {
    val p = LocalPalette.current
    Card {
        item.lines.forEach { line ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BasicText(line.text, style = Type.quote.copy(color = p.text))
                Source(SurfaceDomain.CALLS, line.source)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item.actions.forEach { a -> PillButton(a, primary = false, modifier = Modifier.weight(1f)) { onAction(a) } }
        }
    }
}

@Composable
fun HandledCard(item: Handled) {
    val p = LocalPalette.current
    Card {
        BasicText("Handled ${item.since}", style = Type.chip.copy(color = p.muted))
        item.rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                DomainMark(row.domain)
                Column {
                    if (row.label.isNotEmpty()) BasicText(row.label, style = Type.chip.copy(color = p.muted))
                    BasicText(row.text, style = Type.bodyMuted.copy(color = p.text))
                }
            }
        }
    }
}

@Composable
fun ReceiptRow(item: Receipt, onFix: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        DomainMark(item.domain)
        BasicText(item.text, style = Type.body.copy(color = p.text), modifier = Modifier.weight(1f))
        PillButton(item.fix, primary = false, height = 44.dp, onClick = onFix)
    }
}

@Composable
fun ComingUpCard(item: ComingUp) {
    val p = LocalPalette.current
    Card {
        BasicText("Coming up", style = Type.chip.copy(color = p.muted))
        item.rows.forEach { (time, what) ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (time.isNotEmpty()) BasicText(time, style = Type.bodyMuted.copy(color = p.muted), modifier = Modifier.width(70.dp))
                BasicText(what, style = Type.bodyMuted.copy(color = p.text))
            }
        }
    }
}
