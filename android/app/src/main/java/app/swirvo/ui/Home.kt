@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package app.swirvo.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.swirvo.R
import app.swirvo.ads.BannerAd
import app.swirvo.core.Doc
import app.swirvo.core.Group
import app.swirvo.core.Kind
import app.swirvo.core.ToolId
import app.swirvo.ui.theme.EmberGradient
import app.swirvo.ui.theme.OnEmber
import java.io.File

@Composable
fun HomeScreen(model: AppModel, actions: Actions, snackbar: SnackbarHostState) {
    val docs by model.library.docs.collectAsState()
    val context = LocalContext.current
    val selecting = model.selected.isNotEmpty()
    var confirmDelete by remember { mutableStateOf(false) }
    val searchFocus = remember { FocusRequester() }

    BackHandler(selecting || model.searching || model.homeTab != 0) {
        when {
            selecting -> model.selected.clear()
            model.searching -> {
                model.searching = false
                model.query = ""
            }
            else -> model.homeTab = 0
        }
    }

    val shown = remember(docs, model.query) {
        val q = model.query.trim()
        if (q.isEmpty()) docs else docs.filter { it.file.name.contains(q, ignoreCase = true) }
    }
    val chosen = docs.filter { it.file.path in model.selected }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            when {
                selecting -> TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { model.selected.clear() }) {
                            Icon(Icons.Outlined.Close, stringResource(R.string.cancel))
                        }
                    },
                    title = { Text(pluralStringResource(R.plurals.selected, chosen.size, chosen.size)) },
                    actions = {
                        if (chosen.size >= 2 && chosen.all { it.kind == Kind.PDF }) {
                            IconButton(onClick = {
                                model.selected.clear()
                                model.openTool(ToolId.MERGE, chosen.map { it.file })
                            }) { Icon(Icons.Outlined.Layers, stringResource(R.string.merge)) }
                        }
                        IconButton(onClick = { context.share(chosen.map { it.file }, model.library) }) {
                            Icon(Icons.Outlined.Share, stringResource(R.string.share))
                        }
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Outlined.Delete, stringResource(R.string.delete))
                        }
                    },
                )
                model.searching -> TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = {
                            model.searching = false
                            model.query = ""
                        }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                    },
                    title = {
                        TextField(
                            value = model.query,
                            onValueChange = { model.query = it },
                            placeholder = { Text(stringResource(R.string.search_files)) },
                            singleLine = true,
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                            ),
                            modifier = Modifier.fillMaxWidth().focusRequester(searchFocus),
                        )
                        LaunchedEffect(Unit) { searchFocus.requestFocus() }
                    },
                )
                else -> TopAppBar(
                    title = {
                        if (model.homeTab == 0) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                SwirvoMark(30.dp)
                                Spacer(Modifier.width(10.dp))
                                Text(stringResource(R.string.app_name))
                            }
                        } else {
                            Text(stringResource(R.string.tools))
                        }
                    },
                    actions = {
                        if (model.homeTab == 0) {
                            if (docs.isNotEmpty()) {
                                IconButton(onClick = { model.searching = true }) {
                                    Icon(Icons.Outlined.Search, stringResource(R.string.search))
                                }
                            }
                            ImportButton(actions)
                        }
                        IconButton(onClick = { model.open(Screen.Settings) }) {
                            Icon(Icons.Outlined.Settings, stringResource(R.string.settings))
                        }
                    },
                )
            }
        },
        bottomBar = {
            Column {
                BannerAd()
                NavigationBar {
                    NavigationBarItem(
                        selected = model.homeTab == 0,
                        onClick = { model.homeTab = 0 },
                        icon = { Icon(Icons.Outlined.FolderOpen, null) },
                        label = { Text(stringResource(R.string.files)) },
                    )
                    ScanButton(Modifier.weight(1f)) { actions.scan(null) }
                    NavigationBarItem(
                        selected = model.homeTab == 1,
                        onClick = { model.homeTab = 1 },
                        icon = { Icon(Icons.Outlined.Widgets, null) },
                        label = { Text(stringResource(R.string.tools)) },
                    )
                }
            }
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            if (model.homeTab == 0) {
                when {
                    docs.isEmpty() -> EmptyFiles(actions)
                    shown.isEmpty() -> Text(
                        stringResource(R.string.no_matches),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.TopCenter).padding(32.dp),
                    )
                    else -> LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                        items(shown, key = { it.file.path }) { doc ->
                            DocRow(
                                doc,
                                selecting = selecting,
                                checked = doc.file.path in model.selected,
                                onClick = {
                                    if (selecting) toggle(model, doc) else model.open(Screen.Document(doc.file.path))
                                },
                                onLongClick = { toggle(model, doc) },
                            )
                        }
                    }
                }
            } else {
                ToolsList(onTool = { t -> if (t == ToolId.SCAN) actions.scan(null) else model.openTool(t) })
            }
            if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(pluralStringResource(R.plurals.delete_files, chosen.size, chosen.size)) },
            text = { Text(stringResource(R.string.delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    model.delete(chosen.map { it.file })
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

private fun toggle(model: AppModel, doc: Doc) {
    val p = doc.file.path
    if (p in model.selected) model.selected.remove(p) else model.selected.add(p)
}

@Composable
private fun ImportButton(actions: Actions) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Outlined.Add, stringResource(R.string.import_)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.import_photos)) },
                leadingIcon = { Icon(Icons.Outlined.PhotoLibrary, null) },
                onClick = {
                    open = false
                    actions.importPhotos()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.import_files)) },
                leadingIcon = { Icon(Icons.Outlined.Folder, null) },
                onClick = {
                    open = false
                    actions.importFiles()
                },
            )
        }
    }
}

@Composable
private fun ScanButton(modifier: Modifier, onClick: () -> Unit) {
    val label = stringResource(R.string.scan)
    Column(
        modifier
            .clip(MaterialTheme.shapes.large)
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(width = 64.dp, height = 40.dp).clip(CircleShape).background(EmberGradient),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.DocumentScanner, null, tint = OnEmber)
        }
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun EmptyFiles(actions: Actions) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        SwirvoMark(88.dp)
        Spacer(Modifier.height(24.dp))
        Text(
            stringResource(R.string.empty_title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.empty_body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 360.dp),
        )
        Spacer(Modifier.height(28.dp))
        Button(onClick = { actions.scan(null) }, modifier = Modifier.widthIn(min = 200.dp)) {
            Icon(Icons.Outlined.DocumentScanner, null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.scan))
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = actions.importFiles, modifier = Modifier.widthIn(min = 200.dp)) {
            Text(stringResource(R.string.import_))
        }
    }
}

@Composable
fun DocRow(doc: Doc, selecting: Boolean, checked: Boolean, onClick: () -> Unit, onLongClick: (() -> Unit)?) {
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DocThumb(doc, 48.dp, 64.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(doc.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(
                docMeta(doc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (selecting) Checkbox(checked = checked, onCheckedChange = { onClick() })
    }
}

@Composable
private fun ToolsList(onTool: (ToolId) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
        // Keys must be unique across the whole list: the Protect section and the Protect
        // tool share a name, and two rows with one key crash as soon as both are on screen.
        Group.entries.forEach { g ->
            item(key = "group:${g.name}") { SectionLabel(stringResource(g.title)) }
            items(ToolId.entries.filter { it.group == g }, key = { "tool:${it.name}" }) { t -> ToolRow(t) { onTool(t) } }
        }
    }
}

@Composable
fun ToolRow(t: ToolId, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(t.icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(t.title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(t.blurb),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.outline)
    }
}

/** Things screens ask the activity to do: the scanner, pickers, Save to phone. */
class Actions(
    val scan: (addTo: File?) -> Unit,
    val importPhotos: () -> Unit,
    val importFiles: () -> Unit,
    val pickFromPhone: (ToolState) -> Unit,
    val saveToPhone: (File) -> Unit,
)
