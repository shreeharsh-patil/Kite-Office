package com.kiteoffice.core.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.MoveToInbox
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.util.Locale

enum class KiteGlyphKind {
    DOC,
    PPT,
    XLS,
    PDF,
    TXT,
    RESUME,
    SCANNER,
    IMAGES,
    RECEIVED,
    OTHER,
    DEVICE,
    DOWNLOAD,
    FOLDER,
    LOCAL_AI,
    ADD_FOLDER,
}

fun kiteGlyphKindFor(extension: String): KiteGlyphKind =
    when (extension.trim().removePrefix(".").lowercase(Locale.ROOT)) {
        "doc", "docx", "odt", "rtf" -> KiteGlyphKind.DOC
        "ppt", "pptx", "odp" -> KiteGlyphKind.PPT
        "xls", "xlsx", "ods", "csv", "tsv" -> KiteGlyphKind.XLS
        "pdf" -> KiteGlyphKind.PDF
        "txt", "md", "markdown" -> KiteGlyphKind.TXT
        "png", "jpg", "jpeg", "webp", "heic", "bmp", "gif" -> KiteGlyphKind.IMAGES
        else -> KiteGlyphKind.OTHER
    }

private fun iconFor(kind: KiteGlyphKind): ImageVector? = when (kind) {
    KiteGlyphKind.SCANNER -> Icons.Outlined.DocumentScanner
    KiteGlyphKind.IMAGES -> Icons.Outlined.PhotoLibrary
    KiteGlyphKind.RECEIVED -> Icons.Outlined.MoveToInbox
    KiteGlyphKind.DEVICE -> Icons.Outlined.Smartphone
    KiteGlyphKind.DOWNLOAD -> Icons.Outlined.FileDownload
    KiteGlyphKind.FOLDER -> Icons.Outlined.Folder
    KiteGlyphKind.LOCAL_AI -> Icons.Outlined.Edit
    KiteGlyphKind.ADD_FOLDER -> Icons.Outlined.CreateNewFolder
    else -> null
}

private fun pigmentFor(kind: KiteGlyphKind): Color = when (kind) {
    KiteGlyphKind.DOC, KiteGlyphKind.RESUME -> DocInk
    KiteGlyphKind.XLS -> SheetGreen
    KiteGlyphKind.PPT -> SlidesOrange
    KiteGlyphKind.PDF -> PdfRed
    else -> ToolTone
}

/**
 * Document kinds are drawn as a page with a folded corner in that format's pigment.
 * Everything else uses a plain outlined icon so the documents stay the loudest thing on screen.
 */
@Composable
fun KiteDuotoneGlyph(kind: KiteGlyphKind, modifier: Modifier = Modifier, size: Dp = 28.dp) {
    val icon = iconFor(kind)
    if (icon != null) {
        Icon(icon, null, modifier.size(size), tint = MaterialTheme.colorScheme.onSurface)
        return
    }
    val pigment = pigmentFor(kind)
    Canvas(modifier.size(size)) { drawPageGlyph(kind, pigment, onTone(pigment)) }
}

/** Leading artwork for list rows: a bare page for documents, a quiet round plate for places and tools. */
@Composable
fun KiteGlyphTile(kind: KiteGlyphKind, modifier: Modifier = Modifier, size: Dp = 38.dp, showDot: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        if (iconFor(kind) != null) {
            Box(Modifier.size(size).clip(CircleShape).background(cs.surfaceVariant), contentAlignment = Alignment.Center) {
                KiteDuotoneGlyph(kind, size = size * 0.52f)
            }
        } else {
            KiteDuotoneGlyph(kind, size = size)
        }
        if (showDot) {
            Box(Modifier.align(Alignment.TopEnd).size(10.dp).clip(CircleShape).background(KiteSignal).border(2.dp, cs.surface, CircleShape))
        }
    }
}

@Composable
fun KiteFileTile(extension: String, modifier: Modifier = Modifier, size: Dp = 38.dp, showDot: Boolean = false) {
    KiteGlyphTile(kiteGlyphKindFor(extension), modifier, size, showDot)
}

@Composable
fun FormatTypeBadge(extension: String, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    KiteFileTile(extension, modifier, size)
}

/** Tool shortcut: icon on a plate with a caption, sized for grids. */
@Composable
fun KiteToolTile(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.onSurface) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier
            .kitePressable(shape, onClick = onClick)
            .background(cs.surface)
            .border(1.dp, cs.outlineVariant, shape)
            .heightIn(min = 104.dp)
            .padding(horizontal = 8.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(cs.background), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(21.dp), tint = tint)
        }
        Spacer(Modifier.height(9.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = cs.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun DrawScope.drawPageGlyph(kind: KiteGlyphKind, pigment: Color, mark: Color) {
    val s = size.minDimension
    val left = s * 0.13f
    val top = s * 0.04f
    val right = s * 0.87f
    val bottom = s * 0.96f
    val r = s * 0.13f
    val fold = s * 0.24f

    val page = Path().apply {
        moveTo(left + r, top)
        lineTo(right - fold, top)
        lineTo(right, top + fold)
        lineTo(right, bottom - r)
        quadraticTo(right, bottom, right - r, bottom)
        lineTo(left + r, bottom)
        quadraticTo(left, bottom, left, bottom - r)
        lineTo(left, top + r)
        quadraticTo(left, top, left + r, top)
        close()
    }
    drawPath(page, pigment)
    val flap = Path().apply {
        moveTo(right - fold, top)
        lineTo(right - fold, top + fold - s * 0.05f)
        quadraticTo(right - fold, top + fold, right - fold + s * 0.05f, top + fold)
        lineTo(right, top + fold)
        close()
    }
    drawPath(flap, mark.copy(alpha = 0.34f))

    val stroke = s * 0.066f
    fun rule(y: Float, from: Float, to: Float) =
        drawLine(mark, Offset(s * from, s * y), Offset(s * to, s * y), strokeWidth = stroke, cap = StrokeCap.Round)

    when (kind) {
        KiteGlyphKind.XLS -> {
            val o = Offset(s * 0.29f, s * 0.42f)
            val g = Size(s * 0.42f, s * 0.36f)
            val thin = s * 0.055f
            drawRoundRect(mark, o, g, CornerRadius(s * 0.05f), style = Stroke(thin))
            drawLine(mark, Offset(o.x + g.width * 0.42f, o.y), Offset(o.x + g.width * 0.42f, o.y + g.height), thin)
            drawLine(mark, Offset(o.x, o.y + g.height * 0.5f), Offset(o.x + g.width, o.y + g.height * 0.5f), thin)
        }

        KiteGlyphKind.PPT -> {
            val base = s * 0.78f
            listOf(0.20f to 0.31f, 0.36f to 0.46f, 0.27f to 0.61f).forEach { (h, x) ->
                drawRoundRect(mark, Offset(s * x, base - s * h), Size(s * 0.095f, s * h), CornerRadius(s * 0.03f))
            }
        }

        KiteGlyphKind.PDF -> {
            // A bound page: spine on the left, one block of text and a seal.
            drawLine(mark, Offset(s * 0.30f, s * 0.42f), Offset(s * 0.30f, s * 0.78f), stroke, StrokeCap.Round)
            rule(0.44f, 0.45f, 0.69f)
            rule(0.57f, 0.45f, 0.69f)
            drawCircle(mark, s * 0.075f, Offset(s * 0.62f, s * 0.735f))
        }

        KiteGlyphKind.TXT -> {
            rule(0.44f, 0.30f, 0.70f)
            drawLine(mark, Offset(s * 0.50f, s * 0.44f), Offset(s * 0.50f, s * 0.77f), stroke, StrokeCap.Round)
        }

        KiteGlyphKind.RESUME -> {
            drawCircle(mark, s * 0.09f, Offset(s * 0.36f, s * 0.44f))
            rule(0.44f, 0.55f, 0.69f)
            rule(0.62f, 0.30f, 0.70f)
            rule(0.76f, 0.30f, 0.58f)
        }

        KiteGlyphKind.OTHER -> {
            listOf(0.33f, 0.50f, 0.67f).forEach { drawCircle(mark, s * 0.045f, Offset(s * it, s * 0.60f)) }
        }

        else -> {
            rule(0.46f, 0.30f, 0.70f)
            rule(0.61f, 0.30f, 0.70f)
            rule(0.76f, 0.30f, 0.54f)
        }
    }
}
