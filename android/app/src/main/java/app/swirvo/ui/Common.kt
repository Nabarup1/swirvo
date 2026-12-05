package app.swirvo.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.swirvo.R
import app.swirvo.core.Doc
import app.swirvo.core.Kind
import app.swirvo.core.Thumbs
import app.swirvo.ui.theme.EmberGradient
import java.io.File

fun Context.share(files: List<File>, lib: app.swirvo.core.Library) {
    runCatching { startActivity(lib.shareIntent(files)) }
}

/** Open [file] in another app ("Open with"). */
fun Context.openWith(file: File, lib: app.swirvo.core.Library): Boolean = try {
    val view = Intent(Intent.ACTION_VIEW)
        .setDataAndType(lib.uriFor(file), lib.mime(file))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    startActivity(Intent.createChooser(view, null))
    true
} catch (_: ActivityNotFoundException) {
    false
}

fun Context.size(bytes: Long): String = Formatter.formatShortFileSize(this, bytes)

fun ago(millis: Long): String =
    DateUtils.getRelativeTimeSpanString(millis, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE)
        .toString()

/** The coloured square for files without a preview: DOCX, XLSX, … */
@Composable
fun ExtBadge(ext: String, kind: Kind, modifier: Modifier = Modifier) {
    val tint = when (kind) {
        Kind.WORD -> Color(0xFF2B579A)
        Kind.SHEET -> Color(0xFF217346)
        Kind.SLIDES -> Color(0xFFC43E1C)
        Kind.EBOOK -> Color(0xFF6A4BA8)
        Kind.PDF -> Color(0xFFD9482B)
        else -> Color(0xFF6B5B52)
    }
    Box(modifier.clip(RoundedCornerShape(10.dp)).background(tint), contentAlignment = Alignment.Center) {
        Text(
            ext.uppercase().take(4).ifEmpty { "?" },
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            maxLines = 1,
        )
    }
}

/** A file's first page or picture, or its badge. */
@Composable
fun DocThumb(doc: Doc, width: Dp, height: Dp, modifier: Modifier = Modifier) {
    val px = with(LocalDensity.current) { width.roundToPx() } * 2
    val thumb by produceState(Thumbs.peek(doc, px), doc.key) { value = Thumbs.load(doc, px) }
    val shape = RoundedCornerShape(10.dp)
    val bmp = thumb?.bitmap
    if (bmp != null) {
        Image(
            bmp.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
            modifier = modifier
                .size(width, height)
                .clip(shape)
                .background(Color.White)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
        )
    } else {
        ExtBadge(doc.ext, doc.kind, modifier.size(width, height))
    }
}

/** "PDF · 3 pages · 1.2 MB · 5 min ago" */
@Composable
fun docMeta(doc: Doc): String {
    val context = LocalContext.current
    val pages by produceState(Thumbs.pagesIfKnown(doc), doc.key) {
        if (doc.kind == Kind.PDF) value = Thumbs.pages(doc)
    }
    val parts = mutableListOf(doc.ext.uppercase())
    pages?.let { parts += pluralStringResource(R.plurals.pages, it, it) }
    parts += context.size(doc.size)
    parts += if (System.currentTimeMillis() - doc.modified < 60_000) stringResource(R.string.just_now) else ago(doc.modified)
    return parts.joinToString(" · ")
}

@Composable
fun SwirvoMark(size: Dp) {
    Box(
        Modifier.size(size).clip(CircleShape).background(EmberGradient),
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(R.drawable.logo_blades), contentDescription = null, modifier = Modifier.size(size * 0.72f))
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp),
    )
}

/** A row of mutually exclusive choices (2–4 short labels). */
@Composable
fun <T> Choice(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        options.forEachIndexed { i, (value, label) ->
            // No check mark, and up to two lines: long words (Tamil, German, …) stay whole.
            SegmentedButton(
                selected = value == selected,
                onClick = { onSelect(value) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
                modifier = Modifier.fillMaxHeight(),
                icon = {},
                label = {
                    Text(label, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                },
            )
        }
    }
}

/** A labelled block of options in a tool. */
@Composable
fun Field(label: String?, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        if (label != null) {
            Text(label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
        }
        content()
    }
}

@Composable
fun Swatches(colors: List<Pair<String, Color>>, selected: String, labels: Map<String, String>, onSelect: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        colors.forEach { (key, color) ->
            val on = key == selected
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .border(if (on) 3.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    .padding(5.dp)
                    .clip(CircleShape)
                    .background(color)
                    .semantics { contentDescription = labels[key] ?: key }
                    .clickable { onSelect(key) },
            )
        }
        Spacer(Modifier.width(1.dp))
    }
}
