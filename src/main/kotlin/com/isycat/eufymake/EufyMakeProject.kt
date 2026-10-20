package com.isycat.eufymake

import com.isycat.eufymake.format.EmpfWriter
import java.io.OutputStream
import java.nio.file.Path

/**
 * A eufyMake Studio project: images placed on a bed, ready to write as a .empf file that eufyMake opens directly.
 *
 * Build one with [eufyMakeProject], or from a list of [layers]. Writing is the only slow part; the project itself is
 * a plain description and can be made on any thread.
 */
public class EufyMakeProject(
    /** The name eufyMake shows in its project list. */
    public val name: String,
    /** The layers, bottom first. */
    public val layers: List<Layer>,
    /** The bed the layers are placed on. */
    public val bed: Bed = Bed.E1,
    /** Material, quality and print order. */
    public val print: PrintSettings = PrintSettings(),
    /** The picture in eufyMake's project list. When null, one is drawn from the layers. */
    public val thumbnail: PngImage? = null,
) {
    init {
        require(name.isNotBlank()) { "A project needs a name" }
    }

    /** Layers that stick out of the bed's print area. eufyMake opens them, but won't print the parts outside it. */
    public val layersOutsideBed: List<Layer> get() = layers.filterNot { it.bounds.isInside(bed) }

    /**
     * Writes this project to [path] as a .empf file, replacing any file there.
     *
     * The file is written beside [path] under a temporary name and moved into place once it's complete, so a failed or
     * cancelled export never leaves half a project behind. Large projects take a few seconds, so call this off the UI
     * thread. Interrupting the thread cancels the write with an [java.io.InterruptedIOException].
     *
     * @param onProgress called on the writing thread with the fraction written so far, from 0 to 1.
     */
    public fun writeTo(path: Path, onProgress: (Double) -> Unit = {}) {
        EmpfWriter().write(this, path, onProgress)
    }

    /**
     * Writes this project to [out] as .empf bytes. [out] is flushed but not closed.
     *
     * @param onProgress called on the writing thread with the fraction written so far, from 0 to 1.
     */
    public fun writeTo(out: OutputStream, onProgress: (Double) -> Unit = {}) {
        EmpfWriter().write(this, out, onProgress)
    }

    override fun toString(): String = "EufyMakeProject($name, ${layers.size} layers on $bed)"
}
