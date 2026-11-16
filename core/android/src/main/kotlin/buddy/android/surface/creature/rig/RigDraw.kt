package buddy.android.surface.creature.rig

import kotlin.math.max
import kotlin.math.min

/**
 * Which colour a mark is inked in: [BODY] is the creature's own colour (the body and the
 * accents around it), [FEATURE] is the eye colour (eyes, brows and mouth, on the body).
 */
enum class Ink { BODY, FEATURE }

/**
 * The few drawing calls the face needs, in 40 x 40 face units. The app's Compose painter
 * and the lock screen's android.graphics painter each implement this, and [RigDraw] is the
 * only code that decides geometry, so the two drawings cannot drift apart.
 *
 * Paths are built with [moveTo]..[close] into one current path, then [fillPath] or
 * [strokePath] draws and clears it. [alpha] multiplies the ink's own alpha.
 */
interface RigCanvas {
    fun save()
    fun restore()
    fun rotate(degrees: Float, px: Float, py: Float)
    fun scale(sx: Float, sy: Float, px: Float, py: Float)

    fun fillEllipse(cx: Float, cy: Float, rx: Float, ry: Float, ink: Ink, alpha: Float)
    fun strokeEllipse(cx: Float, cy: Float, rx: Float, ry: Float, width: Float, ink: Ink, alpha: Float)
    fun fillRoundRect(left: Float, top: Float, right: Float, bottom: Float, radius: Float, ink: Ink, alpha: Float)

    fun moveTo(x: Float, y: Float)
    fun lineTo(x: Float, y: Float)
    fun quadTo(x1: Float, y1: Float, x2: Float, y2: Float)
    fun cubicTo(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float)
    fun close()
    fun fillPath(ink: Ink, alpha: Float)
    /** Round caps and joins. */
    fun strokePath(width: Float, ink: Ink, alpha: Float)

    /**
     * Called right after the body is filled, with its ellipse, for a texture over it (the
     * app's grain). Painters without one do nothing.
     */
    fun bodyTexture(body: BodyPlace) {}
}

/**
 * Draws a [Layout] onto a [RigCanvas]. Geometric shapes only (ellipses, round rects, quads
 * and cubics), so the face is crisp at any size. Allocation-free.
 */
object RigDraw {
    const val EYE_LINE = 2.5f
    const val ACCENT_LINE = 1.6f
    const val GLYPH_LINE = 1.4f
    /** A shut lid never squashes an eye flatter than this, so a blink still shows a line. */
    const val MIN_LID = 0.1f

    /** Bezier handle for a quarter ellipse. */
    private const val K = 0.5523f

    private val EYE_SHAPES = EyeShape.values()

    fun draw(c: RigCanvas, pose: Pose, body: Boolean = true) = draw(c, RigLayout.of(pose), body)

    fun draw(c: RigCanvas, layout: Layout, body: Boolean = true) {
        val b = layout.body
        if (body) {
            c.save()
            c.rotate(b.rotation, b.cx, b.cy)
            c.fillEllipse(b.cx, b.cy, b.rx, b.ry, Ink.BODY, 1f)
            c.restore()
            c.bodyTexture(b)
        }
        brow(c, layout.leftBrow)
        brow(c, layout.rightBrow)
        eye(c, layout.leftEye)
        eye(c, layout.rightEye)
        mouth(c, layout.mouth)
        accent(c, layout.accent)
    }

    private fun eye(c: RigCanvas, e: EyePlace) {
        c.save()
        c.rotate(e.rotation, e.cx, e.cy)
        for (shape in EYE_SHAPES) {
            val w = e.shapes.weight(shape)
            if (w <= 0f) continue
            eyeShape(c, shape, e, w)
        }
        c.restore()
    }

    private fun eyeShape(c: RigCanvas, shape: EyeShape, e: EyePlace, alpha: Float) {
        val cx = e.cx
        val cy = e.cy
        val hw = e.w / 2f
        val hh = e.h / 2f
        // Lines don't blink; filled shapes squash about their centre as the lid comes down.
        val lidded = shape != EyeShape.CLOSED && shape != EyeShape.ARC && e.lid > 0f
        if (lidded) {
            c.save()
            c.scale(1f, max(1f - e.lid, MIN_LID), cx, cy)
        }
        when (shape) {
            EyeShape.BAR -> c.fillRoundRect(cx - hw, cy - hh, cx + hw, cy + hh, min(hw, hh), Ink.FEATURE, alpha)
            EyeShape.OVAL -> c.fillEllipse(cx, cy, hw, hh, Ink.FEATURE, alpha)
            EyeShape.DOT -> {
                val r = min(hw, hh)
                c.fillEllipse(cx, cy, r, r, Ink.FEATURE, alpha)
            }
            EyeShape.HALF_MOON -> {
                // Flat lid on top, a half ellipse hanging under it.
                val top = cy - hh
                val bottom = cy + hh
                val h = e.h
                c.moveTo(cx - hw, top)
                c.lineTo(cx + hw, top)
                c.cubicTo(cx + hw, top + K * h, cx + K * hw, bottom, cx, bottom)
                c.cubicTo(cx - K * hw, bottom, cx - hw, top + K * h, cx - hw, top)
                c.close()
                c.fillPath(Ink.FEATURE, alpha)
            }
            EyeShape.CLOSED -> {
                val inset = EYE_LINE / 2f
                c.moveTo(cx - hw + inset, cy)
                c.lineTo(cx + hw - inset, cy)
                c.strokePath(max(EYE_LINE, min(e.h, EYE_LINE * 1.2f)), Ink.FEATURE, alpha)
            }
            EyeShape.ARC -> {
                // The happy ∩: ends at the bottom of the box, peak at its top.
                val inset = EYE_LINE / 2f
                val endY = cy + hh - inset
                val peakY = cy - hh + inset
                c.moveTo(cx - hw + inset, endY)
                c.quadTo(cx, 2f * peakY - endY, cx + hw - inset, endY)
                c.strokePath(EYE_LINE, Ink.FEATURE, alpha)
            }
        }
        if (lidded) c.restore()
    }

    private fun brow(c: RigCanvas, br: BrowPlace) {
        if (br.alpha <= 0f || br.length <= 0f) return
        c.save()
        c.rotate(br.rotation, br.cx, br.cy)
        val half = br.length / 2f
        val peak = br.cy - br.curve * RigLayout.BROW_BOW
        c.moveTo(br.cx - half, br.cy)
        c.quadTo(br.cx, 2f * peak - br.cy, br.cx + half, br.cy)
        c.strokePath(br.thickness, Ink.FEATURE, br.alpha)
        c.restore()
    }

    private fun mouth(c: RigCanvas, m: MouthPlace) {
        // DASH, FROWN and SMILE are one curve that differs only by [MouthPlace.curve], so
        // they are inked once with their summed weight; O is a filled oval.
        val line = m.shapes.weight(MouthShape.DASH) + m.shapes.weight(MouthShape.FROWN) +
            m.shapes.weight(MouthShape.SMILE)
        val o = m.shapes.weight(MouthShape.O)
        if (line <= 0f && o <= 0f) return
        c.save()
        c.rotate(m.rotation, m.cx, m.cy)
        if (line > 0f && m.width > 0f) {
            val half = m.width / 2f
            val mid = m.cy + m.bow
            c.moveTo(m.cx - half, m.cy)
            c.quadTo(m.cx, 2f * mid - m.cy, m.cx + half, m.cy)
            c.strokePath(RigLayout.STROKE, Ink.FEATURE, min(line, 1f))
        }
        if (o > 0f) {
            val rx = max(m.width / 2f, RigLayout.STROKE / 2f)
            val ry = max(m.openHeight / 2f, RigLayout.STROKE / 2f)
            c.fillEllipse(m.cx, m.cy, rx, ry, Ink.FEATURE, o)
        }
        c.restore()
    }

    private fun accent(c: RigCanvas, a: AccentPlace) {
        val alpha = a.amount
        if (alpha <= 0f) return
        when (a.accent) {
            Accent.NONE -> Unit
            Accent.HALO_SPARKLE -> {
                a.ring?.let { r ->
                    c.save()
                    c.rotate(r.rotation, r.cx, r.cy)
                    c.strokeEllipse(r.cx, r.cy, r.rx, r.ry, ACCENT_LINE, Ink.BODY, alpha)
                    c.restore()
                }
                for (i in a.marks.indices) {
                    val m = a.marks[i]
                    c.moveTo(m[0], m[1])
                    c.lineTo(m[2], m[3])
                    c.strokePath(ACCENT_LINE, Ink.BODY, alpha)
                }
            }
            Accent.SWEAT -> a.glyph?.let { sweat(c, it, alpha) }
            Accent.ZZZ -> a.glyph?.let { zzz(c, it, alpha) }
            Accent.QUESTION -> a.glyph?.let { question(c, it, alpha) }
            Accent.EXCLAIM -> a.glyph?.let { exclaim(c, it, alpha) }
        }
    }

    /** A drop: a round bottom with a point on top. */
    private fun sweat(c: RigCanvas, g: Box, alpha: Float) {
        val r = 2.2f
        val x = (g.left + g.right) / 2f
        val y = g.bottom - r - 0.4f
        c.moveTo(x, y - r * 2.3f)
        c.cubicTo(x + r * 0.35f, y - r * 1.5f, x + r, y - r * 0.9f, x + r, y)
        c.cubicTo(x + r, y + K * r, x + K * r, y + r, x, y + r)
        c.cubicTo(x - K * r, y + r, x - r, y + K * r, x - r, y)
        c.cubicTo(x - r, y - r * 0.9f, x - r * 0.35f, y - r * 1.5f, x, y - r * 2.3f)
        c.close()
        c.fillPath(Ink.BODY, alpha)
    }

    /**
     * A small z then a bigger one rising to the right, both in the top of the glyph box:
     * its lower left corner is over the body, where body ink would vanish.
     */
    private fun zzz(c: RigCanvas, g: Box, alpha: Float) {
        z(c, g.left, g.top + 2.2f, 2f, alpha)
        z(c, g.right - 4f, g.top - 0.2f, 3.6f, alpha)
    }

    private fun z(c: RigCanvas, left: Float, top: Float, size: Float, alpha: Float) {
        c.moveTo(left, top)
        c.lineTo(left + size, top)
        c.lineTo(left, top + size)
        c.lineTo(left + size, top + size)
        c.strokePath(GLYPH_LINE, Ink.BODY, alpha)
    }

    private fun question(c: RigCanvas, g: Box, alpha: Float) {
        val x = (g.left + g.right) / 2f
        val t = g.top + 0.8f
        c.moveTo(x - 2.1f, t + 1.9f)
        c.quadTo(x - 2.1f, t, x, t)
        c.quadTo(x + 2.1f, t, x + 2.1f, t + 1.9f)
        c.quadTo(x + 2.1f, t + 3.2f, x, t + 4f)
        c.lineTo(x, t + 4.9f)
        c.strokePath(GLYPH_LINE + 0.2f, Ink.BODY, alpha)
        c.fillEllipse(x, g.bottom - 0.9f, 0.95f, 0.95f, Ink.BODY, alpha)
    }

    private fun exclaim(c: RigCanvas, g: Box, alpha: Float) {
        val x = (g.left + g.right) / 2f
        c.moveTo(x, g.top + 1f)
        c.lineTo(x, g.bottom - 3.2f)
        c.strokePath(GLYPH_LINE + 0.4f, Ink.BODY, alpha)
        c.fillEllipse(x, g.bottom - 0.9f, 1f, 1f, Ink.BODY, alpha)
    }
}
