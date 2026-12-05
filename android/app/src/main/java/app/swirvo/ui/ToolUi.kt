package app.swirvo.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.BrandingWatermark
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FindInPage
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Numbers
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Rotate90DegreesCw
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.ui.graphics.vector.ImageVector
import app.swirvo.R
import app.swirvo.core.Group
import app.swirvo.core.ToolId

val ToolId.title: Int
    get() = when (this) {
        ToolId.SCAN -> R.string.t_scan
        ToolId.PHOTOS -> R.string.t_photos
        ToolId.DOCUMENTS -> R.string.t_documents
        ToolId.MERGE -> R.string.t_merge
        ToolId.COMPRESS -> R.string.t_compress
        ToolId.SPLIT -> R.string.t_split
        ToolId.ROTATE -> R.string.t_rotate
        ToolId.NUMBERS -> R.string.t_numbers
        ToolId.WATERMARK -> R.string.t_watermark
        ToolId.SIGN -> R.string.t_sign
        ToolId.PROTECT -> R.string.t_protect
        ToolId.UNLOCK -> R.string.t_unlock
        ToolId.WORD -> R.string.t_word
        ToolId.PICTURES -> R.string.t_pictures
        ToolId.TEXT -> R.string.t_text
        ToolId.SEARCHABLE -> R.string.t_searchable
    }

val ToolId.blurb: Int
    get() = when (this) {
        ToolId.SCAN -> R.string.d_scan
        ToolId.PHOTOS -> R.string.d_photos
        ToolId.DOCUMENTS -> R.string.d_documents
        ToolId.MERGE -> R.string.d_merge
        ToolId.COMPRESS -> R.string.d_compress
        ToolId.SPLIT -> R.string.d_split
        ToolId.ROTATE -> R.string.d_rotate
        ToolId.NUMBERS -> R.string.d_numbers
        ToolId.WATERMARK -> R.string.d_watermark
        ToolId.SIGN -> R.string.d_sign
        ToolId.PROTECT -> R.string.d_protect
        ToolId.UNLOCK -> R.string.d_unlock
        ToolId.WORD -> R.string.d_word
        ToolId.PICTURES -> R.string.d_pictures
        ToolId.TEXT -> R.string.d_text
        ToolId.SEARCHABLE -> R.string.d_searchable
    }

val ToolId.icon: ImageVector
    get() = when (this) {
        ToolId.SCAN -> Icons.Outlined.DocumentScanner
        ToolId.PHOTOS -> Icons.Outlined.PhotoLibrary
        ToolId.DOCUMENTS -> Icons.Outlined.Description
        ToolId.MERGE -> Icons.Outlined.Layers
        ToolId.COMPRESS -> Icons.Outlined.Compress
        ToolId.SPLIT -> Icons.Outlined.ContentCut
        ToolId.ROTATE -> Icons.Outlined.Rotate90DegreesCw
        ToolId.NUMBERS -> Icons.Outlined.Numbers
        ToolId.WATERMARK -> Icons.AutoMirrored.Outlined.BrandingWatermark
        ToolId.SIGN -> Icons.Outlined.Draw
        ToolId.PROTECT -> Icons.Outlined.Lock
        ToolId.UNLOCK -> Icons.Outlined.LockOpen
        ToolId.WORD -> Icons.Outlined.EditNote
        ToolId.PICTURES -> Icons.Outlined.Image
        ToolId.TEXT -> Icons.Outlined.TextFields
        ToolId.SEARCHABLE -> Icons.Outlined.FindInPage
    }

val Group.title: Int
    get() = when (this) {
        Group.MAKE -> R.string.group_make
        Group.CHANGE -> R.string.group_change
        Group.PROTECT -> R.string.group_protect
        Group.EXTRACT -> R.string.group_extract
    }
