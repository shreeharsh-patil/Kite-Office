package com.kiteoffice.engine.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class PdfPureHelpersTest {

    @Test
    fun pageRangeParserParsesSinglesRangesAndDeduplicates() {
        val parsed = PageRangeParser.parse("1-3, 2, 5, 4", pageCount = 6)
        assertEquals(listOf(0, 1, 2, 4, 3), parsed)
    }

    @Test
    fun pageRangeParserSupportsReverseRange() {
        val parsed = PageRangeParser.parse("4-2", pageCount = 5)
        assertEquals(listOf(3, 2, 1), parsed)
    }

    @Test(expected = PdfException.InvalidPageRange::class)
    fun pageRangeParserRejectsOutOfBounds() {
        PageRangeParser.parse("1, 7", pageCount = 5)
    }

    @Test
    fun pageRangeParserParsesSplitGroups() {
        val groups = PageRangeParser.parseGroups("1-2; 3; 4-5", pageCount = 5)
        assertEquals(listOf(listOf(0, 1), listOf(2), listOf(3, 4)), groups)
    }

    @Test
    fun searchHelperBuildsSnippetAndMatchCount() {
        val text = "KiteOffice renders native PDF pages offline. Offline privacy matters in KiteOffice."
        val hits = PdfSearchHelper.findHits(pageIndex = 2, pageText = text, query = "offline", contextChars = 16)
        assertEquals(2, hits.size)
        assertEquals(2, hits[0].pageIndex)
        assertEquals(2, hits[0].matchCount)
        assertTrue(hits[0].snippet.contains("offline", ignoreCase = true))
        val slice = hits[0].snippet.substring(hits[0].matchStartInSnippet, hits[0].matchStartInSnippet + hits[0].matchLength)
        assertEquals("offline", slice.lowercase())
    }

    @Test
    fun searchHelperIgnoresBlankQuery() {
        assertTrue(PdfSearchHelper.findHits(0, "Hello PDF", "   ").isEmpty())
    }

    @Test
    fun cacheBudgetClampsHeapAndComputesBuckets() {
        assertEquals(PdfCacheBudget.MIN_CACHE_BYTES, PdfCacheBudget.computeMaxBytes(16L * 1024 * 1024))
        assertEquals(PdfCacheBudget.MAX_CACHE_BYTES, PdfCacheBudget.computeMaxBytes(2L * 1024 * 1024 * 1024))
        assertEquals(
            PdfCacheBudget.buildKey("doc.pdf", 3, 1, 704),
            PdfCacheBudget.buildKey("doc.pdf", 3, 1, 719),
        )
        assertEquals("doc.pdf#v3#p1#w704", PdfCacheBudget.buildKey("doc.pdf", 3, 1, 704))
    }

    @Test
    fun cacheBudgetRenderSizePreservesAspectAndClampsHugePages() {
        val (w, h) = PdfCacheBudget.computeRenderSize(612f, 792f, requestedWidthPx = 1000, maxEdgePx = 2400)
        assertEquals(1000, w)
        assertTrue(h in 1290..1300)

        val (clampedW, clampedH) = PdfCacheBudget.computeRenderSize(600f, 3000f, requestedWidthPx = 2000, maxEdgePx = 2400)
        assertTrue(clampedW <= 2400 && clampedH <= 2400)
    }

    @Test
    fun cacheBudgetTrimPolicyHandlesAndroidLevels() {
        val max = 32 * 1024 * 1024
        assertEquals(0, PdfCacheBudget.trimTargetBytes(max, PdfCacheBudget.TRIM_MEMORY_COMPLETE))
        assertEquals(0, PdfCacheBudget.trimTargetBytes(max, PdfCacheBudget.TRIM_MEMORY_RUNNING_CRITICAL))
        assertEquals(0, PdfCacheBudget.trimTargetBytes(max, PdfCacheBudget.TRIM_MEMORY_UI_HIDDEN))
        assertEquals(max / 4, PdfCacheBudget.trimTargetBytes(max, PdfCacheBudget.TRIM_MEMORY_RUNNING_LOW))
        assertEquals(max / 2, PdfCacheBudget.trimTargetBytes(max, PdfCacheBudget.TRIM_MEMORY_RUNNING_MODERATE))
        assertNull(PdfCacheBudget.trimTargetBytes(max, 0))
    }

    @Test
    fun coordinateMapperConvertsTopLeftToBottomLeft() {
        val (x, y) = PdfCoordinateMapper.normalizedPointToPdf(PdfPoint(0.25f, 0.25f), 400f, 800f)
        assertEquals(100f, x, 0.01f)
        assertEquals(600f, y, 0.01f)

        val rect = PdfCoordinateMapper.normalizedRectToPdf(PdfNormalizedRect(0.1f, 0.2f, 0.6f, 0.5f), 500f, 1000f)
        assertEquals(50f, rect[0], 0.01f)
        assertEquals(500f, rect[1], 0.01f)
        assertEquals(250f, rect[2], 0.01f)
        assertEquals(300f, rect[3], 0.01f)
    }

    @Test
    fun textSanitizerReplacesUnsupportedChars() {
        val safe = PdfTextSanitizer.toWinAnsiSafe("“Hello”—world…\n😀")
        assertEquals("\"Hello\"-world... ?", safe)
    }

    @Test
    fun atomicWriterPreservesOriginalOnFailure() {
        val dir = Files.createTempDirectory("pdf-atomic-test").toFile()
        try {
            val target = File(dir, "sample.pdf")
            target.writeText("ORIGINAL")

            var caught = false
            try {
                PdfAtomicFileWriter.writeWithTempAndRename(target) { tmp ->
                    tmp.writeText("PARTIAL")
                    throw IllegalStateException("Simulated disk error")
                }
            } catch (_: PdfException.IoFailure) {
                caught = true
            }
            assertTrue(caught)
            assertEquals("ORIGINAL", target.readText())
            assertEquals(listOf("sample.pdf"), dir.list()?.toList())

            PdfAtomicFileWriter.writeWithTempAndRename(target) { tmp ->
                tmp.writeText("UPDATED")
            }
            assertEquals("UPDATED", target.readText())
        } finally {
            dir.deleteRecursively()
        }
    }
}
