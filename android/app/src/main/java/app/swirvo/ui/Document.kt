@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package app.swirvo.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Rotate90DegreesCw
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.swirvo.R
import app.swirvo.core.Doc
import app.swirvo.core.Kind
import app.swirvo.core.PdfPages
import app.swirvo.core.Thumbs
import app.swirvo.core.orNull
import app.swirvo.core.ToolId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun DocumentScreen(model: AppModel, path: String, actions: Actions, snackbar: SnackbarHostState) {
    // Re-read when the library changes (rename, added pages, page edits).
    val docs by model.library.docs.collectAsState()
    val doc = remember(docs, path) { model.library.find(path) }
    if (doc == null) {
        // Deleted or renamed away: go back (unless this screen is already on its way out).
        androidx.compose.runtime.LaunchedEffect(Unit) {
            if (model.screen == Screen.Document(path)) model.back()
        }
        return
    }
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var tools by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { model.back() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
                title = { Text(doc.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                actions = {
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, stringResource(R.string.more)) }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            if (doc.kind == Kind.PDF) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.add_pages)) },
                                    leadingIcon = { Icon(Icons.Outlined.AddAPhoto, null) },
                                    onClick = {
                                        menu = false
                                        actions.scan(doc.file)
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.rename)) },
                                leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                                onClick = {
                                    menu = false
                                    renaming = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.open_with)) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, null) },
                                onClick = {
                                    menu = false
                                    if (!context.openWith(doc.file, model.library)) model.note(R.string.no_app)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.delete)) },
                                leadingIcon = { Icon(Icons.Outlined.Delete, null) },
                                onClick = {
                                    menu = false
                                    deleting = true
                                },
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    Action(Icons.Outlined.Share, stringResource(R.string.share)) { context.share(listOf(doc.file), model.library) }
                    Action(Icons.Outlined.SaveAlt, stringResource(R.string.save)) { actions.saveToPhone(doc.file) }
                    if (ToolId.TEXT.takes(doc)) {
                        Action(Icons.Outlined.TextFields, stringResource(R.string.text)) { model.openTool(ToolId.TEXT, listOf(doc.file), run = true) }
                    }
                    Action(Icons.Outlined.Widgets, stringResource(R.string.tools)) { tools = true }
                }
            }
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            when (doc.kind) {
                Kind.PDF -> PdfView(doc, model)
                Kind.IMAGE -> ImageView(doc)
                else -> NoPreview(doc) {
                    if (!context.openWith(doc.file, model.library)) model.note(R.string.no_app)
                }
            }
            if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
        }
    }

    if (tools) {
        ModalBottomSheet(onDismissRequest = { tools = false }) {
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                items(ToolId.forDoc(doc), key = { it.name }) { t ->
                    ToolRow(t) {
                        tools = false
                        if (t == ToolId.SIGN) model.open(Screen.Sign(doc.file.path)) else model.openTool(t, listOf(doc.file))
                    }
                }
            }
        }
    }
    if (renaming) RenameDialog(doc.name, onDismiss = { renaming = false }) { name ->
        renaming = false
        val renamed = model.library.rename(doc.file, name)
        if (renamed == null) model.note(R.string.err_generic) else if (renamed.path != path) model.replace(Screen.Document(renamed.path))
    }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text(stringResource(R.string.delete_one)) },
            text = { Text(stringResource(R.string.delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = false
                    model.delete(listOf(doc.file))
                    model.back()
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun Action(icon: ImageVector, label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null)
            Spacer(Modifier.height(2.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

@Composable
private fun PdfView(doc: Doc, model: AppModel) {
    val pages = remember(doc.key) { PdfPages.open(doc.file) }
    DisposableEffect(pages) { onDispose { pages?.close() } }
    if (pages == null) {
        Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.cant_preview_pdf), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(16.dp))
            Button(onClick = { model.openTool(ToolId.UNLOCK, listOf(doc.file)) }) { Text(stringResource(R.string.t_unlock)) }
        }
        return
    }
    val count = pages.count
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val widthPx = with(LocalDensity.current) { (maxWidth - 32.dp).roundToPx() }
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainer),
        ) {
            items(count, key = { "${doc.key}#$it" }) { i -> PageItem(pages, i, count, widthPx, doc, model) }
        }
    }
}

@Composable
private fun PageItem(pages: PdfPages, index: Int, count: Int, widthPx: Int, doc: Doc, model: AppModel) {
    val aspect by produceState(0.707f, pages, index) { orNull { pages.aspect(index) }?.let { value = it } }
    val bitmap by produceState<ImageBitmap?>(null, pages, index, widthPx) {
        value = orNull { pages.render(index, widthPx) }?.asImageBitmap()
    }
    var menu by remember { mutableStateOf(false) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(aspect.coerceIn(0.2f, 5f))
                    .shadow(2.dp, RoundedCornerShape(4.dp))
                    .background(Color.White)
                    .combinedClickable(onClick = {}, onLongClick = { menu = true }),
            ) {
                bitmap?.let { Image(it, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.rotate_page)) },
                    leadingIcon = { Icon(Icons.Outlined.Rotate90DegreesCw, null) },
                    onClick = {
                        menu = false
                        model.editPages(doc.file, "rotate", index + 1)
                    },
                )
                if (count > 1) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.delete_page)) },
                        leadingIcon = { Icon(Icons.Outlined.Delete, null) },
                        onClick = {
                            menu = false
                            model.editPages(doc.file, "delete", index + 1)
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text("${index + 1} / $count", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ImageView(doc: Doc) {
    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer).padding(16.dp)) {
        val widthPx = with(LocalDensity.current) { maxWidth.roundToPx() }
        val bitmap by produceState<ImageBitmap?>(null, doc.key) {
            value = withContext(Dispatchers.IO) { Thumbs.decodeImage(doc.file, widthPx)?.asImageBitmap() }
        }
        bitmap?.let { Image(it, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
    }
}

@Composable
private fun NoPreview(doc: Doc, onOpen: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ExtBadge(doc.ext, doc.kind, Modifier.size(72.dp, 96.dp).clip(RoundedCornerShape(12.dp)))
        Spacer(Modifier.height(16.dp))
        Text(doc.file.name, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.no_preview),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onOpen) { Text(stringResource(R.string.open_with)) }
    }
}

@Composable
fun RenameDialog(current: String, onDismiss: () -> Unit, onRename: (String) -> Unit) {
    var name by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rename)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onRename(name.trim()) }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
