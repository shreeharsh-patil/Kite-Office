package com.kiteoffice.feature.word

import androidx.compose.material3.TextButton
import com.kiteoffice.core.design.LinkDialog
import com.kiteoffice.core.design.Links
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onPlaced
import kotlin.math.roundToInt
import kotlin.math.abs
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.PinnableContainer
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.offset
import com.kiteoffice.core.design.objectGestures
import com.kiteoffice.core.design.Pose
import com.kiteoffice.core.design.ObjectHost
import com.kiteoffice.core.design.Grips
import com.kiteoffice.core.design.Grip
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kiteoffice.core.design.DocInk
import com.kiteoffice.core.design.KiteType
import com.kiteoffice.core.design.readableOn
import com.kiteoffice.engine.office.BlockAlignment
import com.kiteoffice.engine.office.BlockStyle
import com.kiteoffice.engine.office.TextRun
import com.kiteoffice.engine.office.TextScript
import com.kiteoffice.engine.office.WordBlock
import com.kiteoffice.engine.office.WordDocument
import com.kiteoffice.engine.office.WordImageMeta
import com.kiteoffice.engine.office.WordTable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// ---- pictures --------------------------------------------------------------------------------

internal object WordPictures {
    private val cache = object : LruCache<String, Bitmap>(48 * 1024) { override fun sizeOf(key: String, value: Bitmap) = value.byteCount / 1024 }

    /** The decoded picture, no larger than a page needs; null when Android cannot show the format. */
    fun bitmap(document: WordDocument, image: WordImageMeta): Bitmap? {
        val bytes = document.bytesFor(image) ?: return null
        val key = "${image.targetPath}#${System.identityHashCode(bytes)}"
        cache.get(key)?.let { return it }
        val info = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, info)
        if (info.outWidth <= 0) return null
        var sample = 1
        while (maxOf(info.outWidth, info.outHeight) / sample > 2000) sample *= 2
        return runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) }.getOrNull()?.also { cache.put(key, it) }
    }

    /** The part left after cropping, in pixels. */
    fun visible(bitmap: Bitmap, image: WordImageMeta): android.graphics.Rect {
        val c = image.crop ?: return android.graphics.Rect(0, 0, bitmap.width, bitmap.height)
        val left = (c.left.coerceIn(0f, .95f) * bitmap.width).toInt(); val top = (c.top.coerceIn(0f, .95f) * bitmap.height).toInt()
        return android.graphics.Rect(left, top, ((1 - c.right.coerceIn(0f, 1f)) * bitmap.width).toInt().coerceIn(left + 1, bitmap.width), ((1 - c.bottom.coerceIn(0f, 1f)) * bitmap.height).toInt().coerceIn(top + 1, bitmap.height))
    }
}

@Composable
private fun WordPicture(document: WordDocument, image: WordImageMeta, modifier: Modifier) {
    val loaded by produceState<Pair<Boolean, Bitmap?>>(false to null, image.targetPath, document.bytesFor(image)) { value = true to withContext(Dispatchers.IO) { WordPictures.bitmap(document, image) } }
    val bitmap = loaded.second
    if (bitmap != null) {
        val part = WordPictures.visible(bitmap, image)
        Image(BitmapPainter(bitmap.asImageBitmap(), IntOffset(part.left, part.top), IntSize(part.width(), part.height())), image.description.ifBlank { "Picture" }, modifier, contentScale = ContentScale.FillBounds)
    } else Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        if (loaded.first) Text("This picture format can't be shown here. It stays in the file.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(10.dp))
    }
}

private fun ratio(image: WordImageMeta): Float = ((image.widthEmu ?: 3L).toFloat() / (image.heightEmu ?: 2L).coerceAtLeast(1)).coerceIn(.05f, 40f)

/** Lets a picture be dragged to another place between the paragraphs. [place] is given the finger's height inside the row. */
internal class PictureMover(val start: () -> Unit, val move: (y: Float) -> Unit, val drop: () -> Unit)

private val HANDLE_ROOM = 44.dp

@Composable
internal fun PictureChips(state: WordEditorState, block: WordBlock, image: WordImageMeta, onReplace: () -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        AccentChip("Turn 90\u00B0", selected = false, onClick = { state.beginPictureResize(); state.turnPicture(block.id, image.rotation + 90) })
        AccentChip("Move up", selected = false, onClick = { state.moveBlock(block.id, -1) })
        AccentChip("Move down", selected = false, onClick = { state.moveBlock(block.id, 1) })
        AccentChip("Full width", selected = false, onClick = { state.beginPictureResize(); state.fitPicture(block.id, 1f) })
        AccentChip("Half width", selected = false, onClick = { state.beginPictureResize(); state.fitPicture(block.id, .5f) })
        AccentChip("Replace", selected = false, onClick = onReplace)
        AccentChip("Delete", selected = false, onClick = { state.deleteBlock(block.id) })
    }
}

@Composable
internal fun WordPictureRow(state: WordEditorState, block: WordBlock, selected: Boolean, readOnly: Boolean, mover: PictureMover, onReplace: () -> Unit) {
    val image = state.document.imageFor(block) ?: return
    val focus = LocalFocusManager.current
    val density = LocalDensity.current.density
    val editing = selected && !readOnly
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (editing) PictureChips(state, block, image, onReplace)
        // The row also holds the buttons above the picture; dropping counts from the top of the row.
        val inset = remember { floatArrayOf(0f) }
        BoxWithConstraints(Modifier.fillMaxWidth().onPlaced { inset[0] = it.positionInParent().y + 6 * density }) {
            val full = constraints.maxWidth.toFloat()
            var drag by remember { mutableStateOf(Offset.Zero) }
            var side by remember { mutableStateOf<Int?>(null) }
            // While a handle is held the row keeps its height, so the picture does not run away from the finger.
            var heldHeight by remember { mutableStateOf<Float?>(null) }
            var heldCentre by remember { mutableStateOf<Offset?>(null) }
            fun frame(img: WordImageMeta): Pose { val w = ((img.widthEmu ?: 3_810_000L).toFloat() / state.textWidthEmu).coerceIn(.04f, 1f) * full; return Pose(0f, 0f, w, w / ratio(img), img.rotation) }
            fun placed(img: WordImageMeta, align: BlockAlignment, room: Float): Pose {
                val f = frame(img); val b = f.bounds
                // A turned picture that would stick out is shown smaller.
                val fit = minOf(1f, full / b.width)
                val wide = b.width * fit
                val x = when (align) { BlockAlignment.CENTER -> full / 2; BlockAlignment.END -> full - wide / 2; else -> wide / 2 }
                return Pose(x, room + b.height * fit / 2, f.w * fit, f.h * fit, f.angle)
            }
            val room = if (editing) HANDLE_ROOM.value * density else 0f
            val rest = placed(image, block.alignment, room)
            val pose = heldCentre?.let { rest.copy(cx = it.x, cy = it.y) } ?: rest
            val height = heldHeight ?: (rest.bounds.height + room * 2)
            val now by rememberUpdatedState(rest)
            val picture by rememberUpdatedState(image)
            val spot by rememberUpdatedState(block)
            val chosen by rememberUpdatedState(editing)
            val move by rememberUpdatedState(mover)
            val pin = LocalPinnableContainer.current
            Box(
                Modifier.fillMaxWidth().height((height / density).dp).semantics { contentDescription = image.description.ifBlank { "Picture" } }.then(
                    if (readOnly) Modifier else Modifier.pointerInput(block.id) {
                        val host = object : ObjectHost {
                            var from: Pose? = null
                            var share = 1f
                            var how = Grip.MOVE
                            var hold: PinnableContainer.PinnedHandle? = null
                            override fun selected() = if (chosen) now.also { from = it } else null
                            override val keepRatio get() = true
                            override val least get() = 24 * density
                            override fun grab(at: Offset): Pose? = null
                            override fun tap(at: Offset) { if (now.contains(at)) { focus.clearFocus(); state.selectedBlockId = block.id } }
                            override fun begin(grip: Grip) {
                                how = grip; share = (picture.widthEmu ?: 3_810_000L).toFloat() / state.textWidthEmu
                                side = Grips.side(now, Size(size.width.toFloat(), size.height.toFloat()), density)
                                hold = pin?.pin()
                                if (grip == Grip.MOVE) move.start() else { heldHeight = size.height.toFloat(); heldCentre = now.centre; state.beginPictureResize() }
                            }
                            override fun change(pose: Pose, grip: Grip) {
                                val f = from ?: return
                                if (how == Grip.MOVE && grip == Grip.MOVE) { drag = pose.centre - f.centre; move.move(inset[0] + pose.cy) }
                                else { heldCentre = pose.centre; state.placePicture(spot.id, share * pose.w / f.w, pose.angle) }
                            }
                            override fun end() {
                                if (how == Grip.MOVE) {
                                    // Pushed clearly to one side, it also lines up there.
                                    val f = from
                                    if (f != null && abs(drag.x) > 40 * density) state.alignPicture(spot.id, (f.cx + drag.x) / full)
                                    move.drop()
                                }
                                drag = Offset.Zero; side = null; heldHeight = null; heldCentre = null; hold?.release(); hold = null
                            }
                        }
                        objectGestures { host }
                    },
                ),
            ) {
                WordPicture(state.document, image, Modifier.offset { IntOffset((pose.left + drag.x).roundToInt(), (pose.top + drag.y).roundToInt()) }.requiredSize((pose.w / density).dp, (pose.h / density).dp).graphicsLayer { rotationZ = pose.angle; alpha = if (drag == Offset.Zero) 1f else .75f })
                if (editing) Canvas(Modifier.fillMaxSize()) { val p = pose.copy(cx = pose.cx + drag.x, cy = pose.cy + drag.y); with(Grips) { drawGrips(p, DocInk, true, true, side ?: Grips.side(p, size, density)) } }
            }
        }
    }
}

/** A text box, chart or drawing: shown as words, kept in the file as it was. */
@Composable
internal fun WordNoteRow(state: WordEditorState, block: WordBlock, selected: Boolean, readOnly: Boolean) {
    val cs = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    Column(
        Modifier.fillMaxWidth().padding(vertical = 5.dp).border(1.dp, if (selected && !readOnly) DocInk else cs.outlineVariant, RoundedCornerShape(6.dp))
            .clickable(enabled = !readOnly) { focus.clearFocus(); state.selectedBlockId = block.id }.padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(block.note.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = cs.onSurface)
        if (!readOnly) Text("Kept in the file as it is. Kite can move or delete it, not edit it.", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
    }
}

// ---- lists -----------------------------------------------------------------------------------

/** The bullet or number in front of every list paragraph, by block id. */
internal fun listLabels(blocks: List<WordBlock>): Map<String, String> {
    val out = HashMap<String, String>()
    val counts = IntArray(10)
    for (b in blocks) {
        val level = b.indent.coerceIn(0, 9)
        val plain = b.tableId == null && b.imageId == null && b.note == null
        if (!plain || (b.style != BlockStyle.BULLET && b.style != BlockStyle.NUMBERED)) { counts.fill(0); continue }
        for (l in level + 1..9) counts[l] = 0
        out[b.id] = if (b.style == BlockStyle.BULLET) listOf("\u2022", "\u25E6", "\u25AA")[level % 3] else {
            val n = ++counts[level]
            when (level % 3) { 0 -> "$n."; 1 -> letters(n) + "."; else -> roman(n) + "." }
        }
    }
    return out
}

private fun letters(n: Int): String = generateSequence(n) { ((it - 1) / 26).takeIf { v -> v > 0 } }.map { 'a' + (it - 1) % 26 }.joinToString("").reversed()
private fun roman(n: Int): String {
    var rest = n
    return buildString { for ((v, s) in listOf(100 to "c", 90 to "xc", 50 to "l", 40 to "xl", 10 to "x", 9 to "ix", 5 to "v", 4 to "iv", 1 to "i")) while (rest >= v) { append(s); rest -= v } }
}

// ---- text ------------------------------------------------------------------------------------

private val BlockAlignment.text get() = when (this) { BlockAlignment.START -> TextAlign.Start; BlockAlignment.CENTER -> TextAlign.Center; BlockAlignment.END -> TextAlign.End; BlockAlignment.JUSTIFY -> TextAlign.Justify }

/** Sizes on screen for each style; a size chosen in points grows in the same proportion. */
private fun screenSize(style: BlockStyle) = when (style) { BlockStyle.TITLE -> 27f; BlockStyle.HEADING_1 -> 21f; BlockStyle.HEADING_2 -> 17f; BlockStyle.HEADING_3 -> 15.5f; else -> 15f }

@Composable
internal fun blockTextStyle(block: WordBlock, spacing: Float): TextStyle {
    val cs = MaterialTheme.colorScheme
    val size = screenSize(block.style)
    val m = spacing.coerceIn(1f, 2.2f)
    val base = when (block.style) { BlockStyle.TITLE -> KiteType.title; BlockStyle.HEADING_1, BlockStyle.HEADING_2, BlockStyle.HEADING_3 -> KiteType.heading; else -> KiteType.body }
    val largest = block.runs.maxOf { it.fontSizeSp ?: 0f } * size / defaultSizeForStyle(block.style)
    return base.copy(
        fontSize = size.sp,
        lineHeight = (maxOf(size, largest) * if (base == KiteType.body) m * 1.18f else m.coerceIn(1.18f, 1.4f)).sp,
        fontStyle = if (block.style == BlockStyle.QUOTE) FontStyle.Italic else FontStyle.Normal,
        textAlign = block.alignment.text,
        color = if (block.style == BlockStyle.QUOTE) cs.onSurfaceVariant else cs.onSurface,
    )
}

internal fun readable(color: Color, paper: Color, ink: Color): Color = color.readableOn(paper, ink)

internal fun familyOf(name: String?): FontFamily? = when {
    name == null -> null
    Regex("(?i)courier|consolas|mono|menlo").containsMatchIn(name) -> FontFamily.Monospace
    Regex("(?i)times|georgia|cambria|garamond|serif|palatino|book").containsMatchIn(name) && !name.contains("sans", true) -> FontFamily.Serif
    else -> FontFamily.SansSerif
}

internal fun styledText(
    runs: List<TextRun>, style: BlockStyle, paper: Color, ink: Color, query: String = "", matchCase: Boolean = false, active: Pair<Int, Int>? = null, links: Boolean = false, scale: Float = screenSize(style) / defaultSizeForStyle(style),
): AnnotatedString = buildAnnotatedString {
    val text = runs.joinToString("") { it.text }
    append(text)
    var pos = 0
    for (run in runs) {
        val end = pos + run.text.length
        if (end > pos && run.copy(text = "", extra = null) != TextRun()) {
            val behind = run.highlightArgb?.let { Color(it) }
            addStyle(
                SpanStyle(
                    fontWeight = if (run.bold) FontWeight.Bold else null,
                    fontStyle = if (run.italic) FontStyle.Italic else null,
                    textDecoration = listOfNotNull(TextDecoration.Underline.takeIf { run.underline || run.link != null }, TextDecoration.LineThrough.takeIf { run.strike }).takeIf { it.isNotEmpty() }?.let { TextDecoration.combine(it) },
                    color = when { run.colorArgb != null -> readable(Color(run.colorArgb!!), behind ?: paper, if ((behind ?: paper).luminance() > .4f) Color.Black else ink); behind != null -> if (behind.luminance() > .4f) Color(0xFF111110) else Color.White; else -> Color.Unspecified },
                    background = behind ?: Color.Unspecified,
                    fontSize = run.fontSizeSp?.let { (it * scale).sp } ?: if (run.script != TextScript.NORMAL) (screenSize(style) * .72f).sp else TextUnit.Unspecified,
                    baselineShift = when (run.script) { TextScript.SUPERSCRIPT -> BaselineShift.Superscript; TextScript.SUBSCRIPT -> BaselineShift.Subscript; TextScript.NORMAL -> null },
                    fontFamily = familyOf(run.fontFamily),
                ),
                pos, end,
            )
            val link = run.link?.let(Links::address)
            if (links && link != null) addLink(LinkAnnotation.Url(link), pos, end)
        }
        pos = end
    }
    // Addresses typed as plain text can be tapped too.
    if (links) {
        var at = 0
        val linked = runs.map { r -> (at until at + r.text.length).also { at += r.text.length } to (r.link != null) }.filter { it.second }.map { it.first }
        for ((range, url) in Links.find(text)) if (linked.none { range.first in it }) {
            addStyle(SpanStyle(textDecoration = TextDecoration.Underline), range.first, range.last + 1)
            addLink(LinkAnnotation.Url(url), range.first, range.last + 1)
        }
    }
    if (query.isNotEmpty()) {
        var from = text.indexOf(query, 0, !matchCase)
        while (from >= 0) {
            val end = from + query.length
            addStyle(SpanStyle(background = if (active == from to end) Color(0xFFFFB300) else Color(0xFFFFF59D), color = Color(0xFF111110)), from, end)
            from = text.indexOf(query, end, !matchCase)
        }
    }
}

@Composable
private fun Marker(label: String?, block: WordBlock, style: TextStyle) {
    if (block.indent > 0) Spacer(Modifier.width((block.indent * 22).dp))
    if (block.style == BlockStyle.QUOTE) Box(Modifier.padding(end = 10.dp).width(3.dp).fillMaxHeight().background(DocInk.copy(alpha = .7f)))
    if (label != null) Text(label, style = style.copy(textAlign = TextAlign.Start), modifier = Modifier.width(if (label.length > 2) 30.dp else 22.dp), maxLines = 1)
}

@Composable
internal fun WordBlockReadRow(block: WordBlock, label: String?, spacing: Float, query: String, matchCase: Boolean, active: Pair<Int, Int>?) {
    val style = blockTextStyle(block, spacing)
    if (block.text.isEmpty()) { Spacer(Modifier.height(10.dp)); return }
    val cs = MaterialTheme.colorScheme
    val text = remember(block.runs, block.style, query, matchCase, active, cs.surface) { styledText(block.runs, block.style, cs.surface, cs.onSurface, query, matchCase, active, links = true) }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(vertical = 2.dp), verticalAlignment = Alignment.Top) {
        Marker(label, block, style)
        Text(text, style = style, modifier = Modifier.weight(1f))
    }
}

@Composable
internal fun WordBlockEditorRow(state: WordEditorState, block: WordBlock, selected: Boolean, label: String?, query: String, active: Pair<Int, Int>?, onFocus: () -> Unit) {
    val text = block.text
    var field by remember(block.id) { mutableStateOf(TextFieldValue(text)) }
    // Only a change from outside goes into the field; [block] can be a letter behind while someone types quickly.
    if (field.text != text) state.textNow(block.id)?.takeIf { it != field.text }?.let { now -> field = TextFieldValue(now, TextRange(field.selection.start.coerceIn(0, now.length), field.selection.end.coerceIn(0, now.length))) }
    val requester = remember { FocusRequester() }
    val wanted = state.focusRequest?.takeIf { it.blockId == block.id }
    LaunchedEffect(wanted) {
        if (wanted == null) return@LaunchedEffect
        field = field.copy(selection = TextRange(wanted.at.coerceIn(0, field.text.length)))
        requester.requestFocus()
        state.focusRequest = null
    }
    val cs = MaterialTheme.colorScheme
    val style = blockTextStyle(block, state.meta.lineSpacing.multiplier)
    val styled = remember(block.runs, block.style, query, state.findMatchCase, active, cs.surface) { styledText(block.runs, block.style, cs.surface, cs.onSurface, query, state.findMatchCase, active) }
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).drawBehind {
            if (selected) drawRoundRect(DocInk, Offset(-8.dp.toPx(), 5.dp.toPx()), Size(2.dp.toPx(), (size.height - 10.dp.toPx()).coerceAtLeast(8f)), CornerRadius(2.dp.toPx()))
        }.padding(vertical = 3.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Marker(label, block, style)
        Box(Modifier.weight(1f)) {
            if (text.isEmpty()) {
                val hint = when (block.style) { BlockStyle.TITLE -> "Title"; BlockStyle.HEADING_1, BlockStyle.HEADING_2, BlockStyle.HEADING_3 -> "Heading"; BlockStyle.QUOTE -> "Quote"; else -> if (selected) "Start typing" else "" }
                Text(hint, style = style, color = cs.onSurfaceVariant.copy(alpha = .5f), modifier = Modifier.fillMaxWidth())
            }
            BasicTextField(
                value = field,
                onValueChange = { next ->
                    val before = field
                    field = next
                    if (next.text != before.text) {
                        if (next.text.count { it == '\n' } > before.text.count { it == '\n' }) state.typeNewLine(block.id, next.text) else state.updateBlockText(block.id, next.text)
                    }
                    if (state.selectedBlockId == block.id) state.moveCursor(next.selection.min, next.selection.max, typed = next.text != before.text)
                },
                textStyle = style,
                cursorBrush = SolidColor(DocInk),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                visualTransformation = { input -> TransformedText(if (input.text == styled.text) styled else input, OffsetMapping.Identity) },
                modifier = Modifier.fillMaxWidth().focusRequester(requester)
                    .onPreviewKeyEvent { e -> e.key == Key.Backspace && e.type == KeyEventType.KeyDown && field.selection.collapsed && field.selection.start == 0 && state.joinWithPrevious(block.id) }
                    .onFocusChanged { if (it.isFocused) { onFocus(); state.activeCell = null; state.moveCursor(field.selection.min, field.selection.max, typed = false) } },
            )
        }
    }
    // A tap in the editor places the cursor, so a link there gets a button of its own.
    if (selected) {
        val url = block.runs.firstNotNullOfOrNull { it.link?.let(Links::address) } ?: Links.find(block.text).firstOrNull()?.second
        var asking by remember { mutableStateOf<String?>(null) }
        asking?.let { LinkDialog(it) { asking = null } }
        if (url != null) TextButton({ asking = url }) { Text("Open link") }
    }
}

// ---- tables ----------------------------------------------------------------------------------

@Composable
internal fun WordTableView(state: WordEditorState, table: WordTable, blockId: String, selected: Boolean, readOnly: Boolean) {
    val cs = MaterialTheme.colorScheme
    val columns = table.rows.maxOf { r -> r.sumOf { it.span } }.coerceAtLeast(1)
    val shares = table.columnShares.takeIf { it.size == columns } ?: List(columns) { 1f }
    val total = shares.sum()
    Column(Modifier.fillMaxWidth().clickable(enabled = !readOnly) { state.selectedBlockId = blockId }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (selected && !readOnly) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AccentChip("Add row", selected = false, onClick = { state.addTableRow(table.id) })
            AccentChip("Add column", selected = false, onClick = { state.addTableColumn(table.id) })
            AccentChip("Remove row", selected = false, onClick = { state.deleteTableRow(table.id) })
            AccentChip("Remove column", selected = false, onClick = { state.deleteTableColumn(table.id) })
            AccentChip("Delete table", selected = false, onClick = { state.deleteTable(table.id) })
        }
        BoxWithConstraints {
            // Wide tables scroll sideways instead of squeezing words into slivers.
            val width = maxOf(maxWidth, (columns * 74).dp)
            Column(Modifier.horizontalScroll(rememberScrollState()).width(width).border(1.dp, if (selected && !readOnly) DocInk else cs.outline)) {
                table.rows.forEachIndexed { r, row ->
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                        var column = 0
                        row.forEachIndexed { c, cell ->
                            val share = (column until minOf(column + cell.span, columns)).sumOf { shares[it].toDouble() }.toFloat().coerceAtLeast(total / 100)
                            column += cell.span
                            val fill = cell.fillArgb?.let { Color(it) }
                            val paper = fill ?: cs.surface
                            val ink = if (fill == null) cs.onSurface else if (fill.luminance() > .4f) Color(0xFF16150F) else Color.White
                            Column(Modifier.weight(share).fillMaxHeight().background(paper).border(.5.dp, cs.outlineVariant).padding(horizontal = 8.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                val style = KiteType.body.copy(fontSize = 13.5.sp, lineHeight = 18.sp, color = ink, textAlign = cell.alignment.text)
                                val styled = remember(cell.runs, paper, ink) { styledText(cell.runs, BlockStyle.BODY, paper, ink, links = readOnly, scale = 13.5f / 11f) }
                                if (readOnly) { if (cell.text.isNotEmpty() || cell.imageIds.isEmpty()) Text(styled, style = style, modifier = Modifier.fillMaxWidth()) } else if (!cell.mergedAbove) {
                                    var field by remember(table.id, r, c) { mutableStateOf(TextFieldValue(cell.text)) }
                                    if (field.text != cell.text) state.cellNow(table.id, r, c)?.takeIf { it != field.text }?.let { now -> field = TextFieldValue(now, TextRange(field.selection.start.coerceIn(0, now.length))) }
                                    val requester = remember { FocusRequester() }
                                    val wanted = state.cellFocus == WordCell(table.id, r, c)
                                    LaunchedEffect(wanted) { if (wanted) { field = field.copy(selection = TextRange(field.text.length)); requester.requestFocus(); state.cellFocus = null } }
                                    BasicTextField(
                                        value = field,
                                        onValueChange = { next ->
                                            val changed = next.text != field.text
                                            field = next
                                            if (changed) state.updateTableCell(table.id, r, c, next.text)
                                            if (state.activeCell == WordCell(table.id, r, c)) state.moveCursor(next.selection.min, next.selection.max, typed = changed)
                                        },
                                        textStyle = style,
                                        cursorBrush = SolidColor(DocInk),
                                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                                        visualTransformation = { input -> TransformedText(if (input.text == styled.text) styled else input, OffsetMapping.Identity) },
                                        modifier = Modifier.fillMaxWidth().focusRequester(requester).onFocusChanged { if (it.isFocused) { state.selectedBlockId = blockId; state.activeCell = WordCell(table.id, r, c); state.moveCursor(field.selection.min, field.selection.max, typed = false) } },
                                    )
                                }
                                cell.imageIds.forEach { id -> state.document.image(id)?.let { img ->
                                    val part = ((img.widthEmu ?: 914_400L).toFloat() / (state.textWidthEmu * share / total)).coerceIn(.1f, 1f)
                                    // An exact size, because the row takes its height from what is in it.
                                    val wide = (width * (share / total) - 16.dp).coerceAtLeast(12.dp) * part
                                    val turned = Pose(0f, 0f, wide.value, wide.value / ratio(img), img.rotation); val fit = minOf(1f, wide.value / turned.bounds.width)
                                    Box(Modifier.size((turned.bounds.width * fit).dp, (turned.bounds.height * fit).dp), contentAlignment = Alignment.Center) { WordPicture(state.document, img, Modifier.requiredSize((turned.w * fit).dp, (turned.h * fit).dp).graphicsLayer { rotationZ = img.rotation }) }
                                } }
                            }
                        }
                    }
                }
            }
        }
    }
}
