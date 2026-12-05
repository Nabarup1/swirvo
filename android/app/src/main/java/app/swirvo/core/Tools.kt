package app.swirvo.core

import java.io.File

enum class Group { MAKE, CHANGE, PROTECT, EXTRACT }

/** What a tool takes. */
enum class Accepts(val kinds: Set<Kind>) {
    NOTHING(emptySet()),
    PDF(setOf(Kind.PDF)),
    IMAGES(setOf(Kind.IMAGE)),
    DOCUMENTS(setOf(Kind.WORD, Kind.SHEET, Kind.SLIDES, Kind.EBOOK, Kind.TEXT)),
    PDF_OR_IMAGE(setOf(Kind.PDF, Kind.IMAGE)),
    ;

    /** MIME types for the phone's file picker. */
    val mimes: Array<String>
        get() = when (this) {
            PDF -> arrayOf("application/pdf")
            IMAGES -> arrayOf("image/*")
            PDF_OR_IMAGE -> arrayOf("application/pdf", "image/*")
            DOCUMENTS -> arrayOf(
                "application/msword",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                "application/vnd.ms-excel",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "application/vnd.ms-powerpoint",
                "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                "application/vnd.oasis.opendocument.text",
                "application/vnd.oasis.opendocument.spreadsheet",
                "application/vnd.oasis.opendocument.presentation",
                "application/rtf",
                "text/rtf",
                "application/epub+zip",
                "text/plain",
                "text/csv",
                "text/markdown",
                "text/html",
            )
            NOTHING -> emptyArray()
        }
}

/** The app's tools, in the order the Tools tab lists them. */
enum class ToolId(val group: Group, val accepts: Accepts, val multi: Boolean, val minFiles: Int = 1) {
    SCAN(Group.MAKE, Accepts.NOTHING, false, 0),
    PHOTOS(Group.MAKE, Accepts.IMAGES, true),
    DOCUMENTS(Group.MAKE, Accepts.DOCUMENTS, true),
    MERGE(Group.CHANGE, Accepts.PDF, true, 2),
    COMPRESS(Group.CHANGE, Accepts.PDF, true),
    SPLIT(Group.CHANGE, Accepts.PDF, false),
    ROTATE(Group.CHANGE, Accepts.PDF, true),
    NUMBERS(Group.CHANGE, Accepts.PDF, true),
    WATERMARK(Group.CHANGE, Accepts.PDF, true),
    SIGN(Group.PROTECT, Accepts.PDF, false),
    PROTECT(Group.PROTECT, Accepts.PDF, true),
    UNLOCK(Group.PROTECT, Accepts.PDF, true),
    WORD(Group.EXTRACT, Accepts.PDF, true),
    PICTURES(Group.EXTRACT, Accepts.PDF, false),
    TEXT(Group.EXTRACT, Accepts.PDF_OR_IMAGE, false),
    SEARCHABLE(Group.EXTRACT, Accepts.PDF, true),
    ;

    fun takes(doc: Doc) = doc.kind in accepts.kinds

    companion object {
        /** Tools that make sense for one open document (the Document screen's Tools sheet). */
        fun forDoc(doc: Doc): List<ToolId> = entries.filter { it != SCAN && it != MERGE && it.takes(doc) }
    }
}

/** The few choices tools ask for. Every field has a sensible default. */
data class ToolOptions(
    val quality: String = "balanced",
    val pickPages: Boolean = false,
    val splitPages: String = "",
    val turns: Int = 1,
    val numberStyle: String = "n/total",
    val numberSpot: String = "bottom-center",
    val watermarkText: String = "",
    val watermarkColor: String = "red",
    val watermarkStrength: String = "0.25",
    val password: String = "",
    val png: Boolean = false,
)

/** What a run made: new files in the library, and text for Copy text. */
data class RunResult(val files: List<File>, val text: String? = null, val before: Long = 0, val after: Long = 0)

object Runner {
    /**
     * Run [tool] on [files] (already on the phone's storage). Outputs are moved into the
     * library. Inputs from outside the library are copied into a work folder first, so
     * nothing is written next to them.
     */
    suspend fun run(lib: Library, tool: ToolId, files: List<File>, o: ToolOptions): RunResult {
        val work = lib.newWorkDir()
        try {
            return when (tool) {
                ToolId.SCAN, ToolId.SIGN -> error("not a runner tool")
                ToolId.PHOTOS -> adopt(lib, Engine.runTool("images-to-pdf", staged(files, work)))
                ToolId.DOCUMENTS -> RunResult(lib.adopt(Engine.convert(files, "pdf", o.quality, work)))
                ToolId.MERGE -> adopt(lib, Engine.runTool("pdf-merge", staged(files, work)))
                ToolId.COMPRESS -> {
                    val level = when (o.quality) {
                        "best" -> "light"
                        "smallest" -> "strong"
                        else -> "balanced"
                    }
                    val made = Engine.runTool("pdf-compress", staged(files, work), mapOf("level" to level))
                    RunResult(lib.adopt(made.outputs), before = files.sumOf { it.length() })
                        .let { it.copy(after = it.files.sumOf { f -> f.length() }) }
                }
                ToolId.SPLIT -> {
                    val input = staged(files, work)
                    if (!o.pickPages || o.splitPages.isBlank()) {
                        adopt(lib, Engine.runTool("pdf-split", input))
                    } else {
                        RunResult(lib.adopt(Engine.pages(input[0], "extract", o.splitPages)))
                    }
                }
                ToolId.ROTATE -> {
                    // pdf-rotate turns a quarter clockwise; 2 or 3 turns go round further,
                    // keeping the first pass's names ("x (rotated)", not "x (rotated) (rotated)").
                    var current = Engine.runTool("pdf-rotate", staged(files, work)).outputs
                    val names = current.map { it.name }
                    repeat(o.turns.coerceIn(1, 3) - 1) { current = Engine.runTool("pdf-rotate", current).outputs }
                    val final = current.mapIndexed { i, f ->
                        val t = File(f.parentFile, names.getOrElse(i) { f.name })
                        if (t.path != f.path) {
                            t.delete()
                            f.renameTo(t)
                        }
                        t
                    }
                    RunResult(lib.adopt(final))
                }
                ToolId.NUMBERS -> adopt(
                    lib,
                    Engine.runTool(
                        "pdf-numbers",
                        staged(files, work),
                        mapOf("style" to o.numberStyle, "position" to o.numberSpot),
                    ),
                )
                ToolId.WATERMARK -> adopt(
                    lib,
                    Engine.runTool(
                        "pdf-watermark",
                        staged(files, work),
                        mapOf(
                            "text" to o.watermarkText.trim(),
                            "color" to o.watermarkColor,
                            "strength" to o.watermarkStrength,
                        ),
                    ),
                )
                ToolId.PROTECT -> adopt(lib, Engine.runTool("pdf-protect", staged(files, work), mapOf("password" to o.password)))
                ToolId.UNLOCK -> adopt(lib, Engine.runTool("pdf-unlock", staged(files, work), mapOf("password" to o.password)))
                ToolId.WORD -> RunResult(lib.adopt(Engine.convert(files, "docx", o.quality, work)))
                ToolId.PICTURES -> adopt(lib, Engine.runTool(if (o.png) "pdf-to-png" else "pdf-to-jpg", staged(files, work)))
                ToolId.TEXT -> RunResult(emptyList(), text = readText(files[0], work))
                ToolId.SEARCHABLE -> adopt(lib, Engine.runTool("pdf-searchable", staged(files, work)))
            }
        } finally {
            work.deleteRecursively()
        }
    }

    /**
     * Sign: [signature] is a PNG with a clear background; [cx], [cy] its centre and
     * [width] its width, all as fractions of the page; [page] counts from 1.
     */
    suspend fun sign(lib: Library, pdf: File, signature: File, page: Int, cx: Float, cy: Float, width: Float, suffix: String): File {
        val work = lib.newWorkDir()
        try {
            val input = staged(listOf(pdf), work)
            val made = Engine.runTool(
                "pdf-watermark",
                input,
                mapOf(
                    "image" to signature.path,
                    "strength" to "1",
                    "angle" to "0",
                    "size" to pct(width),
                    "place" to "${pct(cx)}, ${pct(cy)}",
                    "pages" to page.toString(),
                ),
            )
            val out = made.outputs.firstOrNull() ?: throw EngineException("nothing was made")
            val named = File(work, lib.safeName("${pdf.nameWithoutExtension} $suffix") + ".pdf")
            if (!out.renameTo(named)) throw EngineException("can't save the signed copy")
            return lib.adopt(listOf(named)).first()
        } finally {
            work.deleteRecursively()
        }
    }

    /** Add the pages of [extra] (a fresh scan) to the end of [pdf], in place. */
    suspend fun append(lib: Library, pdf: File, extra: File) {
        val work = lib.newWorkDir()
        try {
            val first = File(work, "1.pdf").also { pdf.copyTo(it) }
            val second = File(work, "2.pdf").also { extra.copyTo(it) }
            val merged = Engine.runTool("pdf-merge", listOf(first, second)).outputs.firstOrNull()
                ?: throw EngineException("nothing was made")
            lib.replace(pdf, merged)
        } finally {
            work.deleteRecursively()
        }
    }

    /** Rotate or delete pages of [pdf] in place. [action]: "rotate" or "delete". */
    suspend fun editPages(lib: Library, pdf: File, action: String, pages: String) {
        val work = lib.newWorkDir()
        try {
            val copy = File(work, "in.pdf").also { pdf.copyTo(it) }
            val out = Engine.pages(copy, action, pages).firstOrNull() ?: throw EngineException("nothing was made")
            lib.replace(pdf, out)
        } finally {
            work.deleteRecursively()
        }
    }

    /**
     * The words in a picture or PDF. Pictures go through OCR; a PDF gives its text layer,
     * and a scanned PDF (no text layer) is read with OCR first.
     */
    private suspend fun readText(file: File, work: File): String {
        if (Kind.of(file.extension) == Kind.IMAGE) {
            val r = Engine.runTool("copy-text", staged(listOf(file), work))
            return (r.text ?: "").replace("\r\n", "\n").trim()
        }
        val text = pdfText(file, work)
        if (text.isNotBlank()) return text
        val searchable = Engine.runTool("pdf-searchable", staged(listOf(file), work)).outputs.firstOrNull()
            ?: return ""
        return pdfText(searchable, work)
    }

    private suspend fun pdfText(pdf: File, work: File): String {
        val out = File(work, "text-${System.nanoTime()}").apply { mkdirs() }
        return Engine.convert(listOf(pdf), "txt", "balanced", out).first().readText().trim()
    }

    private fun pct(f: Float) = String.format(java.util.Locale.ROOT, "%.2f", f * 100f)

    /** Copies of [files] in [work], so outputs land there rather than in the library. */
    private fun staged(files: List<File>, work: File): List<File> =
        files.mapIndexed { i, f ->
            val dir = File(work, "in$i").apply { mkdirs() }
            File(dir, f.name).also { f.copyTo(it) }
        }

    private fun adopt(lib: Library, out: ToolOutput) = RunResult(lib.adopt(out.outputs), out.text)
}
