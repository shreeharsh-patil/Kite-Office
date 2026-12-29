package com.kiteoffice.feature.home

import android.media.ExifInterface
import android.graphics.Matrix
import android.graphics.Bitmap
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.kiteoffice.core.document.DocumentException
import com.kiteoffice.core.document.DocumentKind
import com.kiteoffice.engine.office.BlockAlignment
import com.kiteoffice.engine.office.BlockStyle
import com.kiteoffice.engine.office.Cell
import com.kiteoffice.engine.office.CellAlign
import com.kiteoffice.engine.office.CellKey
import com.kiteoffice.engine.office.CellStyle
import com.kiteoffice.engine.office.Deck
import com.kiteoffice.engine.office.PresentationEngine
import com.kiteoffice.engine.office.Sheet
import com.kiteoffice.engine.office.Slide
import com.kiteoffice.engine.office.SlideBlock
import com.kiteoffice.engine.office.SlideThemes
import com.kiteoffice.engine.office.SpreadsheetEngine
import com.kiteoffice.engine.office.TextRun
import com.kiteoffice.engine.office.WordBlock
import com.kiteoffice.engine.office.WordDocument
import com.kiteoffice.engine.office.WordEngine
import com.kiteoffice.engine.office.Workbook
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal object HomeTemplates {
    private val wordEngine = WordEngine()
    private val sheetEngine = SpreadsheetEngine()
    private val slidesEngine = PresentationEngine()

    fun generateBlank(kind: DocumentKind, extension: String, title: String): ByteArray = when (kind) {
        DocumentKind.WORD -> wordEngine.save(extension, wordEngine.create(DocumentKind.WORD, title))
        DocumentKind.SHEET -> sheetEngine.save(extension, sheetEngine.create(DocumentKind.SHEET, title))
        DocumentKind.SLIDES -> slidesEngine.save(extension, slidesEngine.create(DocumentKind.SLIDES, title))
        DocumentKind.PDF -> createBlankPdf(title)
        DocumentKind.UNKNOWN -> throw DocumentException("Unsupported document type: $extension")
    }

    fun generateTemplate(template: DocTemplate, title: String): ByteArray = when (template.id) {
        TemplateId.BLANK_WORD -> wordEngine.save(
            "docx",
            WordDocument(
                title = title,
                blocks = listOf(
                    WordBlock(style = BlockStyle.TITLE, runs = listOf(TextRun(title, bold = true))),
                    WordBlock(style = BlockStyle.BODY, runs = listOf(TextRun(""))),
                ),
            ),
        )

        TemplateId.RESUME_WORD -> wordEngine.save("docx", buildResumeDoc(title))
        TemplateId.STUDY_NOTES_WORD -> wordEngine.save("docx", buildStudyNotesDoc(title))
        TemplateId.LETTER_WORD -> wordEngine.save("docx", buildLetterDoc(title))
        TemplateId.REPORT_WORD -> wordEngine.save("docx", buildReportDoc(title))
        TemplateId.MEETING_NOTES_WORD -> wordEngine.save("docx", buildMeetingNotesDoc(title))
        TemplateId.BLANK_SHEET -> sheetEngine.save("xlsx", sheetEngine.create(DocumentKind.SHEET, title))
        TemplateId.BUDGET_SHEET -> sheetEngine.save("xlsx", buildBudgetWorkbook(title))
        TemplateId.PROJECT_TRACKER_SHEET -> sheetEngine.save("xlsx", buildProjectTrackerWorkbook(title))
        TemplateId.BLANK_SLIDES -> slidesEngine.save("pptx", slidesEngine.create(DocumentKind.SLIDES, title))
        TemplateId.PITCH_DECK_SLIDES -> slidesEngine.save("pptx", buildPitchDeck(title))
        TemplateId.STATUS_UPDATE_SLIDES -> slidesEngine.save("pptx", buildStatusUpdateDeck(title))
        TemplateId.BLANK_PDF -> createBlankPdf(title)
        TemplateId.PDF_FROM_IMAGES -> throw DocumentException("Select one or more images to generate a PDF")
    }

    private fun buildResumeDoc(title: String): WordDocument = WordDocument(
        title = title,
        blocks = listOf(
            WordBlock(style = BlockStyle.TITLE, runs = listOf(TextRun("Your Full Name", bold = true))),
            WordBlock(style = BlockStyle.BODY, runs = listOf(TextRun("City, Country  ·  email@example.com  ·  +1 000 000 0000"))),
            WordBlock(style = BlockStyle.HEADING_1, runs = listOf(TextRun("Professional Summary", bold = true))),
            WordBlock(style = BlockStyle.BODY, runs = listOf(TextRun("Concise 2–3 sentence highlight of your experience, core strengths, and measurable outcomes."))),
            WordBlock(style = BlockStyle.HEADING_1, runs = listOf(TextRun("Experience", bold = true))),
            WordBlock(style = BlockStyle.HEADING_2, runs = listOf(TextRun("Role Title — Company Name (2022–Present)", bold = true))),
            WordBlock(style = BlockStyle.BULLET, runs = listOf(TextRun("Delivered key project outcome with quantified impact."))),
            WordBlock(style = BlockStyle.BULLET, runs = listOf(TextRun("Led collaboration across engineering, design, and stakeholders."))),
            WordBlock(style = BlockStyle.HEADING_1, runs = listOf(TextRun("Education", bold = true))),
            WordBlock(style = BlockStyle.BODY, runs = listOf(TextRun("Degree, University Name · Graduation Year"))),
            WordBlock(style = BlockStyle.HEADING_1, runs = listOf(TextRun("Skills", bold = true))),
            WordBlock(style = BlockStyle.BODY, runs = listOf(TextRun("Skill One  ·  Skill Two  ·  Skill Three  ·  Skill Four"))),
        ),
    )

    private fun buildStudyNotesDoc(title: String): WordDocument {
        val date = SimpleDateFormat("d MMMM yyyy", Locale.getDefault()).format(Date())
        return WordDocument(
            title = title,
            blocks = listOf(
                WordBlock(style = BlockStyle.TITLE, runs = listOf(TextRun(title, bold = true))),
                WordBlock(style = BlockStyle.BODY, runs = listOf(TextRun("Course / Topic  ·  $date", italic = true))),
                WordBlock(style = BlockStyle.HEADING_1, runs = listOf(TextRun("Key Concepts", bold = true))),
                WordBlock(style = BlockStyle.BULLET, runs = listOf(TextRun("Core term", bold = true), TextRun(" — short definition and example."))),
                WordBlock(style = BlockStyle.BULLET, runs = listOf(TextRun("Formula / framework", bold = true), TextRun(" — when and why to apply it."))),
                WordBlock(style = BlockStyle.HEADING_1, runs = listOf(TextRun("Lecture Notes", bold = true))),
                WordBlock(style = BlockStyle.BODY, runs = listOf(TextRun("Capture main ideas, worked examples, and questions to revisit."))),
                WordBlock(style = BlockStyle.HEADING_1, runs = listOf(TextRun("Review Questions", bold = true))),
                WordBlock(style = BlockStyle.NUMBERED, runs = listOf(TextRun("What is the main takeaway from this chapter?"))),
                WordBlock(style = BlockStyle.NUMBERED, runs = listOf(TextRun("How does this connect to prior topics?"))),
            ),
        )
    }

    private fun buildLetterDoc(title: String): WordDocument {
        val date = SimpleDateFormat("d MMMM yyyy", Locale.getDefault()).format(Date())
        return WordDocument(
            title = title,
            blocks = listOf(
                WordBlock(style = BlockStyle.BODY, runs = listOf(TextRun(date))),
                WordBlock(style = BlockStyle.BODY, runs = listOf(TextRun("Recipient Name\nOrganization\nStreet Address"))),
                WordBlock(style = BlockStyle.HEADING_2, runs = listOf(TextRun("Subject: $title", bold = true))),
                WordBlock(style = BlockStyle.BODY, runs = listOf(TextRun("Dear Recipient,"))),
                WordBlock(style = BlockStyle.BODY, runs = listOf(TextRun("Open with the purpose of your letter clearly and politely in one concise paragraph."))),
                WordBlock(style = BlockStyle.BODY, runs = listOf(TextRun("Share supporting details, relevant dates, or requested next steps here."))),
                WordBlock(style = BlockStyle.BODY, runs = listOf(TextRun("Thank you for your time and consideration."))),
                WordBlock(style = BlockStyle.BODY, runs = listOf(TextRun("Sincerely,\nYour Name"))),
            ),
        )
    }

    private fun buildReportDoc(title: String): WordDocument {
        val date = SimpleDateFormat("d MMMM yyyy", Locale.getDefault()).format(Date())
        return WordDocument(
            title = title,
            blocks = listOf(
                WordBlock(style = BlockStyle.TITLE, runs = listOf(TextRun(title, bold = true))),
                WordBlock(style = BlockStyle.BODY, runs = listOf(TextRun("Prepared on $date · Confidential Draft", italic = true))),
                WordBlock(style = BlockStyle.HEADING_1, runs = listOf(TextRun("Executive Summary", bold = true))),
                WordBlock(style = BlockStyle.BODY, runs = listOf(TextRun("Summarize the goal, headline finding, and recommended decision in two to three crisp sentences."))),
                WordBlock(style = BlockStyle.HEADING_1, runs = listOf(TextRun("Key Findings", bold = true))),
                WordBlock(style = BlockStyle.BULLET, runs = listOf(TextRun("Primary metric or observation", bold = true), TextRun(" — replace with evidence and context."))),
                WordBlock(style = BlockStyle.BULLET, runs = listOf(TextRun("Constraint or risk", bold = true), TextRun(" — note assumptions and trade-offs."))),
                WordBlock(style = BlockStyle.BULLET, runs = listOf(TextRun("Opportunity", bold = true), TextRun(" — quantify expected impact if pursued."))),
                WordBlock(style = BlockStyle.HEADING_1, runs = listOf(TextRun("Recommendation", bold = true))),
                WordBlock(style = BlockStyle.QUOTE, runs = listOf(TextRun("Highlight the single most important takeaway or stakeholder quote here.", italic = true))),
                WordBlock(style = BlockStyle.HEADING_2, runs = listOf(TextRun("Next Steps", bold = true))),
                WordBlock(style = BlockStyle.NUMBERED, runs = listOf(TextRun("Confirm scope and owner by end of week."))),
                WordBlock(style = BlockStyle.NUMBERED, runs = listOf(TextRun("Deliver milestone review with updated figures."))),
                WordBlock(style = BlockStyle.BODY, alignment = BlockAlignment.START, runs = listOf(TextRun(""))),
            ),
        )
    }

    private fun buildMeetingNotesDoc(title: String): WordDocument {
        val date = SimpleDateFormat("EEE, d MMM yyyy", Locale.getDefault()).format(Date())
        return WordDocument(
            title = title,
            blocks = listOf(
                WordBlock(style = BlockStyle.TITLE, runs = listOf(TextRun(title, bold = true))),
                WordBlock(style = BlockStyle.BODY, runs = listOf(TextRun("Date: ", bold = true), TextRun(date))),
                WordBlock(style = BlockStyle.BODY, runs = listOf(TextRun("Attendees: ", bold = true), TextRun("Add names"))),
                WordBlock(style = BlockStyle.HEADING_1, runs = listOf(TextRun("Agenda", bold = true))),
                WordBlock(style = BlockStyle.NUMBERED, runs = listOf(TextRun("Quick status check (5 min)"))),
                WordBlock(style = BlockStyle.NUMBERED, runs = listOf(TextRun("Main discussion topic (20 min)"))),
                WordBlock(style = BlockStyle.NUMBERED, runs = listOf(TextRun("Decisions & owners (5 min)"))),
                WordBlock(style = BlockStyle.HEADING_1, runs = listOf(TextRun("Notes", bold = true))),
                WordBlock(style = BlockStyle.BULLET, runs = listOf(TextRun("Capture key context and open questions here."))),
                WordBlock(style = BlockStyle.HEADING_1, runs = listOf(TextRun("Decisions Made", bold = true))),
                WordBlock(style = BlockStyle.BULLET, runs = listOf(TextRun("Decision 1 — owner & rationale"))),
                WordBlock(style = BlockStyle.HEADING_1, runs = listOf(TextRun("Action Items", bold = true))),
                WordBlock(style = BlockStyle.BULLET, runs = listOf(TextRun("[ ] Follow-up task — Owner — Due date"))),
            ),
        )
    }

    private fun buildBudgetWorkbook(title: String): Workbook {
        val headerStyle = CellStyle(
            bold = true,
            backgroundArgb = 0xFF1A1D16.toInt(),
            foregroundArgb = 0xFFCBEF6B.toInt(),
            align = CellAlign.LEFT,
        )
        val headerRight = headerStyle.copy(align = CellAlign.RIGHT)
        val money = CellStyle(numberFormat = "#,##0.00", align = CellAlign.RIGHT)
        val totalLabel = CellStyle(bold = true, backgroundArgb = 0xFFE9E2D6.toInt())
        val totalMoney = CellStyle(bold = true, backgroundArgb = 0xFFE9E2D6.toInt(), numberFormat = "#,##0.00", align = CellAlign.RIGHT)

        val cells = linkedMapOf<CellKey, Cell>(
            CellKey(0, 0) to Cell("Category", style = headerStyle),
            CellKey(0, 1) to Cell("Planned", style = headerRight),
            CellKey(0, 2) to Cell("Actual", style = headerRight),
            CellKey(0, 3) to Cell("Variance", style = headerRight),
            CellKey(0, 4) to Cell("Notes", style = headerStyle),
        )
        val rows = listOf(
            Triple("Housing", "1800", "1800"),
            Triple("Groceries", "550", "492"),
            Triple("Utilities", "210", "228"),
            Triple("Transport", "180", "145"),
            Triple("Health", "120", "120"),
            Triple("Savings", "600", "650"),
        )
        rows.forEachIndexed { idx, (label, planned, actual) ->
            val r = idx + 1
            val excelRow = r + 1
            cells[CellKey(r, 0)] = Cell(label)
            cells[CellKey(r, 1)] = Cell(planned, style = money)
            cells[CellKey(r, 2)] = Cell(actual, style = money)
            cells[CellKey(r, 3)] = Cell(formula = "B$excelRow-C$excelRow", style = money)
            cells[CellKey(r, 4)] = Cell(if (idx == 5) "On track" else "")
        }
        val totalRow = rows.size + 1
        val lastDataExcelRow = rows.size + 1
        cells[CellKey(totalRow, 0)] = Cell("Total", style = totalLabel)
        cells[CellKey(totalRow, 1)] = Cell(formula = "SUM(B2:B$lastDataExcelRow)", style = totalMoney)
        cells[CellKey(totalRow, 2)] = Cell(formula = "SUM(C2:C$lastDataExcelRow)", style = totalMoney)
        cells[CellKey(totalRow, 3)] = Cell(formula = "SUM(D2:D$lastDataExcelRow)", style = totalMoney)
        cells[CellKey(totalRow, 4)] = Cell(formula = "IF(D${totalRow + 1}>=0,\"Under budget\",\"Over budget\")", style = totalLabel)

        return Workbook(
            title = title,
            sheets = listOf(
                Sheet(
                    name = "Budget",
                    cells = cells,
                    columnWidths = mapOf(0 to 160f, 1 to 110f, 2 to 110f, 3 to 110f, 4 to 160f),
                    frozenRows = 1,
                ),
            ),
        )
    }

    private fun buildProjectTrackerWorkbook(title: String): Workbook {
        val header = CellStyle(bold = true, backgroundArgb = 0xFF1A1D16.toInt(), foregroundArgb = 0xFFF3EFE6.toInt())
        val tasks = linkedMapOf<CellKey, Cell>(
            CellKey(0, 0) to Cell("Task", style = header),
            CellKey(0, 1) to Cell("Owner", style = header),
            CellKey(0, 2) to Cell("Status", style = header),
            CellKey(0, 3) to Cell("Priority", style = header),
            CellKey(0, 4) to Cell("Due", style = header),
        )
        val items = listOf(
            listOf("Define scope", "Maya", "Done", "High", "Week 1"),
            listOf("Design review", "Leo", "In Progress", "High", "Week 2"),
            listOf("Build prototype", "Asha", "In Progress", "Medium", "Week 3"),
            listOf("Field testing", "Sam", "Open", "Medium", "Week 4"),
            listOf("Launch checklist", "Maya", "Open", "High", "Week 5"),
        )
        items.forEachIndexed { idx, row ->
            row.forEachIndexed { col, value -> tasks[CellKey(idx + 1, col)] = Cell(value) }
        }
        val summary = linkedMapOf<CellKey, Cell>(
            CellKey(0, 0) to Cell("Status", style = header),
            CellKey(0, 1) to Cell("Count", style = header),
            CellKey(1, 0) to Cell("Done"),
            CellKey(1, 1) to Cell(formula = "COUNTIF(Tasks!C2:C20,\"Done\")"),
            CellKey(2, 0) to Cell("In Progress"),
            CellKey(2, 1) to Cell(formula = "COUNTIF(Tasks!C2:C20,\"In Progress\")"),
            CellKey(3, 0) to Cell("Open"),
            CellKey(3, 1) to Cell(formula = "COUNTIF(Tasks!C2:C20,\"Open\")"),
            CellKey(4, 0) to Cell("Total", style = CellStyle(bold = true)),
            CellKey(4, 1) to Cell(formula = "SUM(B2:B4)", style = CellStyle(bold = true)),
        )
        return Workbook(
            title = title,
            sheets = listOf(
                Sheet("Tasks", tasks, columnWidths = mapOf(0 to 190f, 1 to 100f, 2 to 115f, 3 to 90f, 4 to 90f), frozenRows = 1),
                Sheet("Summary", summary, columnWidths = mapOf(0 to 140f, 1 to 100f), frozenRows = 1),
            ),
        )
    }

    private fun buildPitchDeck(title: String): Deck {
        val light = SlideThemes.themes[0]
        val dark = SlideThemes.themes[1]
        val lime = SlideThemes.themes[2]
        return Deck(
            title = title,
            slides = listOf(
                Slide(
                    backgroundArgb = dark.backgroundArgb,
                    notes = "Open with a concise hook and why this matters right now.",
                    blocks = listOf(
                        SlideBlock(text = title, x = 0.08f, y = 0.28f, width = 0.84f, height = 0.24f, fontSizeSp = 54f, bold = true, colorArgb = dark.titleColorArgb),
                        SlideBlock(text = "One-line thesis that frames the opportunity.", x = 0.08f, y = 0.56f, width = 0.80f, height = 0.14f, fontSizeSp = 27f, colorArgb = dark.accentArgb),
                    ),
                ),
                Slide(
                    backgroundArgb = light.backgroundArgb,
                    notes = "Describe the real user pain using one memorable concrete example.",
                    blocks = listOf(
                        SlideBlock(text = "The Problem", x = 0.08f, y = 0.12f, width = 0.84f, height = 0.14f, fontSizeSp = 40f, bold = true, colorArgb = light.titleColorArgb),
                        SlideBlock(text = "• Today's workflow is slow, fragmented, or expensive\n• Key users lose hours each week to manual workarounds\n• Existing tools overlook offline reliability and privacy", x = 0.08f, y = 0.34f, width = 0.84f, height = 0.44f, fontSizeSp = 27f, colorArgb = light.bodyColorArgb),
                    ),
                ),
                Slide(
                    backgroundArgb = lime.backgroundArgb,
                    notes = "Show how the product solves the pain simply and differently.",
                    blocks = listOf(
                        SlideBlock(text = "Our Solution", x = 0.08f, y = 0.12f, width = 0.84f, height = 0.14f, fontSizeSp = 40f, bold = true, colorArgb = lime.titleColorArgb),
                        SlideBlock(text = "A focused, fast approach built directly around how people work — simple to adopt, measurable from day one.", x = 0.08f, y = 0.36f, width = 0.84f, height = 0.34f, fontSizeSp = 30f, colorArgb = lime.bodyColorArgb),
                    ),
                ),
                Slide(
                    backgroundArgb = light.backgroundArgb,
                    notes = "Share concrete traction metrics or pilot feedback.",
                    blocks = listOf(
                        SlideBlock(text = "Traction & Proof", x = 0.08f, y = 0.12f, width = 0.84f, height = 0.14f, fontSizeSp = 40f, bold = true, colorArgb = light.titleColorArgb),
                        SlideBlock(text = "• Milestone 1: add verified metric\n• Milestone 2: customer quote or retention figure\n• Milestone 3: partnership or pipeline summary", x = 0.08f, y = 0.34f, width = 0.84f, height = 0.42f, fontSizeSp = 27f, colorArgb = light.bodyColorArgb),
                    ),
                ),
                Slide(
                    backgroundArgb = dark.backgroundArgb,
                    notes = "Close with a crisp ask and timeline.",
                    blocks = listOf(
                        SlideBlock(text = "Next Steps", x = 0.08f, y = 0.18f, width = 0.84f, height = 0.16f, fontSizeSp = 46f, bold = true, colorArgb = dark.accentArgb),
                        SlideBlock(text = "Confirm pilot partners, timeline, and decision checkpoint.", x = 0.08f, y = 0.44f, width = 0.84f, height = 0.22f, fontSizeSp = 30f, colorArgb = dark.titleColorArgb),
                    ),
                ),
            ),
        )
    }

    private fun buildStatusUpdateDeck(title: String): Deck {
        val light = SlideThemes.themes[0]
        val sky = SlideThemes.themes[3]
        return Deck(
            title = title,
            slides = listOf(
                Slide(
                    backgroundArgb = sky.backgroundArgb,
                    notes = "Set context for the week or sprint.",
                    blocks = listOf(
                        SlideBlock(text = title, x = 0.08f, y = 0.28f, width = 0.84f, height = 0.22f, fontSizeSp = 49f, bold = true, colorArgb = sky.titleColorArgb),
                        SlideBlock(text = "Status: On Track  ·  Update highlights & priorities", x = 0.08f, y = 0.54f, width = 0.84f, height = 0.14f, fontSizeSp = 26f, colorArgb = sky.accentArgb),
                    ),
                ),
                Slide(
                    backgroundArgb = light.backgroundArgb,
                    notes = "Lead with finished outcomes rather than raw task lists.",
                    blocks = listOf(
                        SlideBlock(text = "Wins This Period", x = 0.08f, y = 0.12f, width = 0.84f, height = 0.14f, fontSizeSp = 38f, bold = true, colorArgb = light.titleColorArgb),
                        SlideBlock(text = "• Shipped item 1\n• Resolved key blocker\n• Completed stakeholder review", x = 0.08f, y = 0.34f, width = 0.84f, height = 0.42f, fontSizeSp = 27f, colorArgb = light.bodyColorArgb),
                    ),
                ),
                Slide(
                    backgroundArgb = light.backgroundArgb,
                    notes = "Call out owners and dates for each open risk.",
                    blocks = listOf(
                        SlideBlock(text = "Risks & Focus Next", x = 0.08f, y = 0.12f, width = 0.84f, height = 0.14f, fontSizeSp = 38f, bold = true, colorArgb = light.titleColorArgb),
                        SlideBlock(text = "• Risk / Dependency — Mitigation & owner\n• Next week priority 1\n• Next week priority 2", x = 0.08f, y = 0.34f, width = 0.84f, height = 0.42f, fontSizeSp = 27f, colorArgb = light.bodyColorArgb),
                    ),
                ),
            ),
        )
    }

    fun createBlankPdf(title: String): ByteArray {
        val doc = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(612, 792, 1).create()
            val page = doc.startPage(pageInfo)
            val canvas: Canvas = page.canvas
            canvas.drawColor(Color.WHITE)
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF1A1D16.toInt()
                textSize = 24f
                isFakeBoldText = true
            }
            val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF6B6A61.toInt()
                textSize = 11f
            }
            val rulePaint = Paint().apply {
                color = 0xFFDDD5C7.toInt()
                strokeWidth = 1f
            }
            canvas.drawText(title.take(60), 54f, 82f, titlePaint)
            val date = SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date())
            canvas.drawText("Created with Kite · $date", 54f, 106f, metaPaint)
            canvas.drawLine(54f, 122f, 558f, 122f, rulePaint)
            doc.finishPage(page)
            return ByteArrayOutputStream().use { out ->
                doc.writeTo(out)
                out.toByteArray()
            }
        } finally {
            doc.close()
        }
    }

    fun createPdfFromImages(context: Context, uris: List<Uri>): ByteArray {
        if (uris.isEmpty()) throw DocumentException("No images selected")
        val doc = PdfDocument()
        try {
            var added = 0
            val pageW = 612
            val pageH = 792
            val margin = 28f
            for (uri in uris.take(40)) {
                val bitmap = loadUpright(context, uri, 2200) ?: continue
                try {
                    added++
                    val info = PdfDocument.PageInfo.Builder(pageW, pageH, added).create()
                    val page = doc.startPage(info)
                    val canvas = page.canvas
                    canvas.drawColor(Color.WHITE)
                    val availW = pageW - margin * 2
                    val availH = pageH - margin * 2
                    val scale = minOf(availW / bitmap.width.toFloat(), availH / bitmap.height.toFloat())
                    val drawW = bitmap.width * scale
                    val drawH = bitmap.height * scale
                    val left = (pageW - drawW) / 2f
                    val top = (pageH - drawH) / 2f
                    canvas.drawBitmap(bitmap, null, RectF(left, top, left + drawW, top + drawH), Paint(Paint.FILTER_BITMAP_FLAG))
                    doc.finishPage(page)
                } finally {
                    bitmap.recycle()
                }
            }
            if (added == 0) throw DocumentException("Could not decode the selected images")
            return ByteArrayOutputStream().use { out ->
                doc.writeTo(out)
                out.toByteArray()
            }
        } finally {
            doc.close()
        }
    }

    fun loadUpright(context: Context, uri: Uri, maxDim: Int): Bitmap? = decodeSampledBitmap(context, uri, maxDim)?.let { upright(context, uri, it) }

    /** Cameras store the picture sideways and note the turn in EXIF, which BitmapFactory ignores. */
    private fun upright(context: Context, uri: Uri, bitmap: Bitmap): Bitmap {
        val degrees = runCatching {
            context.contentResolver.openInputStream(uri)?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
        }.getOrNull().let {
            when (it) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> return bitmap
            }
        }
        val turned = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(degrees) }, true)
        if (turned !== bitmap) bitmap.recycle()
        return turned
    }

    private fun decodeSampledBitmap(context: Context, uri: Uri, maxDim: Int) = runCatching {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        var sample = 1
        while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }.getOrNull()
}
