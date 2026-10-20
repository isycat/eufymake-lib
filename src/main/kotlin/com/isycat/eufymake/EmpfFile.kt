package com.isycat.eufymake

import com.isycat.eufymake.format.CanvasJson
import com.isycat.eufymake.format.Container
import com.isycat.eufymake.format.EmpfWriter
import com.isycat.eufymake.format.LayerReader
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayInputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipInputStream

/** A file that isn't a readable eufyMake project. */
public class EmpfFormatException(message: String, cause: Throwable? = null) : IOException(message, cause)

/** The plain header at the start of a .empf file. */
public data class EmpfHeader(
    /** The header's length in bytes; the encrypted body starts here. */
    public val length: Int,
    /** The header format's version (1). */
    public val headerVersion: Int,
    /** Which key the body is encrypted with: 1 for projects saved locally, others for account keys. */
    public val keyVersion: Int,
    /** "offline" for projects saved locally. */
    public val userId: String,
    /** The body's type once decrypted ("application/zip"). */
    public val mimeType: String,
    /** The name eufyMake gives the body ("file"). */
    public val fileName: String,
)

/**
 * A .empf file read back: its header, the files in its zip, and the project and canvas JSON.
 *
 * It's for checking exports (see [problems]) and for tests; it reads the whole project into memory.
 */
public class EmpfFile private constructor(
    /** The file's plain header. */
    public val header: EmpfHeader,
    private val entries: Map<String, ByteArray>,
) {
    /** The zip's entries, in the order they're stored. */
    public val entryNames: List<String> get() = entries.keys.toList()

    /** The bytes of the zip entry [name], or null if there's no such entry. */
    public fun entry(name: String): ByteArray? = entries[name]

    private val readProblems = mutableListOf<String>()

    /** Metadata/project_info.json, or null if it's missing or not JSON. */
    public val projectInfo: JsonObject? = parse(EmpfWriter.PROJECT_INFO)

    /** The canvas JSON, with the strings eufyMake stored as separate files put back in, or null if it's missing. */
    public val canvas: JsonObject? = readCanvas()

    /** The project's name, as eufyMake lists it. */
    public val name: String?
        get() = CanvasJson.stringOf(projectInfo?.get("project_info")?.jsonObjectOrNull?.get("project_name"))

    /** The print settings eufyMake will use, where they're ones this library knows. */
    public val print: PrintSettings? get() = readPrintSettings()

    /**
     * The canvas's layers that this library can describe: PNG images at quarter turns, with a known ink, or textures.
     * Text, shapes and anything else eufyMake can hold are left out.
     */
    public val layers: List<Layer> by lazy { canvasObjects().mapNotNull(LayerReader::layerOf) }

    /**
     * What would stop eufyMake opening or printing this project as expected, checked the way eufyMake reads it. An
     * empty list means none were found.
     */
    public fun problems(): List<String> {
        val problems = readProblems.toMutableList()
        if (header.mimeType != Container.MIME_ZIP && header.mimeType != "application/octet-stream") {
            problems += "The header's type is \"${header.mimeType}\", not a zip"
        }
        if (EmpfWriter.FONT_MAPPING !in entries) problems += "There's no ${EmpfWriter.FONT_MAPPING} (eufyMake copes without it)"
        // eufyMake's isInvalidProjectFile: both parts must be objects, and project_info.json must hold a project_info object.
        if (projectInfo?.get("project_info") !is JsonObject || canvas == null) {
            problems += "eufyMake would refuse this project: project_info.json or the canvas JSON isn't a valid object"
        }
        canvasObjects().forEachIndexed { index, obj -> problems += objectProblems(index, obj) }
        return problems
    }

    private fun objectProblems(index: Int, obj: JsonObject): List<String> {
        val problems = mutableListOf<String>()
        val where = "Layer ${index + 1} (${CanvasJson.stringOf(obj["_layerNameCus"]) ?: CanvasJson.stringOf(obj["_layerName"])})"
        if (CanvasJson.stringOf(obj["type"]) == "image") {
            // _cacheHash isn't checked: eufyMake keeps the hash of the image as first imported, so after a crop or an
            // edit it no longer matches, and eufyMake opens such projects all the same.
            if (CanvasJson.stringOf(obj["src"]).isNullOrEmpty()) problems += "$where: it has no image"
            for (key in listOf("left", "top", "width", "height", "scaleX", "scaleY")) {
                if ((obj[key] as? JsonPrimitive)?.doubleOrNull == null) problems += "$where: $key is missing"
            }
        }
        if ((obj["_skipPrint"] as? JsonPrimitive)?.booleanOrNull == true) problems += "$where: marked \"skip print\", so it won't print"
        return problems
    }

    private fun canvasObjects(): List<JsonObject> = (canvas?.get("objects") as? JsonArray)?.mapNotNull { it as? JsonObject } ?: emptyList()

    private fun parse(name: String): JsonObject? {
        val bytes = entries[name] ?: return null.also { readProblems += "There's no $name" }
        return try {
            Json.parseToJsonElement(bytes.toString(Charsets.UTF_8)) as? JsonObject
        } catch (e: SerializationException) {
            readProblems += "$name isn't JSON: ${e.message}"
            null
        }
    }

    // eufyMake reads the first .json under Asset/project_file/ that isn't a stored string, and puts each {"__ref"} back.
    private fun readCanvas(): JsonObject? {
        val name =
            entries.keys.firstOrNull { it.startsWith(EmpfWriter.CANVAS_DIR) && it.endsWith(".json") && "_prop_" !in it }
                ?: return null.also { readProblems += "There's no canvas JSON under ${EmpfWriter.CANVAS_DIR}" }
        val stem = name.removePrefix(EmpfWriter.CANVAS_DIR).removeSuffix(".json")
        return parse(name)?.let { restore(it, stem) as JsonObject }
    }

    private fun restore(element: JsonElement, stem: String): JsonElement = when (element) {
        is JsonArray -> JsonArray(element.map { restore(it, stem) })
        is JsonObject -> {
            val ref = CanvasJson.stringOf(element[CanvasJson.REF])
            if (ref != null) {
                val chunk = entries["${EmpfWriter.CANVAS_DIR}${stem}_$ref"]
                if (chunk == null) readProblems += "The canvas refers to $ref, which isn't in the file"
                JsonPrimitive(chunk?.toString(Charsets.UTF_8) ?: "")
            } else {
                JsonObject(element.mapValues { restore(it.value, stem) })
            }
        }
        else -> element
    }

    private fun readPrintSettings(): PrintSettings? {
        val canvases = projectInfo?.get("canvases") as? JsonArray ?: return null
        val canvas = canvases.firstOrNull() as? JsonObject ?: return null
        val param =
            CanvasJson.stringOf(canvas["print_param"])?.let {
                runCatching { Json.parseToJsonElement(it).jsonObject }.getOrNull()
            } ?: return null
        return PrintSettings(
            material = param["material"]?.jsonPrimitive?.intOrNull?.let(Material::ofId) ?: return null,
            quality = param["selectedPrintQuality"]?.jsonPrimitive?.intOrNull?.let(PrintQuality::ofId) ?: return null,
            order = CanvasJson.stringOf(param["printMode"])?.let(PrintOrder::ofWireName) ?: PrintOrder.COMPOSITE,
        )
    }

    /** Reads .empf files. */
    public companion object {
        /**
         * Reads and decrypts the project at [path].
         *
         * @throws EmpfFormatException if it isn't a eufyMake project, was saved with an account key rather than
         *   locally, or is damaged.
         */
        public fun read(path: Path): EmpfFile = read(Files.readAllBytes(path))

        /** Reads and decrypts a project from its file [bytes]; see [read]. */
        public fun read(bytes: ByteArray): EmpfFile {
            val (header, zip) = Container.decrypt(bytes)
            val entries = linkedMapOf<String, ByteArray>()
            try {
                ZipInputStream(ByteArrayInputStream(zip)).use { input ->
                    generateSequence { input.nextEntry }.forEach { entries[it.name] = input.readBytes() }
                }
            } catch (e: IOException) {
                throw EmpfFormatException("The project's contents aren't a readable zip", e)
            }
            if (entries.isEmpty()) throw EmpfFormatException("The project's contents aren't a readable zip")
            return EmpfFile(header, entries)
        }
    }
}

private val JsonElement.jsonObjectOrNull: JsonObject? get() = this as? JsonObject
