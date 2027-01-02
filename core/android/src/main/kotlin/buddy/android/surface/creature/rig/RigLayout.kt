package buddy.android.surface.creature.rig

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** An axis-aligned box in face units. */
data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    fun inside(other: Box, slack: Float = 0f): Boolean =
        left >= other.left - slack && top >= other.top - slack &&
            right <= other.right + slack && bottom <= other.bottom + slack
}

/**
 * Where every part of a [Pose] lands in the 40 x 40 face, already gazed, squashed and
 * leant. Painters draw these numbers and nothing else, so the app, the lock screen and the
 * boot frames agree to the unit.
 */
data class Layout(
    val body: BodyPlace,
    val leftEye: EyePlace,
    val rightEye: EyePlace,
    val accent: AccentPlace,
) {
    /** Every visible part's bounding box, rotation included. */
    fun boxes(): List<Box> = buildList {
        add(body.box)
        add(leftEye.box)
        add(rightEye.box)
        if (accent.amount > 0f) addAll(accent.boxes)
    }
}

/**
 * The body's outline: [shapes] turned by [spin], stretched to [rx] x [ry], turned by
 * [rotation] (the lean) and centred at [cx], [cy]. Degrees are clockwise.
 */
data class BodyPlace(
    val cx: Float,
    val cy: Float,
    val rx: Float,
    val ry: Float,
    val rotation: Float,
    val shapes: ShapeMix<BodyShape>,
    val spin: Float,
    val wobble: Float = 0f,
    val phase: Float = 0f,
    val pullX: Float = 0f,
    val pullY: Float = 0f,
    val dentX: Float = 0f,
    val dentY: Float = 0f,
) {
    private val pull = sqrt(pullX * pullX + pullY * pullY)
    private val dent = sqrt(dentX * dentX + dentY * dentY)
    private val soft = wobble != 0f || pull > 1e-4f || dent > 1e-4f
    private val spinCos = cos(rad(spin))
    private val spinSin = sin(rad(spin))
    private val leanCos = cos(rad(rotation))
    private val leanSin = sin(rad(rotation))

    /** Outline point [i] of [Shapes.N], handed to [at] in face units. */
    inline fun outline(i: Int, at: (x: Float, y: Float) -> Unit) {
        val k = i % Shapes.N
        val r = Shapes.radius(shapes, k) * give(k)
        at(pointX(k, r), pointY(k, r))
    }

    /** How far out the soft body is at sample [i]: a slow ripple, and a swell towards what pulls it. */
    @PublishedApi internal fun give(i: Int): Float {
        if (!soft) return 1f
        val x = Shapes.COS[i] * spinCos - Shapes.SIN[i] * spinSin
        val y = Shapes.COS[i] * spinSin + Shapes.SIN[i] * spinCos
        var g = 1f
        if (wobble != 0f) {
            // Harmonics built from the direction itself, so the ripple stays put while he spins.
            val x2 = x * x - y * y
            val y2 = 2f * x * y
            val x3 = x2 * x - y2 * y
            val y3 = x2 * y + y2 * x
            g += wobble * (x2 * sin(phase * 1.1f) + y2 * sin(phase * 0.83f + 1f) + 0.7f * (x3 * sin(phase * 1.47f + 2f) + y3 * sin(phase * 1.9f)))
        }
        // Out on one side is a little in on the other: he has only so much of himself.
        if (pull > 1e-4f) g += pull * lobe((x * pullX + y * pullY) / pull)
        if (dent > 1e-4f) g -= dent * lobe((x * dentX + y * dentY) / dent)
        return g
    }

    private fun lobe(along: Float): Float = if (along > 0f) along * along * along else -0.3f * along * along

    @PublishedApi internal fun pointX(i: Int, r: Float): Float = cx + localX(i, r) * leanCos - localY(i, r) * leanSin
    @PublishedApi internal fun pointY(i: Int, r: Float): Float = cy + localX(i, r) * leanSin + localY(i, r) * leanCos

    private fun localX(i: Int, r: Float) = r * (Shapes.COS[i] * spinCos - Shapes.SIN[i] * spinSin) * rx
    private fun localY(i: Int, r: Float) = r * (Shapes.COS[i] * spinSin + Shapes.SIN[i] * spinCos) * ry

    val box: Box
        get() {
            var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
            for (i in 0 until Shapes.N) outline(i) { x, y ->
                l = min(l, x); t = min(t, y); r = max(r, x); b = max(b, y)
            }
            return Box(l, t, r, b)
        }
}

/** [rotation] already includes the body's lean and the roll of the look. */
data class EyePlace(
    val shapes: ShapeMix<EyeShape>,
    val cx: Float,
    val cy: Float,
    val w: Float,
    val h: Float,
    val rotation: Float,
    val lid: Float,
) {
    val box: Box get() = rotatedRectBox(cx, cy, w / 2f, h / 2f, rotation)
}

/**
 * The accent's marks. [Accent.SPARKLE] is four ticks off the shoulders ([marks], each a line
 * as x1, y1, x2, y2); the others are glyphs drawn in [glyph], up and right of the head.
 */
data class AccentPlace(
    val accent: Accent,
    val amount: Float,
    val marks: List<FloatArray>,
    val glyph: Box?,
) {
    val boxes: List<Box>
        get() = buildList {
            for (m in marks) add(Box(min(m[0], m[2]), min(m[1], m[3]), max(m[0], m[2]), max(m[1], m[3])))
            glyph?.let { add(it) }
        }

    override fun equals(other: Any?): Boolean =
        other is AccentPlace && accent == other.accent && amount == other.amount &&
            glyph == other.glyph && marks.size == other.marks.size &&
            marks.indices.all { marks[it].contentEquals(other.marks[it]) }

    override fun hashCode(): Int = accent.hashCode() * 31 + amount.hashCode()
}

object RigLayout {
    const val UNITS = 40f
    const val CENTRE = 20f
    const val BODY_RADIUS = 19f
    /** The foot: the body stands here whatever its radius or squash. */
    const val GROUND = CENTRE + BODY_RADIUS

    /** How far each eye sits from the middle of the face, looking ahead. */
    const val EYE_SPREAD = 4.3f
    /** And how far below it. */
    const val EYE_DROP = 0.4f

    /** The ball the face is on: its radius, and how far full gaze turns it, in degrees. */
    const val FACE_BALL = 15f
    const val YAW = 27f
    const val PITCH = 25f
    /** How far the head rolls into a full sideways look. */
    const val ROLL = 8f

    val FACE = Box(0f, 0f, UNITS, UNITS)

    /** Where the glyph accents go. A pose that shows one has a slightly smaller body to make room. */
    private val GLYPH = Box(29.5f, 0.4f, 39.4f, 14f)

    /** Angles (from straight up, degrees) of the sparkle ticks, and how far out they run. */
    private val SPARKLES = floatArrayOf(-58f, -36f, 36f, 58f)

    fun of(pose: Pose): Layout {
        val b = pose.body
        val rx = b.radius * b.squashX
        val ry = b.radius * b.squashY
        var faceDy = 0f
        var centreDy = 0f
        for ((shape, w) in b.shapes.weights) {
            faceDy += shape.faceDy * w
            centreDy += shape.centreDy * w
        }
        val cx = CENTRE
        val cy = GROUND - ry + centreDy * ry
        val size = b.radius / BODY_RADIUS
        val gx = pose.gazeX.coerceIn(-1f, 1f)
        val gy = pose.gazeY.coerceIn(-1f, 1f)
        val turn = b.lean + gx * ROLL
        // The face rides the soft body: out with a pull, and back from whatever is pressing on it.
        val shiftX = (b.pullX * 0.3f - b.dentX * 0.75f) * rx
        val shiftY = (b.pullY * 0.3f - b.dentY * 0.75f) * ry

        fun eye(e: Eye, side: Float): EyePlace {
            // Where it sits on the ball looking ahead, then turned by the gaze.
            val across = asin(((side * EYE_SPREAD + e.dx) / FACE_BALL).coerceIn(-0.95f, 0.95f))
            val down = asin(((EYE_DROP + e.dy + faceDy) / FACE_BALL).coerceIn(-0.95f, 0.95f))
            val a = across + rad(gx * YAW)
            val d = down + rad(gy * PITCH)
            val x = FACE_BALL * sin(a) * size * b.squashX
            val y = FACE_BALL * sin(d) * size * b.squashY
            val r = rad(turn)
            return EyePlace(
                shapes = e.shapes,
                cx = cx + shiftX + x * cos(r) - y * sin(r),
                cy = cy + shiftY + x * sin(r) + y * cos(r),
                w = e.w * size * cos(a) / cos(across),
                h = e.h * size * cos(d) / cos(down),
                rotation = e.tilt + turn,
                lid = e.lid.coerceIn(0f, 1f),
            )
        }

        val accent = when (pose.accent) {
            Accent.NONE -> AccentPlace(Accent.NONE, 0f, emptyList(), null)
            Accent.SPARKLE -> AccentPlace(
                Accent.SPARKLE,
                pose.accentAmount,
                SPARKLES.map {
                    val r = rad(it)
                    floatArrayOf(cx + 18.8f * sin(r), 22f - 18.8f * cos(r), cx + 21.6f * sin(r), 22f - 21.6f * cos(r))
                },
                null,
            )
            else -> AccentPlace(pose.accent, pose.accentAmount, emptyList(), GLYPH)
        }

        return Layout(
            body = BodyPlace(cx, cy, rx, ry, b.lean, b.shapes, b.spin, b.wobble, b.phase, b.pullX, b.pullY, b.dentX, b.dentY),
            leftEye = eye(pose.leftEye, -1f),
            rightEye = eye(pose.rightEye, 1f),
            accent = accent,
        )
    }

    /** True when every visible part of [pose] stays inside the 40 x 40 face. */
    fun fits(pose: Pose): Boolean = of(pose).boxes().all { it.inside(FACE, slack = 0.01f) }
}

private fun rad(degrees: Float): Float = degrees * (Math.PI.toFloat() / 180f)

private fun rotatedRectBox(cx: Float, cy: Float, hw: Float, hh: Float, degrees: Float): Box {
    val c = abs(cos(rad(degrees)))
    val s = abs(sin(rad(degrees)))
    val ex = hw * c + hh * s
    val ey = hw * s + hh * c
    return Box(cx - ex, cy - ey, cx + ex, cy + ey)
}
