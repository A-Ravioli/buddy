import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.w3c.dom.Node
import java.awt.Color as AwtColor
import java.awt.Rectangle
import java.awt.RenderingHints
import java.awt.TexturePaint
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.awt.image.DataBufferByte
import java.awt.image.IndexColorModel
import java.io.ByteArrayInputStream
import java.io.File
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageTypeSpecifier
import javax.imageio.metadata.IIOMetadataNode
import kotlin.math.roundToInt

// Turning rendered frames into the README's images: side-by-side panels and GIFs. Plain
// java.awt and javax.imageio, so assembling them needs nothing installed.

fun Image.toBuffered(): BufferedImage =
    ImageIO.read(ByteArrayInputStream(encodeToData(EncodedImageFormat.PNG)!!.bytes))

fun BufferedImage.scaledTo(width: Int): BufferedImage {
    if (width == this.width) return this
    val height = (this.height * width / this.width.toFloat()).roundToInt()
    // Halve in steps: one bilinear pass from far above the target drops thin strokes.
    var src = this
    while (src.width / 2 >= width) src = src.resample(src.width / 2, src.height / 2)
    return src.resample(width, height)
}

private fun BufferedImage.resample(w: Int, h: Int): BufferedImage {
    val out = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
    val g = out.createGraphics()
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
    g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
    g.drawImage(this, 0, 0, w, h, null)
    g.dispose()
    return out
}

fun BufferedImage.cropped(x: Int, y: Int, w: Int, h: Int): BufferedImage {
    val out = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
    val g = out.createGraphics()
    g.drawImage(this, -x, -y, null)
    g.dispose()
    return out
}

/** The screen in a phone: its corners rounded off, [corner] of its width, and a thin black edge round it. */
fun BufferedImage.inPhone(corner: Float = 44f / 390f, edge: Float = 9f / 390f, around: AwtColor = AwtColor(0xE4, 0xE0, 0xDA)): BufferedImage {
    val e = (width * edge).roundToInt()
    val r = width * corner
    val out = BufferedImage(width + 2 * e, height + 2 * e, BufferedImage.TYPE_INT_RGB)
    val g = out.createGraphics()
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    g.color = around
    g.fillRect(0, 0, out.width, out.height)
    g.color = AwtColor(0x0B, 0x0B, 0x0C)
    g.fill(RoundRectangle2D.Float(0f, 0f, out.width.toFloat(), out.height.toFloat(), 2 * (r + e), 2 * (r + e)))
    g.paint = TexturePaint(this, Rectangle(e, e, width, height))
    g.fill(RoundRectangle2D.Float(e.toFloat(), e.toFloat(), width.toFloat(), height.toFloat(), 2 * r, 2 * r))
    g.dispose()
    return out
}

/** Screens side by side, each [panel] px wide, on the a warm grey with a [gap] around every one. */
fun panels(images: List<BufferedImage>, panel: Int, gap: Int = 24): BufferedImage {
    val scaled = images.map { it.scaledTo(panel) }
    val h = scaled.maxOf { it.height }
    val out = BufferedImage(gap + scaled.size * (panel + gap), h + 2 * gap, BufferedImage.TYPE_INT_RGB)
    val g = out.createGraphics()
    g.color = AwtColor(0xE4, 0xE0, 0xDA)
    g.fillRect(0, 0, out.width, out.height)
    scaled.forEachIndexed { i, img -> g.drawImage(img, gap + i * (panel + gap), gap, null) }
    g.dispose()
    return out
}

fun BufferedImage.writePng(file: File) {
    file.parentFile.mkdirs()
    ImageIO.write(this, "png", file)
    println("wrote ${file.name}")
}

/**
 * An endlessly looping GIF. [delaysMs] is per frame (or one value for all); GIF counts in
 * hundredths, so each delay is rounded and the rounding carried into the next frame,
 * which keeps the total running time true.
 */
fun writeGif(file: File, images: List<BufferedImage>, delaysMs: List<Int>, dither: Boolean = false) {
    require(images.isNotEmpty())
    val frames = indexed(images, dither)
    file.parentFile.mkdirs()
    val writer = ImageIO.getImageWritersByFormatName("gif").next()
    file.delete()
    ImageIO.createImageOutputStream(file).use { stream ->
        writer.output = stream
        writer.prepareWriteSequence(null)
        var owed = 0f
        frames.forEachIndexed { i, full ->
            // Only what changed since the last frame: most of a screen is still.
            val area = if (i == 0) Rectangle(0, 0, full.width, full.height) else changed(frames[i - 1], full)
            val frame = if (i == 0) full else full.getSubimage(area.x, area.y, area.width, area.height)
            val wantCs = delaysMs[minOf(i, delaysMs.lastIndex)] / 10f + owed
            val cs = wantCs.roundToInt().coerceAtLeast(2)
            owed = wantCs - cs
            val type = ImageTypeSpecifier.createFromRenderedImage(frame)
            val meta = writer.getDefaultImageMetadata(type, writer.defaultWriteParam)
            val format = meta.nativeMetadataFormatName
            val root = meta.getAsTree(format) as IIOMetadataNode
            root.child("GraphicControlExtension").apply {
                setAttribute("disposalMethod", "none")
                setAttribute("userInputFlag", "FALSE")
                setAttribute("transparentColorFlag", "FALSE")
                setAttribute("delayTime", cs.toString())
                setAttribute("transparentColorIndex", "0")
            }
            // Without one of its own here, the writer takes the colour table from the image.
            root.drop("LocalColorTable")
            root.child("ImageDescriptor").apply {
                setAttribute("imageLeftPosition", area.x.toString())
                setAttribute("imageTopPosition", area.y.toString())
            }
            if (i == 0) {
                val apps = root.child("ApplicationExtensions")
                apps.appendChild(IIOMetadataNode("ApplicationExtension").apply {
                    setAttribute("applicationID", "NETSCAPE")
                    setAttribute("authenticationCode", "2.0")
                    userObject = byteArrayOf(1, 0, 0) // loop forever
                })
            }
            meta.setFromTree(format, root)
            writer.writeToSequence(IIOImage(frame, null, meta), writer.defaultWriteParam)
        }
        writer.endWriteSequence()
    }
    writer.dispose()
    println("wrote ${file.name} (${frames.size} frames, ${file.length() / 1024} KB)")
}

/**
 * Every frame on one palette of the commonest colours, so a patch drawn over the last frame
 * matches what is around it exactly.
 */
private fun indexed(images: List<BufferedImage>, dither: Boolean): List<BufferedImage> {
    val pixels = images.map { it.getRGB(0, 0, it.width, it.height, null, 0, it.width) }
    // A glow has more colours than a GIF: nudge each pixel by its place in a fixed grid, so the
    // steps between the ones there are break up, and what is still from frame to frame stays still.
    if (dither) pixels.forEachIndexed { k, px ->
        val w = images[k].width
        for (i in px.indices) {
            val by = BAYER[(i / w and 3) * 4 + (i % w and 3)] - 7
            fun c(shift: Int) = ((px[i] shr shift and 255) + by).coerceIn(0, 255) shl shift
            if (px[i] and 0xFFFFFF != 0xFFFFFF) px[i] = c(16) or c(8) or c(0)
        }
    }
    val counts = HashMap<Int, Int>()
    for (px in pixels) for (c in px) counts.merge(c and 0xFFFFFF, 1, Int::plus)
    // One colour from each small cube of the colour space, so near-duplicates don't crowd out the rest.
    val palette = counts.entries.sortedByDescending { it.value }
        .distinctBy { (c, _) -> (c shr 19 shl 10) or ((c shr 11 and 31) shl 5) or (c shr 3 and 31) }
        .take(256).map { it.key }
    val nearest = HashMap<Int, Byte>()
    fun index(c: Int): Byte = nearest.getOrPut(c and 0xFFFFFF) {
        palette.indices.minBy { i ->
            val p = palette[i]
            val r = (p shr 16) - (c shr 16 and 255)
            val g = (p shr 8 and 255) - (c shr 8 and 255)
            val b = (p and 255) - (c and 255)
            r * r + g * g + b * b
        }.toByte()
    }
    fun channel(shift: Int) = ByteArray(palette.size) { (palette[it] shr shift).toByte() }
    val model = IndexColorModel(8, palette.size, channel(16), channel(8), channel(0))
    return images.mapIndexed { k, image ->
        BufferedImage(image.width, image.height, BufferedImage.TYPE_BYTE_INDEXED, model).also { out ->
            val data = (out.raster.dataBuffer as DataBufferByte).data
            for (i in data.indices) data[i] = index(pixels[k][i])
        }
    }
}

private val BAYER = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)

/** The smallest rectangle holding every pixel that differs; one pixel when none does. */
private fun changed(a: BufferedImage, b: BufferedImage): Rectangle {
    val w = b.width
    val pa = a.getRGB(0, 0, w, b.height, null, 0, w)
    val pb = b.getRGB(0, 0, w, b.height, null, 0, w)
    val out = Rectangle(-1, -1)
    for (i in pb.indices) if (pa[i] != pb[i]) out.add(Rectangle(i % w, i / w, 1, 1))
    return if (out.isEmpty) Rectangle(0, 0, 1, 1) else out
}

private fun IIOMetadataNode.drop(name: String) {
    val nodes = (0 until childNodes.length).map { childNodes.item(it) }
    nodes.filter { it.nodeName == name }.forEach { removeChild(it) }
}

private fun IIOMetadataNode.child(name: String): IIOMetadataNode {
    var n: Node? = firstChild
    while (n != null) {
        if (n.nodeName == name) return n as IIOMetadataNode
        n = n.nextSibling
    }
    return IIOMetadataNode(name).also { appendChild(it) }
}
