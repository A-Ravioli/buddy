package buddy.android.surface.creature

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import buddy.android.surface.creature.rig.Dither
import buddy.android.surface.creature.rig.Ink
import buddy.android.surface.creature.rig.Pose
import buddy.android.surface.creature.rig.RigCanvas
import buddy.android.surface.creature.rig.RigDraw
import buddy.android.surface.creature.rig.RigLayout
import buddy.android.surface.creature.rig.Skin

/**
 * buddy drawn with plain framework calls, for the places Compose cannot go: the lock
 * screen and the always-on display, which SystemUI draws in its own process.
 *
 * It draws a [Pose] through [RigDraw], the same geometry the Compose [drawPose] runs, in the
 * same [Skin], so this is the same creature rather than a second drawing of him. The skin's
 * image is made once and kept: nothing here allocates a bitmap per frame, because the
 * always-on display redraws this for hours.
 */
class FacePainter : RigCanvas {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    // No bitmap filter: the halftone cells stay square.
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFilterBitmap = false }
    private var bodyKey: Triple<Skin, Int, Int>? = null
    private val rect = RectF()
    private val path = Path()

    private var canvas: Canvas? = null
    private var skin = Skin.WHITE
    private var eyeColor = Color.BLACK
    private var markColor = Color.WHITE

    override var cells: Int = Dither.cells(0f)
        private set

    /** Draws [pose] centred in [bounds], the 40 x 40 face scaled to its smaller side. */
    fun draw(canvas: Canvas, bounds: RectF, pose: Pose, skin: Skin, eyeColor: Int, markColor: Int) {
        val px = minOf(bounds.width(), bounds.height())
        val u = px / RigLayout.UNITS
        if (u <= 0f) return
        this.canvas = canvas
        this.skin = skin
        this.eyeColor = eyeColor
        this.markColor = markColor
        cells = Dither.cells(px)
        val saved = canvas.save()
        canvas.translate(bounds.centerX() - RigLayout.CENTRE * u, bounds.centerY() - RigLayout.CENTRE * u)
        canvas.scale(u, u)
        RigDraw.draw(this, pose)
        canvas.restoreToCount(saved)
        this.canvas = null
    }

    private fun paintFor(ink: Ink, alpha: Float, style: Paint.Style, width: Float = 0f): Paint {
        val c = if (ink == Ink.MARK) markColor else eyeColor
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

    override fun translate(x: Float, y: Float) = c.translate(x, y)

    override fun fillEllipse(cx: Float, cy: Float, rx: Float, ry: Float, ink: Ink, alpha: Float) {
        rect.set(cx - rx, cy - ry, cx + rx, cy + ry)
        c.drawOval(rect, paintFor(ink, alpha, Paint.Style.FILL))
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

    override fun fillBody(step: Int) {
        val key = Triple(skin, cells, step)
        if (key != bodyKey) {
            val image = Bitmap.createBitmap(Dither.pixels(skin, cells, step), cells, cells, Bitmap.Config.ARGB_8888)
            bodyPaint.shader = BitmapShader(image, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            bodyKey = key
        }
        c.drawPath(path, bodyPaint)
        path.reset()
    }
}
