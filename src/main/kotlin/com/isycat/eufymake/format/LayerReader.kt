package com.isycat.eufymake.format

import com.isycat.eufymake.ImageLayer
import com.isycat.eufymake.Layer
import com.isycat.eufymake.PngImage
import com.isycat.eufymake.Rotation
import com.isycat.eufymake.TextureInk
import com.isycat.eufymake.TextureLayer
import com.isycat.eufymake.mm
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import java.util.Base64

/**
 * Turns canvas objects back into [Layer]s: PNG images at quarter turns with an ink this library models, and pattern
 * textures. Anything else gives null, as does an object whose fields don't add up.
 */
internal object LayerReader {
    fun layerOf(obj: JsonObject): Layer? {
        if (CanvasJson.stringOf(obj["type"]) != "image") return null
        val image = imageOf(obj) ?: return null
        val placement = placementOf(obj) ?: return null
        val name = CanvasJson.stringOf(obj["_layerNameCus"]) ?: CanvasJson.stringOf(obj["_layerName"]) ?: ""
        return runCatching {
            if (obj.flag("isCanvasTexture")) textureOf(obj, name, image, placement) else imageLayerOf(obj, name, image, placement)
        }.getOrNull()
    }

    private fun imageOf(obj: JsonObject): PngImage? {
        val src = CanvasJson.stringOf(obj["src"])?.takeIf { it.startsWith(PngDataUrl.PREFIX) } ?: return null
        return runCatching { PngImage.of(Base64.getDecoder().decode(src.substring(PngDataUrl.PREFIX.length))) }.getOrNull()
    }

    private fun placementOf(obj: JsonObject): FabricPlacement? {
        val origin = Origin.of(CanvasJson.stringOf(obj["originX"]), CanvasJson.stringOf(obj["originY"])) ?: return null
        val rotation = Rotation.ofDegrees(obj.number("angle") ?: 0.0) ?: return null
        val (left, top, width, height) = listOf("left", "top", "width", "height").map { obj.number(it) ?: return null }
        return FabricPlacement(
            origin = origin,
            left = left,
            top = top,
            width = width * (obj.number("scaleX") ?: 1.0),
            height = height * (obj.number("scaleY") ?: 1.0),
            rotation = rotation,
        )
    }

    private fun textureOf(obj: JsonObject, name: String, image: PngImage, placement: FabricPlacement): TextureLayer? {
        val thickness = obj.number("thickness") ?: return null
        val ink = TextureInk.ofWireName(CanvasJson.stringOf(obj["inkMode"])) ?: return null
        return TextureLayer(
            name = name,
            image = image,
            bounds = placement.bounds(),
            thickness = thickness.mm,
            ink = ink,
            passes = (obj.number("varnishLayerNum")?.toInt() ?: 1).coerceAtLeast(1),
            rotation = placement.rotation,
        )
    }

    private fun imageLayerOf(obj: JsonObject, name: String, image: PngImage, placement: FabricPlacement): ImageLayer? {
        // eufyMake has written subPrintModel as a number and as a string.
        val mode = (obj["subPrintModel"] as? JsonPrimitive)?.content?.toDoubleOrNull()?.toInt() ?: return null
        val fields =
            InkFields(
                mode = mode,
                color = obj.number("colorLayerNum")?.toInt(),
                white = obj.number("whiteLayerNum")?.toInt(),
                varnish = obj.number("varnishLayerNum")?.toInt(),
            )
        val ink = fields.toInk() ?: return null
        return ImageLayer(name, image, placement.bounds(), ink, placement.rotation)
    }

    private fun JsonObject.number(key: String): Double? = (this[key] as? JsonPrimitive)?.doubleOrNull

    private fun JsonObject.flag(key: String): Boolean = (this[key] as? JsonPrimitive)?.booleanOrNull == true
}
