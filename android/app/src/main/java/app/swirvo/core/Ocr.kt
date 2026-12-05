package app.swirvo.core

import android.annotation.SuppressLint
import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.graphics.createBitmap
import com.google.android.gms.common.moduleinstall.InstallStatusListener
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.android.gms.common.moduleinstall.ModuleInstallStatusUpdate
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** The scripts ML Kit reads on the phone. Each also reads Latin letters. */
enum class Script(val key: String) {
    AUTO("auto"), LATIN("latin"), DEVANAGARI("devanagari"), CHINESE("chinese"), JAPANESE("japanese"), KOREAN("korean");

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: AUTO
    }
}

/** Text recognition for the engine (Native.ocr), with ML Kit on the phone. */
// It keeps the application context, which lives as long as the app: nothing to leak.
@SuppressLint("StaticFieldLeak")
object Ocr {
    @Volatile
    var script: Script = Script.AUTO

    private var context: Context? = null
    private val clients = ConcurrentHashMap<Script, TextRecognizer>()
    private val installed = ConcurrentHashMap.newKeySet<Script>()

    fun init(context: Context) {
        this.context = context.applicationContext
    }

    /**
     * Latin comes with the app's install (manifest DEPENDENCIES). The other scripts'
     * models are downloaded by Google Play services the first time they're needed.
     */
    private fun ensureInstalled(s: Script, client: TextRecognizer) {
        if (s in installed) return
        val ctx = context ?: return
        runCatching {
            val modules = ModuleInstall.getClient(ctx)
            if (!Tasks.await(modules.areModulesAvailable(client), 30, TimeUnit.SECONDS).areModulesAvailable()) {
                // The install call returns once the download is accepted; wait for it to end.
                val done = CountDownLatch(1)
                val listener = InstallStatusListener { update ->
                    when (update.installState) {
                        ModuleInstallStatusUpdate.InstallState.STATE_COMPLETED,
                        ModuleInstallStatusUpdate.InstallState.STATE_FAILED,
                        ModuleInstallStatusUpdate.InstallState.STATE_CANCELED,
                        -> done.countDown()
                    }
                }
                val request = ModuleInstallRequest.newBuilder().addApi(client).setListener(listener).build()
                try {
                    if (!Tasks.await(modules.installModules(request), 1, TimeUnit.MINUTES).areModulesAlreadyInstalled()) {
                        done.await(5, TimeUnit.MINUTES)
                    }
                } finally {
                    modules.unregisterListener(listener)
                }
            }
            installed += s
        }
    }

    /** AUTO follows the app's language: Hindi or Marathi read Devanagari, and so on. */
    fun resolved(): Script {
        if (script != Script.AUTO) return script
        val lang = AppCompatDelegate.getApplicationLocales()[0]?.language ?: Locale.getDefault().language
        return when (lang) {
            "hi", "mr", "ne", "sa" -> Script.DEVANAGARI
            "zh" -> Script.CHINESE
            "ja" -> Script.JAPANESE
            "ko" -> Script.KOREAN
            else -> Script.LATIN
        }
    }

    private fun client(s: Script): TextRecognizer = clients.getOrPut(s) {
        when (s) {
            Script.DEVANAGARI -> TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
            Script.CHINESE -> TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
            Script.JAPANESE -> TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
            Script.KOREAN -> TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
            else -> TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        }
    }

    /** Read [pixels] (RGBA, row by row). Runs on the engine's thread, never the main one. */
    fun read(pixels: ByteBuffer, width: Int, height: Int): ByteArray {
        val bitmap = createBitmap(width, height)
        try {
            pixels.rewind()
            bitmap.copyPixelsFromBuffer(pixels)
            val s = resolved()
            val client = client(s)
            ensureInstalled(s, client)
            val text = Tasks.await(client.process(InputImage.fromBitmap(bitmap, 0)), 2, TimeUnit.MINUTES)
            val lines = JSONArray()
            for (block in text.textBlocks) {
                for (line in block.lines) {
                    val words = JSONArray()
                    for (e in line.elements) {
                        val box = e.boundingBox ?: continue
                        words.put(
                            JSONObject()
                                .put("t", e.text)
                                .put("x", box.left)
                                .put("y", box.top)
                                .put("w", box.width())
                                .put("h", box.height()),
                        )
                    }
                    if (words.length() > 0) lines.put(JSONObject().put("w", words))
                }
            }
            return lines.toString().toByteArray(Charsets.UTF_8)
        } finally {
            bitmap.recycle()
        }
    }
}
