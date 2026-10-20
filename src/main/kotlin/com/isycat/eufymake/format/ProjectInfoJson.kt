package com.isycat.eufymake.format

import com.isycat.eufymake.EufyMakeProject
import com.isycat.eufymake.ImageLayer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.math.roundToInt

/**
 * Metadata/project_info.json: the project's name and id, its one canvas (bed, artwork, thumbnail) and the print
 * settings, which eufyMake keeps as JSON strings inside the JSON.
 */
internal object ProjectInfoJson {
    private const val STANDARD_PRODUCT = 1
    private const val PROJECT_TYPE = 1
    private const val PRINT_MODEL_PER_LAYER_INK = 200 // each layer picks its own ink mode ("PicCusInk")
    private const val IMAGE_QUALITY_DPI = 720
    private const val PRINT_TYPE_PER_LAYER_INK = 3

    // eufyMake's warning states, all clear for a new project.
    private val EXCEPTION_FLAGS =
        listOf(
            "inkLayerException", "showInkLayerException", "inkLayerExceptionTriggered", "userClosedInkLayerException",
            "stickerException", "showStickerException", "userClosedStickerException", "stickerExceptionTriggered",
            "gildException", "showGildException", "userClosedGildException", "gildExceptionTriggered",
            "cutLineException", "showCutLineException", "undoable",
        )

    fun projectInfo(project: EufyMakeProject, projectId: String, thumbnailDataUrl: String): JsonObject = buildJsonObject {
        put(
            "project_info",
            buildJsonObject {
                put("project_name", project.name)
                put("category", project.bed.product.category)
                put("sub_category", project.bed.product.subCategory)
                put("is_standard_product", STANDARD_PRODUCT)
                put("project_id", projectId)
                put("project_type", PROJECT_TYPE)
                put("is_local_project", true)
                put("isSavedLocal", true)
            },
        )
        put("canvasesIndex", 0)
        put("canvases", buildJsonArray { add(canvas(project, thumbnailDataUrl)) })
        for (flag in EXCEPTION_FLAGS) put(flag, false)
    }

    private fun canvas(project: EufyMakeProject, thumbnailDataUrl: String): JsonObject {
        val bed = project.bed
        return buildJsonObject {
            put("canvas_name", "Untitled Design")
            put("is_standard_product", STANDARD_PRODUCT)
            put("category", bed.product.category)
            put("sub_category", bed.product.subCategory)
            put("scenes", "[]")
            put("base_map", bed.product.baseMapUrl)
            put("base_map_width", bed.width.units.roundToInt())
            put("base_map_height", bed.height.units.roundToInt())
            put("model_link", "")
            put("print_param", Json.encodeToString(JsonObject.serializer(), printParam(project)))
            put("extra", Json.encodeToString(JsonObject.serializer(), extra()))
            put("thumb_file", buildJsonObject { put("thumbnail", thumbnailDataUrl) })
            // eufyMake reads effect_file whether or not there's an effect image, so it must be here.
            put(
                "effect_file",
                buildJsonObject {
                    put("file_name", "")
                    put("effectImage", "")
                },
            )
        }
    }

    private fun printParam(project: EufyMakeProject): JsonObject {
        val masks = maskList(project)
        val width = project.bed.width.millimetres.roundToInt()
        val height = project.bed.height.millimetres.roundToInt()
        return buildJsonObject {
            put("printModel", PRINT_MODEL_PER_LAYER_INK)
            put("imgQuality", IMAGE_QUALITY_DPI)
            put(
                "printLayerData",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("printType", PRINT_TYPE_PER_LAYER_INK)
                            put("printTypeFileStr", "PicCusInk")
                            put("printTypeMaskFileStr", "PicCusMaskInk")
                            put("maskList", masks)
                            put("layerNum", 1)
                            put("printLayerObjIds", buildJsonArray { })
                        },
                    )
                },
            )
            put("format_size_w", width)
            put("format_size_h", height)
            put("format_size_w_non", width)
            put("format_size_h_non", height)
            put("cavas_map", project.bed.product.canvasMapUrl)
            put("shape_cavas_map", "")
            put("selectedInkMode", PRINT_MODEL_PER_LAYER_INK)
            put("subPrintType", -1)
            put("is3dPrint", false)
            put("inkModeEnabled", false)
            put("maskList", masks)
            put("maxThickness", 0)
            put("max_thickness", 0)
            put("gloss_thickness", 0)
            put("max_gray_value", 0)
            put("material", project.print.material.id)
            put("selectedPrintQuality", project.print.quality.id)
            put("printMode", project.print.order.wireName)
        }
    }

    // pcZeroAlignmentEnabled lines the design up with the printer's zero point, rather than with a photo of the bed.
    private fun extra(): JsonObject = buildJsonObject {
        put("cutData", "")
        put("appCavas", "")
        put("pcCavas", "")
        put("canvasShape", JsonNull)
        put("bleedingLine", JsonNull)
        put("pcZeroAlignmentEnabled", true)
        put("pcPhotoAlignmentEnabled", false)
    }

    /**
     * print_param's maskList: each ink mode and pass count combination, in the order the layers first use it, with -1
     * for counts a mode doesn't use (CanvasParams.canvas_print_sub_layernum_def). Textures aren't listed.
     */
    private fun maskList(project: EufyMakeProject): JsonArray = buildJsonArray {
        val combos = project.layers.filterIsInstance<ImageLayer>().map { it.ink.fields() }.distinct()
        combos.forEachIndexed { index, ink ->
            add(
                buildJsonObject {
                    put("maskId", index + 1)
                    put("subPrintModel", ink.mode)
                    put("colorLayerNum", ink.color ?: -1)
                    put("whiteLayerNum", ink.white ?: -1)
                    put("varnishLayerNum", ink.varnish ?: -1)
                },
            )
        }
    }
}
