package buddy.android.surface.creature.rig

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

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
    val leftBrow: BrowPlace,
    val rightBrow: BrowPlace,
    val mouth: MouthPlace,
    val accent: AccentPlace,
) {
    /** Every visible part's bounding box, rotation included. */
    fun boxes(): List<Box> = buildList {
        add(body.box)
        add(leftEye.box)
        add(rightEye.box)
        if (leftBrow.alpha > 0f) add(leftBrow.box)
        if (rightBrow.alpha > 0f) add(rightBrow.box)
        if (mouth.shapes.weight(MouthShape.NONE) < 1f) add(mouth.box)
        if (accent.amount > 0f) addAll(accent.boxes)
    }
}

/** An ellipse centred at [cx], [cy]; [rotation] degrees clockwise. */
data class BodyPlace(val cx: Float, val cy: Float, val rx: Float, val ry: Float, val rotation: Float) {
    val box: Box get() = rotatedEllipseBox(cx, cy, rx, ry, rotation)
}

/** [rotation] already includes the body's lean. */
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

data class BrowPlace(
    val cx: Float,
    val cy: Float,
    val length: Float,
    val rotation: Float,
    val curve: Float,
    val thickness: Float,
    val alpha: Float,
) {
    val box: Box
        get() = rotatedRectBox(cx, cy, length / 2f, thickness / 2f + abs(curve) * RigLayout.BROW_BOW, rotation)
}

data class MouthPlace(
    val shapes: ShapeMix<MouthShape>,
    val cx: Float,
    val cy: Float,
    val width: Float,
    val curve: Float,
    val open: Float,
    val rotation: Float,
) {
    /** How far the curve bows from the chord, in units (positive: the middle sits lower, a smile). */
    val bow: Float get() = curve * width * RigLayout.MOUTH_BOW

    /** Height of the O when [open] is 1. */
    val openHeight: Float get() = open * RigLayout.MOUTH_O_HEIGHT

    val box: Box
        get() {
            val half = max(abs(bow), openHeight / 2f) + RigLayout.STROKE / 2f
            return rotatedRectBox(cx, cy, width / 2f + RigLayout.STROKE / 2f, half, rotation)
        }
}

/**
 * The accent's marks. For [Accent.HALO_SPARKLE]: [ring] is the halo ellipse over the head
 * and [marks] are the three sparkle ticks above it (each a line, as x1, y1, x2, y2). Other
 * accents are glyphs drawn in [glyph], the empty corner up and right of the head.
 */
data class AccentPlace(
    val accent: Accent,
    val amount: Float,
    val ring: BodyPlace?,
    val marks: List<FloatArray>,
    val glyph: Box?,
) {
    val boxes: List<Box>
        get() = buildList {
            ring?.let { add(it.box) }
            for (m in marks) add(Box(min(m[0], m[2]), min(m[1], m[3]), max(m[0], m[2]), max(m[1], m[3])))
            glyph?.let { add(it) }
        }

    override fun equals(other: Any?): Boolean =
        other is AccentPlace && accent == other.accent && amount == other.amount && ring == other.ring &&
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

    /** Eye seats relative to the body centre, at rest. */
    const val EYE_SPREAD = 5.5f
    const val EYE_RISE = 1f
    /** Brows sit this far above the top of their eye. */
    const val BROW_GAP = 2.5f
    const val BROW_THICKNESS = 2.5f
    const val BROW_BOW = 1.5f
    /** The mouth sits this far below the body centre. */
    const val MOUTH_DROP = 8f
    const val MOUTH_BOW = 0.3f
    const val MOUTH_O_HEIGHT = 5f
    const val STROKE = 2f

    /** How far full gaze slides the eyes and brows; the mouth follows by [MOUTH_GAZE]. */
    const val GAZE_SHIFT = 1.5f
    const val MOUTH_GAZE = 0.5f

    val FACE = Box(0f, 0f, UNITS, UNITS)

    fun of(pose: Pose): Layout {
        val b = pose.body
        val rx = b.radius * b.squashX
        val ry = b.radius * b.squashY
        val cx = CENTRE
        val cy = GROUND - ry
        val lean = b.lean
        val gx = pose.gazeX.coerceIn(-1f, 1f) * GAZE_SHIFT
        val gy = pose.gazeY.coerceIn(-1f, 1f) * GAZE_SHIFT

        // A part placed at (x, y) relative to the unleant body centre, then turned with the lean.
        fun place(x: Float, y: Float): Pair<Float, Float> = rotate(cx + x * b.squashX, cy + y * b.squashY, cx, cy, lean)

        fun eye(e: Eye, side: Float): EyePlace {
            val (x, y) = place(side * EYE_SPREAD + e.dx + gx, -EYE_RISE + e.dy + gy)
            return EyePlace(e.shapes, x, y, e.w, e.h, e.tilt + lean, e.lid.coerceIn(0f, 1f))
        }

        fun brow(br: Brow, e: Eye, side: Float): BrowPlace {
            val ey = -EYE_RISE + e.dy + gy
            val (x, y) = place(side * EYE_SPREAD + e.dx + gx, ey - e.h / 2f - BROW_GAP + br.dy)
            return BrowPlace(x, y, br.length, br.tilt + lean, br.curve, BROW_THICKNESS, br.visible.coerceIn(0f, 1f))
        }

        val m = pose.mouth
        val (mx, my) = place(gx * MOUTH_GAZE, MOUTH_DROP + gy * MOUTH_GAZE)
        val bodyTop = cy - ry

        val accent = when (pose.accent) {
            Accent.NONE -> AccentPlace(Accent.NONE, 0f, null, emptyList(), null)
            Accent.HALO_SPARKLE -> {
                // Over the head, kept inside the face when the body is tall.
                val hy = max(bodyTop - 1.5f, 2.2f)
                val ring = BodyPlace(cx, hy, 7f, 1.6f, lean)
                val marks = listOf(
                    floatArrayOf(7f, 5.5f, 9f, 7.5f),
                    floatArrayOf(4.5f, 11f, 7f, 11.5f),
                    floatArrayOf(33f, 5.5f, 31f, 7.5f),
                )
                AccentPlace(Accent.HALO_SPARKLE, pose.accentAmount, ring, marks, null)
            }
            else -> AccentPlace(pose.accent, pose.accentAmount, null, emptyList(), Box(31f, 1f, 38f, 9f))
        }

        return Layout(
            body = BodyPlace(cx, cy, rx, ry, lean),
            leftEye = eye(pose.leftEye, -1f),
            rightEye = eye(pose.rightEye, 1f),
            leftBrow = brow(pose.leftBrow, pose.leftEye, -1f),
            rightBrow = brow(pose.rightBrow, pose.rightEye, 1f),
            mouth = MouthPlace(m.shapes, mx, my, m.width, m.curve, m.open, lean),
            accent = accent,
        )
    }

    /** True when every visible part of [pose] stays inside the 40 x 40 face. */
    fun fits(pose: Pose): Boolean = of(pose).boxes().all { it.inside(FACE, slack = 0.01f) }

    private fun rotate(x: Float, y: Float, ox: Float, oy: Float, degrees: Float): Pair<Float, Float> {
        if (degrees == 0f) return x to y
        val r = Math.toRadians(degrees.toDouble())
        val c = cos(r).toFloat()
        val s = sin(r).toFloat()
        val dx = x - ox
        val dy = y - oy
        return (ox + dx * c - dy * s) to (oy + dx * s + dy * c)
    }
}

private fun rotatedRectBox(cx: Float, cy: Float, hw: Float, hh: Float, degrees: Float): Box {
    val r = Math.toRadians(degrees.toDouble())
    val c = abs(cos(r)).toFloat()
    val s = abs(sin(r)).toFloat()
    val ex = hw * c + hh * s
    val ey = hw * s + hh * c
    return Box(cx - ex, cy - ey, cx + ex, cy + ey)
}

private fun rotatedEllipseBox(cx: Float, cy: Float, rx: Float, ry: Float, degrees: Float): Box {
    val r = Math.toRadians(degrees.toDouble())
    val c = cos(r)
    val s = sin(r)
    val ex = kotlin.math.sqrt(rx * rx * c * c + ry * ry * s * s).toFloat()
    val ey = kotlin.math.sqrt(rx * rx * s * s + ry * ry * c * c).toFloat()
    return Box(cx - ex, cy - ey, cx + ex, cy + ey)
}
