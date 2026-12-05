package app.swirvo.core

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.core.graphics.createBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/** A PDF opened with Android's own renderer, for previews. Pages render one at a time. */
class PdfPages private constructor(private val fd: ParcelFileDescriptor, private val renderer: PdfRenderer) : Closeable {
    private val lock = Mutex()
    val count: Int = renderer.pageCount

    @Volatile
    private var closed = false

    /** Page [index] [widthPx] wide, on white. */
    suspend fun render(index: Int, widthPx: Int): Bitmap = lock.withLock {
        withContext(Dispatchers.IO) {
            if (closed) throw CancellationException("closed")
            renderer.openPage(index).use { page ->
                val w = widthPx.coerceIn(16, 2400)
                val h = (w * page.height / page.width.toFloat()).roundToInt().coerceIn(16, 4000)
                val bmp = createBitmap(w, h)
                bmp.eraseColor(Color.WHITE)
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bmp
            }
        }
    }

    /** Page [index]'s width ÷ height. */
    suspend fun aspect(index: Int): Float = lock.withLock {
        withContext(Dispatchers.IO) {
            if (closed) throw CancellationException("closed")
            renderer.openPage(index).use { it.width / it.height.toFloat() }
        }
    }

    /** Closes once no page is being drawn (a screen may leave mid-render). */
    override fun close() {
        closed = true
        closer.launch {
            lock.withLock {
                runCatching { renderer.close() }
                runCatching { fd.close() }
            }
        }
    }

    companion object {
        private val closer = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        /** Null for files Android can't open (damaged, or protected with a password). */
        fun open(file: File): PdfPages? = runCatching {
            val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            try {
                PdfPages(fd, PdfRenderer(fd))
            } catch (e: Exception) {
                fd.close()
                throw e
            }
        }.getOrNull()
    }
}

/** [block]'s result, or null if it fails: a damaged page draws blank instead of crashing. */
suspend fun <T> orNull(block: suspend () -> T): T? = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    null
}

/** Small previews for the file list, cached in memory. */
object Thumbs {
    data class Thumb(val bitmap: Bitmap?, val pages: Int?)

    private val cache = object : LruCache<String, Thumb>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Thumb) = max(1, value.bitmap?.byteCount ?: 1)
    }

    private val counts = java.util.concurrent.ConcurrentHashMap<String, Int>()

    fun peek(doc: Doc, widthPx: Int): Thumb? = cache.get("${doc.key}#$widthPx")

    fun pagesIfKnown(doc: Doc): Int? = counts[doc.key]

    /** A PDF's page count (null if Android can't open it). */
    suspend fun pages(doc: Doc): Int? {
        counts[doc.key]?.let { return it }
        val n = withContext(Dispatchers.IO) { PdfPages.open(doc.file)?.use { it.count } } ?: return null
        counts[doc.key] = n
        return n
    }

    suspend fun load(doc: Doc, widthPx: Int): Thumb {
        val key = "${doc.key}#$widthPx"
        cache.get(key)?.let { return it }
        val thumb = withContext(Dispatchers.IO) {
            try {
                when (doc.kind) {
                    Kind.PDF -> PdfPages.open(doc.file)?.use { p ->
                        Thumb(if (p.count > 0) p.render(0, widthPx) else null, p.count)
                    } ?: Thumb(null, null)
                    Kind.IMAGE -> Thumb(decodeImage(doc.file, widthPx), null)
                    else -> Thumb(null, null)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Thumb(null, null) // a damaged file shows its badge
            }
        }
        cache.put(key, thumb)
        thumb.pages?.let { counts[doc.key] = it }
        return thumb
    }

    fun decodeImage(file: File, widthPx: Int): Bitmap? = runCatching {
        if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
                val scale = widthPx / info.size.width.toFloat()
                if (scale < 1f) {
                    decoder.setTargetSize(widthPx, max(1, (info.size.height * scale).roundToInt()))
                }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= widthPx) sample *= 2
            BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
        }
    }.getOrNull()
}
