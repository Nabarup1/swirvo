@file:OptIn(ExperimentalMaterial3Api::class)

package app.swirvo.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import app.swirvo.R
import app.swirvo.core.PdfPages
import app.swirvo.core.orNull
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val InkBlack = Color(0xFF111111)
private val InkBlue = Color(0xFF1A3D9C)

/** The drawn signature: strokes in the pad's pixels. */
private class Ink {
    val strokes = mutableStateListOf<List<Offset>>()
    val current = mutableStateListOf<Offset>()
    val empty get() = strokes.isEmpty() && current.isEmpty()
}

@Composable
fun SignScreen(model: AppModel, path: String) {
    val pdf = remember(path) { File(path) }
    val ink = remember { Ink() }
    var color by remember { mutableStateOf(InkBlack) }
    var signature by remember { mutableStateOf<Pair<File, ImageBitmap>?>(null) }

    BackHandler { if (signature != null) signature = null else model.back() }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { if (signature != null) signature = null else model.back() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
                title = { Text(stringResource(R.string.t_sign)) },
            )
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            val sig = signature
            if (sig == null) {
                Draw(ink, color, onColor = { color = it }) { strokePx ->
                    val file = File(model.library.newWorkDir(), "signature.png")
                    val bmp = render(ink, color, strokePx) ?: return@Draw
                    file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    signature = file to bmp.asImageBitmap()
                }
            } else {
                Place(model, pdf, sig.first, sig.second)
            }
            if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
        }
    }
}

@Composable
private fun Draw(ink: Ink, color: Color, onColor: (Color) -> Unit, onNext: (strokePx: Float) -> Unit) {
    val strokePx = with(LocalDensity.current) { 3.dp.toPx() }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text(
            stringResource(R.string.sign_here),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        Canvas(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1.8f)
                .background(Color.White, RoundedCornerShape(16.dp))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { ink.current.clear(); ink.current.add(it) },
                        onDrag = { change, _ -> ink.current.add(change.position) },
                        onDragEnd = {
                            ink.strokes.add(ink.current.toList())
                            ink.current.clear()
                        },
                    )
                }
                .pointerInput(Unit) { detectTapGestures { ink.strokes.add(listOf(it, it + Offset(0.5f, 0.5f))) } },
        ) {
            val style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
            (ink.strokes + listOf(ink.current.toList())).forEach { pts ->
                if (pts.isNotEmpty()) drawPath(pathOf(pts), color, style = style)
            }
            // The line people sign on.
            val y = size.height * 0.78f
            drawLine(Color(0x33000000), Offset(size.width * 0.08f, y), Offset(size.width * 0.92f, y), strokeWidth = 1.5f)
        }
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Swatches(
                listOf("black" to InkBlack, "blue" to InkBlue),
                if (color == InkBlue) "blue" else "black",
                mapOf("black" to stringResource(R.string.c_black), "blue" to stringResource(R.string.c_blue)),
            ) { onColor(if (it == "blue") InkBlue else InkBlack) }
            Spacer(Modifier.weight(1f))
            OutlinedButton(onClick = { ink.strokes.clear(); ink.current.clear() }, enabled = !ink.empty) {
                Text(stringResource(R.string.clear))
            }
        }
        Spacer(Modifier.weight(1f))
        Button(onClick = { onNext(strokePx) }, enabled = !ink.empty, modifier = Modifier.fillMaxWidth().navigationBarsPadding().height(52.dp)) {
            Text(stringResource(R.string.next))
        }
    }
}

private fun pathOf(pts: List<Offset>): Path = Path().apply {
    moveTo(pts[0].x, pts[0].y)
    if (pts.size == 1) {
        lineTo(pts[0].x + 0.5f, pts[0].y + 0.5f)
        return@apply
    }
    // Smooth through the midpoints so fast strokes don't look jagged.
    for (i in 1 until pts.size - 1) {
        val mid = Offset((pts[i].x + pts[i + 1].x) / 2, (pts[i].y + pts[i + 1].y) / 2)
        quadraticTo(pts[i].x, pts[i].y, mid.x, mid.y)
    }
    lineTo(pts.last().x, pts.last().y)
}

/** The strokes, cropped to what was drawn, at twice the pad's resolution, on clear. */
private fun render(ink: Ink, color: Color, strokePx: Float): Bitmap? {
    val all = ink.strokes.flatten()
    if (all.isEmpty()) return null
    val pad = strokePx * 2
    val left = all.minOf { it.x } - pad
    val top = all.minOf { it.y } - pad
    val right = all.maxOf { it.x } + pad
    val bottom = all.maxOf { it.y } + pad
    val scale = 2f
    val w = max(8, ((right - left) * scale).roundToInt())
    val h = max(8, ((bottom - top) * scale).roundToInt())
    val bmp = createBitmap(w, h)
    val canvas = android.graphics.Canvas(bmp)
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style = android.graphics.Paint.Style.STROKE
        strokeWidth = strokePx * scale
        strokeCap = android.graphics.Paint.Cap.ROUND
        strokeJoin = android.graphics.Paint.Join.ROUND
        this.color = color.toArgb()
    }
    canvas.scale(scale, scale)
    canvas.translate(-left, -top)
    ink.strokes.forEach { pts -> if (pts.isNotEmpty()) canvas.drawPath(pathOf(pts).asAndroidPath(), paint) }
    return bmp
}

@Composable
private fun Place(model: AppModel, pdf: File, file: File, sig: ImageBitmap) {
    val pages = remember(pdf) { PdfPages.open(pdf) }
    DisposableEffect(pages) { onDispose { pages?.close() } }
    if (pages == null) {
        Text(stringResource(R.string.cant_preview_pdf), Modifier.padding(32.dp), textAlign = TextAlign.Center)
        return
    }
    var page by remember { mutableIntStateOf(pages.count - 1) }
    var cx by remember { mutableFloatStateOf(0.7f) }
    var cy by remember { mutableFloatStateOf(0.85f) }
    var w by remember { mutableFloatStateOf(0.3f) }
    val suffix = stringResource(R.string.signed_suffix)
    val sigAspect = sig.width / sig.height.toFloat()

    Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            stringResource(R.string.place_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val aspect by produceState(0.707f, pages, page) { orNull { pages.aspect(page) }?.let { value = it } }
            // Fit the page inside the space, whatever its shape.
            val boxW = with(LocalDensity.current) { maxWidth.toPx() }
            val boxH = with(LocalDensity.current) { maxHeight.toPx() }
            val pageW = min(boxW, boxH * aspect)
            val pageH = pageW / aspect
            val density = LocalDensity.current
            val bitmap by produceState<ImageBitmap?>(null, pages, page) {
                value = orNull { pages.render(page, pageW.roundToInt()) }?.asImageBitmap()
            }
            Box(
                Modifier
                    .size(with(density) { pageW.toDp() }, with(density) { pageH.toDp() })
                    .background(Color.White)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    .pointerInput(page) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            w = (w * zoom).coerceIn(0.08f, 0.95f)
                            cx = (cx + pan.x / pageW).coerceIn(0f, 1f)
                            cy = (cy + pan.y / pageH).coerceIn(0f, 1f)
                        }
                    }
                    .pointerInput(page) {
                        detectTapGestures { p ->
                            cx = p.x / pageW
                            cy = p.y / pageH
                        }
                    },
            ) {
                bitmap?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize()) }
                val sw = w * pageW
                val sh = sw / sigAspect
                Image(
                    sig,
                    contentDescription = null,
                    modifier = Modifier
                        .offset { IntOffset((cx * pageW - sw / 2).roundToInt(), (cy * pageH - sh / 2).roundToInt()) }
                        .size(with(density) { sw.toDp() }, with(density) { sh.toDp() })
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                )
            }
        }
        if (pages.count > 1) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                IconButton(onClick = { page-- }, enabled = page > 0) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.previous_page))
                }
                Text("${page + 1} / ${pages.count}", style = MaterialTheme.typography.titleSmall)
                IconButton(onClick = { page++ }, enabled = page < pages.count - 1) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.next_page))
                }
            }
        } else {
            Spacer(Modifier.height(12.dp))
        }
        Surface(Modifier.fillMaxWidth()) {
            Button(
                onClick = { model.sign(pdf, file, page + 1, cx, cy, w, suffix) },
                enabled = !model.busy,
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().height(52.dp),
            ) { Text(stringResource(R.string.add_signature)) }
        }
    }
}
