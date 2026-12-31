package com.kiteoffice.feature.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DuplicatesTest {
    @get:Rule val temp = TemporaryFolder()

    private fun file(path: String, bytes: ByteArray) = File(temp.root, path).apply { parentFile?.mkdirs(); writeBytes(bytes) }

    @Test fun findsOnlyIdenticalContents() {
        val body = ByteArray(300_000) { (it % 251).toByte() }
        val middleDiffers = body.copyOf().also { it[150_000] = 1 }
        val a = file("docs/report.pdf", body)
        val b = file("Download/report (1).pdf", body)
        val c = file("other.pdf", middleDiffers)
        val groups = Duplicates.find(listOf(b, c, a, a, file("empty1", ByteArray(0)), file("empty2", ByteArray(0))))
        assertEquals(1, groups.size)
        assertEquals(listOf(a, b), groups[0].files)
    }

    @Test fun neverRemovesEveryCopyOrAChangedFile() {
        val a = file("a.txt", "same".toByteArray())
        val b = file("b.txt", "same".toByteArray())
        val groups = Duplicates.find(listOf(a, b))
        assertTrue(Duplicates.safeToRemove(groups, setOf(a.absolutePath, b.absolutePath)).isEmpty())
        assertEquals(listOf(b), Duplicates.safeToRemove(groups, setOf(b.absolutePath)))
        a.writeText("edit")
        assertTrue(Duplicates.safeToRemove(groups, setOf(b.absolutePath)).isEmpty())
    }

    @Test fun binRestoresWithoutOverwritingAndExpires() {
        val bin = DuplicateBin(temp.root)
        val a = file("docs/a.txt", "one".toByteArray())
        assertTrue(bin.put(a, now = 1_000))
        a.writeText("new file in its place")
        val restored = bin.restore(bin.items().single())!!
        assertEquals("one", restored.readText())
        assertEquals("new file in its place", a.readText())
        assertTrue(bin.items().isEmpty())

        assertTrue(bin.put(restored, now = 1_000))
        bin.removeOlderThan(30, now = 1_000 + 29 * 86_400_000L)
        assertEquals(1, bin.items().size)
        bin.removeOlderThan(30, now = 1_000 + 31 * 86_400_000L)
        assertTrue(bin.items().isEmpty())
    }
}
