package app.swirvo

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.IntentCompat
import app.swirvo.ads.Ads
import app.swirvo.ui.AppModel
import app.swirvo.ui.SwirvoRoot
import app.swirvo.ui.theme.SwirvoTheme

/** AppCompat, so the in-app language works on every Android version. */
class MainActivity : AppCompatActivity() {
    private val model: AppModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // After super: AppCompat has applied the app's own light/dark choice by then, and
        // the status bar icons follow it rather than the phone's setting.
        enableEdgeToEdge()
        setContent { SwirvoTheme { SwirvoRoot(model) } }
        if (savedInstanceState == null) receive(intent)
        Ads.gather(this) // once per launch; also after Android restores a stopped app

    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receive(intent)
    }

    /** Files shared to Swirvo or opened with it go into the library. */
    private fun receive(intent: Intent?) {
        intent ?: return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                if (uri != null) {
                    model.import(listOf(uri), openOne = true)
                } else {
                    intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }?.let { model.importText(it, getString(R.string.text_name)) }
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val uris = IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                model.import(uris.orEmpty(), openOne = true)
            }
            Intent.ACTION_VIEW -> intent.data?.let { model.import(listOf(it), openOne = true) }
        }
    }
}
