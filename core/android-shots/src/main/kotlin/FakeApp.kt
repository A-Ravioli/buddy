import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.dp
import buddy.android.automation.Using
import buddy.android.surface.home.AppTile
import buddy.android.surface.home.WATCH_FOOT
import buddy.android.surface.theme.Palettes
import buddy.android.surface.theme.Type
import buddy.automation.Glimpse
import buddy.automation.PilotStatus

/**
 * An app for buddy to use in the pictures: a made-up one that books tables, a screen per step.
 * On the phone these pixels are a real app's, off the background display.
 */
class TablesApp(ctx: Context, dark: Boolean = false) {
    private val paper = if (dark) Color(0xFF101512) else Color.White
    private val ink = if (dark) Color(0xFFE8F0EB) else Color(0xFF1B2A22)
    private val leaf = if (dark) Color(0xFF3E8A60) else Color(0xFF2F6B4A)
    private val pale = if (dark) Color(0xFF1E2822) else Color(0xFFEAF1EC)

    private fun screen(ctx: Context, content: @Composable () -> Unit): ImageBitmap =
        Clocked(ctx, Palettes.light, 780, ((844 - WATCH_FOOT.value) * 2).toInt(), 2f) { Box(Modifier.fillMaxSize().background(paper)) { content() } }.use { it.capture().toComposeImageBitmap() }

    @Composable
    private fun Page(title: String, content: @Composable () -> Unit) = Column(
        Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 44.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        BasicText(title, style = Type.display.copy(color = ink))
        content()
    }

    @Composable
    private fun Place(name: String, detail: String, tint: Color) = Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(16.dp)).background(tint))
        Spacer(Modifier.height(8.dp))
        BasicText(name, style = Type.cardTitle.copy(color = ink))
        BasicText(detail, style = Type.small.copy(color = ink.copy(alpha = 0.6f)))
    }

    @Composable
    private fun Times(chosen: String?) = listOf(listOf("6:45", "7:00", "7:30"), listOf("8:15", "8:30", "9:00")).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { t ->
                Box(
                    Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(12.dp)).background(if (t == chosen) leaf else pale),
                    contentAlignment = Alignment.Center,
                ) { BasicText(t, style = Type.button.copy(color = if (t == chosen) Color.White else ink)) }
            }
        }
    }

    val list = screen(ctx) {
        Page("Thursday, for two") {
            Place("Lina's", "Italian · 8 minutes away", Color(0xFFE9B44C))
            Place("Saltmarsh", "Seafood · 15 minutes away", Color(0xFF6FA8C9))
            Place("The Copper Pot", "Indian · 20 minutes away", Color(0xFFD2694A))
        }
    }
    val times = screen(ctx) {
        Page("Lina's") {
            Box(Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFFE9B44C)))
            BasicText("Thursday 7 January, 2 people", style = Type.body.copy(color = ink))
            Times(null)
        }
    }
    val confirm = screen(ctx) {
        Page("Lina's") {
            Box(Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFFE9B44C)))
            BasicText("Thursday 7 January, 2 people", style = Type.body.copy(color = ink))
            Times("7:30")
            Spacer(Modifier.height(40.dp))
            Box(Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(14.dp)).background(leaf), contentAlignment = Alignment.Center) {
                BasicText("Reserve table", style = Type.cta.copy(color = Color.White))
            }
        }
    }
    val booked = screen(ctx) {
        Page("You're booked") {
            Box(Modifier.size(72.dp).clip(RoundedCornerShape(36.dp)).background(leaf))
            BasicText("Lina's, Thursday at 7:30, for two.", style = Type.body.copy(color = ink))
        }
    }

    /** One moment of the job: how long it lasts, what is on his screen, and what he is doing. */
    class Beat(val ms: Long, val frame: ImageBitmap?, val using: Using?)

    private fun using(status: PilotStatus, say: String, x: Float? = null, y: Float? = null, taps: Int = 0, question: String? = null, button: String? = null) =
        Using("book a table for two on Thursday", "Tables", Glimpse(status, say, x, y, taps, question, button))

    val looking = Beat(1_500, list, using(PilotStatus.ACTING, "Looking at Thursday", 0.3f, 0.24f))
    val choosing = Beat(1_300, list, using(PilotStatus.ACTING, "Lina's has space", 0.42f, 0.27f, taps = 1))
    val picking = Beat(1_500, times, using(PilotStatus.ACTING, "Half seven, like last time", 0.84f, 0.543f, taps = 1))
    val picked = Beat(900, confirm, using(PilotStatus.ACTING, "Half seven, like last time", 0.84f, 0.543f, taps = 2))
    val asking = Beat(2_600, confirm, using(PilotStatus.ASKING, "", 0.5f, 0.815f, taps = 2, question = "Lina's, Thursday at 7:30, for two. Shall I book it?", button = "Reserve table"))
    val booking = Beat(700, confirm, using(PilotStatus.ACTING, "Booking it", 0.5f, 0.815f, taps = 3))
    val done = Beat(1_100, booked, using(PilotStatus.ACTING, "Booked", 0.5f, 0.3f, taps = 3))
}

/** What is on a phone, drawn rather than borrowed: nobody's real icon. */
fun sampleApps(ctx: Context): List<AppTile> = listOf(
    "Bank" to 0xFF2D3A8C, "Books" to 0xFFB5622D, "Browser" to 0xFF3D7BEA, "Files" to 0xFF7A8594, "Groceries" to 0xFF4C9A52, "Maps" to 0xFF2FA77A,
    "Music" to 0xFFD9416B, "News" to 0xFF222222, "Notes" to 0xFFE2B33C, "Parcels" to 0xFF9A6B3F, "Photos" to 0xFF8A5BD6, "Podcasts" to 0xFF6B3FA0,
    "Runs" to 0xFFE8633A, "Tables" to 0xFF2F6B4A, "Taxi" to 0xFF161616, "Trains" to 0xFF1F5FA8, "Weather" to 0xFF58A9E0, "Workouts" to 0xFFC43D3D,
).map { (name, colour) ->
    val icon = Clocked(ctx, Palettes.light, 124, 124, 2f) {
        Box(Modifier.fillMaxSize().background(Color(colour)), contentAlignment = Alignment.Center) {
            BasicText(name.take(1), style = Type.display.copy(color = Color.White))
        }
    }.use { it.capture().toComposeImageBitmap() }
    AppTile("app.$name", name, icon)
}
