package com.isycat.eufymake

/**
 * The printer bed a project is laid out on. Every position is measured from the top-left corner of its print area,
 * with y running down the bed, as eufyMake's canvas measures it.
 *
 * Only the E1's flat bed is known so far; other beds need their eufyMake product ids, which haven't been looked up.
 */
public class Bed internal constructor(
    /** The bed's name, for messages. */
    public val name: String,
    /** The print area's width. */
    public val width: Length,
    /** The print area's height. */
    public val height: Length,
    internal val product: Product,
) {
    override fun toString(): String = "$name (${width.millimetres} x ${height.millimetres} mm)"

    /**
     * How eufyMake knows the bed: its product category ids, and the artwork it draws under the bed and around it
     * (from eufyMake's own servers).
     */
    internal data class Product(val category: Int, val subCategory: Int, val baseMapUrl: String, val canvasMapUrl: String)

    /** The beds this library can write projects for. */
    public companion object {
        /** The eufyMake E1's flat bed ("board"): a 333 x 418 mm print area. */
        public val E1: Bed =
            Bed(
                name = "eufyMake E1 flat bed",
                width = 333.mm,
                height = 418.mm,
                product =
                Product(
                    category = 101,
                    subCategory = 101,
                    baseMapUrl = "https://public-makeitreal-cms-prod-eu.s3.eu-central-1.amazonaws.com/max_board_bottom_c92bef0890.svg",
                    canvasMapUrl = "https://public-makeitreal-cms-prod-eu.s3.eu-central-1.amazonaws.com/max_board_c99e854f11.svg",
                ),
            )
    }
}
