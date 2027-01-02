package buddy.android.surface.creature.rig

import kotlin.math.max
import kotlin.math.min

/**
 * Which colour a part is inked in: [FEATURE] is the eyes, the colour of the ground behind him,
 * so they read as holes; [MARK] is the accents beside the head, the colour of text. The body
 * has no ink, it has a [Skin].
 */
enum class Ink { FEATURE, MARK }

/**
 * The few drawing calls the creature needs, in 40 x 40 face units. The app's Compose painter,
 * the lock screen's android.graphics painter and the boot animation each implement this, and
 * [RigDraw] is the only code that decides geometry, so the drawings cannot drift apart.
 *
 * Paths are built with [moveTo]..[close] into one current path, then [fillPath],
 * [strokePath] or [fillBody] draws and clears it. [alpha] multiplies the ink's own alpha.
 */
interface RigCanvas {
    fun save()
    fun restore()
    fun rotate(degrees: Float, px: Float, py: Float)
    fun scale(sx: Float, sy: Float, px: Float, py: Float)
    fun translate(x: Float, y: Float)

    fun fillEllipse(cx: Float, cy: Float, rx: Float, ry: Float, ink: Ink, alpha: Float)

    fun moveTo(x: Float, y: Float)
    fun lineTo(x: Float, y: Float)
    fun quadTo(x1: Float, y1: Float, x2: Float, y2: Float)
    fun cubicTo(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float)
    fun close()
    fun fillPath(ink: Ink, alpha: Float)
    /** Round caps and joins. */
    fun strokePath(width: Float, ink: Ink, alpha: Float)

    /** Halftone cells across the skin's image at the size being drawn: see [Dither.cells]. */
    val cells: Int

    /**
     * Fills the path with the skin's [Dither] image for light step [step]. The path and the
     * canvas are in cells here (one unit is one pixel of that image), not face units.
     */
    fun fillBody(step: Int)
}

/** Draws a [Layout] onto a [RigCanvas]. Curves only, so he is crisp at any size. */
object RigDraw {
    /** The happy and sleeping eyes' line. */
    const val EYE_LINE = 1.9f
    const val SPARKLE_LINE = 1.4f
    const val GLYPH_LINE = 2.2f
    /** A shut lid never squashes an eye flatter than this, so a blink still shows a line. */
    const val MIN_LID = 0.1f
    /** Ground colour left around a glyph where it crosses the body. */
    private const val KNOCKOUT = 1.5f

    /** Bezier handle for a quarter ellipse, and for the eye, which is a little squarer. */
    private const val K = 0.5523f
    private const val EYE_K = 0.68f

    fun draw(c: RigCanvas, pose: Pose, body: Boolean = true) = draw(c, RigLayout.of(pose), body)

    fun draw(c: RigCanvas, layout: Layout, body: Boolean = true) {
        if (body) body(c, layout.body)
        eye(c, layout.leftEye)
        eye(c, layout.rightEye)
        accent(c, layout.accent)
    }

    /** The body alone, in its skin. */
    fun body(c: RigCanvas, b: BodyPlace) {
        val k = c.cells / Dither.SPAN
        val edge = (Dither.SPAN - RigLayout.UNITS) / 2f
        c.save()
        c.translate(-edge, -edge)
        c.scale(1f / k, 1f / k, 0f, 0f)
        outline(c, b, k, edge)
        c.fillBody(Dither.step(b.spin))
        c.restore()
    }

    /** Traces the silhouette into the current path, moved by [shift] then scaled by [k]: a curve through the midpoints of its samples. */
    fun outline(c: RigCanvas, b: BodyPlace, k: Float = 1f, shift: Float = 0f) {
        var x0 = 0f
        var y0 = 0f
        b.outline(0) { x, y -> x0 = (x + shift) * k; y0 = (y + shift) * k }
        for (i in 1..Shapes.N + 1) {
            b.outline(i) { px, py ->
                val x = (px + shift) * k
                val y = (py + shift) * k
                val mx = (x0 + x) / 2f
                val my = (y0 + y) / 2f
                if (i == 1) c.moveTo(mx, my) else c.quadTo(x0, y0, mx, my)
                x0 = x
                y0 = y
            }
        }
        c.close()
    }

    private fun eye(c: RigCanvas, e: EyePlace) {
        c.save()
        c.rotate(e.rotation, e.cx, e.cy)
        val open = e.shapes.weight(EyeShape.OVAL)
        if (open > 0f) {
            // The lid comes down for a blink, and on the way to an arc, so an open eye
            // closes into the smile rather than fading through it. Shut, it spreads a little.
            val shut = max(e.lid, 1f - open)
            c.save()
            c.scale(1f + 0.14f * shut, max(1f - shut, MIN_LID), e.cx, e.cy)
            val hw = e.w / 2f
            val hh = e.h / 2f
            c.moveTo(e.cx, e.cy - hh)
            c.cubicTo(e.cx + EYE_K * hw, e.cy - hh, e.cx + hw, e.cy - EYE_K * hh, e.cx + hw, e.cy)
            c.cubicTo(e.cx + hw, e.cy + EYE_K * hh, e.cx + EYE_K * hw, e.cy + hh, e.cx, e.cy + hh)
            c.cubicTo(e.cx - EYE_K * hw, e.cy + hh, e.cx - hw, e.cy + EYE_K * hh, e.cx - hw, e.cy)
            c.cubicTo(e.cx - hw, e.cy - EYE_K * hh, e.cx - EYE_K * hw, e.cy - hh, e.cx, e.cy - hh)
            c.close()
            c.fillPath(Ink.FEATURE, min(1f, open * 2f))
            c.restore()
        }
        arc(c, e, up = 1f, alpha = e.shapes.weight(EyeShape.SMILE))
        arc(c, e, up = -1f, alpha = e.shapes.weight(EyeShape.SLEEP))
        c.restore()
    }

    /** An arc filling the eye's box, bowing up ([up] 1) or down (-1). */
    private fun arc(c: RigCanvas, e: EyePlace, up: Float, alpha: Float) {
        if (alpha <= 0f) return
        val inset = EYE_LINE / 2f
        val half = max(e.w / 2f - inset, 0.1f)
        val rise = max(e.h / 2f - inset, 0.1f)
        val end = e.cy + up * rise
        // Handles past the peak, so it is round on top like the reference, not pointed.
        val pull = end - up * rise * 2f * 1.33f
        c.moveTo(e.cx - half, end)
        c.cubicTo(e.cx - half * 0.72f, pull, e.cx + half * 0.72f, pull, e.cx + half, end)
        c.strokePath(EYE_LINE, Ink.FEATURE, alpha)
    }

    private fun accent(c: RigCanvas, a: AccentPlace) {
        val alpha = a.amount
        if (alpha <= 0f) return
        when (a.accent) {
            Accent.NONE -> Unit
            Accent.SPARKLE -> for (m in a.marks) {
                c.moveTo(m[0], m[1])
                c.lineTo(m[2], m[3])
                c.strokePath(SPARKLE_LINE, Ink.MARK, alpha)
            }
            Accent.ZZZ -> a.glyph?.let { zzz(c, it, alpha) }
            Accent.QUESTION -> a.glyph?.let { question(c, it, alpha) }
            Accent.EXCLAIM -> a.glyph?.let { exclaim(c, it, alpha) }
        }
    }

    /** A small z then a bigger one, rising to the right. */
    private fun zzz(c: RigCanvas, g: Box, alpha: Float) {
        z(c, g.left + 1.4f, g.top + 7.2f, 2.4f, 1.3f, alpha)
        z(c, g.left + 4.8f, g.top + 1.4f, 3.8f, 1.6f, alpha)
    }

    private fun z(c: RigCanvas, left: Float, top: Float, size: Float, line: Float, alpha: Float) {
        for (pass in 0..1) {
            c.moveTo(left, top)
            c.lineTo(left + size, top)
            c.lineTo(left, top + size)
            c.lineTo(left + size, top + size)
            if (pass == 0) c.strokePath(line + KNOCKOUT, Ink.FEATURE, alpha) else c.strokePath(line, Ink.MARK, alpha)
        }
    }

    private fun question(c: RigCanvas, g: Box, alpha: Float) {
        val x = (g.left + g.right) / 2f
        val t = g.top + 2.2f
        val dot = t + 9.2f
        c.save()
        c.rotate(TILT, x, (g.top + g.bottom) / 2f)
        for (pass in 0..1) {
            c.moveTo(x - 2.5f, t + 2.3f)
            c.cubicTo(x - 2.5f, t - 0.8f, x + 2.5f, t - 0.8f, x + 2.5f, t + 2.3f)
            c.cubicTo(x + 2.5f, t + 4.1f, x, t + 3.9f, x, t + 5.9f)
            if (pass == 0) c.strokePath(GLYPH_LINE + KNOCKOUT, Ink.FEATURE, alpha) else c.strokePath(GLYPH_LINE, Ink.MARK, alpha)
            c.fillEllipse(x, dot, 1.3f + knock(pass), 1.3f + knock(pass), if (pass == 0) Ink.FEATURE else Ink.MARK, alpha)
        }
        c.restore()
    }

    /** A fat tapered stroke over a dot, tilted like it was thrown there. */
    private fun exclaim(c: RigCanvas, g: Box, alpha: Float) {
        val x = (g.left + g.right) / 2f
        val top = g.top + 1f
        val bottom = top + 7.6f
        val dot = bottom + 2.9f
        c.save()
        c.rotate(TILT, x, (g.top + g.bottom) / 2f)
        for (pass in 0..1) {
            val o = knock(pass)
            val wide = 2.15f + o
            val narrow = 1.15f + o
            val ty = top - o
            val by = bottom + o
            c.moveTo(x, ty)
            c.cubicTo(x + wide * 1.2f, ty, x + wide * 1.1f, ty + 3f, x + narrow * 1.15f, by - 1.6f)
            c.cubicTo(x + narrow * 0.9f, by, x + K * narrow, by, x, by)
            c.cubicTo(x - K * narrow, by, x - narrow * 0.9f, by, x - narrow * 1.15f, by - 1.6f)
            c.cubicTo(x - wide * 1.1f, ty + 3f, x - wide * 1.2f, ty, x, ty)
            c.close()
            c.fillPath(if (pass == 0) Ink.FEATURE else Ink.MARK, alpha)
            c.fillEllipse(x, dot, 1.5f + o, 1.5f + o, if (pass == 0) Ink.FEATURE else Ink.MARK, alpha)
        }
        c.restore()
    }

    private fun knock(pass: Int) = if (pass == 0) KNOCKOUT / 2f else 0f

    private const val TILT = 11f
}
