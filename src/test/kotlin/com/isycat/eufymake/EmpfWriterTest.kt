package com.isycat.eufymake

import com.isycat.eufymake.format.EmpfWriter
import com.isycat.eufymake.format.quickImageHash
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InterruptedIOException
import java.nio.file.Files
import java.util.Random
import javax.imageio.ImageIO
import kotlin.io.path.listDirectoryEntries
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EmpfWriterTest {
    private val cards = Resolution(pixels = 420, per = 63.mm)
    private val color = TestImages.large(seed = 1, name = "lucario")
    private val white = TestImages.small(name = "lucario white")
    private val depth = TestImages.large(seed = 2, name = "lucario depth")

    private fun project() = eufyMakeProject("Test cards") {
        resolution = cards
        print = PrintSettings(Material.PLASTIC, PrintQuality.HIGH, PrintOrder.SEQUENTIAL)
        image(white) {
            at(10.mm, 20.mm)
            size(63.mm, 88.mm)
            ink = Ink.White(passes = 2)
        }
        image(color) {
            at(10.mm, 20.mm)
            size(63.mm, 88.mm)
        }
        // The same picture again: stored once.
        image(color, name = "lucario again") {
            from(Corner.BOTTOM_RIGHT, 0.mm, 0.mm)
            rotation = Rotation.CLOCKWISE
        }
        texture(depth) {
            at(10.mm, 20.mm)
            size(63.mm, 88.mm)
            thickness = 0.3.mm
        }
    }

    private fun written(project: EufyMakeProject = project()): ByteArray =
        ByteArrayOutputStream().also { EmpfWriter(Random(1)) { 1_760_000_000_000 }.write(project, it) { } }.toByteArray()

    @Test
    fun `lays the zip out as eufyMake does`() {
        val file = EmpfFile.read(written())
        assertEquals(
            listOf(
                "Metadata/",
                "Metadata/project_info.json",
                "Asset/",
                "Asset/images/",
                "Asset/images/thumbnail.png",
                "Asset/project_file/",
                "Asset/project_file/canvas_undefined_prop_0.dat",
                "Asset/project_file/canvas_undefined_prop_1.dat",
                "Asset/project_file/canvas_undefined.json",
                "Asset/font/",
                "Asset/font/font_mapping.json",
            ),
            file.entryNames,
        )
        assertEquals(emptyList(), file.problems())
    }

    @Test
    fun `large images are stored once each, and small ones stay in the canvas`() {
        val file = EmpfFile.read(written())
        val raw = Json.parseToJsonElement(file.entry("Asset/project_file/canvas_undefined.json")!!.decodeToString()).jsonObject
        val objects = raw["objects"]!!.jsonArray.map { it.jsonObject }
        fun ref(obj: JsonObject, key: String) = (obj[key] as? JsonObject)?.get("__ref")?.jsonPrimitive?.content
        assertTrue(objects[0]["src"]!!.jsonPrimitive.content.startsWith("data:image/png;base64,"))
        assertEquals("prop_0.dat", ref(objects[1], "src"))
        assertEquals("prop_0.dat", ref(objects[2], "src"))
        assertEquals("prop_1.dat", ref(objects[3], "src"))
        assertEquals("prop_1.dat", ref(objects[3], "grayscale"))
        val chunk = file.entry("Asset/project_file/canvas_undefined_prop_0.dat")!!.decodeToString()
        assertEquals(color.bytesForTest().toList(), java.util.Base64.getDecoder().decode(chunk.substringAfter(',')).toList())
    }

    @Test
    fun `layers read back as they were written`() {
        val project = project()
        val back = EmpfFile.read(written(project))
        assertEquals("Test cards", back.name)
        assertEquals(project.print, back.print)
        assertEquals(project.layers.size, back.layers.size)
        for ((wrote, read) in project.layers.zip(back.layers)) {
            assertEquals(wrote.name, read.name)
            assertEquals(wrote.rotation, read.rotation)
            assertContentEquals(wrote.image.bytesForTest(), read.image.bytesForTest())
            for ((a, b) in listOf(
                wrote.bounds.x to read.bounds.x,
                wrote.bounds.y to read.bounds.y,
                wrote.bounds.width to read.bounds.width,
                wrote.bounds.height to read.bounds.height,
            )) {
                assertTrue(abs(a.millimetres - b.millimetres) < 1e-9, "${wrote.name}: ${read.bounds}, not ${wrote.bounds}")
            }
            when (wrote) {
                is ImageLayer -> assertEquals(wrote.ink, (read as ImageLayer).ink)
                is TextureLayer -> {
                    read as TextureLayer
                    assertEquals(wrote.thickness, read.thickness)
                    assertEquals(wrote.ink, read.ink)
                    assertEquals(wrote.passes, read.passes)
                }
            }
        }
    }

    @Test
    fun `every image carries eufyMake's hash of it`() {
        val objects = EmpfFile.read(written()).canvas!!["objects"]!!.jsonArray.map { it.jsonObject }
        for (obj in objects) {
            assertEquals(quickImageHash(obj["src"]!!.jsonPrimitive.content), obj["_cacheHash"]!!.jsonPrimitive.content)
        }
    }

    @Test
    fun `writes eufyMake's ink and print fields`() {
        val file = EmpfFile.read(written())
        val objects = file.canvas!!["objects"]!!.jsonArray.map { it.jsonObject }
        assertEquals(3, objects[0]["subPrintModel"]!!.jsonPrimitive.int)
        assertEquals(2, objects[0]["whiteLayerNum"]!!.jsonPrimitive.int)
        assertEquals(null, objects[0]["colorLayerNum"])
        assertEquals(1, objects[1]["subPrintModel"]!!.jsonPrimitive.int)
        assertEquals(90, objects[2]["angle"]!!.jsonPrimitive.int)
        assertEquals("center", objects[3]["originX"]!!.jsonPrimitive.content)
        assertEquals("gloss", objects[3]["inkMode"]!!.jsonPrimitive.content)
        assertEquals("pattern", objects[3]["textureType"]!!.jsonPrimitive.content)
        assertTrue(objects.all { it["_skipPrint"] == JsonPrimitive(false) })

        val canvas = file.projectInfo!!["canvases"]!!.jsonArray[0].jsonObject
        val param = Json.parseToJsonElement(canvas["print_param"]!!.jsonPrimitive.content).jsonObject
        assertEquals(5, param["material"]!!.jsonPrimitive.int)
        assertEquals(2, param["selectedPrintQuality"]!!.jsonPrimitive.int)
        assertEquals("sequential", param["printMode"]!!.jsonPrimitive.content)
        // One mask per ink and pass combination, in the order the layers first use it; textures aren't masks.
        val masks = (param["maskList"] as JsonArray).map { it.jsonObject }
        assertEquals(
            listOf(3 to -1, 1 to 1),
            masks.map {
                it["subPrintModel"]!!.jsonPrimitive.int to it["colorLayerNum"]!!.jsonPrimitive.int
            },
        )
        assertEquals(656, canvas["base_map_width"]!!.jsonPrimitive.int)
    }

    @Test
    fun `draws a thumbnail of the bed`() {
        val file = EmpfFile.read(written())
        val thumbnail = ImageIO.read(ByteArrayInputStream(file.entry("Asset/images/thumbnail.png")))
        assertEquals(600, thumbnail.height)
        assertEquals(478, thumbnail.width)
        // The bed is white where nothing's printed; the colour card shows where it was placed.
        assertEquals(0xFFFFFF, thumbnail.getRGB(5, 5) and 0xFFFFFF)
        val inCard = thumbnail.getRGB((40.0 / 333 * 478).toInt(), (60.0 / 418 * 600).toInt()) and 0xFFFFFF
        assertTrue(inCard != 0xFFFFFF, "the card should show in the thumbnail")
    }

    @Test
    fun `writes the same file from the same seed`() {
        assertContentEquals(written(), written())
    }

    @Test
    fun `writes to a path in one step`() {
        val dir = Files.createTempDirectory("empf")
        val path = dir.resolve("cards.empf")
        Files.write(path, byteArrayOf(1, 2, 3))
        val progress = mutableListOf<Double>()
        project().writeTo(path) { progress += it }
        assertEquals(emptyList(), EmpfFile.read(path).problems())
        assertEquals(listOf(path), dir.listDirectoryEntries(), "no temporary file is left behind")
        assertEquals(1.0, progress.last())
        assertEquals(progress.sorted(), progress)
    }

    @Test
    fun `an interrupted write leaves nothing behind`() {
        val dir = Files.createTempDirectory("empf")
        val path = dir.resolve("cards.empf")
        try {
            assertFailsWith<InterruptedIOException> {
                project().writeTo(path) { if (it > 0.2) Thread.currentThread().interrupt() }
            }
        } finally {
            Thread.interrupted()
        }
        assertFalse(Files.exists(path))
        assertEquals(emptyList(), dir.listDirectoryEntries())
    }

    @Test
    fun `uses the given thumbnail`() {
        val thumbnail = TestImages.small(width = 10, height = 12)
        val project = eufyMakeProject("thumb") {
            this.thumbnail = thumbnail
            image(white) { size(10.mm, 10.mm) }
        }
        assertContentEquals(thumbnail.bytesForTest(), EmpfFile.read(written(project)).entry("Asset/images/thumbnail.png"))
    }
}
