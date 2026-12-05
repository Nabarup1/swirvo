package app.swirvo

import android.app.Application
import app.swirvo.core.Engine
import app.swirvo.core.Library
import app.swirvo.core.Ocr
import app.swirvo.core.Prefs

class SwirvoApp : Application() {
    lateinit var library: Library
        private set
    lateinit var prefs: Prefs
        private set

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        prefs.applyTheme()
        Ocr.script = prefs.ocrScript
        Ocr.init(this)
        library = Library(this)
        // Left over from a run the system stopped: copies of picked files, partial outputs.
        library.clearWork()
        Engine.start(this)
    }
}
