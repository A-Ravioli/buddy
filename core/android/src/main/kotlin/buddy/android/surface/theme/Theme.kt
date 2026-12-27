package buddy.android.surface.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.buddy.R

val LocalPalette = staticCompositionLocalOf { Palettes.light }

/** One clean grotesk throughout. buddy's own words are set larger, not differently. */
object Type {
    private val sans = FontFamily(
        Font(R.font.geist_400, FontWeight.Normal),
        Font(R.font.geist_500, FontWeight.Medium),
        Font(R.font.geist_600, FontWeight.SemiBold),
    )

    private fun style(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, tracking: Double = 0.0) =
        TextStyle(fontFamily = sans, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, letterSpacing = tracking.sp)

    /** What buddy says in the chat. */
    val voice = style(20, 27, FontWeight.Medium, -0.3)
    /** A card's one-line question. */
    val cardTitle = style(19, 25, FontWeight.Medium, -0.3)
    /** A quoted message. */
    val quote = style(17, 24, tracking = -0.1)
    /** The big line on an empty or onboarding screen. */
    val display = style(32, 37, FontWeight.Medium, -1.0)
    val number = style(44, 48, FontWeight.Medium, -1.6)

    val body = style(16, 23, tracking = -0.1)
    val bodyMuted = style(15, 21)
    val small = style(13, 18)
    val chip = style(13, 17, FontWeight.Medium)
    val button = style(15, 19, FontWeight.Medium, -0.1)
    val cta = style(17, 21, FontWeight.Medium, -0.2)
    /** A screen's name in its header. */
    val header = style(17, 22, FontWeight.Medium, -0.2)
    /** The name. Sized where it is used. */
    val wordmark = style(20, 24, FontWeight.SemiBold)
}

@Composable
fun BuddyTheme(palette: Palette, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalPalette provides palette) {
        Box(Modifier.fillMaxSize().background(palette.background)) {
            content()
        }
    }
}
