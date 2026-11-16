package buddy.boot

import buddy.android.surface.creature.rig.Boot
import buddy.android.surface.creature.rig.InPlace
import buddy.android.surface.creature.rig.Ink
import buddy.android.surface.creature.rig.RigCanvas
import buddy.android.surface.creature.rig.RigDraw
import buddy.android.surface.creature.rig.RigLayout
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.Shape
import java.awt.geom.AffineTransform
import java.awt.geom.Ellipse2D
import java.awt.geom.Path2D
import java.awt.geom.Rectangle2D
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.imageio.ImageIO

/**
 * The first thing the phone shows. Not a logo: buddy opening his eyes, from the same
 * rig the app and the lock screen draw him with (`creature/rig`: [Boot] says what each frame
 * is, [RigDraw] how it is drawn), so the creature on the boot screen is the creature — not a
 * picture of him that drifts a release later.
 *
 * Two parts, the format surfaceflinger reads:
 *
 * - **part0** plays once: the shut strokes fade up on black, the body grows out behind
 *   them, and the eyes open into the resting face the lock screen shows.
 * - **part1** loops while the rest of the system starts: one breath, with one blink.
 *
 * It ends where the lock screen begins, so a cold boot is one continuous movement rather
 * than an animation that stops and a screen that starts.
 */
private const val WIDTH = 720
private const val HEIGHT = 1600
private const val FPS = 24
private const val WAKE_FRAMES = 28
/** One breath, the same breath the lock screen takes. */
private val LOOP_FRAMES = (InPlace.BREATH_MS * FPS / 1000).toInt()

/** The face's size on screen, in pixels across, and where its centre sits. */
private const val FACE = 300f
private val CENTRE_Y = HEIGHT * 0.42f

private val BLACK = Color(0, 0, 0)
private val WHITE = Color(0xF2, 0xEF, 0xE9)

fun main(args: Array<String>) {
    val out = File(args.firstOrNull() ?: "bootanimation.zip")
    out.parentFile?.mkdirs()

    val wake = (0 until WAKE_FRAMES).map { frame -> png(wakeFrame(it = frame / (WAKE_FRAMES - 1f))) }
    val loop = (0 until LOOP_FRAMES).map { frame -> png(loopFrame(frame)) }

    ZipOutputStream(out.outputStream().buffered()).use { zip ->
        // bootanimation refuses a deflated zip: every entry is stored.
        zip.setMethod(ZipOutputStream.STORED)
        val desc = """
            |$WIDTH $HEIGHT $FPS
            |p 1 0 part0
            |p 0 0 part1
            |
        """.trimMargin().toByteArray()
        store(zip, "desc.txt", desc)
        wake.forEachIndexed { i, bytes -> store(zip, "part0/%03d.png".format(i), bytes) }
        loop.forEachIndexed { i, bytes -> store(zip, "part1/%03d.png".format(i), bytes) }
    }
    println("wrote ${out.absolutePath} (${out.length() / 1024} KiB, ${wake.size + loop.size} frames)")
}

/**
 * The wake: the shut strokes fade up on black, then the body grows out from behind them,
 * and the eyes open as it arrives. All of it is [Boot.wake]; this only paints it.
 */
private fun wakeFrame(it: Float): BufferedImage = frame { g ->
    val f = Boot.wake(it)
    val layout = RigLayout.of(f.pose)
    val face = Java2DRig(g)

    // Before the body: the strokes alone, in the body's colour, fading up.
    face.paint(feature = WHITE, body = WHITE, alpha = f.featureAlpha) { RigDraw.draw(face, layout, body = false) }

    // The body, grown about its own centre.
    val b = layout.body
    val body = face.toPixels(
        Ellipse2D.Float(b.cx - b.rx * f.bodyGrow, b.cy - b.ry * f.bodyGrow, 2 * b.rx * f.bodyGrow, 2 * b.ry * f.bodyGrow),
        b.rotation, b.cx, b.cy,
    )
    g.color = WHITE
    g.fill(body)

    // Inside the body the strokes are the eye colour; outside they are still the body's,
    // so the growing body reads as arriving behind them rather than covering them.
    g.clip = body
    face.paint(feature = BLACK, body = WHITE, alpha = f.featureAlpha) { RigDraw.draw(face, layout, body = false) }
    g.clip = null
}

/** Breathing, with one blink, seamless end to start: [Boot.loop]. */
private fun loopFrame(frame: Int): BufferedImage = frame { g ->
    val face = Java2DRig(g)
    face.paint(feature = BLACK, body = WHITE) { RigDraw.draw(face, Boot.loop(frame, LOOP_FRAMES)) }
}

/**
 * [RigCanvas] on Java2D: the rig's 40 x 40 face units mapped onto the frame, [FACE] pixels
 * across, centred at ([WIDTH] / 2, [CENTRE_Y]). The same calls the phone's painters answer,
 * so this is the same face, not a drawing of it. No grain (spec: off on boot).
 */
private class Java2DRig(private val g: Graphics2D) : RigCanvas {
    private val base: AffineTransform = AffineTransform().apply {
        translate(WIDTH / 2.0, CENTRE_Y.toDouble())
        scale(FACE / RigLayout.UNITS.toDouble(), FACE / RigLayout.UNITS.toDouble())
        translate(-RigLayout.CENTRE.toDouble(), -RigLayout.CENTRE.toDouble())
    }
    private val stack = ArrayDeque<AffineTransform>()
    private var path = Path2D.Float()
    private var feature = BLACK
    private var body = WHITE
    private var alpha = 1f

    /** Runs [draw] with face units mapped to pixels and the two inks set. */
    fun paint(feature: Color, body: Color, alpha: Float = 1f, draw: () -> Unit) {
        this.feature = feature
        this.body = body
        this.alpha = alpha.coerceIn(0f, 1f)
        val old = g.transform
        g.transform(base)
        draw()
        g.transform = old
    }

    /** [shape] in face units, turned [degrees] about ([px], [py]), as a pixel shape. */
    fun toPixels(shape: Shape, degrees: Float, px: Float, py: Float): Shape {
        val t = AffineTransform(base)
        t.rotate(Math.toRadians(degrees.toDouble()), px.toDouble(), py.toDouble())
        return t.createTransformedShape(shape)
    }

    private fun ink(ink: Ink, a: Float) {
        val c = if (ink == Ink.BODY) body else feature
        g.color = Color(c.red, c.green, c.blue, (255 * a * alpha).toInt().coerceIn(0, 255))
    }

    override fun save() { stack.addLast(g.transform) }
    override fun restore() { g.transform = stack.removeLast() }
    override fun rotate(degrees: Float, px: Float, py: Float) {
        if (degrees != 0f) g.rotate(Math.toRadians(degrees.toDouble()), px.toDouble(), py.toDouble())
    }
    override fun scale(sx: Float, sy: Float, px: Float, py: Float) {
        g.translate(px.toDouble(), py.toDouble())
        g.scale(sx.toDouble(), sy.toDouble())
        g.translate(-px.toDouble(), -py.toDouble())
    }

    override fun fillEllipse(cx: Float, cy: Float, rx: Float, ry: Float, ink: Ink, alpha: Float) {
        ink(ink, alpha)
        g.fill(Ellipse2D.Float(cx - rx, cy - ry, rx * 2, ry * 2))
    }

    override fun strokeEllipse(cx: Float, cy: Float, rx: Float, ry: Float, width: Float, ink: Ink, alpha: Float) {
        ink(ink, alpha)
        g.stroke = BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        g.draw(Ellipse2D.Float(cx - rx, cy - ry, rx * 2, ry * 2))
    }

    override fun fillRoundRect(left: Float, top: Float, right: Float, bottom: Float, radius: Float, ink: Ink, alpha: Float) {
        ink(ink, alpha)
        g.fill(RoundRectangle2D.Float(left, top, right - left, bottom - top, radius * 2, radius * 2))
    }

    override fun moveTo(x: Float, y: Float) = path.moveTo(x, y)
    override fun lineTo(x: Float, y: Float) = path.lineTo(x, y)
    override fun quadTo(x1: Float, y1: Float, x2: Float, y2: Float) = path.quadTo(x1, y1, x2, y2)
    override fun cubicTo(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) =
        path.curveTo(x1, y1, x2, y2, x3, y3)
    override fun close() = path.closePath()

    override fun fillPath(ink: Ink, alpha: Float) {
        ink(ink, alpha)
        g.fill(path)
        path = Path2D.Float()
    }

    override fun strokePath(width: Float, ink: Ink, alpha: Float) {
        ink(ink, alpha)
        g.stroke = BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        g.draw(path)
        path = Path2D.Float()
    }
}

private fun frame(draw: (Graphics2D) -> Unit): BufferedImage {
    val image = BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB)
    val g = image.createGraphics()
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
    g.color = BLACK
    g.fill(Rectangle2D.Float(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat()))
    draw(g)
    g.dispose()
    return image
}

private fun png(image: BufferedImage): ByteArray {
    val out = ByteArrayOutputStream()
    ImageIO.write(image, "png", out)
    return out.toByteArray()
}

private fun store(zip: ZipOutputStream, name: String, bytes: ByteArray) {
    val entry = ZipEntry(name)
    entry.method = ZipEntry.STORED
    entry.size = bytes.size.toLong()
    entry.compressedSize = bytes.size.toLong()
    entry.crc = CRC32().apply { update(bytes) }.value
    zip.putNextEntry(entry)
    zip.write(bytes)
    zip.closeEntry()
}
