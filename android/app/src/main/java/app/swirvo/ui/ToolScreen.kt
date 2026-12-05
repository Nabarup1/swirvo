@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package app.swirvo.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.swirvo.R
import app.swirvo.ads.Ads
import app.swirvo.core.Doc
import app.swirvo.core.Engine
import app.swirvo.core.ToolId

@Composable
fun ToolScreen(model: AppModel, state: ToolState, actions: Actions, snackbar: SnackbarHostState) {
    val context = LocalContext.current
    val phase = state.phase
    var choosing by remember { mutableStateOf(false) }

    fun leave() {
        val done = phase is Phase.Done
        if (model.back() && done) (context as? Activity)?.let { Ads.afterTask(it, model.prefs) }
    }
    BackHandler { if (phase != Phase.Running) leave() }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (phase != Phase.Running) {
                        IconButton(onClick = ::leave) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                    }
                },
                title = { Text(stringResource(state.tool.title)) },
            )
        },
        bottomBar = {
            if (phase == Phase.Setup) {
                Surface(tonalElevation = 3.dp) {
                    Button(
                        onClick = {
                            if (state.tool == ToolId.SIGN) {
                                model.replace(Screen.Sign(state.files.first().path))
                            } else {
                                model.run(state)
                            }
                        },
                        enabled = ready(state),
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(16.dp)
                            .height(52.dp),
                    ) { Text(stringResource(if (state.tool == ToolId.SIGN) R.string.next else R.string.start)) }
                }
            }
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            when (phase) {
                Phase.Setup -> Setup(model, state, actions, onChoose = { choosing = true })
                Phase.Running -> Running()
                is Phase.Done -> Done(model, state, phase, actions)
                is Phase.Failed -> Failed(phase.message) { state.phase = Phase.Setup }
            }
            if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
        }
    }

    if (choosing) {
        LibraryPicker(model, state, onDismiss = { choosing = false })
    }
}

private fun ready(s: ToolState): Boolean {
    val o = s.options
    if (s.files.size < s.tool.minFiles) return false
    return when (s.tool) {
        ToolId.WATERMARK -> o.watermarkText.isNotBlank()
        ToolId.PROTECT -> o.password.isNotEmpty()
        ToolId.UNLOCK -> o.password.isNotEmpty()
        ToolId.SPLIT -> !o.pickPages || o.splitPages.isNotBlank()
        else -> true
    }
}

@Composable
private fun Setup(model: AppModel, state: ToolState, actions: Actions, onChoose: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Text(
            stringResource(state.tool.blurb),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        SectionLabel(stringResource(if (state.tool.multi) R.string.files else R.string.file))
        state.files.forEach { f ->
            val doc = remember(f) { Doc(f) }
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DocThumb(doc, 36.dp, 48.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(doc.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        docMeta(doc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = { state.files.remove(f) }) { Icon(Icons.Outlined.Close, stringResource(R.string.remove)) }
            }
        }
        if (state.files.size < state.tool.minFiles && state.tool.minFiles > 1) {
            Text(
                stringResource(R.string.choose_two),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
        }
        if (state.tool.multi || state.files.isEmpty()) {
            // Wraps to two lines where the labels are long (Tamil, Malayalam, …).
            FlowRow(
                Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = onChoose) {
                    Icon(Icons.Outlined.FolderOpen, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.from_swirvo), maxLines = 1, softWrap = false)
                }
                OutlinedButton(onClick = { actions.pickFromPhone(state) }) {
                    Icon(Icons.Outlined.PhoneAndroid, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.from_phone), maxLines = 1, softWrap = false)
                }
            }
        }
        Options(state)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Options(state: ToolState) {
    val o = state.options
    when (state.tool) {
        ToolId.COMPRESS -> Field(stringResource(R.string.quality)) {
            Choice(
                listOf("best" to stringResource(R.string.q_best), "balanced" to stringResource(R.string.q_balanced), "smallest" to stringResource(R.string.q_smallest)),
                o.quality,
                { state.options = o.copy(quality = it) },
            )
        }
        ToolId.SPLIT -> Field(stringResource(R.string.split_how)) {
            Column {
                Radio(!o.pickPages, stringResource(R.string.split_each)) { state.options = o.copy(pickPages = false) }
                Radio(o.pickPages, stringResource(R.string.split_pick)) { state.options = o.copy(pickPages = true) }
                if (o.pickPages) {
                    OutlinedTextField(
                        value = o.splitPages,
                        onValueChange = { v -> state.options = o.copy(splitPages = v.filter { it.isDigit() || it in ",- " }) },
                        label = { Text(stringResource(R.string.pages_label)) },
                        placeholder = { Text("1-3, 5") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    )
                }
            }
        }
        ToolId.ROTATE -> Field(stringResource(R.string.turn)) {
            Choice(
                listOf(1 to stringResource(R.string.turn_right), 2 to stringResource(R.string.turn_half), 3 to stringResource(R.string.turn_left)),
                o.turns,
                { state.options = o.copy(turns = it) },
            )
        }
        ToolId.NUMBERS -> {
            Field(stringResource(R.string.style)) {
                Choice(listOf("n/total" to "1 / 9", "n" to "1"), o.numberStyle, { state.options = o.copy(numberStyle = it) })
            }
            Field(stringResource(R.string.position)) {
                Choice(
                    listOf(
                        "bottom-center" to stringResource(R.string.pos_bottom_center),
                        "bottom-right" to stringResource(R.string.pos_bottom_right),
                        "top-right" to stringResource(R.string.pos_top_right),
                    ),
                    o.numberSpot,
                    { state.options = o.copy(numberSpot = it) },
                )
            }
        }
        ToolId.WATERMARK -> {
            Field(stringResource(R.string.watermark_text)) {
                OutlinedTextField(
                    value = o.watermarkText,
                    onValueChange = { state.options = o.copy(watermarkText = it.take(60)) },
                    placeholder = { Text(stringResource(R.string.watermark_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Field(stringResource(R.string.colour)) {
                Swatches(
                    listOf("red" to Color(0xFFD32F2F), "gray" to Color(0xFF808080), "blue" to Color(0xFF1E5BD8), "black" to Color(0xFF111111)),
                    o.watermarkColor,
                    mapOf(
                        "red" to stringResource(R.string.c_red),
                        "gray" to stringResource(R.string.c_grey),
                        "blue" to stringResource(R.string.c_blue),
                        "black" to stringResource(R.string.c_black),
                    ),
                ) { state.options = o.copy(watermarkColor = it) }
            }
            Field(stringResource(R.string.strength)) {
                Choice(
                    listOf("0.15" to stringResource(R.string.s_light), "0.25" to stringResource(R.string.s_medium), "0.4" to stringResource(R.string.s_strong)),
                    o.watermarkStrength,
                    { state.options = o.copy(watermarkStrength = it) },
                )
            }
        }
        ToolId.PROTECT -> Field(null) {
            PasswordBox(o.password, { state.options = o.copy(password = it) }, stringResource(R.string.password))
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.password_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        ToolId.UNLOCK -> Field(null) {
            PasswordBox(o.password, { state.options = o.copy(password = it) }, stringResource(R.string.current_password))
        }
        ToolId.PICTURES -> Field(stringResource(R.string.format)) {
            Choice(listOf(false to "JPG", true to "PNG"), o.png, { state.options = o.copy(png = it) })
        }
        else -> {}
    }
}

@Composable
private fun Radio(selected: Boolean, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected = selected, onClick = onClick, role = Role.RadioButton).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Text(label)
    }
}

@Composable
private fun PasswordBox(value: String, onChange: (String) -> Unit, label: String) {
    var show by remember { mutableStateOf(false) }
    val field = rememberTextFieldState(value)
    LaunchedEffect(field) { snapshotFlow { field.text.toString() }.collect(onChange) }
    OutlinedSecureTextField(
        state = field,
        label = { Text(label) },
        textObfuscationMode = if (show) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
        trailingIcon = {
            IconButton(onClick = { show = !show }) {
                Icon(
                    if (show) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                    stringResource(if (show) R.string.hide_password else R.string.show_password),
                )
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun Running() {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(20.dp))
        Text(stringResource(R.string.working), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(24.dp))
        OutlinedButton(onClick = { Engine.cancel() }) { Text(stringResource(R.string.cancel)) }
    }
}

@Composable
private fun Done(model: AppModel, state: ToolState, done: Phase.Done, actions: Actions) {
    val context = LocalContext.current
    val files = done.result.files
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(24.dp))
        Icon(Icons.Outlined.CheckCircle, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(56.dp))
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.done), style = MaterialTheme.typography.headlineSmall)
        if (done.result.before > 0 && done.result.after > 0) {
            Spacer(Modifier.height(4.dp))
            Text(
                "${context.size(done.result.before)} → ${context.size(done.result.after)}",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.saved_in_swirvo),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        val docs = files.map(::Doc)
        docs.take(20).forEach { d ->
            DocRow(d, selecting = false, checked = false, onClick = { model.replace(Screen.Document(d.file.path)) }, onLongClick = null)
        }
        if (docs.size > 20) Text("+${docs.size - 20}", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = { context.share(files, model.library) }) { Text(stringResource(R.string.share)) }
            if (files.size == 1) {
                OutlinedButton(onClick = { actions.saveToPhone(files[0]) }) { Text(stringResource(R.string.save)) }
            }
        }
    }
}

@Composable
private fun Failed(message: String, onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Outlined.ErrorOutline, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.err_generic), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (message.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(20.dp))
        Button(onClick = onRetry) { Text(stringResource(R.string.try_again)) }
    }
}

/** "From Swirvo": pick files already in the library. */
@Composable
private fun LibraryPicker(model: AppModel, state: ToolState, onDismiss: () -> Unit) {
    val docs by model.library.docs.collectAsState()
    val fits = docs.filter { state.tool.takes(it) && state.files.none { f -> f.path == it.file.path } }
    val picked = remember { mutableStateListOf<String>() }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        if (fits.isEmpty()) {
            Text(
                stringResource(R.string.nothing_to_pick),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(24.dp),
            )
        } else {
            LazyColumn(Modifier.weight(1f, fill = false), contentPadding = PaddingValues(bottom = 8.dp)) {
                items(fits, key = { it.file.path }) { d ->
                    val on = d.file.path in picked
                    DocRow(
                        d,
                        selecting = state.tool.multi,
                        checked = on,
                        onClick = {
                            if (!state.tool.multi) {
                                state.files.clear()
                                state.files += d.file
                                onDismiss()
                            } else if (on) {
                                picked.remove(d.file.path)
                            } else {
                                picked.add(d.file.path)
                            }
                        },
                        onLongClick = null,
                    )
                }
            }
            if (state.tool.multi) {
                HorizontalDivider()
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                    Spacer(Modifier.width(8.dp))
                    Button(enabled = picked.isNotEmpty(), onClick = {
                        // In the order they were tapped (that is the order Merge uses).
                        picked.forEach { p -> fits.firstOrNull { it.file.path == p }?.let { state.files += it.file } }
                        onDismiss()
                    }) { Text(stringResource(R.string.add)) }
                }
            }
        }
        Spacer(Modifier.navigationBarsPadding())
    }
}
