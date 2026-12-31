package com.kiteoffice.engine.pdf

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionGoTo
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionURI
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDNamedDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination
import java.io.File

/** A tappable area of a page, in the page's shown orientation: either a web address or another page. */
data class PdfLink(val area: PdfNormalizedRect, val url: String? = null, val page: Int? = null)

object PdfLinks {
    fun read(file: File, password: String?): Map<Int, List<PdfLink>> = PdfEngine.loadFile(file, password).use { document ->
        val found = HashMap<Int, List<PdfLink>>()
        document.pages.forEachIndexed { index, page ->
            val box = page.cropBox
            val links = page.annotations.filterIsInstance<PDAnnotationLink>().mapNotNull { link ->
                runCatching {
                    val r = link.rectangle ?: return@runCatching null
                    val area = place(r.lowerLeftX - box.lowerLeftX, r.lowerLeftY - box.lowerLeftY, r.upperRightX - box.lowerLeftX, r.upperRightY - box.lowerLeftY, box.width, box.height, page.rotation)
                    when (val action = link.action) {
                        is PDActionURI -> action.uri?.let { PdfLink(area, url = it) }
                        is PDActionGoTo -> pageOf(document, action.destination)?.let { PdfLink(area, page = it) }
                        else -> pageOf(document, link.destination)?.let { PdfLink(area, page = it) }
                    }
                }.getOrNull()
            }
            if (links.isNotEmpty()) found[index] = links
        }
        found
    }

    private fun pageOf(document: PDDocument, destination: PDDestination?): Int? {
        val target = when (destination) {
            is PDPageDestination -> destination
            is PDNamedDestination -> document.documentCatalog.findNamedDestinationPage(destination)
            else -> null
        } ?: return null
        return target.retrievePageNumber().takeIf { it >= 0 }
    }

    /** From PDF points, measured up from the bottom left of the unturned page, to fractions of the page as shown. */
    fun place(left: Float, bottom: Float, right: Float, top: Float, width: Float, height: Float, rotation: Int): PdfNormalizedRect {
        val x1 = left / width; val x2 = right / width
        val y1 = 1f - top / height; val y2 = 1f - bottom / height
        return when (((rotation % 360) + 360) % 360) {
            90 -> PdfNormalizedRect(1f - y2, x1, 1f - y1, x2)
            180 -> PdfNormalizedRect(1f - x2, 1f - y2, 1f - x1, 1f - y1)
            270 -> PdfNormalizedRect(y1, 1f - x2, y2, 1f - x1)
            else -> PdfNormalizedRect(x1, y1, x2, y2)
        }.normalized()
    }
}
