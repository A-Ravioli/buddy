package buddy.android.surface.creature

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import buddy.android.surface.creature.rig.BodyPlace
import buddy.android.surface.creature.rig.Ink
import buddy.android.surface.creature.rig.Pose
import buddy.android.surface.creature.rig.RigCanvas
import buddy.android.surface.creature.rig.RigDraw
import buddy.android.surface.creature.rig.RigLayout
import kotlin.random.Random

/**
 * Draws [pose] centred in this scope, the 40 x 40 face scaled to the smaller side. The
 * geometry is [RigDraw]'s, the same code the lock screen's [FacePainter] runs, so the app
 * and the lock screen draw one face.
 *
 * @param body false draws the features and accents without the body (the wake-up
 *   sequence, where the whole screen is the body).
 * @param grain a static speckle over the body, like ink on rough paper. App only.
 */
fun DrawScope.drawPose(
    pose: Pose,
    color: Color,
    eyeColor: Color,
    grain: Boolean = false,
    body: Boolean = true,
) {
    val u = size.minDimension / RigLayout.UNITS
    if (u <= 0f) return
    val ox = (size.width - RigLayout.UNITS * u) / 2f
    val oy = (size.height - RigLayout.UNITS * u) / 2f
    drawIntoCanvas { canvas ->
        canvas.save()
        canvas.translate(ox, oy)
        canvas.scale(u, u)
        RigDraw.draw(ComposeRigCanvas(canvas, color, eyeColor, grain), pose, body)
        canvas.restore()
    }
}

private class ComposeRigCanvas(
    private val canvas: Canvas,
    private val bodyColor: Color,
    private val eyeColor: Color,
    private val grain: Boolean,
) : RigCanvas {
    private val paint = Paint().apply { isAntiAlias = true }
    private val path = Path()

    private fun paintFor(ink: Ink, alpha: Float, style: PaintingStyle, width: Float = 0f): Paint {
        val c = if (ink == Ink.BODY) bodyColor else eyeColor
        paint.color = c.copy(alpha = (c.alpha * alpha).coerceIn(0f, 1f))
        paint.style = style
        paint.strokeWidth = width
        paint.strokeCap = StrokeCap.Round
        paint.strokeJoin = StrokeJoin.Round
        return paint
    }

    override fun save() = canvas.save()
    override fun restore() = canvas.restore()

    override fun rotate(degrees: Float, px: Float, py: Float) {
        if (degrees == 0f) return
        canvas.translate(px, py)
        canvas.rotate(degrees)
        canvas.translate(-px, -py)
    }

    override fun scale(sx: Float, sy: Float, px: Float, py: Float) {
        canvas.translate(px, py)
        canvas.scale(sx, sy)
        canvas.translate(-px, -py)
    }

    override fun fillEllipse(cx: Float, cy: Float, rx: Float, ry: Float, ink: Ink, alpha: Float) =
        canvas.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, paintFor(ink, alpha, PaintingStyle.Fill))

    override fun strokeEllipse(cx: Float, cy: Float, rx: Float, ry: Float, width: Float, ink: Ink, alpha: Float) =
        canvas.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, paintFor(ink, alpha, PaintingStyle.Stroke, width))

    override fun fillRoundRect(left: Float, top: Float, right: Float, bottom: Float, radius: Float, ink: Ink, alpha: Float) =
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, paintFor(ink, alpha, PaintingStyle.Fill))

    override fun moveTo(x: Float, y: Float) = path.moveTo(x, y)
    override fun lineTo(x: Float, y: Float) = path.lineTo(x, y)
    override fun quadTo(x1: Float, y1: Float, x2: Float, y2: Float) = path.quadraticBezierTo(x1, y1, x2, y2)
    override fun cubicTo(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) =
        path.cubicTo(x1, y1, x2, y2, x3, y3)
    override fun close() = path.close()

    override fun fillPath(ink: Ink, alpha: Float) {
        canvas.drawPath(path, paintFor(ink, alpha, PaintingStyle.Fill))
        path.reset()
    }

    override fun strokePath(width: Float, ink: Ink, alpha: Float) {
        canvas.drawPath(path, paintFor(ink, alpha, PaintingStyle.Stroke, width))
        path.reset()
    }

    override fun bodyTexture(body: BodyPlace) {
        if (!grain) return
        canvas.save()
        canvas.translate(body.cx, body.cy)
        canvas.rotate(body.rotation)
        canvas.scale(body.rx, body.ry)
        // Speckles are baked in the unit disc, so they stay inside the body whatever its squash.
        val p = paintFor(Ink.FEATURE, GRAIN_ALPHA, PaintingStyle.Stroke, GRAIN_DOT / body.rx.coerceAtLeast(1f))
        p.strokeCap = StrokeCap.Round
        canvas.drawPoints(PointMode.Points, Grain.points, p)
        canvas.restore()
    }

    private companion object {
        const val GRAIN_ALPHA = 0.14f
        /** Speckle diameter in face units. */
        const val GRAIN_DOT = 0.45f
    }
}

/** The grain texture: speckles in the unit disc, generated once and shared by every creature. */
private object Grain {
    val points: List<Offset> by lazy {
        val r = Random(0x6B1D)
        val out = ArrayList<Offset>(COUNT)
        while (out.size < COUNT) {
            val x = r.nextFloat() * 2f - 1f
            val y = r.nextFloat() * 2f - 1f
            // A little inside the rim so no speck reads as a bump on the outline.
            if (x * x + y * y <= 0.94f) out.add(Offset(x, y))
        }
        out
    }
    private const val COUNT = 700
}
