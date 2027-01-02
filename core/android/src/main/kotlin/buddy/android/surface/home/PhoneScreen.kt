package buddy.android.surface.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import buddy.android.surface.creature.Companion
import buddy.android.surface.creature.rig.BodyShape
import buddy.android.surface.kit.Icon
import buddy.android.surface.kit.IconMark
import buddy.android.surface.kit.ScreenHeader
import buddy.android.surface.kit.floating
import buddy.android.surface.kit.pressable
import buddy.android.surface.theme.LocalPalette
import buddy.android.surface.theme.Type

/** An app as the phone screen shows it. */
data class AppTile(val packageName: String, val label: String, val icon: ImageBitmap?)

/** The things a phone is for, which here have no app of their own or shouldn't need finding. */
enum class Essential(val label: String, val icon: Icon) {
    CALLS("Calls", Icon.ANSWER), TEXTS("Texts", Icon.MESSAGE), CAMERA("Camera", Icon.CAMERA), SETTINGS("Settings", Icon.SETTINGS), DONE("What I did", Icon.HISTORY)
}

/**
 * The phone underneath. It is all still there: every app, and calls, texts, the camera and
 * settings by hand. He stands in front of it by default, and steps aside when you ask.
 */
@Composable
fun PhoneScreen(apps: List<AppTile>, onBack: () -> Unit, onEssential: (Essential) -> Unit, onBuddy: () -> Unit, onOpen: (String) -> Unit) {
    val p = LocalPalette.current
    var query by remember { mutableStateOf("") }
    val shown = remember(apps, query) { apps.filter { it.label.contains(query.trim(), ignoreCase = true) } }
    Column(Modifier.fillMaxSize().background(p.background).statusBarsPadding().navigationBarsPadding().imePadding()) {
        ScreenHeader("Your phone", onBack) {
            Box(Modifier.pressable(label = "About buddy", onClick = onBuddy).size(44.dp), contentAlignment = Alignment.Center) {
                Companion(BodyShape.SUN, p.skin, size = 38.dp)
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Essential.entries.forEach { e -> EssentialTile(e) { onEssential(e) } }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp).height(48.dp).clip(RoundedCornerShape(24.dp)).background(p.quiet).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconMark(Icon.SEARCH, p.muted, size = 20.dp)
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) BasicText("Find an app", style = Type.body.copy(color = p.muted))
                BasicTextField(
                    query, { query = it }, Modifier.fillMaxWidth(),
                    textStyle = Type.body.copy(color = p.text), cursorBrush = SolidColor(p.accent), singleLine = true,
                )
            }
        }
        LazyVerticalGrid(
            GridCells.Fixed(4),
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            items(shown, key = { it.packageName }) { app ->
                Column(
                    Modifier.pressable(label = app.label) { onOpen(app.packageName) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    val shape = RoundedCornerShape(19.dp)
                    Box(Modifier.size(62.dp).clip(shape).background(p.quiet), contentAlignment = Alignment.Center) {
                        if (app.icon != null) Image(app.icon, null, Modifier.fillMaxSize())
                        else BasicText(app.label.take(1).uppercase(), style = Type.cardTitle.copy(color = p.text))
                    }
                    BasicText(app.label, style = Type.small.copy(color = p.text, textAlign = TextAlign.Center), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun RowScope.EssentialTile(e: Essential, onClick: () -> Unit) {
    val p = LocalPalette.current
    Column(
        Modifier.weight(1f).pressable(label = e.label, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).floating(RoundedCornerShape(22.dp), lift = 8.dp), contentAlignment = Alignment.Center) {
            IconMark(e.icon, p.text, size = 26.dp)
        }
        BasicText(e.label, style = Type.small.copy(color = p.text), maxLines = 1)
    }
}
