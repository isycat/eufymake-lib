package com.isycat.eufymake

import com.isycat.eufymake.format.Images
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.HexFormat
import javax.imageio.ImageIO

/**
 * A PNG image to place on the bed, kept as its encoded bytes.
 *
 * eufyMake stores each layer's PNG as it is, so an image read from a file is written out byte for byte, never decoded
 * and re-encoded. Make one with [read], [of] or [encode].
 */
public class PngImage private constructor(
    internal val bytes: ByteArray,
    /** Width in pixels, from the PNG's header. */
    public val widthPx: Int,
    /** Height in pixels, from the PNG's header. */
    public val heightPx: Int,
    /** A name for layers made from this image when they aren't given one, e.g. the file name without its extension. */
    public val name: String?,
    /** A small copy of the picture when there's one already, so drawing the thumbnail doesn't decode the PNG. */
    internal val preview: BufferedImage?,
) {
    /** The size of the encoded PNG in bytes. */
    public val byteCount: Int get() = bytes.size

    /** Identical images are stored in the project once, however many layers use them; this is how they're matched. */
    internal val contentKey: String by lazy { HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)) }

    override fun toString(): String = "PngImage(${name ?: "unnamed"}, $widthPx x $heightPx px, $byteCount bytes)"

    /** Makes PNG images. */
    public companion object {
        private val SIGNATURE = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 13, 10, 26, 10)

        // The 8-byte signature, then the IHDR chunk: its 4-byte length, its type "IHDR", then width and height.
        private const val IHDR_TYPE_OFFSET = 12
        private const val CHUNK_TYPE_LENGTH = 4
        private const val IHDR_WIDTH_OFFSET = 16
        private const val MIN_LENGTH = 24

        /**
         * Wraps the PNG file [bytes]. The array is used as it is, not copied, because layer images run to tens of
         * megabytes, so don't change it afterwards.
         *
         * @throws IllegalArgumentException if [bytes] isn't a PNG.
         */
        public fun of(bytes: ByteArray, name: String? = null): PngImage {
            require(
                bytes.size >= MIN_LENGTH &&
                    bytes.copyOfRange(0, SIGNATURE.size).contentEquals(SIGNATURE) &&
                    String(bytes, IHDR_TYPE_OFFSET, CHUNK_TYPE_LENGTH, Charsets.US_ASCII) == "IHDR",
            ) {
                "Not a PNG image${name?.let { " ($it)" } ?: ""}: eufyMake projects hold PNGs only"
            }
            val header = ByteBuffer.wrap(bytes, IHDR_WIDTH_OFFSET, 2 * Int.SIZE_BYTES)
            val width = header.getInt()
            val height = header.getInt()
            require(width > 0 && height > 0) { "PNG${name?.let { " $it" } ?: ""} has no pixels ($width x $height)" }
            return PngImage(bytes, width, height, name, preview = null)
        }

        /** Reads a PNG file. Its name, without the extension, becomes the name of layers made from it. */
        public fun read(path: Path): PngImage = of(Files.readAllBytes(path), path.fileName.toString().substringBeforeLast('.'))

        /** Reads a PNG file. Its name, without the extension, becomes the name of layers made from it. */
        public fun read(file: File): PngImage = read(file.toPath())

        /**
         * Encodes [image] as a PNG, for images made in memory (e.g. a card layer composed for export). Only a small copy
         * of [image] is kept, for the project's thumbnail, so a sheet-sized image can be dropped once it's encoded.
         */
        public fun encode(image: BufferedImage, name: String? = null): PngImage {
            val out = ByteArrayOutputStream()
            check(ImageIO.write(image, "png", out)) { "Java can't write this image (type ${image.type}) as a PNG" }
            return PngImage(out.toByteArray(), image.width, image.height, name, Images.preview(image))
        }
    }
}
