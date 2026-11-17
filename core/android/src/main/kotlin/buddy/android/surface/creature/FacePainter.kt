package buddy.android.surface.creature

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import buddy.android.surface.creature.rig.Ink
import buddy.android.surface.creature.rig.Pose
import buddy.android.surface.creature.rig.RigCanvas
import buddy.android.surface.creature.rig.RigDraw
import buddy.android.surface.creature.rig.RigLayout
import buddy.android.surface.creature.rig.blinked
import buddy.android.surface.creature.rig.expression
import buddy.android.surface.creature.rig.pose

/**
 * buddy drawn with plain framework calls, for the places Compose cannot go: the lock
 * screen and the always-on display, which SystemUI draws in its own process.
 *
 * It draws a [Pose] through [RigDraw], the same geometry the Compose [drawPose] runs, so
 * this is the same face rather than a second drawing of it. No grain here (cost). Allocation
 * free once constructed, because the always-on display redraws this for hours.
 */
class FacePainter : RigCanvas {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val rect = RectF()
    private val path = Path()

    private var canvas: Canvas? = null
    private var bodyColor = Color.WHITE
    private var eyeColor = Color.BLACK

    /**
     * Draws [pose] centred in [bounds], the 40 x 40 face scaled to its smaller side.
     *
     * @param bodyColor the body, or [Color.TRANSPARENT] for the features alone.
     * @param breathe an extra scale about the centre, 1 for none.
     */
    fun draw(
        canvas: Canvas,
        bounds: RectF,
        pose: Pose,
        bodyColor: Int,
        eyeColor: Int,
        breathe: Float = 1f,
    ) {
        val u = minOf(bounds.width(), bounds.height()) / RigLayout.UNITS
        if (u <= 0f) return
        val cx = bounds.centerX()
        val cy = bounds.centerY()
        this.canvas = canvas
        this.bodyColor = bodyColor
        this.eyeColor = eyeColor
        val saved = canvas.save()
        if (breathe != 1f) canvas.scale(breathe, breathe, cx, cy)
        canvas.translate(cx - RigLayout.CENTRE * u, cy - RigLayout.CENTRE * u)
        canvas.scale(u, u)
        RigDraw.draw(this, pose, body = Color.alpha(bodyColor) != 0)
        canvas.restoreToCount(saved)
        this.canvas = null
    }

    /**
     * The mood-level entry point the lock screen used before the rig: [mood]'s pose, with
     * [blink] (1 open, 0 shut) lowering the lids.
     */
    fun draw(
        canvas: Canvas,
        bounds: RectF,
        mood: Mood,
        bodyColor: Int,
        eyeColor: Int,
        blink: Float = 1f,
        breathe: Float = 1f,
    ) = draw(canvas, bounds, mood.expression().pose.blinked(1f - blink), bodyColor, eyeColor, breathe)

    private fun paintFor(ink: Ink, alpha: Float, style: Paint.Style, width: Float = 0f): Paint {
        val c = if (ink == Ink.BODY) bodyColor else eyeColor
        paint.color = c
        paint.alpha = (Color.alpha(c) * alpha).toInt().coerceIn(0, 255)
        paint.style = style
        paint.strokeWidth = width
        return paint
    }

    private val c: Canvas get() = canvas!!

    override fun save() {
        c.save()
    }

    override fun restore() = c.restore()

    override fun rotate(degrees: Float, px: Float, py: Float) {
        if (degrees != 0f) c.rotate(degrees, px, py)
    }

    override fun scale(sx: Float, sy: Float, px: Float, py: Float) = c.scale(sx, sy, px, py)

    override fun fillEllipse(cx: Float, cy: Float, rx: Float, ry: Float, ink: Ink, alpha: Float) {
        rect.set(cx - rx, cy - ry, cx + rx, cy + ry)
        c.drawOval(rect, paintFor(ink, alpha, Paint.Style.FILL))
    }

    override fun strokeEllipse(cx: Float, cy: Float, rx: Float, ry: Float, width: Float, ink: Ink, alpha: Float) {
        rect.set(cx - rx, cy - ry, cx + rx, cy + ry)
        c.drawOval(rect, paintFor(ink, alpha, Paint.Style.STROKE, width))
    }

    override fun fillRoundRect(left: Float, top: Float, right: Float, bottom: Float, radius: Float, ink: Ink, alpha: Float) {
        rect.set(left, top, right, bottom)
        c.drawRoundRect(rect, radius, radius, paintFor(ink, alpha, Paint.Style.FILL))
    }

    override fun moveTo(x: Float, y: Float) = path.moveTo(x, y)
    override fun lineTo(x: Float, y: Float) = path.lineTo(x, y)
    override fun quadTo(x1: Float, y1: Float, x2: Float, y2: Float) = path.quadTo(x1, y1, x2, y2)
    override fun cubicTo(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) =
        path.cubicTo(x1, y1, x2, y2, x3, y3)
    override fun close() = path.close()

    override fun fillPath(ink: Ink, alpha: Float) {
        c.drawPath(path, paintFor(ink, alpha, Paint.Style.FILL))
        path.reset()
    }

    override fun strokePath(width: Float, ink: Ink, alpha: Float) {
        c.drawPath(path, paintFor(ink, alpha, Paint.Style.STROKE, width))
        path.reset()
    }
}
