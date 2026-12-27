package buddy.android.surface.creature.rig

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The silhouettes a creature can have. buddy is the [SUN]; the others are his companions, one
 * per domain (see the theme's cast), and what he passes through when he changes shape.
 *
 * Each is one radius per direction from its centre, so any two blend by blending radii: a
 * rounded square melts into the scalloped sun without a cut.
 *
 * @param faceDy how far below the centre the face sits, in face units, for shapes whose
 *   middle isn't where a face belongs.
 * @param centreDy how far down the shape is moved so it looks centred, as a share of its radius.
 * @param turn degrees after which the shape looks the same again, light included (the light
 *   repeats every half turn), so a spin can stop there.
 */
enum class BodyShape(val faceDy: Float = 0f, val centreDy: Float = 0f, val turn: Float = 180f) {
    SUN, CIRCLE, SQUARE, DIAMOND, HEXAGON, PEBBLE, CLOVER, QUATREFOIL, FLOWER,
    STAR(faceDy = 1f, centreDy = 0.05f, turn = 360f),
    DOME(faceDy = -1f, centreDy = 0.1f, turn = 360f),
    TRIANGLE(faceDy = 2.5f, centreDy = 0.22f, turn = 360f),
}

/** The silhouettes' radii, sampled once around the circle and shared by every painter. */
object Shapes {
    /** Samples per outline: twelve for each of the sun's scallops. */
    const val N = 144

    /** Unit direction of each sample, clockwise from the right (y is down). */
    val COS = FloatArray(N) { cos(angle(it)).toFloat() }
    val SIN = FloatArray(N) { sin(angle(it)).toFloat() }

    private val RADII: Array<FloatArray> = Array(BodyShape.entries.size) { sample(BodyShape.entries[it]) }

    /** [shape]'s radius at each sample, the furthest point at 1. */
    fun radii(shape: BodyShape): FloatArray = RADII[shape.ordinal]

    /** The blended radius of [mix] at sample [i]. */
    fun radius(mix: ShapeMix<BodyShape>, i: Int): Float {
        var r = 0f
        for ((shape, w) in mix.weights) r += RADII[shape.ordinal][i] * w
        return r
    }

    private fun angle(i: Int) = i * 2.0 * PI / N

    private fun sample(shape: BodyShape): FloatArray {
        val raw = FloatArray(N) { polar(shape, angle(it)).toFloat() }
        // Petals meet in a crease; rounding it off is what makes them look soft.
        val soft = when (shape) {
            BodyShape.CLOVER, BodyShape.QUATREFOIL, BodyShape.FLOWER -> smooth(smooth(raw))
            else -> raw
        }
        val top = soft.max()
        return FloatArray(N) { soft[it] / top }
    }

    private fun polar(shape: BodyShape, a: Double): Double = when (shape) {
        BodyShape.CIRCLE -> 1.0
        BodyShape.SUN -> 0.92 + 0.08 * cos(12 * (a + UP))
        BodyShape.STAR -> 0.82 + 0.17 * cos(5 * (a + UP)) + 0.02 * cos(10 * (a + UP))
        BodyShape.SQUARE -> superellipse(a, 1.0, 1.0, 5.0)
        BodyShape.PEBBLE -> superellipse(a, 1.0, 0.74, 2.8)
        BodyShape.DIAMOND -> polygon(a, 4, 5.0, phase = PI / 4)
        BodyShape.HEXAGON -> polygon(a, 6, 14.0, phase = 0.0)
        BodyShape.TRIANGLE -> polygon(a, 3, 5.5, phase = PI / 2)
        BodyShape.CLOVER -> petals(a, 4, 0.52, phase = PI / 4)
        BodyShape.QUATREFOIL -> petals(a, 4, 0.52, phase = 0.0)
        BodyShape.FLOWER -> petals(a, 6, 0.62, phase = PI / 2)
        BodyShape.DOME -> {
            // A circle seen from above its middle, cut flat underneath, the corners rounded.
            val off = 0.3
            val circle = off * sin(a) + sqrt(1 - off * off * cos(a) * cos(a))
            val floor = max(0.0, sin(a)) / 0.52
            (circle.pow(-12.0) + floor.pow(12.0)).pow(-1 / 12.0)
        }
    }

    private const val UP = PI / 2

    private fun superellipse(a: Double, rx: Double, ry: Double, n: Double): Double =
        ((abs(cos(a)) / rx).pow(n) + (abs(sin(a)) / ry).pow(n)).pow(-1 / n)

    /** A polygon with [sides] faces, the first facing [phase]; smaller [p] rounds the corners more. */
    private fun polygon(a: Double, sides: Int, p: Double, phase: Double): Double {
        var sum = 0.0
        for (k in 0 until sides) sum += max(0.0, cos(a - phase - k * 2 * PI / sides)).pow(p)
        return sum.pow(-1 / p)
    }

    /** [count] round petals centred [d] from the middle and reaching 1, the first towards [phase]. */
    private fun petals(a: Double, count: Int, d: Double, phase: Double): Double {
        val pitch = 2 * PI / count
        val from = (a - phase).mod(pitch)
        val off = min(from, pitch - from)
        val r = 1 - d
        return d * cos(off) + sqrt(max(0.0, r * r - d * d * sin(off) * sin(off)))
    }

    private fun smooth(r: FloatArray): FloatArray = FloatArray(N) { i ->
        (r[(i + N - 2) % N] + 2 * r[(i + N - 1) % N] + 3 * r[i] + 2 * r[(i + 1) % N] + r[(i + 2) % N]) / 9f
    }
}
