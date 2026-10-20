package com.isycat.eufymake.format

import java.util.Base64
import java.util.Random
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * eufyMake looks a layer's render up by `_cacheHash`, so a wrong hash means a layer it can't match to its image. The
 * expected values come from the Python port that was checked against hashes in a project eufyMake saved
 * (2026-10-20).
 */
class QuickImageHashTest {
    private val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    private fun body(length: Int) = String(CharArray(length) { alphabet[(it * 31 + it / 7) % 64] })

    @Test
    fun `matches the Python port`() {
        val expected =
            mapOf(
                0 to "a54c0c4a42a238ec",
                150 to "74fe76d1e9d46273",
                200 to "9a67b0c1ad8f3263",
                201 to "639cab1fb0b44f41",
                1000 to "37fb6cf35b7fad95",
                4096 to "e1f1400f057580b1",
                65537 to "3c901517d09c69f9",
                700001 to "4eb54483644c35a5",
            )
        for ((length, hash) in expected) {
            assertEquals(hash, quickImageHash("data:image/png;base64," + body(length)), "body of $length characters")
        }
    }

    @Test
    fun `handles text without a comma`() {
        assertEquals("7a897dbfd8a83921", quickImageHash(""))
        assertEquals("c5ef36f283feb854", quickImageHash("abc"))
        assertEquals("0f1efff13b134f93", quickImageHash("no comma here at all"))
    }

    @Test
    fun `hashing a data URL from its bytes matches hashing the whole string`() {
        val random = Random(42)
        for (size in listOf(0, 1, 2, 3, 4, 149, 150, 151, 152, 299, 300, 301, 1000, 4097, 100_000, 400_001)) {
            val png = ByteArray(size).also(random::nextBytes)
            val url = PngDataUrl(png)
            val whole = PngDataUrl.PREFIX + Base64.getEncoder().encodeToString(png)
            assertEquals(whole.length, url.length, "length for $size bytes")
            assertEquals(whole, url.toString(), "text for $size bytes")
            assertEquals(quickImageHash(whole), url.cacheHash, "hash for $size bytes")
        }
    }
}
