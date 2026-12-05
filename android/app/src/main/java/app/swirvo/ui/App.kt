package app.swirvo.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import app.swirvo.R
import app.swirvo.core.Accepts
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import kotlinx.coroutines.launch
import java.io.File

/** File types the Import button offers. */
private val IMPORT_MIMES = (Accepts.PDF.mimes + Accepts.IMAGES.mimes + Accepts.DOCUMENTS.mimes).distinct().toTypedArray()

/** "Save to phone": the system's save dialog, with the file's own type. */
private class SaveAs : ActivityResultContract<Pair<String, String>, Uri?>() {
    override fun createIntent(context: Context, input: Pair<String, String>): Intent =
        Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType(input.second)
            .putExtra(Intent.EXTRA_TITLE, input.first)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        if (resultCode == Activity.RESULT_OK) intent?.data else null
}

@Composable
fun SwirvoRoot(model: AppModel) {
    val context = LocalContext.current
    val activity = context as Activity
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val scanWord = stringResource(R.string.scan_name)
    // The current language's strings, also after a configuration change.
    val resources by rememberUpdatedState(LocalResources.current)

    LaunchedEffect(Unit) {
        model.noteFlow.collect { n ->
            val text = resources.getString(n.text)
            snackbar.showSnackbar(if (n.detail.isNullOrBlank()) text else "$text\n${n.detail}")
        }
    }

    val scanLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        val target = model.scanTarget
        model.scanTarget = null
        if (r.resultCode == Activity.RESULT_OK) {
            GmsDocumentScanningResult.fromActivityResultIntent(r.data)?.pdf?.uri?.let { model.scanned(it, scanWord, target) }
        }
    }
    val importPhotos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(100)) {
        model.import(it, openOne = true)
    }
    val importFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        model.import(it, openOne = true)
    }
    val toolPhotos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(100)) { uris ->
        model.pickTarget?.let { model.pickForTool(it, uris) }
    }
    val toolFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        model.pickTarget?.let { model.pickForTool(it, uris) }
    }
    val toolFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        model.pickTarget?.let { t -> uri?.let { model.pickForTool(t, listOf(it)) } }
    }
    val save = rememberLauncherForActivityResult(SaveAs()) { uri ->
        val file = model.saveTarget
        model.saveTarget = null
        if (uri != null && file != null) {
            scope.launch {
                runCatching { model.library.saveTo(file, uri) }
                    .onSuccess { model.note(R.string.saved) }
                    .onFailure { model.note(R.string.err_generic, it.message) }
            }
        }
    }

    val actions = remember {
        Actions(
            scan = { addTo -> startScan(activity, model, scanLauncher, addTo) },
            importPhotos = {
                importPhotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            importFiles = { importFiles.launch(IMPORT_MIMES) },
            pickFromPhone = { state ->
                model.pickTarget = state
                when {
                    state.tool.accepts == Accepts.IMAGES ->
                        toolPhotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    state.tool.multi -> toolFiles.launch(state.tool.accepts.mimes)
                    else -> toolFile.launch(state.tool.accepts.mimes)
                }
            },
            saveToPhone = { file ->
                model.saveTarget = file
                save.launch(file.name to model.library.mime(file))
            },
        )
    }

    BackHandler(model.stack.size > 1) { model.back() }

    AnimatedContent(
        targetState = model.screen,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "screen",
    ) { s ->
        when (s) {
            Screen.Home -> HomeScreen(model, actions, snackbar)
            is Screen.Document -> DocumentScreen(model, s.path, actions, snackbar)
            is Screen.Tool -> ToolScreen(model, s.state, actions, snackbar)
            is Screen.Sign -> SignScreen(model, s.path)
            is Screen.Text -> TextScreen(model, s.title, s.text, snackbar)
            Screen.Settings -> SettingsScreen(model)
            Screen.Licences -> LicencesScreen(model)
        }
    }
}

private fun startScan(activity: Activity, model: AppModel, launcher: ActivityResultLauncher<IntentSenderRequest>, addTo: File?) {
    model.scanTarget = addTo
    val options = GmsDocumentScannerOptions.Builder()
        .setGalleryImportAllowed(true)
        .setPageLimit(100)
        .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_PDF)
        .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
        .build()
    GmsDocumentScanning.getClient(options)
        .getStartScanIntent(activity)
        .addOnSuccessListener { launcher.launch(IntentSenderRequest.Builder(it).build()) }
        .addOnFailureListener { model.note(R.string.err_scanner, it.message) }
}
