package com.isycat.eufymake

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ProjectBuilderTest {
    private val card = TestImages.small(width = 400, height = 560, name = "lucario")

    @Test
    fun `layers stack in the order they're added`() {
        val project =
            eufyMakeProject("order") {
                resolution = Resolution(pixels = 400, per = 63.mm)
                image(card, name = "white") { ink = Ink.White() }
                image(card, name = "color")
                texture(card, name = "depth")
            }
        assertEquals(listOf("white", "color", "depth"), project.layers.map { it.name })
        assertEquals(Ink.White(), (project.layers[0] as ImageLayer).ink)
        assertEquals(Ink.Cmyk(), (project.layers[1] as ImageLayer).ink)
    }

    @Test
    fun `layers are named after their image unless given a name`() {
        val project = eufyMakeProject("names") { image(card) { size(63.mm, 88.mm) } }
        assertEquals("lucario", project.layers.single().name)
    }

    @Test
    fun `sizes come from size, one side, or the resolution`() {
        val project =
            eufyMakeProject("sizes") {
                resolution = Resolution(pixels = 4000, per = 89.9.mm)
                image(card) { size(10.mm, 20.mm) }
                image(card) { width(40.mm) }
                image(card) { height(56.mm) }
                image(card)
                image(card) { resolution = Resolution.dpi(25.4) }
            }
        val sizes = project.layers.map { it.bounds.width.millimetres to it.bounds.height.millimetres }
        assertClose(10.0 to 20.0, sizes[0])
        assertClose(40.0 to 56.0, sizes[1])
        assertClose(40.0 to 56.0, sizes[2])
        assertClose(400 * 89.9 / 4000 to 560 * 89.9 / 4000, sizes[3])
        assertClose(400.0 to 560.0, sizes[4])
    }

    @Test
    fun `a layer with no size and no resolution is refused`() {
        assertFailsWith<IllegalArgumentException> { eufyMakeProject("no size") { image(card) } }
    }

    @Test
    fun `a sideways layer's footprint swaps width and height`() {
        val project =
            eufyMakeProject("landscape") {
                resolution = Resolution(pixels = 400, per = 40.mm)
                image(card) { rotation = Rotation.CLOCKWISE }
            }
        assertClose(56.0 to 40.0, project.layers.single().bounds.let { it.width.millimetres to it.height.millimetres })
    }

    @Test
    fun `positions can be measured from any corner`() {
        val project =
            eufyMakeProject("corners") {
                image(card) {
                    size(100.mm, 50.mm)
                    from(Corner.BOTTOM_RIGHT, 0.mm, 0.mm)
                }
                image(card) {
                    size(100.mm, 50.mm)
                    from(Corner.TOP_RIGHT, 5.mm, 7.mm)
                }
                image(card) {
                    size(100.mm, 50.mm)
                    from(Corner.BOTTOM_LEFT, 5.mm, 7.mm)
                }
            }
        val (bottomRight, topRight, bottomLeft) = project.layers.map { it.bounds }
        assertClose(233.0 to 368.0, bottomRight.x.millimetres to bottomRight.y.millimetres)
        assertEquals(Bed.E1.width, bottomRight.right)
        assertEquals(Bed.E1.height, bottomRight.bottom)
        assertClose(228.0 to 7.0, topRight.x.millimetres to topRight.y.millimetres)
        assertClose(5.0 to 361.0, bottomLeft.x.millimetres to bottomLeft.y.millimetres)
        assertTrue(project.layersOutsideBed.isEmpty())
    }

    @Test
    fun `offset moves everything inside it`() {
        val project =
            eufyMakeProject("offset") {
                offset(100.mm, 50.mm) {
                    image(card) {
                        size(10.mm, 10.mm)
                        at(1.mm, 2.mm)
                    }
                    offset(1.mm, 1.mm) { image(card) { size(10.mm, 10.mm) } }
                }
                image(card) { size(10.mm, 10.mm) }
            }
        val positions = project.layers.map { it.bounds.x.millimetres to it.bounds.y.millimetres }
        assertEquals(listOf(101.0 to 52.0, 101.0 to 51.0, 0.0 to 0.0), positions)
    }

    @Test
    fun `layers off the bed are reported`() {
        val project = eufyMakeProject("off") { image(card) { size(400.mm, 10.mm) } }
        assertEquals(project.layers, project.layersOutsideBed)
    }

    @Test
    fun `textures stay within eufyMake's thickness limits`() {
        assertFailsWith<IllegalArgumentException> {
            eufyMakeProject("thin") {
                texture(card) {
                    size(10.mm, 10.mm)
                    thickness = 0.1.mm
                }
            }
        }
        val project =
            eufyMakeProject("ok") {
                texture(card) {
                    size(10.mm, 10.mm)
                    thickness = 0.3.mm
                    ink = TextureInk.COLOR
                }
            }
        val texture = project.layers.single() as TextureLayer
        assertEquals(0.3.mm, texture.thickness)
        assertEquals(TextureInk.COLOR, texture.ink)
    }

    private fun assertClose(expected: Pair<Double, Double>, actual: Pair<Double, Double>) {
        assertTrue(
            abs(expected.first - actual.first) < 1e-9 && abs(expected.second - actual.second) < 1e-9,
            "expected $expected, got $actual",
        )
    }
}
