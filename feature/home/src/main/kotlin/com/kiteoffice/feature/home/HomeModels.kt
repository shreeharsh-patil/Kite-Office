package com.kiteoffice.feature.home

import android.content.Context
import android.net.Uri
import com.kiteoffice.core.data.DocumentEntity
import com.kiteoffice.core.design.ThemeMode
import com.kiteoffice.core.document.DocumentKind
import java.io.File

enum class HomeTab(val label: String) {
    RECENT("Home"),
    FILES("Files"),
    DISCOVER("Templates"),
    SUITE("Tools"),
}

enum class RecentSubTab(val label: String) {
    ALL("All files"),
    RECENT("Recent"),
    STARRED("Starred"),
}

enum class FileFilter(val label: String) {
    ALL("All"),
    WORD("Word"),
    PDF("PDF"),
    SHEET("Excel"),
    SLIDES("PowerPoint"),
    TXT("Text"),
    OTHER("Other"),
    STARRED("Starred"),
}

enum class FileViewMode(val label: String) {
    WORKSPACE("All my files"),
    DEVICE("This Device"),
    RECEIVED("From other apps"),
    EXTERNAL("Linked folder"),
}

enum class FilesLayoutMode(val label: String) {
    LIST("List"),
    GRID("Grid"),
}

enum class SortOrder(val label: String) {
    RECENT("Recently opened"),
    MODIFIED("Last modified"),
    NAME_ASC("Name (A–Z)"),
    NAME_DESC("Name (Z–A)"),
    SIZE_DESC("Size (largest)"),
    TYPE("File type"),
}

enum class TemplateCategory(val label: String) {
    ALL("All"),
    RESUME("Resume"),
    EDUCATION("Education"),
    BUSINESS("Business"),
    LETTER("Letter"),
    SHEET("Sheet"),
    SLIDES("Slides"),
    PDF("PDF"),
}

enum class TemplateId {
    RESUME_WORD,
    BLANK_WORD,
    REPORT_WORD,
    MEETING_NOTES_WORD,
    STUDY_NOTES_WORD,
    LETTER_WORD,
    BLANK_SHEET,
    BUDGET_SHEET,
    PROJECT_TRACKER_SHEET,
    BLANK_SLIDES,
    PITCH_DECK_SLIDES,
    STATUS_UPDATE_SLIDES,
    BLANK_PDF,
    PDF_FROM_IMAGES,
}

enum class PdfToolKind(val title: String, val subtitle: String) {
    MERGE("Merge PDFs", "Combine 2+ PDFs into one file"),
    SPLIT("Split PDF", "By page ranges or single pages"),
    ROTATE("Rotate PDF", "Turn pages 90°, 180°, or 270°"),
    EXTRACT("Extract Pages", "Save chosen pages as a new PDF"),
    IMAGES_TO_PDF("Images to PDF", "Combine photos into one PDF"),
    PDF_TO_IMAGES("PDF to Images", "Export pages as PNG images"),
    PROTECT("Protect PDF", "Encrypt with AES-256 password"),
    UNLOCK("Unlock PDF", "Remove password protection"),
    SIGN_FORMS("Sign and fill", "Open a PDF to sign it or fill in its form"),
    WATERMARK("Watermark", "Print faint text across every page"),
    PAGE_NUMBERS("Page numbers", "Number every page at the foot"),
    COMPRESS("Make smaller", "Shrink the pictures inside a PDF"),
    SEARCHABLE("Make searchable", "Recognise the words in a scanned PDF"),
    TO_WORD("PDF to Word", "Turn the text into an editable document"),
}

enum class SplitMode(val label: String) {
    RANGES("Page ranges"),
    SINGLE_PAGES("Every page"),
}

enum class LocalAssistantAction(val label: String, val subtitle: String) {
    SUMMARIZE("Summary", "The most telling sentences"),
    KEY_POINTS("Key points", "Bullet takeaways"),
    TIGHTEN("Tighten", "Trim filler & spacing"),
    OUTLINE("Outline", "Markdown structure"),
}

data class LocalAssistantResult(
    val action: LocalAssistantAction,
    val sourceTitle: String,
    val text: String,
    val wordCount: Int,
)

data class PdfToolResult(
    val title: String,
    val summary: String,
    val documents: List<DocumentEntity> = emptyList(),
    val extraFiles: List<File> = emptyList(),
    val extraMimeType: String = "image/png",
)

data class PdfInsightResult(
    val doc: DocumentEntity,
    val pageCount: Int,
    val sampledPages: Int,
    val wordCount: Int,
    val charCount: Int,
    val isEncrypted: Boolean,
    val fileSizeBytes: Long,
    val titleMeta: String,
    val authorMeta: String,
    val sampleText: String,
)

data class DeviceStorageInfo(
    val usedBytes: Long,
    val totalBytes: Long,
    val freeBytes: Long,
) {
    val usedFraction: Float
        get() = if (totalBytes > 0L) (usedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

data class DocTemplate(
    val id: TemplateId,
    val title: String,
    val subtitle: String,
    val extension: String,
    val kind: DocumentKind,
    val badge: String,
    val category: TemplateCategory,
    val isNew: Boolean = false,
) {
    val fileLabel: String get() = "$title.$extension"
}

data class ExternalEntry(
    val uri: Uri,
    val name: String,
    val extension: String,
    val sizeBytes: Long,
    val lastModified: Long,
    val isDirectory: Boolean,
)

data class OpenSourceNotice(
    val name: String,
    val license: String,
    val purpose: String,
    val detail: String,
)

object KiteCatalog {
    val recentFilterMenuItems: List<FileFilter> = listOf(
        FileFilter.WORD,
        FileFilter.PDF,
        FileFilter.SHEET,
        FileFilter.SLIDES,
        FileFilter.TXT,
        FileFilter.OTHER,
    )

    val discoverCategories: List<TemplateCategory> = listOf(
        TemplateCategory.RESUME,
        TemplateCategory.EDUCATION,
        TemplateCategory.BUSINESS,
        TemplateCategory.LETTER,
        TemplateCategory.SHEET,
        TemplateCategory.SLIDES,
        TemplateCategory.PDF,
    )

    val templates: List<DocTemplate> = listOf(
        DocTemplate(TemplateId.RESUME_WORD, "Modern Resume", "Experience, skills & highlights", "docx", DocumentKind.WORD, "NEW", TemplateCategory.RESUME, isNew = true),
        DocTemplate(TemplateId.STUDY_NOTES_WORD, "Study Notes", "Key concepts, summary & review", "docx", DocumentKind.WORD, "DOCX", TemplateCategory.EDUCATION),
        DocTemplate(TemplateId.REPORT_WORD, "Business Report", "Summary, sections & actions", "docx", DocumentKind.WORD, "DOCX", TemplateCategory.BUSINESS),
        DocTemplate(TemplateId.MEETING_NOTES_WORD, "Meeting Notes", "Agenda, decisions & owners", "docx", DocumentKind.WORD, "DOCX", TemplateCategory.BUSINESS),
        DocTemplate(TemplateId.LETTER_WORD, "Formal Letter", "Clean correspondence layout", "docx", DocumentKind.WORD, "DOCX", TemplateCategory.LETTER),
        DocTemplate(TemplateId.BLANK_WORD, "Blank Doc", "Clean page ready to write", "docx", DocumentKind.WORD, "DOCX", TemplateCategory.LETTER),
        DocTemplate(TemplateId.BUDGET_SHEET, "Monthly Budget", "Planned vs actual formulas", "xlsx", DocumentKind.SHEET, "XLSX", TemplateCategory.SHEET),
        DocTemplate(TemplateId.PROJECT_TRACKER_SHEET, "Project Tracker", "Tasks, status & COUNTIF", "xlsx", DocumentKind.SHEET, "XLSX", TemplateCategory.SHEET),
        DocTemplate(TemplateId.BLANK_SHEET, "Blank Sheet", "Grid with formulas ready", "xlsx", DocumentKind.SHEET, "XLSX", TemplateCategory.SHEET),
        DocTemplate(TemplateId.PITCH_DECK_SLIDES, "Pitch Deck", "5-slide story with notes", "pptx", DocumentKind.SLIDES, "PPTX", TemplateCategory.SLIDES),
        DocTemplate(TemplateId.STATUS_UPDATE_SLIDES, "Status Update", "Weekly wins, metrics & risks", "pptx", DocumentKind.SLIDES, "PPTX", TemplateCategory.SLIDES),
        DocTemplate(TemplateId.BLANK_SLIDES, "Blank Deck", "Clean canvas slide deck", "pptx", DocumentKind.SLIDES, "PPTX", TemplateCategory.SLIDES),
        DocTemplate(TemplateId.BLANK_PDF, "Blank PDF", "Single US Letter note page", "pdf", DocumentKind.PDF, "PDF", TemplateCategory.PDF),
        DocTemplate(TemplateId.PDF_FROM_IMAGES, "Photos to PDF", "One picture on each page", "pdf", DocumentKind.PDF, "SCAN", TemplateCategory.PDF),
    )

    val wordFormats = listOf("docx", "odt", "rtf", "md", "txt")
    val sheetFormats = listOf("xlsx", "ods", "csv", "tsv")
    val slidesFormats = listOf("pptx", "odp")
    val pdfFormats = listOf("pdf")

    val autosaveOptions: List<Pair<Int, String>> = listOf(
        5 to "5 sec",
        15 to "15 sec",
        30 to "30 sec",
        60 to "60 sec",
        0 to "Manual",
    )

    val notices: List<OpenSourceNotice> = listOf(
        OpenSourceNotice(
            name = "Kite",
            license = "First-party source",
            purpose = "Original DOCX/ODT/RTF/MD/TXT, XLSX/ODS/CSV/TSV, PPTX/ODP engines and Material 3 UI",
            detail = "Written in Kotlin.",
        ),
        OpenSourceNotice(
            name = "AndroidX Jetpack (Compose, Room, Navigation, Lifecycle, Core)",
            license = "Apache-2.0",
            purpose = "UI toolkit, local SQLite persistence, navigation, lifecycle, and FileProvider storage helpers",
            detail = "Copyright The Android Open Source Project. Licensed under the Apache License, Version 2.0.",
        ),
        OpenSourceNotice(
            name = "Kotlin Standard Library & Coroutines",
            license = "Apache-2.0",
            purpose = "Language runtime and structured concurrency for off-main-thread I/O and parsing",
            detail = "Copyright JetBrains s.r.o. and contributors. Licensed under the Apache License, Version 2.0.",
        ),
        OpenSourceNotice(
            name = "PDFBox-Android (com.tom-roush:pdfbox-android:2.0.27.0)",
            license = "Apache-2.0",
            purpose = "Offline PDF structure, text extraction, page operations, annotations, forms, and encryption",
            detail = "Copyright Tom Roush / The Apache Software Foundation. Paired with Android's built-in PdfRenderer.",
        ),
        OpenSourceNotice(
            name = "Bouncy Castle 1.72 (bcprov-jdk15to18, bcpkix-jdk15to18, bcutil-jdk15to18)",
            license = "Bouncy Castle Licence",
            purpose = "AES-256 PDF encryption and decryption primitives (transitive via pdfbox-android:2.0.27.0)",
            detail = "Copyright The Legion of the Bouncy Castle Inc. Permissive MIT-style licence.",
        ),
        OpenSourceNotice(
            name = "Manrope Typeface",
            license = "SIL Open Font License 1.1",
            purpose = "UI headings, body copy, and tabular labels",
            detail = "Bundled in :core:design with full OFL-Manrope.txt license text.",
        ),
        OpenSourceNotice(
            name = "Newsreader Typeface",
            license = "SIL Open Font License 1.1",
            purpose = "Editorial display titles and serif accents",
            detail = "Bundled in :core:design with full OFL-Newsreader.txt license text.",
        ),
        OpenSourceNotice(
            name = "JUnit 4 (testImplementation only)",
            license = "EPL-1.0",
            purpose = "JVM unit tests only — not shipped in the APK",
            detail = "Test-scope dependency excluded from release builds.",
        ),
    )
}

class KitePreferences(context: Context) {
    private val prefs = context.getSharedPreferences("kite_prefs", Context.MODE_PRIVATE)

    fun loadThemeMode(): ThemeMode {
        val raw = prefs.getString(KEY_THEME, ThemeMode.SYSTEM.name)
        return ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.SYSTEM
    }

    fun saveThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME, mode.name).apply()
    }

    fun loadPhoneLinks(): Map<String, PhoneLink> = prefs.getStringSet(KEY_LINKS, emptySet()).orEmpty().mapNotNull { row ->
        val parts = row.split('|', limit = 4)
        val id = parts.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
        val phone = parts.getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null
        val copy = parts.getOrNull(2)?.toLongOrNull() ?: return@mapNotNull null
        parts.getOrNull(3)?.let { it to PhoneLink(id, phone, copy) }
    }.toMap()

    fun savePhoneLinks(links: Map<String, PhoneLink>) {
        prefs.edit().putStringSet(KEY_LINKS, links.map { (path, l) -> "${l.documentId}|${l.phoneModifiedAt}|${l.copyModifiedAt}|$path" }.toSet()).apply()
    }

    fun loadAutosaveSeconds(): Int = prefs.getInt(KEY_AUTOSAVE, 15)

    fun saveAutosaveSeconds(seconds: Int) {
        prefs.edit().putInt(KEY_AUTOSAVE, seconds).apply()
    }

    fun loadExternalTreeUri(): Uri? = prefs.getString(KEY_EXTERNAL_TREE, null)?.let(Uri::parse)

    fun saveExternalTreeUri(uri: Uri?) {
        prefs.edit().apply {
            if (uri == null) remove(KEY_EXTERNAL_TREE) else putString(KEY_EXTERNAL_TREE, uri.toString())
        }.apply()
    }

    companion object {
        private const val KEY_LINKS = "phone_links"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_AUTOSAVE = "autosave_seconds"
        private const val KEY_EXTERNAL_TREE = "external_tree_uri"
    }
}
