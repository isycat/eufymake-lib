package com.isycat.eufymake.format

import java.awt.RenderingHints
import java.awt.image.BufferedImage
import kotlin.math.max
import kotlin.math.roundToInt

/** Shrinking pictures for the project thumbnail. */
internal object Images {
    // Twice the thumbnail's height, so the last shrink still has pixels to average.
    private const val PREVIEW_SIZE = 1200

    /** A copy of [image] no larger than [PREVIEW_SIZE] on its longer side, or [image] itself if it's that small. */
    fun preview(image: BufferedImage): BufferedImage {
        val scale = PREVIEW_SIZE.toDouble() / max(image.width, image.height)
        if (scale >= 1) return image
        return shrink(image, max(1, (image.width * scale).roundToInt()), max(1, (image.height * scale).roundToInt()))
    }

    /** Halves [source] until it's within twice the target size, then draws it at the target size: smooth and fast. */
    fun shrink(source: BufferedImage, width: Int, height: Int): BufferedImage {
        var current = source
        while (current.width >= width * 2 && current.height >= height * 2) {
            current = draw(current, current.width / 2, current.height / 2)
        }
        return if (current.width == width && current.height == height) current else draw(current, width, height)
    }

    private fun draw(source: BufferedImage, width: Int, height: Int): BufferedImage {
        val out = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        val g = out.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            g.drawImage(source, 0, 0, width, height, null)
        } finally {
            g.dispose()
        }
        return out
    }
}
