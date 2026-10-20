package com.isycat.eufymake.format

import com.isycat.eufymake.ImageLayer
import com.isycat.eufymake.Layer
import com.isycat.eufymake.TextureLayer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * The canvas: Fabric.js 5.3.0 JSON, one image object per layer, bottom first. Objects carry every field eufyMake
 * writes for an imported PNG, in its order, so eufyMake treats them as its own.
 */
internal object CanvasJson {
    const val FABRIC_VERSION = "5.3.0"

    /** Where a large string went: the canvas JSON holds `{"__ref": name}` and the string is a file of its own. */
    const val REF = "__ref"

    /** eufyMake moves strings at least this long out of the canvas JSON (safeStringify's extractLargeProps). */
    const val LARGE_STRING = 512 * 1024

    private const val IMPORT_SOURCE_LOCAL = 1019 // UploadSource.Edit2dLocal: a picture added from this computer
    private const val TEXTURE_LAYER_NAME = "Texture Layer" // eufyMake's LayerType.TextureImage
    private const val TEXTURE_MAX_GRAY = 255
    private const val FABRIC_MITER_LIMIT = 4 // Fabric.js's default, which every object carries

    fun canvas(objects: List<JsonObject>): JsonObject = buildJsonObject {
        put("version", FABRIC_VERSION)
        put("objects", buildJsonArray { objects.forEach { add(it) } })
        put("id", "canvas")
        put("selectable", true)
        put("selection", true)
        put("evented", true)
    }

    /**
     * The object for [layer]. [src] is the image's data URL, or a `{"__ref"}` to it; [cacheHash] is its
     * [quickImageHash]; [id] and [layerId] are fresh UUIDs.
     */
    fun imageObject(layer: Layer, src: JsonElement, cacheHash: String, id: String, layerId: String): JsonObject {
        // Textures are centred, as eufyMake makes them; images hang from their top-left corner, as eufyMake imports them.
        val origin = if (layer is TextureLayer) Origin.CENTER else Origin.TOP_LEFT
        val placement = FabricPlacement.of(layer.bounds, layer.rotation, origin)
        return buildJsonObject {
            fabricFields(layer, placement)
            put("id", id)
            put("selectable", true)
            put("hasControls", true)
            put("hasBorders", true)
            put("fileType", "png")
            put("importSource", IMPORT_SOURCE_LOCAL)
            put("layerId", layerId)
            put("key_prefix", "")
            put("evented", true)
            put("_layerNameCus", layer.name)
            put("_customType", "customImage")
            // eufyMake's per-layer "skip print" switch: true leaves the layer out of the print.
            put("_skipPrint", false)
            put("pixelWidth", layer.image.widthPx)
            put("pixelHeight", layer.image.heightPx)
            put("_layerName", if (layer is TextureLayer) TEXTURE_LAYER_NAME else layer.name)
            put("_cacheHash", cacheHash)
            put("padding", 0)
            put("lockMovementX", false)
            put("lockMovementY", false)
            put("parentId", JsonNull)
            put("src", src)
            put("crossOrigin", JsonNull)
            put("filters", buildJsonArray { })
            when (layer) {
                is TextureLayer -> textureFields(layer, src)
                is ImageLayer -> inkFields(layer.ink.fields())
            }
        }
    }

    /** The fields Fabric.js itself writes for an image, as `toObject()` orders them. */
    private fun JsonObjectBuilder.fabricFields(layer: Layer, placement: FabricPlacement) {
        val image = layer.image
        put("type", "image")
        put("version", FABRIC_VERSION)
        put("originX", placement.origin.x)
        put("originY", placement.origin.y)
        put("left", placement.left)
        put("top", placement.top)
        put("width", image.widthPx)
        put("height", image.heightPx)
        put("fill", "rgb(0,0,0)")
        put("stroke", JsonNull)
        put("strokeWidth", 0)
        put("strokeDashArray", JsonNull)
        put("strokeLineCap", "butt")
        put("strokeDashOffset", 0)
        put("strokeLineJoin", "miter")
        put("strokeUniform", false)
        put("strokeMiterLimit", FABRIC_MITER_LIMIT)
        put("scaleX", placement.width / image.widthPx)
        put("scaleY", placement.height / image.heightPx)
        put("angle", layer.rotation.degrees)
        put("flipX", false)
        put("flipY", false)
        put("opacity", 1)
        put("shadow", JsonNull)
        put("visible", true)
        put("backgroundColor", "")
        put("fillRule", "nonzero")
        put("paintFirst", "fill")
        put("globalCompositeOperation", "source-over")
        put("skewX", 0)
        put("skewY", 0)
        put("cropX", 0)
        put("cropY", 0)
    }

    private fun JsonObjectBuilder.inkFields(ink: InkFields) {
        put("subPrintModel", ink.mode)
        ink.color?.let { put("colorLayerNum", it) }
        ink.white?.let { put("whiteLayerNum", it) }
        ink.varnish?.let { put("varnishLayerNum", it) }
    }

    // A "Pattern texture": the greyscale image is the height map, and here the picture shown is that same image.
    private fun JsonObjectBuilder.textureFields(layer: TextureLayer, src: JsonElement) {
        put("textureType", "pattern")
        put("isCanvasTexture", true)
        put("_isCustomizeTexture", false)
        put("isPublish", false)
        put("grayscale", src)
        put("inkMode", layer.ink.wireName)
        put("isRaised", false)
        put("thickness", layer.thickness.millimetres)
        put("contrastNew", 0)
        put("invert", false)
        put("maxGrayValue", TEXTURE_MAX_GRAY)
        put("brightness", 0)
        put("highlights", 0)
        put("shadows", 0)
        put("subPrintModel", "")
        put("varnishLayerNum", layer.passes)
        put("strokeWidthMM", 0)
        put("isBaseShape", false)
        put("_isBrushstroke", false)
        put("groupParents", JsonNull)
    }

    /** `{"__ref": name}`, standing in for a string stored as its own file. */
    fun ref(name: String): JsonObject = buildJsonObject { put(REF, name) }

    /** The string [element] holds, if it's a string. */
    fun stringOf(element: JsonElement?): String? = (element as? JsonPrimitive)?.takeIf { it.isString }?.content
}
