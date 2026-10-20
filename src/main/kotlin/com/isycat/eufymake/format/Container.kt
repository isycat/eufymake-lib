package com.isycat.eufymake.format

import com.isycat.eufymake.EmpfFormatException
import com.isycat.eufymake.EmpfHeader
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.util.Base64
import java.util.Random
import javax.crypto.Cipher
import javax.crypto.CipherOutputStream
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * The .empf container: a small plain header, then the project zip encrypted with AES-256-GCM.
 *
 * Header: the magic "eufyMake", a big-endian u32 giving the whole header's length, then fields as (u8 tag, big-endian
 * u16 length, value), in the order eufyMake's FileEncryptionManager writes them. Body: a 12-byte nonce, then the
 * ciphertext with its 16-byte GCM tag appended and no associated data.
 */
internal object Container {
    val MAGIC: ByteArray = "eufyMake".toByteArray(Charsets.US_ASCII)
    const val NONCE_LENGTH = 12
    const val TAG_BITS = 128
    const val MIME_ZIP = "application/zip"

    // Locally saved projects use key version 1 and this key, built into eufyMake Studio's web bundle (decryptionKeys in
    // main.editor.js) as base64 of base64. The key is those 32 ASCII characters as bytes, not hex decoded.
    const val OFFLINE_KEY_VERSION = 1
    const val OFFLINE_USER_ID = "offline"
    private val OFFLINE_KEY: ByteArray =
        Base64.getDecoder().decode(Base64.getDecoder().decode("WVdJeU5HSmhOell3WVRnNU5tTmtPRGxsWWpsbE1UVmhPV05oWldNM1ptRT0="))

    private const val TAG_HEADER_VERSION = 1
    private const val TAG_KEY_VERSION = 3
    private const val TAG_USER_ID = 4
    private const val TAG_FILE_NAME = 5
    private const val TAG_MIME_TYPE = 6
    private const val USER_ID_LENGTH = 40
    private const val PREFIX_LENGTH = 12 // magic + length
    private const val FIELD_PREFIX_LENGTH = 3 // tag + length

    /** The header eufyMake writes for a locally saved project. */
    fun header(mimeType: String = MIME_ZIP, fileName: String = "file"): ByteArray {
        val fields = ByteArrayOutputStream()
        DataOutputStream(fields).use { out ->
            out.field(TAG_HEADER_VERSION, byteArrayOf(1))
            out.field(TAG_KEY_VERSION, byteArrayOf(OFFLINE_KEY_VERSION.toByte()))
            out.field(TAG_USER_ID, OFFLINE_USER_ID.toByteArray(Charsets.UTF_8).copyOf(USER_ID_LENGTH))
            out.field(TAG_MIME_TYPE, mimeType.toByteArray(Charsets.UTF_8))
            out.field(TAG_FILE_NAME, fileName.toByteArray(Charsets.UTF_8))
        }
        val body = fields.toByteArray()
        return ByteBuffer
            .allocate(PREFIX_LENGTH + body.size)
            .put(MAGIC)
            .putInt(PREFIX_LENGTH + body.size)
            .put(body)
            .array()
    }

    private fun DataOutputStream.field(tag: Int, value: ByteArray) {
        writeByte(tag)
        writeShort(value.size)
        write(value)
    }

    /** Reads the header at the start of [data], the way eufyMake's decryptFile does. */
    fun parseHeader(data: ByteArray): EmpfHeader {
        ensure(data.size >= PREFIX_LENGTH && data.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) {
            "Not a eufyMake project: the file doesn't start with \"eufyMake\""
        }
        val buffer = ByteBuffer.wrap(data)
        val length = buffer.getInt(MAGIC.size)
        ensure(length in PREFIX_LENGTH..data.size) { "The project's header is damaged" }
        val fields = mutableMapOf<Int, ByteArray>()
        var offset = PREFIX_LENGTH
        while (offset + FIELD_PREFIX_LENGTH <= length) {
            val tag = java.lang.Byte.toUnsignedInt(data[offset])
            val size = java.lang.Short.toUnsignedInt(buffer.getShort(offset + 1))
            val start = offset + FIELD_PREFIX_LENGTH
            ensure(start + size <= length) { "The project's header is damaged" }
            fields[tag] = data.copyOfRange(start, start + size)
            offset = start + size
        }
        fun text(tag: Int) = fields[tag]?.toString(Charsets.UTF_8)?.trimEnd('\u0000') ?: ""
        return EmpfHeader(
            length = length,
            headerVersion = fields[TAG_HEADER_VERSION]?.firstOrNull()?.toInt() ?: 0,
            keyVersion = keyVersion(fields[TAG_KEY_VERSION]),
            userId = text(TAG_USER_ID),
            mimeType = text(TAG_MIME_TYPE),
            fileName = text(TAG_FILE_NAME),
        )
    }

    // eufyMake reads the key version as text when it starts with an ASCII digit, and as the byte itself otherwise.
    private fun keyVersion(raw: ByteArray?): Int {
        if (raw == null || raw.isEmpty()) return 0
        val first = java.lang.Byte.toUnsignedInt(raw[0])
        return if (first in '0'.code..'9'.code) raw.toString(Charsets.US_ASCII).trim().toIntOrNull() ?: 0 else first
    }

    /** Writes the header and nonce to [out] and returns a stream that encrypts into it; closing it writes the GCM tag. */
    fun encryptingStream(out: OutputStream, random: Random): OutputStream {
        val nonce = ByteArray(NONCE_LENGTH).also(random::nextBytes)
        out.write(header())
        out.write(nonce)
        return CipherOutputStream(out, cipher(Cipher.ENCRYPT_MODE, nonce))
    }

    /** Decrypts a whole .empf file and returns the project zip. */
    fun decrypt(data: ByteArray): Pair<EmpfHeader, ByteArray> {
        val header = parseHeader(data)
        ensure(header.keyVersion == OFFLINE_KEY_VERSION) {
            "This project is encrypted with key version ${header.keyVersion}, an account key. Only projects saved " +
                "locally (key version $OFFLINE_KEY_VERSION) can be read; save it to this computer in eufyMake first."
        }
        val body = header.length
        ensure(data.size >= body + NONCE_LENGTH + TAG_BITS / Byte.SIZE_BITS) { "The project file is cut short" }
        val nonce = data.copyOfRange(body, body + NONCE_LENGTH)
        val plain =
            try {
                cipher(Cipher.DECRYPT_MODE, nonce).doFinal(data, body + NONCE_LENGTH, data.size - body - NONCE_LENGTH)
            } catch (e: GeneralSecurityException) {
                throw EmpfFormatException("The project file is damaged: it doesn't decrypt with eufyMake's key", e)
            }
        return header to plain
    }

    private fun cipher(mode: Int, nonce: ByteArray): Cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(mode, SecretKeySpec(OFFLINE_KEY, "AES"), GCMParameterSpec(TAG_BITS, nonce))
    }

    private inline fun ensure(condition: Boolean, message: () -> String) {
        if (!condition) throw EmpfFormatException(message())
    }
}
