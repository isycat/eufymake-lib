package com.isycat.eufymake

import com.isycat.eufymake.format.units
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class LengthTest {
    @Test
    fun `converts between millimetres and inches`() {
        assertEquals(25.4, 1.inches.millimetres, 1e-12)
        assertEquals(2.0, 50.8.mm.inches, 1e-12)
        assertEquals(63.mm, 60.mm + 3.mm)
        assertEquals(2.0, 10.mm / 5.mm, 1e-12)
        assertEquals(-(5.mm), 5.mm - 10.mm)
    }

    @Test
    fun `cardSTUDIO's resolution prints a 4000 px card 89,9 mm tall`() {
        val cards = Resolution(pixels = 4000, per = 89.9.mm)
        assertEquals(89.9, cards.lengthOf(4000).millimetres, 1e-9)
        // The scale eufyMake stores for it: canvas units per pixel.
        assertEquals(0.0442421, cards.lengthOf(1).units, 1e-7)
        assertEquals(300.0, Resolution.dpi(300.0).dpi, 1e-9)
    }

    @Test
    fun `refuses lengths eufyMake's JSON can't hold`() {
        assertFailsWith<IllegalArgumentException> { Double.NaN.mm }
        assertFailsWith<IllegalArgumentException> { Double.POSITIVE_INFINITY.mm }
        assertFailsWith<IllegalArgumentException> { Resolution(pixels = 0, per = 1.mm) }
    }
}
