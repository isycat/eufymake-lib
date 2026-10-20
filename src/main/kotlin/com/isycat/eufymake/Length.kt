package com.isycat.eufymake

/**
 * A physical length on the bed, kept in millimetres.
 *
 * Every position and size in this library is a [Length], so millimetres, inches and pixels can't be mixed up. Make one
 * with [mm] or [inches], e.g. `63.mm` or `2.5.inches`, and convert pixels with a [Resolution].
 */
@JvmInline
public value class Length private constructor(
    /** This length in millimetres. */
    public val millimetres: Double,
) : Comparable<Length> {
    /** This length in inches. */
    public val inches: Double get() = millimetres / MM_PER_INCH

    /** The sum of two lengths. */
    public operator fun plus(other: Length): Length = Length(millimetres + other.millimetres)

    /** The difference of two lengths. */
    public operator fun minus(other: Length): Length = Length(millimetres - other.millimetres)

    /** This length scaled by [factor]. */
    public operator fun times(factor: Double): Length = millimetres(millimetres * factor)

    /** This length scaled by [factor]. */
    public operator fun times(factor: Int): Length = Length(millimetres * factor)

    /** This length divided by [divisor]. */
    public operator fun div(divisor: Double): Length = millimetres(millimetres / divisor)

    /** This length divided by [divisor]. */
    public operator fun div(divisor: Int): Length = millimetres(millimetres / divisor)

    /** How many times [other] fits in this length. */
    public operator fun div(other: Length): Double = millimetres / other.millimetres

    /** This length, negated. */
    public operator fun unaryMinus(): Length = Length(-millimetres)

    override fun compareTo(other: Length): Int = millimetres.compareTo(other.millimetres)

    override fun toString(): String = "$millimetres mm"

    /** Makes lengths from numbers. The [mm] and [inches] extensions read better in most code. */
    public companion object {
        /** No length: the bed's top or left edge. */
        public val ZERO: Length = Length(0.0)

        /** A length of [value] millimetres. */
        public fun millimetres(value: Double): Length {
            // eufyMake's JSON can't hold NaN or infinity, so they're stopped here, where the mistake is made.
            require(value.isFinite()) { "A length must be a finite number of millimetres, not $value" }
            return Length(value)
        }

        /** A length of [value] inches. */
        public fun inches(value: Double): Length = millimetres(value * MM_PER_INCH)
    }
}

/** This many millimetres. */
public val Double.mm: Length get() = Length.millimetres(this)

/** This many millimetres. */
public val Int.mm: Length get() = Length.millimetres(toDouble())

/** This many inches. */
public val Double.inches: Length get() = Length.inches(this)

/** This many inches. */
public val Int.inches: Length get() = Length.inches(toDouble())

internal const val MM_PER_INCH = 25.4

/**
 * How densely an image's pixels print, used to size an image from its pixel dimensions.
 *
 * cardSTUDIO's cards are 4000 px across 89.9 mm, which is `Resolution(pixels = 4000, per = 89.9.mm)`. A 300 dpi image is
 * `Resolution.dpi(300.0)`.
 */
@JvmInline
public value class Resolution private constructor(
    /** Pixels per millimetre. */
    public val pixelsPerMillimetre: Double,
) {
    /** Pixels per inch. */
    public val dpi: Double get() = pixelsPerMillimetre * MM_PER_INCH

    /** How long [pixels] pixels print at this resolution. */
    public fun lengthOf(pixels: Int): Length = Length.millimetres(pixels / pixelsPerMillimetre)

    override fun toString(): String = "$pixelsPerMillimetre px/mm"

    /** Makes resolutions. */
    public companion object {
        /** [pixels] pixels across [per], e.g. `Resolution(pixels = 4000, per = 89.9.mm)`. */
        public operator fun invoke(pixels: Int, per: Length): Resolution {
            require(pixels > 0) { "A resolution needs a positive number of pixels, not $pixels" }
            require(per > Length.ZERO) { "A resolution needs a positive length, not $per" }
            return Resolution(pixels / per.millimetres)
        }

        /** [dotsPerInch] pixels per inch. */
        public fun dpi(dotsPerInch: Double): Resolution {
            require(dotsPerInch > 0 && dotsPerInch.isFinite()) { "A resolution needs a positive dpi, not $dotsPerInch" }
            return Resolution(dotsPerInch / MM_PER_INCH)
        }
    }
}
