package com.isycat.eufymake.format

import com.isycat.eufymake.Ink

/**
 * How an [Ink] is stored on a canvas object: `subPrintModel` picks the mode (eufyMake's PrintModelSub, in its menu's
 * order), and colorLayerNum, whiteLayerNum and varnishLayerNum count the passes of each ink the mode uses. A mode
 * leaves the counts it doesn't use out.
 */
internal data class InkFields(val mode: Int, val color: Int? = null, val white: Int? = null, val varnish: Int? = null)

// The numbers are eufyMake's PrintModelSub ids; these two functions are the one place they're listed.
@Suppress("MagicNumber")
internal fun Ink.fields(): InkFields = when (this) {
    is Ink.WhiteCmyk -> InkFields(0, white = whitePasses, color = colorPasses)
    is Ink.Cmyk -> InkFields(1, color = passes)
    is Ink.Gloss -> InkFields(2, varnish = passes)
    is Ink.White -> InkFields(3, white = passes)
    is Ink.CmykWhite -> InkFields(4, color = colorPasses, white = whitePasses)
    is Ink.CmykWhiteCmyk -> InkFields(5, color = colorPasses, white = whitePasses)
    is Ink.CmykGloss -> InkFields(6, color = colorPasses, varnish = glossPasses)
    is Ink.WhiteCmykGloss -> InkFields(7, white = whitePasses, color = colorPasses, varnish = glossPasses)
}

/** The [Ink] these fields describe, or null for modes this library doesn't model (custom, sticker). */
@Suppress("MagicNumber")
internal fun InkFields.toInk(): Ink? {
    // eufyMake writes -1 for a count a mode doesn't use; any count below one reads as a single pass.
    val c = (color ?: 1).coerceAtLeast(1)
    val w = (white ?: 1).coerceAtLeast(1)
    val v = (varnish ?: 1).coerceAtLeast(1)
    return when (mode) {
        0 -> Ink.WhiteCmyk(whitePasses = w, colorPasses = c)
        1 -> Ink.Cmyk(c)
        2 -> Ink.Gloss(v)
        3 -> Ink.White(w)
        4 -> Ink.CmykWhite(colorPasses = c, whitePasses = w)
        5 -> Ink.CmykWhiteCmyk(colorPasses = c, whitePasses = w)
        6 -> Ink.CmykGloss(colorPasses = c, glossPasses = v)
        7 -> Ink.WhiteCmykGloss(whitePasses = w, colorPasses = c, glossPasses = v)
        else -> null
    }
}
