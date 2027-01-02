package buddy.android.surface.creature

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import buddy.android.surface.creature.rig.Dither
import buddy.android.surface.creature.rig.Ink
import buddy.android.surface.creature.rig.Pose
import buddy.android.surface.creature.rig.RigCanvas
import buddy.android.surface.creature.rig.RigDraw
import buddy.android.surface.creature.rig.RigLayout
import buddy.android.surface.creature.rig.Skin

/**
 * Draws [pose] centred in this scope, the 40 x 40 face scaled to the smaller side. The
 * geometry is [RigDraw]'s, the same code the lock screen's [FacePainter] runs, so the app
 * and the lock screen draw one creature.
 *
 * @param eyeColor the ground behind him, so the eyes read as holes.
 * @param markColor the accents beside the head: the colour of text.
 * @param arrived how much of the skin has spread over a body that starts flat [under]: 1
 *   everywhere but the wake-up.
 */
fun DrawScope.drawPose(
    pose: Pose,
    skin: Skin,
    eyeColor: Color,
    markColor: Color,
    arrived: Float = 1f,
    under: Color = markColor,
) = inFace { canvas, px ->
    RigDraw.draw(ComposeRigCanvas(canvas, px, skin, eyeColor, markColor, arrived, under), pose)
}

/** Only [pose]'s silhouette, flat in [color] and [scale]d about its middle: a ripple, or a body with no skin yet. */
fun DrawScope.drawSilhouette(pose: Pose, color: Color, scale: Float = 1f) {
    withTransform({ scale(scale, scale, center) }) {
        inFace { canvas, px ->
            val c = ComposeRigCanvas(canvas, px, null, color, color, 1f, color)
            RigDraw.outline(c, RigLayout.of(pose).body)
            c.fillPath(Ink.MARK, 1f)
        }
    }
}

private inline fun DrawScope.inFace(crossinline draw: (canvas: Canvas, px: Float) -> Unit) {
    val px = size.minDimension
    val u = px / RigLayout.UNITS
    if (u <= 0f) return
    val ox = (size.width - px) / 2f
    val oy = (size.height - px) / 2f
    drawIntoCanvas { canvas ->
        canvas.save()
        canvas.translate(ox, oy)
        canvas.scale(u, u)
        draw(canvas, px)
        canvas.restore()
    }
}

private class ComposeRigCanvas(
    private val canvas: Canvas,
    px: Float,
    private val skin: Skin?,
    private val eyeColor: Color,
    private val markColor: Color,
    private val arrived: Float,
    private val under: Color,
) : RigCanvas {
    private val paint = Paint().apply {
        isAntiAlias = true
        strokeCap = StrokeCap.Round
        strokeJoin = StrokeJoin.Round
    }
    private val path = Path()

    override val cells: Int = Dither.cells(px)

    private fun paintFor(ink: Ink, alpha: Float, style: PaintingStyle, width: Float = 0f): Paint {
        val c = if (ink == Ink.MARK) markColor else eyeColor
        paint.color = c.copy(alpha = (c.alpha * alpha).coerceIn(0f, 1f))
        paint.style = style
        paint.strokeWidth = width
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

    override fun translate(x: Float, y: Float) = canvas.translate(x, y)

    override fun fillEllipse(cx: Float, cy: Float, rx: Float, ry: Float, ink: Ink, alpha: Float) =
        canvas.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, paintFor(ink, alpha, PaintingStyle.Fill))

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

    override fun fillBody(step: Int) {
        val skin = skin ?: return path.reset()
        val body = Paint().apply {
            isAntiAlias = true
            filterQuality = FilterQuality.None
            shader = if (arrived >= 1f) SkinShaders.of(skin, cells, step) else SkinShaders.arriving(skin, cells, arrived, under)
        }
        canvas.drawPath(path, body)
        path.reset()
    }
}

/**
 * The [Dither] images as shaders, made once each and shared by every creature. Main thread
 * only. A skin at one size is one small image, and only a creature at work asks for the other
 * turns of the light, so the whole cast fits in well under a megabyte.
 */
private object SkinShaders {
    private val made = HashMap<Triple<Skin, Int, Int>, Shader>()

    fun of(skin: Skin, cells: Int, step: Int): Shader =
        made.getOrPut(Triple(skin, cells, step)) { shader(Dither.pixels(skin, cells, step), cells) }

    fun arriving(skin: Skin, cells: Int, amount: Float, under: Color): Shader =
        shader(Dither.arriving(skin, cells, amount, argb(under)), cells)

    private fun shader(pixels: IntArray, cells: Int): Shader {
        val image = ImageBitmap(cells, cells)
        val canvas = Canvas(image)
        val paint = Paint().apply { isAntiAlias = false }
        // Runs of one colour as single rectangles: there is no portable way to set pixels.
        for (y in 0 until cells) {
            var x = 0
            while (x < cells) {
                val c = pixels[y * cells + x]
                var end = x + 1
                while (end < cells && pixels[y * cells + end] == c) end++
                paint.color = Color(c)
                canvas.drawRect(x.toFloat(), y.toFloat(), end.toFloat(), y + 1f, paint)
                x = end
            }
        }
        return ImageShader(image)
    }

    private fun argb(c: Color): Int {
        fun b(v: Float) = (v * 255f + 0.5f).toInt()
        return (0xFF shl 24) or (b(c.red) shl 16) or (b(c.green) shl 8) or b(c.blue)
    }
}
