package buddy.android.surface.creature.rig

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * What a creature is made of: five opaque ARGB colours from its middle to its lit rim. They
 * are never blended; neighbouring colours are dithered into each other ([Dither]), which is
 * the halftone you see on him up close.
 */
data class Skin(val ramp: List<Int>) {
    init {
        require(ramp.size == LEVELS) { "a skin has $LEVELS colours, not ${ramp.size}" }
    }

    companion object {
        const val LEVELS = 5

        /** buddy in the light. */
        val ORANGE = Skin(listOf(0xFFE55B30, 0xFFEE7F31, 0xFFF0A33B, 0xFFF6C649, 0xFFFBE47C).map { it.toInt() })
        /** buddy in the dark, and on every locked phone. */
        val WHITE = Skin(listOf(0xFFFFFFFF, 0xFFF1F1F1, 0xFFD6D6D6, 0xFFB2B2B2, 0xFF8C8C8C).map { it.toInt() })
        val RED = Skin(listOf(0xFFD0403F, 0xFFDA5C63, 0xFFE57F90, 0xFFEFA2BD, 0xFFF6C3DF).map { it.toInt() })
        val PINK = Skin(listOf(0xFFDC4580, 0xFFDA5BA0, 0xFFD078C6, 0xFFC290EC, 0xFFD5BAFB).map { it.toInt() })
        val GREEN = Skin(listOf(0xFF459A68, 0xFF5BB47F, 0xFF79CD9D, 0xFF98E4BB, 0xFFB8F6D7).map { it.toInt() })
        val BLUE = Skin(listOf(0xFF3D6BEE, 0xFF3F88F0, 0xFF46A6F2, 0xFF62C3F5, 0xFF8CDDF8).map { it.toInt() })
        val VIOLET = Skin(listOf(0xFF7350EA, 0xFF7867F0, 0xFF8085F5, 0xFF95A8F8, 0xFFB8CAFB).map { it.toInt() })
    }
}

/**
 * Turns a [Skin] into a small square image, one pixel per halftone cell, that painters fill
 * the body with (nearest-neighbour, so the cells stay square).
 *
 * The light runs in a band from the upper left to the lower right: solid in the middle,
 * brightest at the upper right and lower left. It is the same after half a turn, so a whole
 * spin needs only [STEPS] images.
 */
object Dither {
    const val STEP_DEGREES = 5f
    const val STEPS = 36

    /** How many face units the image spans, centred: wider than the face, since a pulled body leaves it. */
    const val SPAN = 52f

    /** Which image shows the light turned by [spin] degrees. */
    fun step(spin: Float): Int = ((spin / STEP_DEGREES).roundToInt() % STEPS + STEPS) % STEPS

    /** How many cells across the image when the 40-unit face is [px] pixels wide: fewer when small, so the dots stay dots. */
    fun cells(px: Float): Int = when {
        px >= 300f -> 114
        px >= 170f -> 78
        px >= 96f -> 52
        else -> 32
    }

    /** [cells] x [cells] ARGB pixels, row by row. */
    fun pixels(skin: Skin, cells: Int, step: Int = 0): IntArray {
        val turn = step * STEP_DEGREES * PI / 180
        val c = cos(turn).toFloat()
        val s = sin(turn).toFloat()
        return IntArray(cells * cells) { i ->
            val x = unit(i % cells, cells)
            val y = unit(i / cells, cells)
            val v = light(x * c + y * s, y * c - x * s) + threshold(i % cells, i / cells)
            skin.ramp[floor(v).toInt().coerceIn(0, Skin.LEVELS - 1)]
        }
    }

    /**
     * The skin arriving on a body that is still flat [under]: [amount] 0 none of it, 1 all of
     * it, spreading out from the middle dot by dot.
     */
    fun arriving(skin: Skin, cells: Int, amount: Float, under: Int): IntArray {
        val full = pixels(skin, cells)
        if (amount >= 1f) return full
        for (i in full.indices) {
            val x = unit(i % cells, cells)
            val y = unit(i / cells, cells)
            val front = amount * (1.15f + EDGE) - sqrt(x * x + y * y)
            if (front <= threshold(i % cells, i / cells) * EDGE) full[i] = under
        }
        return full
    }

    /** Cell [i]'s centre, -1..1 across the resting body. */
    private fun unit(i: Int, cells: Int): Float =
        ((i + 0.5f) / cells - 0.5f) * SPAN / RigLayout.BODY_RADIUS

    /** How lit a point is, in ramp levels: 0 is the solid middle. */
    private fun light(x: Float, y: Float): Float {
        val side = abs(x) / 0.43f
        val across = abs(x - y) * 0.7071f / 0.49f
        val l = (side.pow(2.8f) + across.pow(2.8f)).pow(1 / 2.8f)
        // Slow to leave the solid middle, so the first dots are few and far between.
        val lit = ((l - 0.92f) / 1.55f).coerceIn(0f, 1f).pow(1.15f)
        return (lit * (Skin.LEVELS - 1)).coerceAtMost(Skin.LEVELS - 1.01f)
    }

    /** Ordered 8 x 8 dither, 0..1 (exclusive): the 4 x 4 pattern repeated inside itself. */
    private fun threshold(x: Int, y: Int): Float {
        val fine = BAYER[(y % 4) * 4 + x % 4]
        val coarse = BAYER_2[(y / 4 % 2) * 2 + x / 4 % 2]
        return (fine * 4 + coarse + 0.5f) / 64f
    }

    private val BAYER = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)
    private val BAYER_2 = intArrayOf(0, 2, 3, 1)

    /** How wide the dotted front is while the skin arrives. */
    private const val EDGE = 0.45f
}
