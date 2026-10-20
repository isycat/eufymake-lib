package com.isycat.eufymake

/**
 * Project-wide print settings, saved with the project as eufyMake's own print panel saves them. eufyMake still lets
 * you change them before printing.
 */
public data class PrintSettings(
    /** What's being printed on. */
    public val material: Material = Material.PLASTIC,
    /** Print quality. */
    public val quality: PrintQuality = PrintQuality.HIGH,
    /** How the layers are printed. */
    public val order: PrintOrder = PrintOrder.SEQUENTIAL,
)

/** eufyMake's materials, with the ids its "Material" menu saves. */
public enum class Material(internal val id: Int) {
    /** "Unknown". */
    UNKNOWN(0),

    /** "Wood". */
    WOOD(1),

    /** "Acrylic". */
    ACRYLIC(2),

    /** "Metal". */
    METAL(3),

    /** "Drawing Board". */
    DRAWING_BOARD(4),

    /** "Plastic". */
    PLASTIC(5),

    /** "Ceramics". */
    CERAMICS(6),

    /** "Glass", which eufyMake only offers for the rotary attachment, not the flat bed. */
    GLASS(7),

    /** "Cotton canvas". */
    COTTON_CANVAS(8),

    /** "Polyester canvas". */
    POLYESTER_CANVAS(9),

    /** "Linen canvas". */
    LINEN_CANVAS(10),

    /** "Artificial leather". */
    ARTIFICIAL_LEATHER(11),

    /** "Genuine leather". */
    GENUINE_LEATHER(12),

    /** "Cardboard". */
    CARDBOARD(13),
    ;

    internal companion object {
        fun ofId(id: Int): Material? = entries.firstOrNull { it.id == id }
    }
}

/** eufyMake's print qualities, with the ids its "Print quality" menu saves. */
public enum class PrintQuality(internal val id: Int) {
    /** "Draft". */
    DRAFT(0),

    /** "Standard". */
    STANDARD(1),

    /** "High Quality". */
    HIGH(2),
    ;

    internal companion object {
        fun ofId(id: Int): PrintQuality? = entries.firstOrNull { it.id == id }
    }
}

/** How eufyMake works through the layers when it prints. */
public enum class PrintOrder(internal val wireName: String) {
    /** eufyMake's "Default print". */
    COMPOSITE("composite"),

    /** eufyMake's "Sequential print", which prints the layers in turn. */
    SEQUENTIAL("sequential"),
    ;

    internal companion object {
        fun ofWireName(name: String): PrintOrder? = entries.firstOrNull { it.wireName == name }
    }
}
