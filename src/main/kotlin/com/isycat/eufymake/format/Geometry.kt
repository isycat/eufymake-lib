package com.isycat.eufymake.format

import com.isycat.eufymake.Bounds
import com.isycat.eufymake.Length
import com.isycat.eufymake.MM_PER_INCH
import com.isycat.eufymake.Rotation

/** eufyMake's canvas measures 50 units to the inch (CanvasParams.canvas_dpi_def), from the print area's top-left. */
internal const val CANVAS_UNITS_PER_INCH = 50.0

internal val Length.units: Double get() = millimetres * CANVAS_UNITS_PER_INCH / MM_PER_INCH

internal fun unitsToLength(units: Double): Length = Length.millimetres(units * MM_PER_INCH / CANVAS_UNITS_PER_INCH)

/** Where Fabric.js anchors an object: the point that `left` and `top` give, as a fraction of its width and height. */
internal enum class Origin(val fractionX: Double, val fractionY: Double, val x: String, val y: String) {
    TOP_LEFT(0.0, 0.0, "left", "top"),
    CENTER(0.5, 0.5, "center", "center"),
    ;

    companion object {
        fun of(x: String?, y: String?): Origin? = entries.firstOrNull { it.x == (x ?: "left") && it.y == (y ?: "top") }
    }
}

/**
 * A Fabric.js image's placement in canvas units: [left] and [top] put its [origin] point there, [width] and [height]
 * are its size before rotating (pixels times scale), and it's turned by [rotation] about the origin point.
 */
internal data class FabricPlacement(
    val origin: Origin,
    val left: Double,
    val top: Double,
    val width: Double,
    val height: Double,
    val rotation: Rotation,
) {
    /** The footprint on the bed: the box around the rotated image. */
    fun bounds(): Bounds {
        val box = cornerBox(origin, width, height, rotation)
        return Bounds(
            x = unitsToLength(left + box.minX),
            y = unitsToLength(top + box.minY),
            width = unitsToLength(box.maxX - box.minX),
            height = unitsToLength(box.maxY - box.minY),
        )
    }

    companion object {
        /** The placement that puts an image, turned by [rotation] about [origin], exactly on [bounds]. */
        fun of(bounds: Bounds, rotation: Rotation, origin: Origin): FabricPlacement {
            // Upright size: a sideways image's footprint is as wide as the image is tall.
            val width = if (rotation.isSideways) bounds.height.units else bounds.width.units
            val height = if (rotation.isSideways) bounds.width.units else bounds.height.units
            val box = cornerBox(origin, width, height, rotation)
            return FabricPlacement(origin, bounds.x.units - box.minX, bounds.y.units - box.minY, width, height, rotation)
        }
    }
}

private data class Box(val minX: Double, val minY: Double, val maxX: Double, val maxY: Double)

/**
 * The box around a [width] x [height] image's corners, relative to its origin point, after Fabric turns it clockwise
 * (y runs down) about that point. Quarter turns have exact sines and cosines, so the box is exact too.
 */
private fun cornerBox(origin: Origin, width: Double, height: Double, rotation: Rotation): Box {
    val (cos, sin) =
        when (rotation) {
            Rotation.NONE -> 1 to 0
            Rotation.CLOCKWISE -> 0 to 1
            Rotation.HALF_TURN -> -1 to 0
            Rotation.ANTICLOCKWISE -> 0 to -1
        }
    val xs = mutableListOf<Double>()
    val ys = mutableListOf<Double>()
    for (cornerX in listOf(0.0, width)) {
        for (cornerY in listOf(0.0, height)) {
            val x = cornerX - origin.fractionX * width
            val y = cornerY - origin.fractionY * height
            xs += x * cos - y * sin
            ys += x * sin + y * cos
        }
    }
    return Box(xs.min(), ys.min(), xs.max(), ys.max())
}
