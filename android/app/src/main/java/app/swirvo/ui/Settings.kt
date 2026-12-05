@file:OptIn(ExperimentalMaterial3Api::class)

package app.swirvo.ui

import android.app.Activity
import android.content.Intent
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.core.os.LocaleListCompat
import app.swirvo.BuildConfig
import app.swirvo.R
import app.swirvo.ads.Ads
import app.swirvo.core.Script

/** Languages the app is translated into, each named in itself. The tag "" follows the phone. */
val LANGUAGES = listOf(
    "en" to "English",
    "hi" to "हिन्दी",
    "bn" to "বাংলা",
    "mr" to "मराठी",
    "te" to "తెలుగు",
    "ta" to "தமிழ்",
    "gu" to "ગુજરાતી",
    "kn" to "ಕನ್ನಡ",
    "ml" to "മലയാളം",
    "ur" to "اردو",
    "es" to "Español",
    "pt-BR" to "Português (Brasil)",
    "id" to "Bahasa Indonesia",
    "fr" to "Français",
    "de" to "Deutsch",
    "ar" to "العربية",
    "ru" to "Русский",
    "tr" to "Türkçe",
    "vi" to "Tiếng Việt",
    "ja" to "日本語",
    "ko" to "한국어",
    "zh-CN" to "简体中文",
)

private const val PRIVACY_URL = "https://swirvo.vercel.app/privacy/android"

private enum class Ask { LANGUAGE, THEME, QUALITY, SCRIPT }

@Composable
fun SettingsScreen(model: AppModel) {
    val context = LocalContext.current
    val prefs = model.prefs
    var ask by remember { mutableStateOf<Ask?>(null) }
    var theme by remember { mutableStateOf(prefs.theme) }
    var quality by remember { mutableStateOf(prefs.quality) }
    var script by remember { mutableStateOf(prefs.ocrScript) }
    val privacyOptions by Ads.privacyOptions.collectAsState()

    val langTag = AppCompatDelegate.getApplicationLocales().toLanguageTags().substringBefore(',')
    val langName = LANGUAGES.firstOrNull { matches(it.first, langTag) }?.second ?: stringResource(R.string.system_default)
    val themeName = stringResource(
        when (theme) {
            "light" -> R.string.theme_light
            "dark" -> R.string.theme_dark
            else -> R.string.theme_system
        },
    )
    val qualityName = stringResource(qualityLabel(quality))
    val scriptName = stringResource(scriptLabel(script))

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { model.back() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
                title = { Text(stringResource(R.string.settings)) },
            )
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState())) {
            Item(Icons.Outlined.Language, stringResource(R.string.language), langName) { ask = Ask.LANGUAGE }
            Item(Icons.Outlined.DarkMode, stringResource(R.string.theme), themeName) { ask = Ask.THEME }
            Item(Icons.Outlined.Tune, stringResource(R.string.default_quality), qualityName) { ask = Ask.QUALITY }
            Item(Icons.Outlined.TextFields, stringResource(R.string.text_recognition), scriptName) { ask = Ask.SCRIPT }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text(
                stringResource(R.string.privacy_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            if (privacyOptions) {
                Item(Icons.Outlined.PrivacyTip, stringResource(R.string.ad_privacy), null) {
                    (context as? Activity)?.let { Ads.showPrivacyOptions(it) }
                }
            }
            Item(Icons.Outlined.Policy, stringResource(R.string.privacy_policy), null) {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, PRIVACY_URL.toUri())) }
            }
            Item(Icons.Outlined.Gavel, stringResource(R.string.licences), null) { model.open(Screen.Licences) }
            Item(Icons.Outlined.StarOutline, stringResource(R.string.rate), null) {
                val market = Intent(Intent.ACTION_VIEW, "market://details?id=${context.packageName}".toUri())
                runCatching { context.startActivity(market) }.onFailure {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, "https://play.google.com/store/apps/details?id=${context.packageName}".toUri()),
                        )
                    }
                }
            }
            Item(Icons.Outlined.Info, stringResource(R.string.version), BuildConfig.VERSION_NAME, onClick = null)
        }
    }

    when (ask) {
        Ask.LANGUAGE -> Pick(
            stringResource(R.string.language),
            listOf("" to stringResource(R.string.system_default)) + LANGUAGES,
            LANGUAGES.firstOrNull { matches(it.first, langTag) }?.first ?: "",
            onDismiss = { ask = null },
        ) { tag ->
            ask = null
            // AppCompat stores the choice and recreates the screen in the new language.
            AppCompatDelegate.setApplicationLocales(
                if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag),
            )
        }
        Ask.THEME -> Pick(
            stringResource(R.string.theme),
            listOf(
                "system" to stringResource(R.string.theme_system),
                "light" to stringResource(R.string.theme_light),
                "dark" to stringResource(R.string.theme_dark),
            ),
            theme,
            onDismiss = { ask = null },
        ) {
            ask = null
            prefs.theme = it
            theme = it
        }
        Ask.QUALITY -> Pick(
            stringResource(R.string.default_quality),
            listOf("best", "balanced", "smallest").map { it to stringResource(qualityLabel(it)) },
            quality,
            onDismiss = { ask = null },
        ) {
            ask = null
            prefs.quality = it
            quality = it
        }
        Ask.SCRIPT -> Pick(
            stringResource(R.string.text_recognition),
            Script.entries.map { it.key to stringResource(scriptLabel(it)) },
            script.key,
            onDismiss = { ask = null },
        ) {
            ask = null
            prefs.ocrScript = Script.of(it)
            script = prefs.ocrScript
        }
        null -> {}
    }
}

/** "pt-BR" matches "pt-BR"; "id" also matches the old code "in". */
private fun matches(tag: String, current: String): Boolean {
    if (current.isEmpty()) return false
    val a = tag.lowercase().replace('_', '-')
    val b = current.lowercase().replace('_', '-').replace(Regex("^in(?=-|$)"), "id")
    return a == b || (a.length == 2 && b.substringBefore('-') == a && LANGUAGES.none { it.first.lowercase() == b })
}

private fun qualityLabel(q: String) = when (q) {
    "best" -> R.string.q_best
    "smallest" -> R.string.q_smallest
    else -> R.string.q_balanced
}

private fun scriptLabel(s: Script) = when (s) {
    Script.AUTO -> R.string.script_auto
    Script.LATIN -> R.string.script_latin
    Script.DEVANAGARI -> R.string.script_devanagari
    Script.CHINESE -> R.string.script_chinese
    Script.JAPANESE -> R.string.script_japanese
    Script.KOREAN -> R.string.script_korean
}

@Composable
private fun Item(icon: ImageVector, title: String, value: String?, onClick: (() -> Unit)?) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(20.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (value != null) {
                Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Pick(title: String, options: List<Pair<String, String>>, selected: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn(Modifier.heightIn(max = 440.dp)) {
                items(options, key = { it.first }) { (key, label) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(selected = key == selected, role = Role.RadioButton) { onPick(key) }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = key == selected, onClick = null)
                        Spacer(Modifier.width(16.dp))
                        Text(label)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun LicencesScreen(model: AppModel) {
    val context = LocalContext.current
    val text = remember {
        runCatching { context.assets.open("licences.txt").bufferedReader().use { it.readText() } }.getOrDefault("")
    }
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { model.back() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
                title = { Text(stringResource(R.string.licences)) },
            )
        },
    ) { pad ->
        val lines = remember(text) { text.lines() }
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(20.dp)) {
            items(lines.size) { i ->
                Text(lines[i], style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
