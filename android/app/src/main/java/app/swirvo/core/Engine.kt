package app.swirvo.core

import android.content.Context
import android.system.Os
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

/** What a tool made. [text] is set by tools that read text (Copy text). */
data class ToolOutput(val outputs: List<File>, val text: String?)

class EngineException(message: String) : Exception(message)

/**
 * Kotlin's side of the Rust engine: one job at a time, always off the main thread.
 * Results land next to the inputs (or in `outDir` for conversions); the caller moves
 * them into the library.
 */
object Engine {
    private val lock = Mutex()
    private val ready = CompletableDeferred<Unit>()

    /**
     * Engine calls run here: one thread with a big stack. Android gives other threads about
     * 1 MB, and deeply nested documents (XML, PDF objects) can need more.
     */
    private val thread = Executors.newSingleThreadExecutor { r ->
        Thread(null, r, "swirvo-engine", 64L shl 20).apply { isDaemon = true }
    }.asCoroutineDispatcher()

    fun start(context: Context) {
        // The engine keeps its settings and temporary files in the app's own folders.
        val data = File(context.filesDir, "engine").apply { mkdirs() }
        val tmp = File(context.cacheDir, "tmp").apply { mkdirs() }
        runCatching {
            Os.setenv("SWIRVO_DATA_DIR", data.path, true)
            Os.setenv("TMPDIR", tmp.path, true)
            Os.setenv("HOME", data.path, true)
        }
        if (!Native.load()) {
            ready.complete(Unit)
            return
        }
        CoroutineScope(thread).launch {
            runCatching { raw(JSONObject().put("op", "init")) }
            ready.complete(Unit)
        }
    }

    private fun raw(request: JSONObject): JSONObject {
        if (!Native.loaded) throw EngineException("engine missing")
        val reply = Native.call(request.toString().toByteArray(Charsets.UTF_8))
        return JSONObject(String(reply, Charsets.UTF_8))
    }

    private suspend fun call(request: JSONObject): JSONObject {
        ready.await()
        val reply = lock.withLock { withContext(thread) { raw(request) } }
        val error = reply.optString("error")
        if (error.isNotEmpty()) throw EngineException(error)
        return reply
    }

    /** Stop the job that is running (it ends with an error the caller shows as "Cancelled"). */
    fun cancel() {
        Thread { runCatching { raw(JSONObject().put("op", "cancel")) } }.start()
    }

    suspend fun runTool(tool: String, files: List<File>, options: Map<String, String> = emptyMap()): ToolOutput {
        val r = call(
            JSONObject()
                .put("op", "run_tool")
                .put("tool", tool)
                .put("files", JSONArray(files.map { it.path }))
                .put("options", JSONObject(options as Map<*, *>)),
        )
        return ToolOutput(r.optJSONArray("outputs").files(), if (r.has("text")) r.getString("text") else null)
    }

    /** Convert each file to `to` ("pdf", "docx", …) into [outDir]. Fails only if all fail. */
    suspend fun convert(files: List<File>, to: String, preset: String, outDir: File): List<File> {
        val r = call(
            JSONObject()
                .put("op", "convert")
                .put("files", JSONArray(files.map { it.path }))
                .put("to", to)
                .put("preset", preset)
                .put("out_dir", outDir.path),
        )
        val rows = r.optJSONArray("results") ?: JSONArray()
        val done = mutableListOf<File>()
        var firstError: String? = null
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            if (row.optString("status") == "done") {
                done += File(row.getString("output"))
            } else if (firstError == null) {
                firstError = row.optString("error")
            }
        }
        if (done.isEmpty()) throw EngineException(firstError ?: "nothing was converted")
        return done
    }

    /** Page operations: [action] is rotate, delete, extract or split; [pages] like "1,3-5". */
    suspend fun pages(file: File, action: String, pages: String): List<File> {
        val r = call(
            JSONObject()
                .put("op", "pages")
                .put("file", file.path)
                .put("action", action)
                .put("pages", pages),
        )
        return r.optJSONArray("outputs").files()
    }

    suspend fun pageCount(file: File): Int? =
        runCatching { call(JSONObject().put("op", "page_count").put("file", file.path)).getInt("pages") }.getOrNull()

    private fun JSONArray?.files(): List<File> =
        if (this == null) emptyList() else (0 until length()).map { File(getString(it)) }
}
