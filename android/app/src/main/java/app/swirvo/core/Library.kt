package app.swirvo.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class Kind {
    PDF, IMAGE, WORD, SHEET, SLIDES, EBOOK, TEXT, OTHER;

    companion object {
        fun of(ext: String) = when (ext.lowercase()) {
            "pdf" -> PDF
            "jpg", "jpeg", "png", "webp", "heic", "heif", "gif", "bmp", "tif", "tiff", "avif" -> IMAGE
            "doc", "docx", "odt", "rtf" -> WORD
            "xls", "xlsx", "ods", "csv" -> SHEET
            "ppt", "pptx", "odp" -> SLIDES
            "epub" -> EBOOK
            "txt", "md", "html", "htm" -> TEXT
            else -> OTHER
        }
    }
}

/** A file in the library. A snapshot: a changed file gets a new Doc on the next refresh. */
data class Doc(val file: File) {
    val name: String = file.name.substringBeforeLast('.')
    val ext: String = file.name.substringAfterLast('.', "").lowercase()
    val kind: Kind = Kind.of(ext)
    val size: Long = file.length()
    val modified: Long = file.lastModified()
    val key: String = "${file.path}@$modified"
}

/**
 * The person's files: one flat folder in the app's private storage. Nothing here is
 * uploaded or synced; Save copies a file out to wherever the person picks.
 */
class Library(private val context: Context) {
    val dir: File = File(context.filesDir, "library").apply { mkdirs() }
    private val workRoot = File(context.cacheDir, "work")
    private val _docs = MutableStateFlow(scan())
    val docs: StateFlow<List<Doc>> = _docs.asStateFlow()

    fun refresh() {
        _docs.value = scan()
    }

    private fun scan(): List<Doc> =
        (dir.listFiles() ?: emptyArray())
            .filter { it.isFile && !it.name.startsWith(".") }
            .sortedByDescending { it.lastModified() }
            .map(::Doc)

    fun find(path: String): Doc? = File(path).takeIf { it.isFile }?.let(::Doc)

    /** `name.ext`, or `name (2).ext`, … : the first name free in [inDir]. */
    fun unique(name: String, inDir: File = dir): File {
        val base = name.substringBeforeLast('.')
        val ext = name.substringAfterLast('.', "")
        var f = File(inDir, name)
        var k = 2
        while (f.exists()) {
            f = File(inDir, if (ext.isEmpty()) "$base ($k)" else "$base ($k).$ext")
            k++
        }
        return f
    }

    fun safeName(raw: String): String =
        raw.replace(Regex("[\\\\/:*?\"<>|\\x00-\\x1f]"), "_").trim().trim('.').ifEmpty { "file" }.take(120)

    fun displayName(uri: Uri): String? =
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')

    /** Copy a shared or picked file into [into] (the library by default). */
    suspend fun copyIn(uri: Uri, into: File = dir): File = withContext(Dispatchers.IO) {
        var name = safeName(displayName(uri) ?: "file")
        if (!name.contains('.')) {
            val ext = context.contentResolver.getType(uri)?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
            if (ext != null) name = "$name.$ext"
        }
        val target = unique(name, into)
        val input = context.contentResolver.openInputStream(uri) ?: throw EngineException("can't open the file")
        input.use { i -> target.outputStream().use { o -> i.copyTo(o) } }
        target
    }

    /** A scan from the scanner: "Scan 2026-12-04 14.32.pdf" (the word in the app's language). */
    suspend fun addScan(pdf: Uri, word: String): File = withContext(Dispatchers.IO) {
        val stamp = SimpleDateFormat("yyyy-MM-dd HH.mm", Locale.ROOT).format(Date())
        val target = unique(safeName("$word $stamp") + ".pdf")
        val input = context.contentResolver.openInputStream(pdf) ?: throw EngineException("can't read the scan")
        input.use { i -> target.outputStream().use { o -> i.copyTo(o) } }
        refresh()
        target
    }

    /** Move engine output into the library (folders are flattened). Returns the new files. */
    fun adopt(outputs: List<File>): List<File> {
        val result = mutableListOf<File>()
        for (f in outputs) {
            when {
                f.isDirectory -> {
                    result += adopt(f.listFiles()?.sortedBy { it.name }?.toList() ?: emptyList())
                    f.delete()
                }
                f.parentFile?.canonicalPath == dir.canonicalPath -> result += f
                f.isFile -> {
                    val t = unique(f.name)
                    if (!f.renameTo(t)) {
                        f.copyTo(t)
                        f.delete()
                    }
                    result += t
                }
            }
        }
        refresh()
        return result
    }

    fun newWorkDir(): File = File(workRoot, UUID.randomUUID().toString()).apply { mkdirs() }

    fun clearWork() {
        workRoot.deleteRecursively()
    }

    fun rename(file: File, newName: String): File? {
        val ext = file.name.substringAfterLast('.', "")
        val name = safeName(newName) + if (ext.isNotEmpty()) ".$ext" else ""
        if (name == file.name) return file
        val target = unique(name)
        return if (file.renameTo(target)) target.also { refresh() } else null
    }

    /** Replace [file]'s contents with [with] (used by "Add pages"), keeping its name. */
    fun replace(file: File, with: File): File {
        val tmp = File(dir, ".replace-" + UUID.randomUUID())
        with.copyTo(tmp, overwrite = true)
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
        if (with.canonicalPath != file.canonicalPath) with.delete()
        refresh()
        return file
    }

    fun delete(files: Collection<File>) {
        files.forEach { it.delete() }
        refresh()
    }

    fun uriFor(file: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)

    fun mime(file: File): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: "application/octet-stream"

    fun shareIntent(files: List<File>): Intent {
        val uris = ArrayList(files.map(::uriFor))
        val type = files.map(::mime).distinct().singleOrNull() ?: "*/*"
        val send = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        }
        send.type = type
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = android.content.ClipData.newRawUri("", uris[0]).apply {
            uris.drop(1).forEach { addItem(android.content.ClipData.Item(it)) }
        }
        return Intent.createChooser(send, null)
    }

    suspend fun saveTo(file: File, target: Uri) = withContext(Dispatchers.IO) {
        val out = context.contentResolver.openOutputStream(target) ?: throw EngineException("can't write there")
        out.use { o -> file.inputStream().use { it.copyTo(o) } }
    }
}
