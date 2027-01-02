package buddy.android.surface.home

import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import buddy.android.device.PastCall
import buddy.android.device.TextLine
import buddy.android.device.TextThread
import buddy.android.surface.kit.Icon
import buddy.android.surface.kit.IconButton
import buddy.android.surface.kit.IconMark
import buddy.android.surface.kit.ScreenHeader
import buddy.android.surface.kit.floating
import buddy.android.surface.kit.pressable
import buddy.android.surface.theme.LocalPalette
import buddy.android.surface.theme.Type
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Ringing someone by hand: who you rang lately, and a keypad. */
@Composable
fun CallsScreen(recent: List<PastCall>, onBack: () -> Unit, onCall: (String) -> Unit) {
    val p = LocalPalette.current
    var number by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().background(p.background).statusBarsPadding().navigationBarsPadding()) {
        ScreenHeader("Calls", onBack)
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)) {
            items(recent, key = { it.id }) { c ->
                Entry(
                    c.who, (if (c.missed) "Missed" else if (c.outgoing) "You rang" else "Rang you") + " · " + ago(c.at),
                    nameColor = if (c.missed) p.accent else p.text, label = "Call ${c.who}", enabled = c.number.isNotEmpty(),
                    mark = { IconMark(Icon.ANSWER, p.muted, size = 20.dp) },
                ) { onCall(c.number) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 28.dp).height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.size(44.dp))
            BasicText(number, style = Type.display.copy(color = p.text, textAlign = TextAlign.Center), modifier = Modifier.weight(1f), maxLines = 1)
            Box(Modifier.size(44.dp)) {
                if (number.isNotEmpty()) IconButton(Icon.DELETE, "Delete", background = Color.Transparent, color = p.muted) { number = number.dropLast(1) }
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            listOf("123", "456", "789", "*0#").forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { c ->
                        Box(
                            Modifier.pressable { number += c }.size(92.dp, 58.dp).floating(RoundedCornerShape(24.dp), lift = 5.dp),
                            contentAlignment = Alignment.Center,
                        ) { BasicText(c.toString(), style = Type.cardTitle.copy(color = p.text)) }
                    }
                }
            }
            Box(
                Modifier.padding(top = 6.dp).pressable(enabled = number.isNotEmpty(), label = "Call") { onCall(number) }
                    .size(300.dp, 60.dp).clip(RoundedCornerShape(24.dp)).background(if (number.isEmpty()) p.quiet else p.action),
                contentAlignment = Alignment.Center,
            ) { IconMark(Icon.ANSWER, if (number.isEmpty()) p.dim else p.onAction, size = 28.dp) }
        }
    }
}

/** Every conversation, newest first. */
@Composable
fun TextsScreen(threads: List<TextThread>, onBack: () -> Unit, onOpen: (TextThread) -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize().background(p.background).statusBarsPadding().navigationBarsPadding()) {
        ScreenHeader("Texts", onBack)
        if (threads.isEmpty()) BasicText("No texts yet.", style = Type.body.copy(color = p.muted), modifier = Modifier.padding(24.dp))
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp)) {
            items(threads, key = { it.id }) { t ->
                Entry(t.who, t.last, nameColor = p.text, label = "Conversation with ${t.who}", mark = {
                    BasicText(ago(t.at), style = Type.small.copy(color = p.muted))
                }) { onOpen(t) }
            }
        }
    }
}

/** One conversation, by hand. */
@Composable
fun ConversationScreen(thread: TextThread, lines: List<TextLine>, onBack: () -> Unit, onSend: (String) -> Unit) {
    val p = LocalPalette.current
    var text by remember { mutableStateOf("") }
    val list = rememberLazyListState()
    LaunchedEffect(lines.size) { if (lines.isNotEmpty()) list.scrollToItem(lines.size - 1) }
    Column(Modifier.fillMaxSize().background(p.background).statusBarsPadding().navigationBarsPadding().imePadding()) {
        ScreenHeader(thread.who, onBack)
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(), state = list,
            contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom),
        ) {
            items(lines, key = { it.id }) { l ->
                Box(Modifier.fillMaxWidth(), contentAlignment = if (l.mine) Alignment.CenterEnd else Alignment.CenterStart) {
                    BasicText(
                        l.text,
                        style = Type.body.copy(color = if (l.mine) p.onUserBubble else p.text),
                        modifier = Modifier.widthIn(max = 290.dp)
                            .clip(RoundedCornerShape(22.dp, 22.dp, if (l.mine) 6.dp else 22.dp, if (l.mine) 22.dp else 6.dp))
                            .background(if (l.mine) p.userBubble else p.quiet)
                            .padding(horizontal = 16.dp, vertical = 11.dp),
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(16.dp).floating(RoundedCornerShape(30.dp)).heightIn(min = 60.dp).padding(start = 22.dp, end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                if (text.isEmpty()) BasicText("Text ${thread.who}", style = Type.body.copy(color = p.dim), maxLines = 1)
                BasicTextField(
                    text, { text = it }, Modifier.fillMaxWidth(), textStyle = Type.body.copy(color = p.text),
                    cursorBrush = SolidColor(p.accent), maxLines = 5,
                )
            }
            if (text.isNotBlank()) IconButton(Icon.SEND, "Send", background = p.action, color = p.onAction) { onSend(text.trim()); text = "" }
        }
    }
}

@Composable
private fun Entry(name: String, detail: String, nameColor: Color, label: String, enabled: Boolean = true, mark: @Composable () -> Unit, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().pressable(enabled = enabled, label = label, onClick = onClick).padding(vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(p.quiet), contentAlignment = Alignment.Center) {
            BasicText(name.firstOrNull { it.isLetter() }?.uppercase() ?: "#", style = Type.button.copy(color = p.text))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BasicText(name, style = Type.button.copy(color = nameColor), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(detail, style = Type.small.copy(color = p.muted), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        mark()
    }
}

/** The time today, the day this week, the date before that. */
internal fun ago(at: Long, now: Long = System.currentTimeMillis()): String {
    val days = (now - at) / 86_400_000L
    val format = if (days < 1) "H:mm" else if (days < 7) "EEE" else "d MMM"
    return SimpleDateFormat(format, Locale.getDefault()).format(Date(at))
}
