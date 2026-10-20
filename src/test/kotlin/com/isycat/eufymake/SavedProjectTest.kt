package com.isycat.eufymake

import com.isycat.eufymake.format.Container
import com.isycat.eufymake.format.quickImageHash
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import org.junit.jupiter.api.Assumptions.assumeTrue
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Checks the library against a project eufyMake itself saved. Real projects run to 100 MB, so none is checked in:
 * run `./gradlew test -Pempf.example=<path to a .empf saved locally by eufyMake>`. Without it these tests are skipped.
 */
class SavedProjectTest {
    private val example: Path? = System.getProperty("empf.example")?.takeIf { it.isNotBlank() }?.let(Path::of)

    private fun read(): EmpfFile {
        val path = example
        assumeTrue(path != null && Files.exists(path), "no -Pempf.example project to check against")
        return EmpfFile.read(path!!)
    }

    @Test
    fun `its header is the one this library writes`() {
        val file = read()
        assertContentEquals(Container.header(), Files.newInputStream(example!!).use { it.readNBytes(file.header.length) })
    }

    @Test
    fun `it reads without problems, apart from layers switched off`() {
        val problems = read().problems().filterNot { "skip print" in it }
        assertEquals(emptyList(), problems)
    }

    @Test
    fun `its PNG layers read back`() {
        val layers = read().layers
        assertTrue(layers.all { it.bounds.width > Length.ZERO && it.bounds.height > Length.ZERO })
    }

    /**
     * eufyMake keeps the hash of an image as it was imported, so only PNGs that haven't been cropped or edited since
     * still match it. Which those are can only be guessed from the file, so this asks for at least one match; in the
     * 8-card project eufyMake saved on 2026-10-19, every image matched.
     */
    @Test
    fun `its untouched imports carry the hash this library computes`() {
        val objects = read().canvas!!["objects"]!!.jsonArray.map { it as JsonObject }
        val untouched =
            objects.filter {
                text(it, "src")?.startsWith("data:image/png;base64,") == true &&
                    text(it, "cropKey") == null &&
                    (it["imageOriginSize"] == null)
            }
        assumeTrue(untouched.isNotEmpty(), "no untouched PNG imports in this project")
        val matching = untouched.count { quickImageHash(text(it, "src")!!) == text(it, "_cacheHash") }
        assertTrue(matching > 0, "none of ${untouched.size} imported PNGs carry the hash this library computes")
    }

    private fun text(obj: JsonObject, key: String): String? = (obj[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
}
