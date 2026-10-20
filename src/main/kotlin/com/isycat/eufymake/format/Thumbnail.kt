package com.isycat.eufymake.format

import com.isycat.eufymake.EufyMakeProject
import com.isycat.eufymake.ImageLayer
import com.isycat.eufymake.Ink
import com.isycat.eufymake.PngImage
import java.awt.AlphaComposite
import java.awt.Color
import java.awt.RenderingHints
import java.awt.geom.AffineTransform
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The picture eufyMake shows in its project list: the bed's print area in white, with each printed layer drawn in
 * order. Textures are left out, being relief rather than a picture, and white ink is drawn light grey so it shows on
 * white.
 */
internal object Thumbnail {
    private const val HEIGHT = 600
    private val WHITE_INK = Color(220, 220, 220)

    fun render(project: EufyMakeProject): ByteArray {
        val bedWidth = project.bed.width.units
        val bedHeight = project.bed.height.units
        val scale = HEIGHT / bedHeight
        val thumb = BufferedImage((bedWidth * scale).roundToInt(), HEIGHT, BufferedImage.TYPE_INT_RGB)
        val g = thumb.createGraphics()
        try {
            g.color = Color.WHITE
            g.fillRect(0, 0, thumb.width, thumb.height)
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
            for (layer in project.layers.filterIsInstance<ImageLayer>()) {
                val placement = FabricPlacement.of(layer.bounds, layer.rotation, Origin.TOP_LEFT)
                val width = max(1, (placement.width * scale).roundToInt())
                val height = max(1, (placement.height * scale).roundToInt())
                var picture = scaled(layer.image, width, height)
                if (layer.ink is Ink.White) picture = tinted(picture, WHITE_INK)
                // The same transform Fabric applies: move to the origin point, then turn about it.
                val transform = AffineTransform()
                transform.translate(placement.left * scale, placement.top * scale)
                transform.rotate(Math.toRadians(layer.rotation.degrees.toDouble()))
                transform.scale(width.toDouble() / picture.width, height.toDouble() / picture.height)
                g.drawImage(picture, transform, null)
            }
        } finally {
            g.dispose()
        }
        return ByteArrayOutputStream().also { ImageIO.write(thumb, "png", it) }.toByteArray()
    }

    /** [image] at about [width] x [height], decoding only every nth pixel of a large PNG instead of all of it. */
    private fun scaled(image: PngImage, width: Int, height: Int): BufferedImage {
        val source = image.preview ?: decodeSubsampled(image, width, height)
        return Images.shrink(source, width, height)
    }

    private fun decodeSubsampled(image: PngImage, width: Int, height: Int): BufferedImage {
        // Keep twice the target size, so the final shrink still has pixels to average.
        val step = max(1, minOf(image.widthPx / (width * 2), image.heightPx / (height * 2)))
        ImageIO.createImageInputStream(ByteArrayInputStream(image.bytes)).use { input ->
            val reader = ImageIO.getImageReaders(input).asSequence().firstOrNull() ?: error("No PNG reader for $image")
            try {
                reader.input = input
                val param = reader.defaultReadParam
                param.setSourceSubsampling(step, step, 0, 0)
                return reader.read(0, param)
            } finally {
                reader.dispose()
            }
        }
    }

    /** [source]'s shape (its alpha) filled with [color]. */
    private fun tinted(source: BufferedImage, color: Color): BufferedImage {
        val out = BufferedImage(source.width, source.height, BufferedImage.TYPE_INT_ARGB)
        val g = out.createGraphics()
        try {
            g.drawImage(source, 0, 0, null)
            g.composite = AlphaComposite.SrcIn
            g.color = color
            g.fillRect(0, 0, out.width, out.height)
        } finally {
            g.dispose()
        }
        return out
    }
}
