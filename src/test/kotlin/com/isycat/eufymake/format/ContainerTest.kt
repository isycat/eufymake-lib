package com.isycat.eufymake.format

import com.isycat.eufymake.EmpfFormatException
import java.io.ByteArrayOutputStream
import java.util.HexFormat
import java.util.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ContainerTest {
    /** The first 88 bytes of a project eufyMake Studio 1.21.09 saved locally (2026-10-19). */
    private val savedHeader =
        HexFormat.of().parseHex(
            "657566794d616b650000005801000101030001010400286f66666c696e65000000000000000000000000000000000000000000000000" +
                "00000000000000000006000f6170706c69636174696f6e2f7a697005000466696c65",
        )

    @Test
    fun `writes the header eufyMake writes`() {
        assertContentEquals(savedHeader, Container.header())
    }

    @Test
    fun `reads eufyMake's header`() {
        val header = Container.parseHeader(savedHeader)
        assertEquals(88, header.length)
        assertEquals(1, header.headerVersion)
        assertEquals(1, header.keyVersion)
        assertEquals("offline", header.userId)
        assertEquals("application/zip", header.mimeType)
        assertEquals("file", header.fileName)
    }

    @Test
    fun `encrypts so that it decrypts again`() {
        val plain = "a zip, in real life".toByteArray()
        val out = ByteArrayOutputStream()
        Container.encryptingStream(out, Random(7)).use { it.write(plain) }
        val file = out.toByteArray()
        // Header, 12-byte nonce, ciphertext the length of the plain text, then the 16-byte GCM tag.
        assertEquals(88 + 12 + plain.size + 16, file.size)
        val (header, decrypted) = Container.decrypt(file)
        assertEquals("offline", header.userId)
        assertContentEquals(plain, decrypted)
    }

    @Test
    fun `reads a key version written as text`() {
        val text = savedHeader.copyOf()
        text[12 + 4 + 3] = '1'.code.toByte() // the key version field's value
        assertEquals(1, Container.parseHeader(text).keyVersion)
    }

    @Test
    fun `refuses files that aren't eufyMake projects`() {
        assertFailsWith<EmpfFormatException> { Container.parseHeader("PK\u0003\u0004 a plain zip".toByteArray()) }
    }

    @Test
    fun `refuses projects encrypted with an account key`() {
        val account = savedHeader.copyOf()
        account[12 + 4 + 3] = 2
        val error = assertFailsWith<EmpfFormatException> { Container.decrypt(account + ByteArray(40)) }
        assertEquals(true, error.message?.contains("account key"))
    }

    @Test
    fun `refuses a damaged file`() {
        val out = ByteArrayOutputStream()
        Container.encryptingStream(out, Random(7)).use { it.write(ByteArray(100)) }
        val file = out.toByteArray()
        file[file.size - 20] = (file[file.size - 20].toInt() xor 1).toByte()
        assertFailsWith<EmpfFormatException> { Container.decrypt(file) }
    }
}
