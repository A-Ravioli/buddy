package buddy.android.surface.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import buddy.android.surface.creature.rig.Expression
import buddy.android.surface.creature.stage.CREATURE_POSING_SIZE
import buddy.android.surface.creature.stage.creatureHome
import buddy.android.surface.kit.DomainMark
import buddy.android.surface.kit.PillButton
import buddy.android.surface.kit.ScreenHeader
import buddy.android.surface.kit.pressable
import buddy.android.surface.theme.LocalPalette
import buddy.android.surface.theme.Look
import buddy.android.surface.theme.SurfaceDomain
import buddy.android.surface.theme.Type

private val expressionName = mapOf(
    Expression.RESTING to "Resting", Expression.LISTENING to "Listening", Expression.WORKING to "Working",
    Expression.NEEDS_YOU to "Needs you", Expression.DONE to "Done", Expression.HOLDING to "Holding",
    Expression.UNSURE to "Unsure", Expression.ASLEEP to "Quiet hours",
    Expression.WINK to "Wink", Expression.DEADPAN to "Deadpan", Expression.SKEPTICAL to "Skeptical",
    Expression.PROUD to "Proud", Expression.STARTLED to "Startled", Expression.GIGGLE to "Giggle",
    Expression.DIZZY to "Dizzy", Expression.CURIOUS to "Curious",
)

/** The companions by name, as the brief talks about them. */
private val kinName = mapOf(
    SurfaceDomain.CALENDAR to "Calendar", SurfaceDomain.MESSAGES to "Messages", SurfaceDomain.EMAIL to "Email",
    SurfaceDomain.MONEY to "Money", SurfaceDomain.DELIVERIES to "Deliveries", SurfaceDomain.CALLS to "Calls",
    SurfaceDomain.EMERGENCY to "Emergency", SurfaceDomain.HEARD to "Heard",
)

/**
 * Meet him: he comes and poses in the middle. Tap him to walk through all sixteen expressions
 * (held here, not decayed), see the companions, and pick light or dark. He is the same one as
 * everywhere, so the screen says which [face] and the stage puts it on him.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlaygroundScreen(face: Expression, onFace: (Expression) -> Unit, look: Look, onLook: (Look) -> Unit, onBack: () -> Unit, onRawTimeline: () -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize().background(p.background).statusBarsPadding().navigationBarsPadding()) {
        ScreenHeader("Buddy", onBack, seat = false)
        // Above the scrolling, so nothing slides about underneath him.
        Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(CREATURE_POSING_SIZE).creatureHome())
            Spacer(Modifier.height(18.dp))
            BasicText(expressionName.getValue(face), style = Type.voice.copy(color = p.text))
        }
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Expression.entries.forEach { e -> Chip(expressionName.getValue(e), selected = e == face) { onFace(e) } }
            }
            Section("Companions")
            Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                SurfaceDomain.entries.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth()) {
                        row.forEach { d ->
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                DomainMark(d, size = 56.dp)
                                BasicText(kinName.getValue(d), style = Type.chip.copy(color = p.text))
                            }
                        }
                    }
                }
            }
            Section("Look")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((option, name) in listOf(Look.SYSTEM to "Automatic", Look.LIGHT to "Light", Look.DARK to "Dark")) {
                    PillButton(name, primary = option == look, modifier = Modifier.weight(1f)) { onLook(option) }
                }
            }
            Spacer(Modifier.height(20.dp))
            PillButton("Raw ledger", primary = false, onClick = onRawTimeline)
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun Section(title: String) {
    BasicText(
        title,
        style = Type.header.copy(color = LocalPalette.current.text),
        modifier = Modifier.fillMaxWidth().padding(top = 34.dp, bottom = 16.dp),
    )
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(
        Modifier.pressable(onClick = onClick).height(44.dp).clip(RoundedCornerShape(16.dp))
            .background(if (selected) p.action else p.quiet).padding(horizontal = 13.dp),
        contentAlignment = Alignment.Center,
    ) { BasicText(label, style = Type.chip.copy(color = if (selected) p.onAction else p.muted)) }
}
