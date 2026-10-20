package com.isycat.eufymake

import java.awt.Color
import java.awt.image.BufferedImage
import java.util.Random
import kotlin.test.assertTrue

/** PNGs made on the spot, so the tests need no image files. */
object TestImages {
    /** A small flat-colour PNG, whose data URL stays inline in the canvas JSON. */
    fun small(width: Int = 40, height: Int = 56, color: Color = Color(200, 40, 90), name: String? = "small"): PngImage {
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        val g = image.createGraphics()
        g.color = color
        g.fillRect(0, 0, width, height)
        g.dispose()
        return PngImage.encode(image, name)
    }

    /** Noise, which PNG can't compress, so its data URL passes eufyMake's 512 KB limit and is stored as its own file. */
    fun large(seed: Long = 1, name: String? = "large"): PngImage {
        val random = Random(seed)
        val image = BufferedImage(420, 420, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until image.height) {
            for (x in 0 until image.width) image.setRGB(x, y, random.nextInt() or (0xFF shl 24))
        }
        val png = PngImage.of(PngImage.encode(image).bytesForTest(), name)
        assertTrue(png.byteCount > 512 * 1024 * 3 / 4, "the noise image must be large enough to leave the canvas JSON")
        return png
    }
}

/** The PNG's bytes, for tests that look inside the written file. */
fun PngImage.bytesForTest(): ByteArray = bytes
