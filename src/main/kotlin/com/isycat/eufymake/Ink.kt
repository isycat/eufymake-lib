package com.isycat.eufymake

/**
 * Which inks print a layer, in printing order, and how many passes of each.
 *
 * These are the modes in eufyMake's per-layer "Ink mode" menu, named as it names them: [CmykWhite] prints colour, then
 * white over it. More passes lay down more of that ink. Pass counts start at 1.
 */
public sealed interface Ink {
    /** Colour only. */
    public data class Cmyk(
        /** Passes of colour. */
        public val passes: Int = 1,
    ) : Ink {
        init {
            requirePasses(passes)
        }
    }

    /** White only, e.g. a card's white underbase as its own layer. */
    public data class White(
        /** Passes of white. */
        public val passes: Int = 1,
    ) : Ink {
        init {
            requirePasses(passes)
        }
    }

    /** Gloss varnish only. */
    public data class Gloss(
        /** Passes of varnish. */
        public val passes: Int = 1,
    ) : Ink {
        init {
            requirePasses(passes)
        }
    }

    /** White, then colour over it. */
    public data class WhiteCmyk(
        /** Passes of white. */
        public val whitePasses: Int = 1,
        /** Passes of colour. */
        public val colorPasses: Int = 1,
    ) : Ink {
        init {
            requirePasses(whitePasses, colorPasses)
        }
    }

    /** Colour, then white over it. */
    public data class CmykWhite(
        /** Passes of colour. */
        public val colorPasses: Int = 1,
        /** Passes of white. */
        public val whitePasses: Int = 1,
    ) : Ink {
        init {
            requirePasses(colorPasses, whitePasses)
        }
    }

    /** Colour, white, then colour again. Both colour layers use [colorPasses]. */
    public data class CmykWhiteCmyk(
        /** Passes of each colour layer. */
        public val colorPasses: Int = 1,
        /** Passes of white. */
        public val whitePasses: Int = 1,
    ) : Ink {
        init {
            requirePasses(colorPasses, whitePasses)
        }
    }

    /** Colour, then gloss varnish over it. */
    public data class CmykGloss(
        /** Passes of colour. */
        public val colorPasses: Int = 1,
        /** Passes of varnish. */
        public val glossPasses: Int = 1,
    ) : Ink {
        init {
            requirePasses(colorPasses, glossPasses)
        }
    }

    /** White, colour, then gloss varnish. */
    public data class WhiteCmykGloss(
        /** Passes of white. */
        public val whitePasses: Int = 1,
        /** Passes of colour. */
        public val colorPasses: Int = 1,
        /** Passes of varnish. */
        public val glossPasses: Int = 1,
    ) : Ink {
        init {
            requirePasses(whitePasses, colorPasses, glossPasses)
        }
    }
}

private fun requirePasses(vararg passes: Int) {
    require(passes.all { it >= 1 }) { "Every ink needs at least one pass, not ${passes.joinToString()}" }
}
