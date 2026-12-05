package app.swirvo.core

import java.nio.ByteBuffer

/**
 * The Rust engine (crates/android). [call] takes one JSON request and returns one JSON
 * reply; the engine calls [ocr] back whenever it needs text read from a picture.
 * Kept whole by proguard-rules.pro: JNI finds both methods by name.
 */
object Native {
    @Volatile
    var loaded = false
        private set

    fun load(): Boolean {
        if (!loaded) {
            loaded = runCatching { System.loadLibrary("swirvo") }.isSuccess
        }
        return loaded
    }

    @JvmStatic
    external fun call(request: ByteArray): ByteArray

    /** Called from Rust with the picture's RGBA pixels; returns JSON lines of words. */
    @JvmStatic
    fun ocr(pixels: ByteBuffer, width: Int, height: Int): ByteArray = Ocr.read(pixels, width, height)
}
