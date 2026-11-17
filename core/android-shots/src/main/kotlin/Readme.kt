import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.w3c.dom.Node
import java.awt.Color as AwtColor
import java.awt.RenderingHints
import java.awt.image.BufferedImage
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

/** Screens side by side, each [panel] px wide, on the README's dark grey with a [gap] around every one. */
fun panels(images: List<BufferedImage>, panel: Int, gap: Int = 24): BufferedImage {
    val scaled = images.map { it.scaledTo(panel) }
    val h = scaled.maxOf { it.height }
    val out = BufferedImage(gap + scaled.size * (panel + gap), h + 2 * gap, BufferedImage.TYPE_INT_RGB)
    val g = out.createGraphics()
    g.color = AwtColor(0x16, 0x16, 0x16)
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
fun writeGif(file: File, frames: List<BufferedImage>, delaysMs: List<Int>) {
    require(frames.isNotEmpty())
    file.parentFile.mkdirs()
    val writer = ImageIO.getImageWritersByFormatName("gif").next()
    file.delete()
    ImageIO.createImageOutputStream(file).use { stream ->
        writer.output = stream
        writer.prepareWriteSequence(null)
        var owed = 0f
        frames.forEachIndexed { i, frame ->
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

private fun IIOMetadataNode.child(name: String): IIOMetadataNode {
    var n: Node? = firstChild
    while (n != null) {
        if (n.nodeName == name) return n as IIOMetadataNode
        n = n.nextSibling
    }
    return IIOMetadataNode(name).also { appendChild(it) }
}
