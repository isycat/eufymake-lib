package com.isycat.eufymake.format

import java.io.OutputStream
import java.util.Base64
import java.util.zip.CRC32

/**
 * A PNG as eufyMake keeps it: a `data:image/png;base64,` URL.
 *
 * A sheet-sized layer runs to tens of megabytes of base64, so the URL is never built as one String unless it's small
 * enough to sit inline in the canvas JSON. Everything else (its length, hash, CRC and the text itself) comes from the
 * PNG bytes as needed.
 */
internal class PngDataUrl(private val png: ByteArray) {
    /** The base64 text's length, padding included. */
    private val bodyLength: Int = Math.multiplyExact((png.size + BYTES_PER_GROUP - 1) / BYTES_PER_GROUP, CHARS_PER_GROUP)

    /** The whole URL's length in characters, which is also its length in bytes: it's all ASCII. */
    val length: Int = PREFIX.length + bodyLength

    /** eufyMake's `_cacheHash` for this URL. */
    val cacheHash: String by lazy { quickImageHash(PREFIX.substringBefore(','), bodyLength, ::body) }

    /** The CRC-32 of the URL's bytes, which a stored zip entry needs before its data. */
    fun crc32(): Long {
        val crc = CRC32()
        writeTo(
            object : OutputStream() {
                override fun write(b: Int) = crc.update(b)

                override fun write(b: ByteArray, off: Int, len: Int) = crc.update(b, off, len)
            },
        )
        return crc.value
    }

    /** Writes the URL to [out] as ASCII, encoding a slice at a time. [out] isn't closed. */
    fun writeTo(out: OutputStream) {
        out.write(PREFIX.toByteArray(Charsets.US_ASCII))
        val encoder = Base64.getEncoder()
        var offset = 0
        while (offset < png.size) {
            val end = minOf(png.size, offset + SLICE_BYTES)
            out.write(encoder.encode(png.copyOfRange(offset, end)))
            offset = end
        }
    }

    /** The whole URL as a String, for the small images that stay inline. */
    override fun toString(): String = PREFIX + Base64.getEncoder().encodeToString(png)

    /** Characters [start] until [end] of the base64 text, encoded from just the bytes they come from. */
    private fun body(start: Int, end: Int): String {
        if (start >= end) return ""
        // Every 3 bytes become 4 characters, so whole 4-character groups map back to whole 3-byte groups, and only the
        // final group carries padding, the same as it does in the full encoding.
        val firstGroup = start / CHARS_PER_GROUP
        val lastGroup = (end + CHARS_PER_GROUP - 1) / CHARS_PER_GROUP
        val bytes = png.copyOfRange(firstGroup * BYTES_PER_GROUP, minOf(png.size, lastGroup * BYTES_PER_GROUP))
        val text = Base64.getEncoder().encodeToString(bytes)
        return text.substring(start - firstGroup * CHARS_PER_GROUP, end - firstGroup * CHARS_PER_GROUP)
    }

    companion object {
        const val PREFIX = "data:image/png;base64,"

        // Base64 turns each group of 3 bytes into 4 characters.
        private const val BYTES_PER_GROUP = 3
        private const val CHARS_PER_GROUP = 4

        // Whole groups, so each slice encodes without padding and the slices join into one valid encoding.
        private const val SLICE_BYTES = BYTES_PER_GROUP * 64 * 1024
    }
}
