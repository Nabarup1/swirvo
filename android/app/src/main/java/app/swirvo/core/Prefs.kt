package app.swirvo.core

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.edit

/** The person's choices, kept in the app's private preferences. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("swirvo", Context.MODE_PRIVATE)

    var theme: String
        get() = sp.getString("theme", "system") ?: "system"
        set(v) {
            sp.edit { putString("theme", v) }
            applyTheme()
        }

    /** best · balanced · smallest */
    var quality: String
        get() = sp.getString("quality", "balanced") ?: "balanced"
        set(v) = sp.edit { putString("quality", v) }

    var ocrScript: Script
        get() = Script.of(sp.getString("ocr", "auto"))
        set(v) {
            sp.edit { putString("ocr", v.key) }
            Ocr.script = v
        }

    var tasksDone: Int
        get() = sp.getInt("tasks", 0)
        set(v) = sp.edit { putInt("tasks", v) }

    var lastFullScreenAd: Long
        get() = sp.getLong("last_ad", 0L)
        set(v) = sp.edit { putLong("last_ad", v) }

    var signatureHint: Boolean
        get() = sp.getBoolean("sign_hint", true)
        set(v) = sp.edit { putBoolean("sign_hint", v) }

    fun applyTheme() {
        AppCompatDelegate.setDefaultNightMode(
            when (theme) {
                "light" -> AppCompatDelegate.MODE_NIGHT_NO
                "dark" -> AppCompatDelegate.MODE_NIGHT_YES
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            },
        )
    }
}
