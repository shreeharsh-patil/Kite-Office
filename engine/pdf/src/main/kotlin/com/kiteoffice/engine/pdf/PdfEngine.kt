package com.kiteoffice.engine.pdf

import com.tom_roush.pdfbox.util.Matrix
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.kiteoffice.core.document.Limits
import com.kiteoffice.core.document.PdfOperations
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDColor
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceRGB
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationText
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationTextMarkup
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDChoice
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDField
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDRadioButton
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.math.max
import kotlin.math.min

/**
 * PDF inspection, text extraction, search, annotation, AcroForm, encryption, merge/split,
 * and image/PNG conversion engine built on Apache-2.0 pdfbox-android + Android PdfRenderer.
 *
 * Zero WebView, zero INTERNET, atomic temp-file-and-rename writes for every mutating operation.
 */
object PdfEngine : PdfOperations {
    @Volatile
    private var initialized = false

    fun ensureInitialized(context: Context) {
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    PDFBoxResourceLoader.init(context.applicationContext)
                    initialized = true
                }
            }
        }
    }

    // ---- PdfOperations (ByteArray contract) --------------------------------------------------

    override fun pageCount(bytes: ByteArray): Int = loadBytes(bytes, null).use { it.numberOfPages }

    override fun extractText(bytes: ByteArray, page: Int): String = loadBytes(bytes, null).use { doc ->
        val index = validatePageIndex(page, doc.numberOfPages)
        val stripper = PDFTextStripper().apply {
            startPage = index + 1
            endPage = index + 1
        }
        stripper.getText(doc) ?: ""
    }

    override fun removePage(bytes: ByteArray, page: Int): ByteArray = loadBytes(bytes, null).use { doc ->
        if (doc.numberOfPages <= 1) {
            throw PdfException.InvalidPageRange("Cannot delete the only remaining page.")
        }
        val index = validatePageIndex(page, doc.numberOfPages)
        doc.removePage(index)
        doc.toByteArray()
    }

    override fun rotatePage(bytes: ByteArray, page: Int, clockwise: Boolean): ByteArray =
        loadBytes(bytes, null).use { doc ->
            val index = validatePageIndex(page, doc.numberOfPages)
            val pdPage = doc.getPage(index)
            val delta = if (clockwise) 90 else -90
            pdPage.rotation = ((pdPage.rotation + delta) % 360 + 360) % 360
            doc.toByteArray()
        }

    override fun reorderPages(bytes: ByteArray, order: List<Int>): ByteArray =
        loadBytes(bytes, null).use { src ->
            val count = src.numberOfPages
            if (order.size != count || order.toSet().size != count || order.any { it !in 0 until count }) {
                throw PdfException.InvalidPageRange("Reorder list must contain each page 1-$count exactly once.")
            }
            PDDocument().use { dst ->
                for (index in order) {
                    dst.importPage(src.getPage(index))
                }
                dst.toByteArray()
            }
        }

    override fun extractPages(bytes: ByteArray, pages: List<Int>): ByteArray =
        loadBytes(bytes, null).use { src ->
            if (pages.isEmpty()) throw PdfException.InvalidPageRange("Select at least one page to extract.")
            val count = src.numberOfPages
            PDDocument().use { dst ->
                for (index in pages) {
                    validatePageIndex(index, count)
                    dst.importPage(src.getPage(index))
                }
                dst.toByteArray()
            }
        }

    override fun merge(first: ByteArray, second: ByteArray): ByteArray {
        val doc1 = loadBytes(first, null)
        val doc2 = try {
            loadBytes(second, null)
        } catch (e: Exception) {
            runCatching { doc1.close() }
            throw e
        }
        val merged = PDDocument()
        return try {
            for (i in 0 until doc1.numberOfPages) merged.importPage(doc1.getPage(i))
            for (i in 0 until doc2.numberOfPages) merged.importPage(doc2.getPage(i))
            merged.toByteArray()
        } finally {
            runCatching { merged.close() }
            runCatching { doc2.close() }
            runCatching { doc1.close() }
        }
    }

    override fun stampText(bytes: ByteArray, page: Int, text: String, signed: Boolean): ByteArray =
        loadBytes(bytes, null).use { doc ->
            val index = validatePageIndex(page, doc.numberOfPages)
            val pdPage = doc.getPage(index)
            val box = pdPage.cropBox ?: pdPage.mediaBox ?: PDRectangle.A4
            val clean = PdfTextSanitizer.toWinAnsiSafe(text.trim())
            if (clean.isEmpty()) throw PdfException.InvalidPageRange("Stamp text cannot be empty.")
            val label = if (signed) "Signed: $clean" else clean
            val fontSize = 11f
            val x = box.lowerLeftX + 36f
            val y = box.lowerLeftY + 36f
            PDPageContentStream(doc, pdPage, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                cs.saveGraphicsState()
                if (signed) {
                    val width = (label.length * fontSize * 0.56f + 16f).coerceAtMost(box.width - 72f)
                    cs.setStrokingColor(0.10f, 0.11f, 0.09f)
                    cs.setNonStrokingColor(0.80f, 0.94f, 0.42f)
                    cs.setLineWidth(1f)
                    cs.addRect(x - 6f, y - 6f, width, fontSize + 14f)
                    cs.fill()
                    cs.addRect(x - 6f, y - 6f, width, fontSize + 14f)
                    cs.stroke()
                }
                cs.beginText()
                cs.setNonStrokingColor(0.10f, 0.11f, 0.09f)
                cs.setFont(if (signed) PDType1Font.HELVETICA_BOLD else PDType1Font.HELVETICA, fontSize)
                cs.newLineAtOffset(x, y)
                cs.showText(label.take(120))
                cs.endText()
                cs.restoreGraphicsState()
            }
            doc.toByteArray()
        }

    // ---- File-based inspection & search ------------------------------------------------------

    fun inspect(file: File, password: String? = null): Pair<PdfMetadata, List<PdfPageInfo>> =
        loadFile(file, password).use { doc ->
            val info = doc.documentInformation
            val meta = PdfMetadata(
                title = info?.title?.trim().orEmpty().ifBlank { file.nameWithoutExtension },
                author = info?.author?.trim().orEmpty(),
                subject = info?.subject?.trim().orEmpty(),
                keywords = info?.keywords?.trim().orEmpty(),
                creator = info?.creator?.trim().orEmpty(),
                producer = info?.producer?.trim().orEmpty(),
                pageCount = doc.numberOfPages,
                isEncrypted = doc.isEncrypted,
                fileSizeBytes = file.length(),
            )
            val pages = (0 until doc.numberOfPages).map { idx ->
                val page = doc.getPage(idx)
                val box = page.cropBox ?: page.mediaBox ?: PDRectangle.A4
                val rot = ((page.rotation % 360) + 360) % 360
                val swapped = rot == 90 || rot == 270
                PdfPageInfo(
                    index = idx,
                    widthPt = if (swapped) box.height else box.width,
                    heightPt = if (swapped) box.width else box.height,
                    rotationDegrees = rot,
                )
            }
            meta to pages
        }

    fun isEncrypted(file: File): Boolean {
        checkFileSize(file)
        return try {
            PDDocument.load(file).use { it.isEncrypted }
        } catch (_: InvalidPasswordException) {
            true
        } catch (_: Exception) {
            false
        }
    }

    fun extractText(file: File, pageIndex: Int, password: String? = null): String =
        loadFile(file, password).use { doc ->
            val idx = validatePageIndex(pageIndex, doc.numberOfPages)
            val stripper = PDFTextStripper().apply {
                startPage = idx + 1
                endPage = idx + 1
            }
            stripper.getText(doc) ?: ""
        }

    suspend fun search(
        file: File,
        query: String,
        password: String? = null,
        maxHits: Int = 200,
    ): List<PdfSearchHit> {
        if (query.isBlank()) return emptyList()
        return loadFile(file, password).use { doc ->
            val stripper = PDFTextStripper()
            val hits = ArrayList<PdfSearchHit>()
            for (i in 0 until doc.numberOfPages) {
                currentCoroutineContext().ensureActive()
                stripper.startPage = i + 1
                stripper.endPage = i + 1
                val text = try {
                    stripper.getText(doc) ?: ""
                } catch (_: Exception) {
                    ""
                }
                if (text.isNotEmpty()) {
                    hits.addAll(PdfSearchHelper.findHits(i, text, query))
                    if (hits.size >= maxHits) {
                        return@use hits.take(maxHits)
                    }
                }
            }
            hits
        }
    }

    // ---- File-based atomic mutations ---------------------------------------------------------

    fun rotatePages(
        file: File,
        pageIndices: Set<Int>,
        deltaDegrees: Int = 90,
        password: String? = null,
    ): File {
        if (pageIndices.isEmpty()) return file
        loadFile(file, password).use { doc ->
            for (idx in pageIndices) {
                validatePageIndex(idx, doc.numberOfPages)
                val page = doc.getPage(idx)
                page.rotation = ((page.rotation + deltaDegrees) % 360 + 360) % 360
            }
            return saveAtomically(doc, file)
        }
    }

    fun deletePages(file: File, pageIndices: Set<Int>, password: String? = null): File {
        if (pageIndices.isEmpty()) return file
        loadFile(file, password).use { doc ->
            val count = doc.numberOfPages
            val valid = pageIndices.sortedDescending()
            for (idx in valid) validatePageIndex(idx, count)
            if (valid.size >= count) {
                throw PdfException.InvalidPageRange("Cannot delete all pages. At least one page must remain.")
            }
            for (idx in valid) {
                doc.removePage(idx)
            }
            return saveAtomically(doc, file)
        }
    }

    fun reorderPages(file: File, newOrder: List<Int>, password: String? = null): File =
        loadFile(file, password).use { src ->
            val count = src.numberOfPages
            if (newOrder.size != count || newOrder.toSet().size != count || newOrder.any { it !in 0 until count }) {
                throw PdfException.InvalidPageRange("Reorder list must contain each page 1-$count exactly once.")
            }
            PDDocument().use { dst ->
                dst.documentInformation = src.documentInformation
                for (idx in newOrder) dst.importPage(src.getPage(idx))
                saveAtomically(dst, file)
            }
        }

    fun extractPages(
        source: File,
        pageIndices: List<Int>,
        destination: File,
        password: String? = null,
    ): File {
        if (pageIndices.isEmpty()) throw PdfException.InvalidPageRange("Select at least one page to extract.")
        return loadFile(source, password).use { src ->
            PDDocument().use { dst ->
                for (idx in pageIndices) {
                    validatePageIndex(idx, src.numberOfPages)
                    dst.importPage(src.getPage(idx))
                }
                saveAtomically(dst, destination)
            }
        }
    }

    fun mergePdfs(
        sources: List<File>,
        destination: File,
        passwords: Map<File, String> = emptyMap(),
    ): File {
        if (sources.isEmpty()) throw PdfException.InvalidPageRange("Select at least one PDF to merge.")
        val opened = ArrayList<PDDocument>(sources.size)
        val merged = PDDocument()
        return try {
            for (source in sources) {
                val doc = loadFile(source, passwords[source])
                opened.add(doc)
                for (i in 0 until doc.numberOfPages) {
                    merged.importPage(doc.getPage(i))
                }
            }
            if (merged.numberOfPages == 0) {
                throw PdfException.InvalidPageRange("Selected PDFs contain no pages.")
            }
            saveAtomically(merged, destination)
        } finally {
            runCatching { merged.close() }
            for (doc in opened) runCatching { doc.close() }
        }
    }

    fun splitByRanges(
        source: File,
        groups: List<List<Int>>,
        outputDir: File,
        baseName: String,
        password: String? = null,
    ): List<File> {
        if (groups.isEmpty()) throw PdfException.InvalidPageRange("Provide at least one page range group.")
        if (!outputDir.exists()) outputDir.mkdirs()
        return loadFile(source, password).use { src ->
            groups.mapIndexed { partIdx, pageIndices ->
                if (pageIndices.isEmpty()) {
                    throw PdfException.InvalidPageRange("Split part ${partIdx + 1} has no pages.")
                }
                val outFile = uniqueFile(outputDir, "${baseName}_part${partIdx + 1}", "pdf")
                PDDocument().use { dst ->
                    for (idx in pageIndices) {
                        validatePageIndex(idx, src.numberOfPages)
                        dst.importPage(src.getPage(idx))
                    }
                    saveAtomically(dst, outFile)
                }
            }
        }
    }

    fun splitSinglePages(
        source: File,
        outputDir: File,
        baseName: String,
        password: String? = null,
    ): List<File> {
        if (!outputDir.exists()) outputDir.mkdirs()
        return loadFile(source, password).use { src ->
            (0 until src.numberOfPages).map { idx ->
                val outFile = uniqueFile(outputDir, "${baseName}_page${idx + 1}", "pdf")
                PDDocument().use { dst ->
                    dst.importPage(src.getPage(idx))
                    saveAtomically(dst, outFile)
                }
            }
        }
    }

    fun applyAnnotations(
        file: File,
        annotations: List<PdfAnnotationDraft>,
        password: String? = null,
    ): File {
        if (annotations.isEmpty()) return file
        return loadFile(file, password).use { doc ->
            for (ann in annotations) {
                if (ann.pageIndex !in 0 until doc.numberOfPages) continue
                val page = doc.getPage(ann.pageIndex)
                when (ann) {
                    is PdfAnnotationDraft.Highlight -> drawHighlight(doc, page, ann)
                    is PdfAnnotationDraft.InkStroke -> drawInkStroke(doc, page, ann)
                    is PdfAnnotationDraft.TextNote -> drawTextNote(doc, page, ann)
                    is PdfAnnotationDraft.SignatureStamp -> drawSignatureStamp(doc, page, ann)
                }
            }
            saveAtomically(doc, file)
        }
    }

    // ---- AcroForms ---------------------------------------------------------------------------

    fun readFormFields(file: File, password: String? = null): List<PdfFormField> =
        loadFile(file, password).use { doc ->
            val form: PDAcroForm = doc.documentCatalog?.acroForm ?: return@use emptyList()
            val out = ArrayList<PdfFormField>()
            for (field in form.fieldTree) {
                val mapped = mapFormField(field) ?: continue
                out.add(mapped)
            }
            out
        }

    fun fillFormFields(
        file: File,
        textUpdates: Map<String, String>,
        checkboxUpdates: Map<String, Boolean>,
        password: String? = null,
    ): File = loadFile(file, password).use { doc ->
        val form = doc.documentCatalog?.acroForm
            ?: throw PdfException.Malformed("This PDF does not contain fillable form fields.")
        for (field in form.fieldTree) {
            val name = field.fullyQualifiedName ?: continue
            if (field.isReadOnly) continue
            when (field) {
                is PDCheckBox -> {
                    val checked = checkboxUpdates[name] ?: continue
                    if (checked) field.check() else field.unCheck()
                }
                is PDTextField -> {
                    val newVal = textUpdates[name] ?: continue
                    field.setValue(PdfTextSanitizer.toWinAnsiSafe(newVal))
                }
                is PDChoice -> {
                    val newVal = textUpdates[name] ?: continue
                    if (newVal.isNotEmpty()) field.setValue(newVal)
                }
                is PDRadioButton -> {
                    val newVal = textUpdates[name] ?: continue
                    if (newVal.isNotEmpty()) field.setValue(newVal)
                }
            }
        }
        runCatching { form.setNeedAppearances(true) }
        saveAtomically(doc, file)
    }

    // ---- Security (AES-256 protect / unlock) -------------------------------------------------

    fun protectPdf(
        file: File,
        userPassword: String,
        ownerPassword: String = userPassword,
        currentPassword: String? = null,
    ): File {
        if (userPassword.isEmpty()) throw PdfException.InvalidPassword("Enter a password to protect this PDF.")
        return loadFile(file, currentPassword).use { doc ->
            val permission = AccessPermission()
            val policy = StandardProtectionPolicy(ownerPassword, userPassword, permission).apply {
                encryptionKeyLength = 256
                permissions = permission
            }
            doc.protect(policy)
            saveAtomically(doc, file)
        }
    }

    fun unlockPdf(file: File, password: String): File =
        loadFile(file, password).use { doc ->
            doc.isAllSecurityToBeRemoved = true
            saveAtomically(doc, file)
        }

    /** Writes a decrypted temporary copy for Android PdfRenderer without mutating the source file. */
    fun decryptToTempCopy(source: File, password: String, destination: File): File =
        loadFile(source, password).use { doc ->
            doc.isAllSecurityToBeRemoved = true
            saveAtomically(doc, destination)
        }

    // ---- Creation & Conversion ---------------------------------------------------------------

    fun createBlankPdf(destination: File, title: String = "Untitled PDF", pageCount: Int = 1): File {
        val count = pageCount.coerceIn(1, 50)
        PDDocument().use { doc ->
            doc.documentInformation.title = title
            doc.documentInformation.creator = "KiteOffice"
            repeat(count) {
                doc.addPage(PDPage(PDRectangle.A4))
            }
            return saveAtomically(doc, destination)
        }
    }

    fun imagesToPdf(imageFiles: List<File>, destination: File): File {
        if (imageFiles.isEmpty()) throw PdfException.InvalidPageRange("Select at least one image to convert.")
        PDDocument().use { doc ->
            for (imgFile in imageFiles) {
                if (!imgFile.isFile) continue
                val jpegBytes = decodeAndCompressForPdf(imgFile)
                    ?: throw PdfException.Malformed("Could not decode image: ${imgFile.name}")
                val bitmapBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size, bitmapBounds)
                val imgW = bitmapBounds.outWidth.coerceAtLeast(1).toFloat()
                val imgH = bitmapBounds.outHeight.coerceAtLeast(1).toFloat()

                val pageRect = if (imgW > imgH) {
                    PDRectangle(PDRectangle.A4.height, PDRectangle.A4.width)
                } else {
                    PDRectangle.A4
                }
                val page = PDPage(pageRect)
                doc.addPage(page)

                val margin = 24f
                val availW = pageRect.width - margin * 2
                val availH = pageRect.height - margin * 2
                val scale = min(availW / imgW, availH / imgH)
                val drawW = imgW * scale
                val drawH = imgH * scale
                val drawX = (pageRect.width - drawW) / 2f
                val drawY = (pageRect.height - drawH) / 2f

                val pdImage = PDImageXObject.createFromByteArray(doc, jpegBytes, imgFile.name)
                PDPageContentStream(doc, page).use { cs ->
                    cs.drawImage(pdImage, drawX, drawY, drawW, drawH)
                }
            }
            if (doc.numberOfPages == 0) {
                throw PdfException.InvalidPageRange("No readable images were selected.")
            }
            return saveAtomically(doc, destination)
        }
    }

    fun exportPageToPng(
        file: File,
        pageIndex: Int,
        destination: File,
        targetWidthPx: Int = 1600,
    ): File {
        if (!file.isFile) throw PdfException.IoFailure("PDF file not found.")
        val pfd = try {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        } catch (e: IOException) {
            throw PdfException.IoFailure("Could not open ${file.name}.", e)
        }
        val renderer = try {
            PdfRenderer(pfd)
        } catch (e: SecurityException) {
            runCatching { pfd.close() }
            throw PdfException.PasswordRequired(cause = e)
        } catch (e: Exception) {
            runCatching { pfd.close() }
            throw PdfException.Malformed(cause = e)
        }
        return try {
            val idx = validatePageIndex(pageIndex, renderer.pageCount)
            renderer.openPage(idx).use { page ->
                val (w, h) = PdfCacheBudget.computeRenderSize(
                    pageWidthPt = page.width.toFloat(),
                    pageHeightPt = page.height.toFloat(),
                    requestedWidthPx = targetWidthPx,
                )
                val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(Color.WHITE)
                try {
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    PdfAtomicFileWriter.writeWithTempAndRename(destination) { tmp ->
                        FileOutputStream(tmp).use { out ->
                            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                                throw PdfException.IoFailure("PNG compression failed.")
                            }
                            out.flush()
                        }
                    }
                } finally {
                    bitmap.recycle()
                }
            }
        } finally {
            runCatching { renderer.close() }
            runCatching { pfd.close() }
        }
    }

    // ---- Internal helpers --------------------------------------------------------------------

    // Everything is drawn on the page as it is seen, so it also lands right on pages that were turned.

    private fun drawHighlight(doc: PDDocument, page: PDPage, ann: PdfAnnotationDraft.Highlight) {
        val (r, g, b) = argbToRgbFloats(ann.colorArgb)
        val size = PdfMarkup.uprightSize(page)
        val box = PdfCoordinateMapper.normalizedRectToPdf(ann.rect, size.first, size.second)
        val w = max(box[2], 2f); val h = max(box[3], 2f)
        PdfMarkup.stamp(doc, page) { cs, _, _ ->
            cs.setGraphicsStateParameters(PDExtendedGraphicsState().apply { setNonStrokingAlphaConstant(ann.opacity.coerceIn(0.1f, 0.85f)) })
            cs.setNonStrokingColor(r, g, b)
            cs.addRect(box[0], box[1], w, h)
            cs.fill()
        }
        // Also store a standards-compliant highlight annotation entry for external PDF readers.
        runCatching {
            val at = PdfMarkup.stored(page, box[0], box[1], w, h)
            page.annotations.add(
                PDAnnotationTextMarkup(PDAnnotationTextMarkup.SUB_TYPE_HIGHLIGHT).apply {
                    rectangle = at
                    quadPoints = floatArrayOf(at.lowerLeftX, at.upperRightY, at.upperRightX, at.upperRightY, at.lowerLeftX, at.lowerLeftY, at.upperRightX, at.lowerLeftY)
                    color = PDColor(floatArrayOf(r, g, b), PDDeviceRGB.INSTANCE)
                    contents = "Highlight"
                },
            )
        }
    }

    private fun drawInkStroke(doc: PDDocument, page: PDPage, ann: PdfAnnotationDraft.InkStroke) {
        if (ann.points.size < 2) return
        val (r, g, b) = argbToRgbFloats(ann.colorArgb)
        PdfMarkup.stamp(doc, page) { cs, w, h ->
            cs.setStrokingColor(r, g, b)
            cs.setLineWidth(ann.strokeWidthPt.coerceIn(0.5f, 16f))
            cs.setLineCapStyle(1)
            cs.setLineJoinStyle(1)
            ann.points.forEachIndexed { i, p -> if (i == 0) cs.moveTo(p.x * w, (1 - p.y) * h) else cs.lineTo(p.x * w, (1 - p.y) * h) }
            cs.stroke()
        }
    }

    private fun drawTextNote(doc: PDDocument, page: PDPage, ann: PdfAnnotationDraft.TextNote) {
        val (r, g, b) = argbToRgbFloats(ann.colorArgb)
        val size = PdfMarkup.uprightSize(page)
        val box = PdfCoordinateMapper.noteBox(ann, size.first, size.second)
        val bottom = size.second - box[1] - box[3]
        // A visible label, plus a standard sticky note that carries the full message.
        PdfMarkup.stamp(doc, page) { cs, _, _ ->
            cs.setNonStrokingColor(r, g, b)
            cs.addRect(box[0], bottom, box[2], box[3])
            cs.fill()
            cs.beginText()
            cs.setNonStrokingColor(1f, 1f, 1f)
            cs.setFont(PDType1Font.HELVETICA_BOLD, 8.5f)
            cs.newLineAtOffset(box[0] + 6f, bottom + 6f)
            cs.showText(PdfCoordinateMapper.noteLabel(ann))
            cs.endText()
        }
        runCatching {
            page.annotations.add(
                PDAnnotationText().apply {
                    rectangle = PdfMarkup.stored(page, box[0], bottom, 20f, 20f)
                    contents = PdfTextSanitizer.toWinAnsiSafe(ann.text.trim())
                    titlePopup = PdfTextSanitizer.toWinAnsiSafe(ann.title.trim().ifBlank { "Note" })
                    color = PDColor(floatArrayOf(r, g, b), PDDeviceRGB.INSTANCE)
                },
            )
        }
    }

    private fun drawSignatureStamp(doc: PDDocument, page: PDPage, ann: PdfAnnotationDraft.SignatureStamp) {
        if (ann.pngBytes.isEmpty()) return
        val picture = PDImageXObject.createFromByteArray(doc, ann.pngBytes, "signature_${ann.id}.png")
        PdfMarkup.stamp(doc, page) { cs, pageW, pageH ->
            val w = max(ann.rect.width * pageW, 4f); val h = max(ann.rect.height * pageH, 4f)
            val cx = (ann.rect.left + ann.rect.right) / 2 * pageW; val cy = (1 - (ann.rect.top + ann.rect.bottom) / 2) * pageH
            // PDF angles run the other way round.
            cs.transform(Matrix.getRotateInstance(Math.toRadians(-ann.rotation.toDouble()), cx, cy))
            cs.drawImage(picture, -w / 2, -h / 2, w, h)
        }
    }

    private fun mapFormField(field: PDField): PdfFormField? {
        val name = field.fullyQualifiedName?.takeIf { it.isNotBlank() } ?: return null
        val label = field.alternateFieldName?.takeIf { it.isNotBlank() }
            ?: field.partialName?.takeIf { it.isNotBlank() }
            ?: name
        return when (field) {
            is PDCheckBox -> PdfFormField(
                name = name,
                label = label,
                type = PdfFieldType.CHECKBOX,
                value = field.valueAsString.orEmpty(),
                checked = field.isChecked,
                readOnly = field.isReadOnly,
                required = field.isRequired,
            )
            is PDTextField -> PdfFormField(
                name = name,
                label = label,
                type = PdfFieldType.TEXT,
                value = field.valueAsString.orEmpty(),
                readOnly = field.isReadOnly,
                required = field.isRequired,
                multiline = field.isMultiline,
            )
            is PDChoice -> PdfFormField(
                name = name,
                label = label,
                type = PdfFieldType.CHOICE,
                value = field.valueAsString.orEmpty(),
                options = field.options ?: emptyList(),
                readOnly = field.isReadOnly,
                required = field.isRequired,
            )
            is PDRadioButton -> PdfFormField(
                name = name,
                label = label,
                type = PdfFieldType.RADIO,
                value = field.valueAsString.orEmpty(),
                options = field.onValues?.toList().orEmpty(),
                readOnly = field.isReadOnly,
                required = field.isRequired,
            )
            else -> null
        }
    }

    private fun decodeAndCompressForPdf(file: File): ByteArray? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val maxDim = 2200
        var sampleSize = 1
        while (bounds.outWidth / sampleSize > maxDim || bounds.outHeight / sampleSize > maxDim) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val bitmap = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
        return try {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
            out.toByteArray()
        } finally {
            bitmap.recycle()
        }
    }

    internal fun loadFile(file: File, password: String?): PDDocument {
        if (!file.isFile) throw PdfException.IoFailure("PDF file not found: ${file.name}")
        checkFileSize(file)
        return try {
            if (password.isNullOrEmpty()) {
                PDDocument.load(file)
            } else {
                PDDocument.load(file, password)
            }
        } catch (e: InvalidPasswordException) {
            if (password.isNullOrEmpty()) {
                throw PdfException.PasswordRequired(cause = e)
            } else {
                throw PdfException.InvalidPassword(cause = e)
            }
        } catch (e: IOException) {
            throw PdfException.Malformed("Could not parse ${file.name}: ${e.message ?: "malformed PDF"}", e)
        } catch (e: Exception) {
            throw PdfException.Malformed("Could not open ${file.name}: ${e.message ?: "unexpected error"}", e)
        }
    }

    private fun loadBytes(bytes: ByteArray, password: String?): PDDocument {
        if (bytes.size.toLong() > Limits.MAX_DOCUMENT_BYTES) throw PdfException.Oversized()
        if (bytes.isEmpty()) throw PdfException.Malformed("PDF data is empty.")
        return try {
            if (password.isNullOrEmpty()) {
                PDDocument.load(bytes)
            } else {
                PDDocument.load(bytes, password)
            }
        } catch (e: InvalidPasswordException) {
            if (password.isNullOrEmpty()) {
                throw PdfException.PasswordRequired(cause = e)
            } else {
                throw PdfException.InvalidPassword(cause = e)
            }
        } catch (e: IOException) {
            throw PdfException.Malformed("Could not parse PDF data: ${e.message ?: "malformed PDF"}", e)
        } catch (e: Exception) {
            throw PdfException.Malformed("Could not open PDF data: ${e.message ?: "unexpected error"}", e)
        }
    }

    internal fun saveAtomically(doc: PDDocument, target: File): File =
        PdfAtomicFileWriter.writeWithTempAndRename(target) { tmp ->
            doc.save(tmp)
        }

    private fun PDDocument.toByteArray(): ByteArray {
        val out = ByteArrayOutputStream()
        save(out)
        val bytes = out.toByteArray()
        if (bytes.size.toLong() > Limits.MAX_DOCUMENT_BYTES) throw PdfException.Oversized()
        return bytes
    }

    private fun checkFileSize(file: File) {
        if (file.length() > Limits.MAX_DOCUMENT_BYTES) throw PdfException.Oversized()
    }

    private fun validatePageIndex(index: Int, pageCount: Int): Int {
        if (index !in 0 until pageCount) {
            throw PdfException.InvalidPageRange("Page ${index + 1} is outside 1-$pageCount.")
        }
        return index
    }

    private fun argbToRgbFloats(argb: Int): Triple<Float, Float, Float> {
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        return Triple(r, g, b)
    }

    private fun uniqueFile(dir: File, base: String, ext: String): File {
        var candidate = File(dir, "$base.$ext")
        var n = 2
        while (candidate.exists()) {
            candidate = File(dir, "${base}_$n.$ext")
            n++
        }
        return candidate
    }
}
