package buddy.android.surface.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import buddy.android.surface.creature.stage.creatureAvoid
import buddy.android.surface.kit.DomainMark
import buddy.android.surface.kit.Icon
import buddy.android.surface.kit.IconButton
import buddy.android.surface.kit.PillButton
import buddy.android.surface.kit.ScreenHeader
import buddy.android.surface.theme.LocalPalette
import buddy.android.surface.theme.Type

/** What is coming, then every action with its reason and an undo. The trust surface. */
@Composable
fun TimelineScreen(entries: List<TimelineEntry>, upcoming: List<String> = emptyList(), onBack: () -> Unit, onUndo: (String) -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize().background(p.background).statusBarsPadding().navigationBarsPadding()) {
        ScreenHeader("What I did", onBack, Modifier.creatureAvoid()) {
            BasicText(if (entries.size == 1) "1 action" else "${entries.size} actions", style = Type.small.copy(color = p.muted), modifier = Modifier.padding(end = 6.dp))
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(26.dp),
        ) {
            if (upcoming.isNotEmpty()) {
                item(key = "upcoming") {
                    Column(Modifier.creatureAvoid(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        BasicText("Coming up", style = Type.chip.copy(color = p.muted))
                        upcoming.forEach { BasicText(it, style = Type.body.copy(color = p.text)) }
                    }
                }
            }
            items(entries, key = { it.id }) { e ->
                Row(Modifier.fillMaxWidth().creatureAvoid(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    DomainMark(e.domain, size = 32.dp)
                    Column(Modifier.weight(1f).padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        BasicText(e.what, style = Type.body.copy(color = p.text))
                        BasicText("${e.time} · ${e.why}", style = Type.small.copy(color = p.muted))
                    }
                    when (e.affordance) {
                        Affordance.UNDO -> IconButton(Icon.UNDO, "Undo: ${e.what}", modifier = Modifier.align(Alignment.Top)) { onUndo(e.id) }
                        Affordance.FIX -> PillButton("Fix it", primary = false, height = 44.dp) { onUndo(e.id) }
                        Affordance.LISTEN -> BasicText("Listen", style = Type.chip.copy(color = p.dim), modifier = Modifier.padding(top = 7.dp))
                        Affordance.KEPT -> BasicText("Kept", style = Type.chip.copy(color = p.dim), modifier = Modifier.padding(top = 7.dp))
                        null -> Unit
                    }
                }
            }
        }
    }
}
