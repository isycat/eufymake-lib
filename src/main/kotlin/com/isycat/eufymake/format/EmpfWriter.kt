package com.isycat.eufymake.format

import com.isycat.eufymake.EufyMakeProject
import com.isycat.eufymake.Layer
import com.isycat.eufymake.PngImage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.BufferedOutputStream
import java.io.FilterOutputStream
import java.io.InterruptedIOException
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.SecureRandom
import java.util.Random
import java.util.UUID
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Writes a project as a .empf file: the zip eufyMake saves, encrypted the way it saves it.
 *
 * The zip is streamed straight into the cipher, and each image's base64 is encoded as it's written, so memory use
 * stays near the size of the PNGs themselves however large the project is.
 *
 * [random] makes the nonce and the ids, and [clock] dates the zip's entries; tests fix both to get the same file
 * every time.
 */
internal class EmpfWriter(private val random: Random = SecureRandom(), private val clock: () -> Long = System::currentTimeMillis) {
    fun write(project: EufyMakeProject, path: Path, onProgress: (Double) -> Unit) {
        val target = path.toAbsolutePath()
        val temp = Files.createTempFile(target.parent, ".${target.fileName}.", ".part")
        try {
            Files.newOutputStream(temp).use { write(project, it, onProgress) }
            try {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(temp)
        }
    }

    fun write(project: EufyMakeProject, out: OutputStream, onProgress: (Double) -> Unit) {
        val entries = layout(project)
        val total = entries.sumOf { it.size }.coerceAtLeast(1)
        val progress = Progress(total, onProgress)
        val time = clock() // every entry gets the same date, as JSZip gives them
        val file = BufferedOutputStream(KeepOpen(out), BUFFER)
        val encrypted = Container.encryptingStream(file, random)
        ZipOutputStream(BufferedOutputStream(encrypted, BUFFER), Charsets.US_ASCII).use { zip ->
            // eufyMake's zip (JSZip) stores everything uncompressed; the PNGs inside are compressed already.
            zip.setMethod(ZipOutputStream.STORED)
            for (entry in entries) {
                zip.putNextEntry(
                    ZipEntry(entry.name).apply {
                        method = ZipEntry.STORED
                        size = entry.size
                        compressedSize = entry.size
                        crc = entry.crc()
                        this.time = time
                    },
                )
                entry.write(Counting(zip, progress))
                zip.closeEntry()
            }
        }
        progress.finish()
    }

    /** Everything that goes in the zip, in the order and layout eufyMake writes. */
    private fun layout(project: EufyMakeProject): List<Entry> {
        val urls = mutableMapOf<String, PngDataUrl>()
        fun urlOf(image: PngImage) = urls.getOrPut(image.contentKey) { PngDataUrl(image.bytes) }

        // Each image goes in once, however many layers use it (a texture's picture and height map are one image).
        val chunks = linkedMapOf<String, String>() // content key -> chunk name
        val objects =
            project.layers.map { layer ->
                val url = urlOf(layer.image)
                val src: JsonElement =
                    if (url.length >= CanvasJson.LARGE_STRING) {
                        CanvasJson.ref(chunks.getOrPut(layer.image.contentKey) { "prop_${chunks.size}.dat" })
                    } else {
                        JsonPrimitive(url.toString())
                    }
                objectFor(layer, src, url.cacheHash)
            }
        val thumbnail = project.thumbnail?.bytes ?: Thumbnail.render(project)
        val info = ProjectInfoJson.projectInfo(project, "local_project_${uuid()}", PngDataUrl(thumbnail).toString())
        val chunkEntries =
            chunks.map { (key, name) -> UrlEntry("$CANVAS_DIR${CANVAS_STEM}_$name", urls.getValue(key)) }
        return listOf(
            folder("Metadata/"),
            BytesEntry(PROJECT_INFO, json(info)),
            folder("Asset/"),
            folder("Asset/images/"),
            BytesEntry(THUMBNAIL, thumbnail),
            folder(CANVAS_DIR),
        ) + chunkEntries +
            listOf(
                BytesEntry("$CANVAS_DIR$CANVAS_STEM.json", json(CanvasJson.canvas(objects))),
                folder("Asset/font/"),
                BytesEntry(FONT_MAPPING, "{}".toByteArray(Charsets.UTF_8)),
            )
    }

    private fun objectFor(layer: Layer, src: JsonElement, cacheHash: String): JsonObject =
        CanvasJson.imageObject(layer, src, cacheHash, id = uuid(), layerId = uuid())

    @Suppress("MagicNumber") // RFC 4122's version and variant bits
    private fun uuid(): String {
        val bytes = ByteArray(16).also(random::nextBytes)
        // A version 4 (random) UUID, the kind eufyMake's v4() makes.
        bytes[6] = (bytes[6].toInt() and 0x0F or 0x40).toByte()
        bytes[8] = (bytes[8].toInt() and 0x3F or 0x80).toByte()
        val buffer = ByteBuffer.wrap(bytes)
        return UUID(buffer.getLong(), buffer.getLong()).toString()
    }

    private fun json(value: JsonObject): ByteArray = Json.encodeToString(JsonObject.serializer(), value).toByteArray(Charsets.UTF_8)

    private fun folder(name: String): Entry = BytesEntry(name, ByteArray(0))

    private sealed interface Entry {
        val name: String
        val size: Long

        fun crc(): Long

        fun write(out: OutputStream)
    }

    private class BytesEntry(override val name: String, val bytes: ByteArray) : Entry {
        override val size: Long get() = bytes.size.toLong()

        override fun crc(): Long = CRC32().apply { update(bytes) }.value

        override fun write(out: OutputStream) = out.write(bytes)
    }

    private class UrlEntry(override val name: String, val url: PngDataUrl) : Entry {
        override val size: Long get() = url.length.toLong()

        override fun crc(): Long = url.crc32()

        override fun write(out: OutputStream) = url.writeTo(out)
    }

    /** Reports the share of [total] bytes written, at most every 1%, and stops the write if the thread is interrupted. */
    private class Progress(private val total: Long, private val onProgress: (Double) -> Unit) {
        private var written = 0L
        private var reported = -1.0

        fun add(count: Int) {
            if (Thread.currentThread().isInterrupted) throw InterruptedIOException("Writing the eufyMake project was cancelled")
            written += count
            val fraction = (written.toDouble() / total).coerceAtMost(1.0)
            if (fraction - reported >= STEP) report(fraction)
        }

        fun finish() = report(1.0)

        private fun report(fraction: Double) {
            reported = fraction
            onProgress(fraction)
        }

        private companion object {
            const val STEP = 0.01
        }
    }

    private class Counting(out: OutputStream, private val progress: Progress) : FilterOutputStream(out) {
        override fun write(b: Int) {
            out.write(b)
            progress.add(1)
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            out.write(b, off, len)
            progress.add(len)
        }
    }

    /** Lets the cipher stream close (which writes the GCM tag) without closing the caller's stream under it. */
    private class KeepOpen(out: OutputStream) : FilterOutputStream(out) {
        override fun write(b: ByteArray, off: Int, len: Int) = out.write(b, off, len)

        override fun close() = flush()
    }

    companion object {
        const val PROJECT_INFO = "Metadata/project_info.json"
        const val THUMBNAIL = "Asset/images/thumbnail.png"
        const val FONT_MAPPING = "Asset/font/font_mapping.json"
        const val CANVAS_DIR = "Asset/project_file/"

        // canvas_${canvas_id}: a local project's canvas has no id, and eufyMake writes the word "undefined".
        const val CANVAS_STEM = "canvas_undefined"
        private const val BUFFER = 1 shl 16
    }
}
