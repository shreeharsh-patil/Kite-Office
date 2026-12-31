package com.kiteoffice.engine.office

import com.kiteoffice.core.document.DocumentException

/**
 * Reader for the OLE2 compound file that holds .doc, .xls and .ppt. Only the streams directly under the root
 * are offered, so that a document embedded inside another one is never mistaken for it.
 * The input is untrusted: every chain is bounded by the number of sectors the file really has.
 */
internal class CompoundFile private constructor(private val data: ByteArray) {
    private class Entry(val name: String, val type: Int, val left: Int, val right: Int, val child: Int, val start: Int, val size: Long)

    private val shift: Int
    private val sectorSize: Int
    private val sectors: Int
    private val fat: IntArray
    private val miniFat: IntArray
    private val miniStream: ByteArray
    private val streams = LinkedHashMap<String, Entry>()
    private val cutoff: Long

    init {
        if (data.size < 512 || !isCompound(data)) throw damaged()
        shift = u16(data, 30)
        if (shift != 9 && shift != 12) throw damaged()
        if (u16(data, 32) != 6) throw damaged()
        sectorSize = 1 shl shift
        // Sector 0 starts after the header, which fills one whole sector.
        sectors = ((data.size.toLong() - sectorSize + sectorSize - 1) / sectorSize).toInt().coerceAtLeast(0)
        cutoff = u32(data, 56).toLong() and 0xFFFFFFFFL

        val fatSectors = u32(data, 44)
        if (fatSectors < 1 || fatSectors > sectors) throw damaged()
        val list = ArrayList<Int>(fatSectors)
        for (i in 0 until 109) if (list.size < fatSectors) list += u32(data, 76 + i * 4)
        var difat = u32(data, 68)
        var steps = 0
        while (list.size < fatSectors) {
            if (difat < 0 || difat >= sectors || ++steps > sectors) throw damaged()
            val at = offset(difat)
            for (i in 0 until sectorSize / 4 - 1) if (list.size < fatSectors) list += u32(data, at + i * 4)
            difat = u32(data, at + sectorSize - 4)
        }
        val perSector = sectorSize / 4
        fat = IntArray(minOf(fatSectors.toLong() * perSector, sectors.toLong()).toInt()) { i ->
            val sector = list[i / perSector]
            if (sector < 0 || sector >= sectors) throw damaged()
            u32(data, offset(sector) + i % perSector * 4)
        }

        val directory = chain(u32(data, 48), null)
        val entries = ArrayList<Entry>()
        var at = 0
        while (at + 128 <= directory.size && entries.size < MAX_ENTRIES) {
            val nameBytes = u16(directory, at + 64).coerceIn(0, 64)
            val name = String(directory, at, (nameBytes - 2).coerceAtLeast(0), Charsets.UTF_16LE)
            val size = if (shift == 9) u32(directory, at + 120).toLong() and 0xFFFFFFFFL else u64(directory, at + 120)
            entries += Entry(name, directory[at + 66].toInt(), u32(directory, at + 68), u32(directory, at + 72), u32(directory, at + 76), u32(directory, at + 116), size)
            at += 128
        }
        val root = entries.firstOrNull()?.takeIf { it.type == 5 } ?: throw damaged()

        val miniFatBytes = if (u32(data, 64) > 0 && u32(data, 60) >= 0) chain(u32(data, 60), null) else ByteArray(0)
        miniFat = IntArray(miniFatBytes.size / 4) { u32(miniFatBytes, it * 4) }
        miniStream = if (root.size > 0) chain(root.start, root.size) else ByteArray(0)

        val seen = HashSet<Int>()
        val queue = ArrayDeque<Int>()
        queue += root.child
        while (queue.isNotEmpty()) {
            val index = queue.removeFirst()
            val entry = entries.getOrNull(index) ?: continue
            if (!seen.add(index)) continue
            if (entry.type == 2) streams[entry.name.uppercase()] = entry
            queue += entry.left
            queue += entry.right
        }
    }

    fun has(name: String): Boolean = name.uppercase() in streams

    fun stream(name: String): ByteArray? {
        val entry = streams[name.uppercase()] ?: return null
        if (entry.size > data.size) throw damaged()
        if (entry.size == 0L) return ByteArray(0)
        return if (entry.size < cutoff) mini(entry.start, entry.size.toInt()) else chain(entry.start, entry.size)
    }

    private fun offset(sector: Int): Int {
        val at = (sector.toLong() + 1) * sectorSize
        if (sector < 0 || at >= data.size) throw damaged()
        return at.toInt()
    }

    /** Follows the sector chain from [start]; [size] null means "until the end mark". */
    private fun chain(start: Int, size: Long?): ByteArray {
        if (size != null && size > data.size) throw damaged()
        val wanted = if (size == null) sectors else ((size + sectorSize - 1) / sectorSize).toInt()
        val found = IntArray(minOf(wanted, sectors))
        var count = 0
        var sector = start
        while (sector >= 0 && count < found.size) {
            if (sector >= fat.size) throw damaged()
            found[count++] = sector
            sector = fat[sector]
        }
        // A chain that is still going after using every sector of the file runs in a circle.
        if (size == null && sector != END_OF_CHAIN) throw damaged()
        val length = size?.toInt() ?: (count.toLong() * sectorSize).also { if (it > data.size) throw damaged() }.toInt()
        if (count.toLong() * sectorSize < length) throw damaged()
        val out = ByteArray(length)
        for (i in 0 until count) {
            val to = i * sectorSize
            if (to >= length) break
            val from = offset(found[i])
            // The last sector of a file is sometimes cut short.
            val n = minOf(sectorSize, length - to, data.size - from)
            data.copyInto(out, to, from, from + n)
        }
        return out
    }

    private fun mini(start: Int, size: Int): ByteArray {
        val out = ByteArray(size)
        var sector = start
        var done = 0
        while (done < size) {
            val from = sector.toLong() * MINI
            if (sector < 0 || sector >= miniFat.size || from >= miniStream.size) throw damaged()
            val n = minOf(MINI, size - done, miniStream.size - from.toInt())
            miniStream.copyInto(out, done, from.toInt(), from.toInt() + n)
            // Each step adds bytes, so a looping chain still ends once the stream is full.
            done += MINI
            sector = miniFat[sector]
        }
        return out
    }

    companion object {
        private const val END_OF_CHAIN = -2
        private const val MINI = 64
        private const val MAX_ENTRIES = 20_000
        private val MAGIC = byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte(), 0xA1.toByte(), 0xB1.toByte(), 0x1A, 0xE1.toByte())

        fun isCompound(bytes: ByteArray): Boolean = bytes.size >= MAGIC.size && MAGIC.indices.all { bytes[it] == MAGIC[it] }
        fun open(bytes: ByteArray): CompoundFile = guarded { CompoundFile(bytes) }
    }
}

internal fun damaged() = DocumentException("This file is damaged or is not a real Office 97-2003 file, so it cannot be opened.")

/** Turns the failures that broken input can provoke into one clear message. */
internal inline fun <T> guarded(work: () -> T): T = try {
    work()
} catch (e: DocumentException) {
    throw e
} catch (e: RuntimeException) {
    throw DocumentException(damaged().message!!, e)
}

internal fun u8(b: ByteArray, at: Int): Int = b[at].toInt() and 0xFF
internal fun u16(b: ByteArray, at: Int): Int = u8(b, at) or (u8(b, at + 1) shl 8)
internal fun u32(b: ByteArray, at: Int): Int = u16(b, at) or (u16(b, at + 2) shl 16)
internal fun u64(b: ByteArray, at: Int): Long = (u32(b, at).toLong() and 0xFFFFFFFFL) or (u32(b, at + 4).toLong() shl 32)

/** Drops the characters that XML, and so the new file, cannot hold. */
internal fun xmlSafe(text: String): String {
    fun bad(i: Int): Boolean {
        val c = text[i]
        return when {
            c < ' ' -> c != '\t' && c != '\n'
            c.isHighSurrogate() -> i + 1 >= text.length || !text[i + 1].isLowSurrogate()
            c.isLowSurrogate() -> i == 0 || !text[i - 1].isHighSurrogate()
            else -> c == '\uFFFE' || c == '\uFFFF'
        }
    }
    if (text.indices.none(::bad)) return text
    return buildString(text.length) { for (i in text.indices) if (!bad(i)) append(text[i]) }
}
