package com.isycat.eufymake

/**
 * A rectangle on the bed: its top-left corner, measured from the print area's top-left corner with y running down,
 * and its size.
 */
public data class Bounds(
    /** Distance from the print area's left edge. */
    public val x: Length,
    /** Distance from the print area's top edge. */
    public val y: Length,
    /** Width. */
    public val width: Length,
    /** Height. */
    public val height: Length,
) {
    init {
        require(width > Length.ZERO && height > Length.ZERO) { "A layer needs a positive size, not $width x $height" }
    }

    /** Distance of the right edge from the print area's left edge. */
    public val right: Length get() = x + width

    /** Distance of the bottom edge from the print area's top edge. */
    public val bottom: Length get() = y + height

    /** Whether this rectangle lies wholly inside [bed]'s print area. */
    public fun isInside(bed: Bed): Boolean = x >= Length.ZERO && y >= Length.ZERO && right <= bed.width && bottom <= bed.height

    /** Makes bounds. */
    public companion object {
        /**
         * The [width] x [height] rectangle whose [corner] is [x] and [y] in from that corner of [bed]'s print area.
         * `Bounds.from(Corner.BOTTOM_RIGHT, 0.mm, 0.mm, w, h, bed)` sits in the bottom-right corner.
         */
        public fun from(corner: Corner, x: Length, y: Length, width: Length, height: Length, bed: Bed = Bed.E1): Bounds {
            val left = if (corner.right) bed.width - x - width else x
            val top = if (corner.bottom) bed.height - y - height else y
            return Bounds(left, top, width, height)
        }
    }
}

/** A corner of the bed's print area, to measure a position from. */
public enum class Corner(internal val right: Boolean, internal val bottom: Boolean) {
    /** The top-left corner, where eufyMake's canvas coordinates start. */
    TOP_LEFT(right = false, bottom = false),

    /** The top-right corner. */
    TOP_RIGHT(right = true, bottom = false),

    /** The bottom-left corner. */
    BOTTOM_LEFT(right = false, bottom = true),

    /** The bottom-right corner, the E1's 0,0. */
    BOTTOM_RIGHT(right = true, bottom = true),
}

/**
 * A quarter-turn rotation, clockwise as seen on eufyMake's canvas. A layer's [Layer.bounds] are always its footprint
 * on the bed, after rotating.
 */
public enum class Rotation(
    /** Clockwise degrees, as eufyMake stores them. */
    public val degrees: Int,
) {
    /** Upright. */
    NONE(0),

    /** A quarter turn clockwise: the image's top edge ends up on the right. */
    CLOCKWISE(90),

    /** Upside down. */
    HALF_TURN(180),

    /** A quarter turn anticlockwise: the image's top edge ends up on the left. */
    ANTICLOCKWISE(270),
    ;

    /** Whether the image lies on its side, so its footprint's width is the image's height. */
    public val isSideways: Boolean get() = this == CLOCKWISE || this == ANTICLOCKWISE

    internal companion object {
        private const val FULL_TURN = 360.0

        fun ofDegrees(degrees: Double): Rotation? = entries.firstOrNull { (degrees - it.degrees) % FULL_TURN == 0.0 }
    }
}

/**
 * One entry in eufyMake's layer list: an image placed on the bed. A project's layers stack in list order, first at the
 * bottom.
 */
public sealed interface Layer {
    /** The name eufyMake shows in its layer list. */
    public val name: String

    /** The PNG this layer prints. */
    public val image: PngImage

    /** The image's footprint on the bed, after [rotation]. The image is stretched to fill it. */
    public val bounds: Bounds

    /** How the image is turned on the bed. */
    public val rotation: Rotation
}

/** An image printed with [ink], e.g. a card's colour or its white underbase. */
public data class ImageLayer(
    override val name: String,
    override val image: PngImage,
    override val bounds: Bounds,
    /** The inks that print this image. */
    public val ink: Ink = Ink.Cmyk(),
    override val rotation: Rotation = Rotation.NONE,
) : Layer

/**
 * A raised texture (eufyMake's "Pattern texture"): [image] is a greyscale height map, built up to at most [thickness]
 * in gloss varnish or colour ink.
 */
public data class TextureLayer(
    override val name: String,
    override val image: PngImage,
    override val bounds: Bounds,
    /** The texture's greatest height, from 0.3 to 2 mm as eufyMake allows. */
    public val thickness: Length = DEFAULT_THICKNESS,
    /** What builds the texture up. */
    public val ink: TextureInk = TextureInk.GLOSS,
    /** Passes of ink. */
    public val passes: Int = 1,
    override val rotation: Rotation = Rotation.NONE,
) : Layer {
    init {
        require(thickness >= MIN_THICKNESS && thickness <= MAX_THICKNESS) {
            "eufyMake textures are ${MIN_THICKNESS.millimetres} to ${MAX_THICKNESS.millimetres} mm thick, not $thickness"
        }
        require(passes >= 1) { "A texture needs at least one pass, not $passes" }
    }

    /** eufyMake's limits and defaults for textures. */
    public companion object {
        /** The thinnest texture eufyMake allows. */
        public val MIN_THICKNESS: Length = 0.3.mm

        /** The thickest gloss or colour texture eufyMake allows. */
        public val MAX_THICKNESS: Length = 2.mm

        /** The thickness eufyMake gives a new texture. */
        public val DEFAULT_THICKNESS: Length = 0.6.mm
    }
}

/** What builds a [TextureLayer] up, as eufyMake's texture "Ink mode" menu offers it. */
public enum class TextureInk(internal val wireName: String) {
    /** "Gloss Raised": clear gloss varnish. */
    GLOSS("gloss"),

    /** "Color Raised": colour ink. */
    COLOR("cmyk"),
    ;

    internal companion object {
        fun ofWireName(name: String?): TextureInk? = entries.firstOrNull { it.wireName == name }
    }
}
