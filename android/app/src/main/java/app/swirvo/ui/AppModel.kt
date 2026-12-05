package app.swirvo.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.swirvo.R
import app.swirvo.SwirvoApp
import app.swirvo.ads.Ads
import app.swirvo.core.EngineException
import app.swirvo.core.Kind
import app.swirvo.core.RunResult
import app.swirvo.core.Runner
import app.swirvo.core.ToolId
import app.swirvo.core.ToolOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import java.io.File

sealed interface Screen {
    data object Home : Screen
    data class Document(val path: String) : Screen
    data class Tool(val state: ToolState) : Screen
    data class Sign(val path: String) : Screen
    data class Text(val title: Int, val text: String) : Screen
    data object Settings : Screen
    data object Licences : Screen
}

sealed interface Phase {
    data object Setup : Phase
    data object Running : Phase
    data class Done(val result: RunResult) : Phase
    data class Failed(val message: String) : Phase
}

/** One tool on screen: its files, choices and progress. */
class ToolState(val tool: ToolId, files: List<File>, quality: String) {
    val files = mutableStateListOf<File>().apply { addAll(files) }
    var options by mutableStateOf(ToolOptions(quality = quality))
    var phase by mutableStateOf<Phase>(Phase.Setup)
    var job: Job? = null
}

/** A message for the snackbar: a string resource, with an optional detail line. */
data class Note(val text: Int, val detail: String? = null)

/**
 * Everything that must outlive a rotation or a language change: where the person is,
 * what is selected, and the job that is running.
 */
class AppModel(app: Application) : AndroidViewModel(app) {
    private val swirvo = app as SwirvoApp
    val library = swirvo.library
    val prefs = swirvo.prefs

    val stack = mutableStateListOf<Screen>(Screen.Home)
    val screen: Screen get() = stack.last()

    var homeTab by mutableIntStateOf(0)
    var query by mutableStateOf("")
    var searching by mutableStateOf(false)
    val selected = mutableStateListOf<String>()
    var busy by mutableStateOf(false)

    // Where the scanner, the phone's picker and Save to phone deliver (kept here so a
    // rotation while the other app is open doesn't lose them).
    var scanTarget: File? = null
    var pickTarget: ToolState? = null
    var saveTarget: File? = null

    private val notes = Channel<Note>(Channel.BUFFERED)
    val noteFlow = notes.receiveAsFlow()

    fun note(text: Int, detail: String? = null) {
        notes.trySend(Note(text, detail))
    }

    fun open(s: Screen) {
        stack.add(s)
    }

    /** Swap the top screen (a tool that ends in another screen). */
    fun replace(s: Screen) {
        stack.removeAt(stack.lastIndex)
        stack.add(s)
    }

    /** Back one screen. False when already home (the system then closes the app). */
    fun back(): Boolean {
        val top = screen
        if (top is Screen.Tool && top.state.phase == Phase.Running) return true
        if (stack.size <= 1) return false
        stack.removeAt(stack.lastIndex)
        return true
    }

    fun home() {
        while (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    fun openTool(tool: ToolId, files: List<File> = emptyList(), run: Boolean = false) {
        val state = ToolState(tool, files, prefs.quality)
        open(Screen.Tool(state))
        if (run) run(state)
    }

    /** Copy shared or picked files into the library; one file opens straight away. */
    fun import(uris: List<Uri>, openOne: Boolean) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            busy = true
            val added = mutableListOf<File>()
            for (u in uris) {
                runCatching { library.copyIn(u) }.onSuccess { added += it }
            }
            library.refresh()
            busy = false
            when {
                added.isEmpty() -> note(R.string.err_open)
                added.size == 1 && openOne -> {
                    home()
                    open(Screen.Document(added[0].path))
                }
                else -> {
                    home()
                    homeTab = 0
                }
            }
        }
    }

    /**
     * Text shared from another app becomes a .txt file (Tools can make it a PDF). [word]
     * starts the file name, in the app's language (from the screen: before Android 13 only
     * screens know the app's own language).
     */
    fun importText(text: String, word: String) {
        viewModelScope.launch {
            val stamp = java.text.SimpleDateFormat("yyyy-MM-dd HH.mm", java.util.Locale.ROOT).format(java.util.Date())
            val name = library.safeName("$word $stamp") + ".txt"
            val f = library.unique(name)
            runCatching {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { f.writeText(text) }
            }.onSuccess {
                library.refresh()
                home()
                open(Screen.Document(f.path))
            }.onFailure { note(R.string.err_generic, it.message) }
        }
    }

    /** Files picked from the phone for a tool: copied to a private work folder. */
    fun pickForTool(state: ToolState, uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            busy = true
            val dir = library.newWorkDir()
            for (u in uris) {
                runCatching { library.copyIn(u, dir) }.onSuccess { f ->
                    if (state.tool.accepts.kinds.contains(Kind.of(f.extension))) {
                        if (!state.tool.multi) state.files.clear()
                        state.files += f
                    }
                }
            }
            busy = false
        }
    }

    fun scanned(pdf: Uri, word: String, addTo: File?) {
        viewModelScope.launch {
            busy = true
            try {
                if (addTo != null) {
                    val tmp = library.copyIn(pdf, library.newWorkDir())
                    Runner.append(library, addTo, tmp)
                } else {
                    val f = library.addScan(pdf, word)
                    home()
                    open(Screen.Document(f.path))
                }
                Ads.taskFinished(getApplication(), prefs)
            } catch (e: Exception) {
                note(R.string.err_generic, e.message)
            } finally {
                busy = false
            }
        }
    }

    fun run(state: ToolState) {
        if (state.phase == Phase.Running) return
        state.phase = Phase.Running
        state.job = viewModelScope.launch {
            state.phase = try {
                val r = Runner.run(library, state.tool, state.files.toList(), state.options)
                Ads.taskFinished(getApplication(), prefs)
                if (r.text != null) {
                    replace(Screen.Text(R.string.t_text, r.text))
                    return@launch
                }
                Phase.Done(r)
            } catch (e: CancellationException) {
                throw e
            } catch (e: EngineException) {
                if (e.message?.contains("cancel", ignoreCase = true) == true) {
                    note(R.string.cancelled)
                    Phase.Setup
                } else {
                    Phase.Failed(e.message ?: "")
                }
            } catch (e: Exception) {
                Phase.Failed(e.message ?: e.javaClass.simpleName)
            }
        }
    }

    /** [suffix] ends the signed copy's name ("signed"), in the app's language. */
    fun sign(pdf: File, signature: File, page: Int, cx: Float, cy: Float, width: Float, suffix: String) {
        viewModelScope.launch {
            busy = true
            try {
                val out = Runner.sign(library, pdf, signature, page, cx, cy, width, suffix)
                Ads.taskFinished(getApplication(), prefs)
                signature.parentFile?.deleteRecursively()
                replace(Screen.Document(out.path))
                note(R.string.signed_done)
            } catch (e: Exception) {
                note(R.string.err_generic, e.message)
            } finally {
                busy = false
            }
        }
    }

    fun editPages(pdf: File, action: String, page: Int) {
        viewModelScope.launch {
            busy = true
            try {
                Runner.editPages(library, pdf, action, page.toString())
            } catch (e: Exception) {
                note(R.string.err_generic, e.message)
            } finally {
                busy = false
            }
        }
    }

    fun delete(files: Collection<File>) {
        library.delete(files)
        selected.clear()
    }
}
