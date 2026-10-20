package com.isycat.eufymake

/** Marks the project-building DSL, so a layer's settings can't reach the project builder around them by accident. */
@DslMarker
public annotation class EufyMakeDsl

/**
 * Builds a eufyMake project. Layers stack in the order they're added, first at the bottom.
 *
 * ```
 * val project = eufyMakeProject("8 cards") {
 *     resolution = Resolution(pixels = 4000, per = 89.9.mm)
 *     image(PngImage.read(whitePath)) { from(Corner.BOTTOM_RIGHT, 0.mm, 0.mm); ink = Ink.White() }
 *     image(PngImage.read(colorPath)) { from(Corner.BOTTOM_RIGHT, 0.mm, 0.mm) }
 *     texture(PngImage.read(depthPath)) { from(Corner.BOTTOM_RIGHT, 0.mm, 0.mm); thickness = 0.3.mm }
 * }
 * project.writeTo(Path.of("8 cards.empf"))
 * ```
 */
public fun eufyMakeProject(name: String, build: ProjectBuilder.() -> Unit): EufyMakeProject = ProjectBuilder(name).apply(build).build()

/** Collects a project's settings and layers; see [eufyMakeProject]. */
@EufyMakeDsl
public class ProjectBuilder internal constructor(private val name: String) {
    /** The bed to lay out on. */
    public var bed: Bed = Bed.E1

    /** Material, quality and print order. */
    public var print: PrintSettings = PrintSettings()

    /**
     * How large images print when a layer doesn't set its own size: each pixel takes `1 / resolution` of a millimetre.
     * Without it, every layer needs a size.
     */
    public var resolution: Resolution? = null

    /** The picture in eufyMake's project list. When null, one is drawn from the layers. */
    public var thumbnail: PngImage? = null

    private val layers = mutableListOf<Layer>()
    private var offsetX = Length.ZERO
    private var offsetY = Length.ZERO

    /** Adds [image], printed with the ink set in [configure] (colour by default), on top of the layers so far. */
    public fun image(image: PngImage, name: String? = null, configure: ImageLayerBuilder.() -> Unit = {}): ImageLayer {
        val builder = ImageLayerBuilder(image).apply(configure)
        val layer = ImageLayer(name ?: image.name ?: "Image ${layers.size + 1}", image, place(builder), builder.ink, builder.rotation)
        layers += layer
        return layer
    }

    /** Adds a raised texture whose height map is [heightMap] on top of the layers so far. */
    public fun texture(heightMap: PngImage, name: String? = null, configure: TextureLayerBuilder.() -> Unit = {}): TextureLayer {
        val builder = TextureLayerBuilder(heightMap).apply(configure)
        val layer =
            TextureLayer(
                name = name ?: heightMap.name ?: "Texture ${layers.size + 1}",
                image = heightMap,
                bounds = place(builder),
                thickness = builder.thickness,
                ink = builder.ink,
                passes = builder.passes,
                rotation = builder.rotation,
            )
        layers += layer
        return layer
    }

    /** Adds a finished [layer] on top of the layers so far, exactly where it is (any [offset] doesn't apply). */
    public fun add(layer: Layer) {
        layers += layer
    }

    /**
     * Moves every layer added in [block] right by [x] and down by [y], e.g. to place a whole page of cards: lay the
     * cards out from the page's corner inside an `offset` to the page's position.
     */
    public fun offset(x: Length, y: Length, block: ProjectBuilder.() -> Unit) {
        offsetX += x
        offsetY += y
        try {
            block()
        } finally {
            offsetX -= x
            offsetY -= y
        }
    }

    private fun place(builder: LayerBuilder): Bounds {
        val placed = builder.bounds(resolution, bed)
        return placed.copy(x = placed.x + offsetX, y = placed.y + offsetY)
    }

    internal fun build(): EufyMakeProject = EufyMakeProject(name, layers.toList(), bed, print, thumbnail)
}

/**
 * Where a layer goes and how large it is. Every size here is the layer's footprint on the bed, after [rotation].
 *
 * The size comes from [size], or [width] or [height] (the other side follows the image's shape), or else the
 * resolution, the layer's own or the project's.
 */
@EufyMakeDsl
public sealed class LayerBuilder(private val image: PngImage) {
    /** How the image is turned on the bed. */
    public var rotation: Rotation = Rotation.NONE

    /** This layer's resolution, used for its size when [size], [width] and [height] aren't set. */
    public var resolution: Resolution? = null

    private var corner = Corner.TOP_LEFT
    private var x = Length.ZERO
    private var y = Length.ZERO
    private var width: Length? = null
    private var height: Length? = null

    /** Puts the layer's top-left corner [x] from the print area's left edge and [y] from its top edge. */
    public fun at(x: Length, y: Length) {
        from(Corner.TOP_LEFT, x, y)
    }

    /**
     * Puts the layer's [corner] [x] and [y] in from the same corner of the print area. `from(Corner.BOTTOM_RIGHT,
     * 0.mm, 0.mm)` puts the layer in the bottom-right corner.
     */
    public fun from(corner: Corner, x: Length, y: Length) {
        this.corner = corner
        this.x = x
        this.y = y
    }

    /** Stretches the image to [width] x [height] on the bed. */
    public fun size(width: Length, height: Length) {
        this.width = width
        this.height = height
    }

    /** Makes the layer [width] wide on the bed; unless [height] is set too, the height follows the image's shape. */
    public fun width(width: Length) {
        this.width = width
    }

    /** Makes the layer [height] tall on the bed; unless [width] is set too, the width follows the image's shape. */
    public fun height(height: Length) {
        this.height = height
    }

    internal fun bounds(projectResolution: Resolution?, bed: Bed): Bounds {
        // The footprint's shape: a sideways image is as wide as it is tall upright.
        val widthPx = if (rotation.isSideways) image.heightPx else image.widthPx
        val heightPx = if (rotation.isSideways) image.widthPx else image.heightPx
        val fixedWidth = width
        val fixedHeight = height
        val (w, h) =
            when {
                fixedWidth != null && fixedHeight != null -> fixedWidth to fixedHeight
                fixedWidth != null -> fixedWidth to fixedWidth * (heightPx.toDouble() / widthPx)
                fixedHeight != null -> fixedHeight * (widthPx.toDouble() / heightPx) to fixedHeight
                else -> {
                    val res =
                        resolution ?: projectResolution
                            ?: throw IllegalArgumentException(
                                "Layer from $image has no size: call size(), width() or height(), or set a resolution",
                            )
                    res.lengthOf(widthPx) to res.lengthOf(heightPx)
                }
            }
        return Bounds.from(corner, x, y, w, h, bed)
    }
}

/** Settings for an image layer; see [LayerBuilder] for placing it. */
public class ImageLayerBuilder internal constructor(image: PngImage) : LayerBuilder(image) {
    /** The inks that print the image. */
    public var ink: Ink = Ink.Cmyk()
}

/** Settings for a texture layer; see [LayerBuilder] for placing it. */
public class TextureLayerBuilder internal constructor(heightMap: PngImage) : LayerBuilder(heightMap) {
    /** The texture's greatest height, from 0.3 to 2 mm. */
    public var thickness: Length = TextureLayer.DEFAULT_THICKNESS

    /** What builds the texture up. */
    public var ink: TextureInk = TextureInk.GLOSS

    /** Passes of ink. */
    public var passes: Int = 1
}
