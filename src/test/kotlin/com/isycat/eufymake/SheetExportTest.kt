package com.isycat.eufymake

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assumptions.assumeTrue
import java.awt.image.BufferedImage
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Writes a project the way cardSTUDIO's eufyMake export does: one whole-page PNG per layer (white, colour, depth), the
 * page turned landscape (anticlockwise) in the bed's bottom-right corner, depth as a 0.3 mm gloss texture, on plastic at high quality,
 * printed in sequence. It checks that sheet-sized images go through, and makes a file to open in eufyMake.
 *
 * It needs card images, so it only runs when asked:
 * `./gradlew test --tests '*SheetExportTest' -Pempf.sheetSpec=<spec.json> -Pempf.sheetOut=<project.empf>`. The spec
 * lists the cards as `{"objects": [{"file", "xMm", "yMm", "widthMm", "heightMm", "ink": "white" | "cmyk" |
 * "texture"}]}`, with files relative to the spec and positions on an A4 page.
 */
class SheetExportTest {
    private val spec = System.getProperty("empf.sheetSpec")?.takeIf { it.isNotBlank() }?.let(Path::of)
    private val out = System.getProperty("empf.sheetOut")?.takeIf { it.isNotBlank() }?.let(Path::of)

    // cardSTUDIO's resolution and default page.
    private val resolution = Resolution(pixels = 4000, per = 89.9.mm)
    private val pageWidth = 210.mm
    private val pageHeight = 297.mm

    @Test
    fun `writes whole-page layers like cardSTUDIO's export`() {
        assumeTrue(spec != null && out != null, "no -Pempf.sheetSpec and -Pempf.sheetOut to build from")
        val cards = Json.parseToJsonElement(Files.readString(spec!!)).jsonObject["objects"]!!.jsonArray.map { it.jsonObject }
        val byInk = cards.groupBy { it["ink"]!!.jsonPrimitive.content }
        fun sheet(ink: String, name: String) = byInk[ink]?.let { PngImage.encode(compose(it), name) }

        val white = sheet("white", "White")
        val color = sheet("cmyk", "Color")
        val depth = sheet("texture", "Depth")
        val project =
            eufyMakeProject("cardSTUDIO sheet export test") {
                this.resolution = this@SheetExportTest.resolution
                fun LayerBuilder.page() {
                    rotation = Rotation.ANTICLOCKWISE
                    from(Corner.BOTTOM_RIGHT, 0.mm, 0.mm)
                }
                white?.let {
                    image(it) {
                        page()
                        ink = Ink.White()
                    }
                }
                color?.let { image(it) { page() } }
                depth?.let {
                    texture(it) {
                        page()
                        thickness = 0.3.mm
                    }
                }
            }
        project.writeTo(out!!)

        val written = EmpfFile.read(out)
        assertEquals(emptyList(), written.problems())
        val page = written.layers.first().bounds
        println("Wrote $out: ${Files.size(out) / 1_000_000} MB, page at ${page.x} ${page.y}, ${page.width} x ${page.height}")
    }

    private fun compose(cards: List<kotlinx.serialization.json.JsonObject>): BufferedImage {
        val perMm = resolution.pixelsPerMillimetre
        val sheet =
            BufferedImage(
                (pageWidth.millimetres * perMm).roundToInt(),
                (pageHeight.millimetres * perMm).roundToInt(),
                BufferedImage.TYPE_INT_ARGB,
            )
        val g = sheet.createGraphics()
        try {
            for (card in cards) {
                fun mm(key: String) = card[key]!!.jsonPrimitive.double * perMm
                val image = ImageIO.read(spec!!.resolveSibling(card["file"]!!.jsonPrimitive.content).toFile())
                g.drawImage(
                    image,
                    mm("xMm").roundToInt(),
                    mm("yMm").roundToInt(),
                    mm("widthMm").roundToInt(),
                    mm("heightMm").roundToInt(),
                    null,
                )
            }
        } finally {
            g.dispose()
        }
        return sheet
    }
}
