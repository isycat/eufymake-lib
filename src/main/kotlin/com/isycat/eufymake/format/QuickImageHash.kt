package com.isycat.eufymake.format

/**
 * eufyMake Studio's quickImageHash, which it stores as an image's `_cacheHash` to find its cached render.
 *
 * It hashes a sample of the data URL, not all of it: the part before the comma, the body's length, the body's first 200
 * characters, 100 characters around each eighth of the way through, and the last 200. Two djb2-style hashes (seeds 5381
 * and 52711) run over the samples joined with ':', in JavaScript's 32-bit integer arithmetic, which Kotlin's Int
 * overflow matches exactly.
 *
 * [bodyLength] and [body] describe the text after the first comma, so a data URL too large to hold as a String can be
 * hashed straight from its bytes.
 */
internal fun quickImageHash(head: String, bodyLength: Int, body: (start: Int, end: Int) -> String): String {
    val parts = mutableListOf(head, bodyLength.toString(), body(0, minOf(EDGE, bodyLength)))
    for (eighth in 1..7) {
        val at = (bodyLength.toLong() * eighth / 8).toInt()
        parts += body(maxOf(0, at - WINDOW / 2), minOf(bodyLength, at + WINDOW / 2))
    }
    if (bodyLength > EDGE) parts += body(bodyLength - EDGE, bodyLength)
    var first = FIRST_SEED
    var second = SECOND_SEED
    for (c in parts.joinToString(":")) {
        first = (first shl DJB2_SHIFT) + first + c.code
        second = (second shl DJB2_SHIFT) + second + c.code
    }
    return hex(first) + hex(second)
}

/** [quickImageHash] of a whole string. */
internal fun quickImageHash(text: String): String {
    val comma = text.indexOf(',')
    val head = if (comma == -1) "" else text.substring(0, comma)
    val body = if (comma == -1) text else text.substring(comma + 1)
    return quickImageHash(head, body.length) { start, end -> body.substring(start, end) }
}

private const val EDGE = 200
private const val WINDOW = 100
private const val FIRST_SEED = 5381
private const val SECOND_SEED = 52711
private const val DJB2_SHIFT = 5 // hash * 33 + c, as (hash << 5) + hash + c
private const val HEX_DIGITS = 8

private fun hex(value: Int): String = Integer.toHexString(value).padStart(HEX_DIGITS, '0')
