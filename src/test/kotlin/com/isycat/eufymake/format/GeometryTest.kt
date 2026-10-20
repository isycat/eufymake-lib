package com.isycat.eufymake.format

import com.isycat.eufymake.Bounds
import com.isycat.eufymake.Length
import com.isycat.eufymake.Rotation
import com.isycat.eufymake.mm
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GeometryTest {
    private val bounds = Bounds(10.mm, 20.mm, 297.mm, 210.mm)

    @Test
    fun `measures 50 canvas units to the inch`() {
        assertEquals(50.0, 25.4.mm.units, 1e-9)
        assertEquals(656, Length.millimetres(333.0).units.let(Math::round).toInt())
        assertEquals(823, Length.millimetres(418.0).units.let(Math::round).toInt())
    }

    @Test
    fun `an upright image hangs from its top-left corner`() {
        val placement = FabricPlacement.of(bounds, Rotation.NONE, Origin.TOP_LEFT)
        assertEquals(10.mm.units, placement.left, 1e-9)
        assertEquals(20.mm.units, placement.top, 1e-9)
        assertEquals(297.mm.units, placement.width, 1e-9)
    }

    @Test
    fun `a clockwise image's top-left corner ends up at the footprint's top right`() {
        // How eufyMake stored an image turned 90 degrees: originX left, angle 90, left at the footprint's right edge.
        val placement = FabricPlacement.of(bounds, Rotation.CLOCKWISE, Origin.TOP_LEFT)
        assertEquals((10 + 297).mm.units, placement.left, 1e-9)
        assertEquals(20.mm.units, placement.top, 1e-9)
        assertEquals(210.mm.units, placement.width, 1e-9, "upright, the image is as wide as its footprint is tall")
        assertEquals(297.mm.units, placement.height, 1e-9)
    }

    @Test
    fun `an anticlockwise image's top-left corner ends up at the footprint's bottom left`() {
        val placement = FabricPlacement.of(bounds, Rotation.ANTICLOCKWISE, Origin.TOP_LEFT)
        assertEquals(10.mm.units, placement.left, 1e-9)
        assertEquals((20 + 210).mm.units, placement.top, 1e-9)
        assertEquals(210.mm.units, placement.width, 1e-9)
        assertEquals(297.mm.units, placement.height, 1e-9)
    }

    @Test
    fun `every rotation and origin lands back on the same footprint`() {
        for (rotation in Rotation.entries) {
            for (origin in Origin.entries) {
                val back = FabricPlacement.of(bounds, rotation, origin).bounds()
                assertClose(bounds, back, "$rotation about $origin")
            }
        }
    }

    private fun assertClose(expected: Bounds, actual: Bounds, what: String) {
        val pairs =
            listOf(
                expected.x to actual.x,
                expected.y to actual.y,
                expected.width to actual.width,
                expected.height to actual.height,
            )
        assertTrue(pairs.all { (e, a) -> abs(e.millimetres - a.millimetres) < 1e-9 }, "$what: $actual, not $expected")
    }
}
