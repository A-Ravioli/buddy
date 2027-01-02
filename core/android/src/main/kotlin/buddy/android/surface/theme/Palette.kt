package buddy.android.surface.theme

import androidx.compose.ui.graphics.Color
import buddy.android.surface.creature.rig.BodyShape
import buddy.android.surface.creature.rig.Skin

/**
 * The domains buddy acts in. Each has a companion ([Kin]) that is the same everywhere it
 * appears, so the blue square is always the calendar. Red is reserved for emergencies.
 */
enum class SurfaceDomain { CALENDAR, MESSAGES, EMAIL, MONEY, DELIVERIES, CALLS, EMERGENCY, HEARD }

/** Which of the two looks to wear; SYSTEM follows the phone's dark mode. */
enum class Look { SYSTEM, LIGHT, DARK }

/** One of buddy's companions: a silhouette and what it is made of. */
data class Kin(val shape: BodyShape, val skin: Skin)

/**
 * The colours of the surface. Colour belongs to the creatures; the interface around them is
 * paper, ink and white (or the reverse), so the only orange thing on the screen is him.
 */
data class Palette(
    val dark: Boolean,
    val background: Color,
    /** Things that float over the ground: cards, the composer, the call's buttons. */
    val card: Color,
    val line: Color,
    val text: Color,
    val muted: Color,
    val dim: Color,
    /** What buddy is made of. */
    val skin: Skin,
    /** His eyes: always the ground, so they read as holes in him. */
    val eye: Color,
    /** The ripples when he listens. */
    val ripple: Color,
    /** The one touch of him in the interface: the cursor, a tick, progress. */
    val accent: Color,
    val onAccent: Color,
    /** The primary button. */
    val action: Color,
    val onAction: Color,
    /** The other button, and anything pressable that shouldn't shout. */
    val quiet: Color,
    val userBubble: Color,
    val onUserBubble: Color,
    /** His light round the edge of the screen while you watch him use the phone ([Aura]). */
    val aura: List<Color>,
) {
    fun kin(domain: SurfaceDomain): Kin = CAST.getValue(domain)

    private companion object {
        val CAST = mapOf(
            SurfaceDomain.CALENDAR to Kin(BodyShape.SQUARE, Skin.BLUE),
            SurfaceDomain.MESSAGES to Kin(BodyShape.FLOWER, Skin.PINK),
            SurfaceDomain.EMAIL to Kin(BodyShape.HEXAGON, Skin.VIOLET),
            SurfaceDomain.MONEY to Kin(BodyShape.TRIANGLE, Skin.GREEN),
            SurfaceDomain.DELIVERIES to Kin(BodyShape.CIRCLE, Skin.ORANGE),
            SurfaceDomain.CALLS to Kin(BodyShape.PEBBLE, Skin.VIOLET),
            SurfaceDomain.EMERGENCY to Kin(BodyShape.STAR, Skin.RED),
            SurfaceDomain.HEARD to Kin(BodyShape.DIAMOND, Skin.BLUE),
        )
    }
}

object Palettes {
    /** Warm paper, black ink, an orange buddy. */
    val light = Palette(
        dark = false,
        background = Color(0xFFF6F4F1),
        card = Color(0xFFFFFFFF),
        line = Color(0xFFE8E4DE),
        text = Color(0xFF111111),
        muted = Color(0xFF6E6B65),
        dim = Color(0xFF77736B),
        skin = Skin.ORANGE,
        eye = Color(0xFFF6F4F1),
        ripple = Color(0xFFF0A33B),
        accent = Color(0xFFE55B30),
        onAccent = Color(0xFFFFFFFF),
        action = Color(0xFF111111),
        onAction = Color(0xFFFFFFFF),
        quiet = Color(0xFFF1EEE9),
        userBubble = Color(0xFF111111),
        onUserBubble = Color(0xFFFFFFFF),
        aura = listOf(Color(0xFFE5481F), Color(0xFFFF8A1F), Color(0xFFFFC53A), Color(0xFFFF6A3D), Color(0xFFF2476A)),
    )

    /** Black and white: a white buddy with black eyes on black. The companions keep their colours. */
    val dark = Palette(
        dark = true,
        background = Color(0xFF000000),
        card = Color(0xFF111111),
        line = Color(0xFF2A2A2A),
        text = Color(0xFFFFFFFF),
        muted = Color(0xFF9E9E9E),
        dim = Color(0xFF858585),
        skin = Skin.WHITE,
        eye = Color(0xFF000000),
        ripple = Color(0xFFFFFFFF),
        accent = Color(0xFFFFFFFF),
        onAccent = Color(0xFF000000),
        action = Color(0xFFFFFFFF),
        onAction = Color(0xFF000000),
        quiet = Color(0xFF232323),
        userBubble = Color(0xFF262626),
        onUserBubble = Color(0xFFFFFFFF),
        aura = listOf(Color(0xFFFFFFFF), Color(0xFFB9C2CE), Color(0xFFF4F6F9), Color(0xFFA9B4C2), Color(0xFFE3E8EE)),
    )

    /** The palette for [look] on a phone whose dark mode is [systemDark]. */
    fun of(look: Look, systemDark: Boolean): Palette = when (look) {
        Look.SYSTEM -> if (systemDark) dark else light
        Look.LIGHT -> light
        Look.DARK -> dark
    }
}
