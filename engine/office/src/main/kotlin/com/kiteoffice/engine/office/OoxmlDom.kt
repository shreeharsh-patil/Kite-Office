package com.kiteoffice.engine.office

import com.kiteoffice.engine.office.xml.Document
import com.kiteoffice.engine.office.xml.Element
import com.kiteoffice.engine.office.xml.Node

internal const val DML = "http://schemas.openxmlformats.org/drawingml/2006/main"
internal const val PML = "http://schemas.openxmlformats.org/presentationml/2006/main"
internal const val CHT = "http://schemas.openxmlformats.org/drawingml/2006/chart"
internal const val REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
internal const val PKG_REL = "http://schemas.openxmlformats.org/package/2006/relationships"

internal fun Element.kids(): List<Element> {
    val out = ArrayList<Element>()
    var n: Node? = firstChild
    while (n != null) { if (n is Element) out += n; n = n.nextSibling }
    return out
}
internal fun Element.kid(name: String): Element? = kids().firstOrNull { it.localName == name }
internal fun Element.kids(name: String): List<Element> = kids().filter { it.localName == name }
internal fun Element.at(vararg path: String): Element? = path.fold(this as Element?) { e, n -> e?.kid(n) }
internal fun Element.attr(name: String): String? = if (hasAttribute(name)) getAttribute(name) else null
internal fun Element.relId(name: String): String? = getAttributeNS(REL, name).takeIf { it.isNotBlank() }
internal fun Element.deep(name: String): List<Element> {
    val list = getElementsByTagNameNS("*", name)
    return (0 until list.length).mapNotNull { list.item(it) as? Element }
}

internal fun Document.toBytes(): ByteArray = write()

/** Parses a fragment that uses the a:, p:, r: and c: prefixes and brings it into this document. */
internal fun Document.fragment(xml: String): Element {
    val wrapped = """<x xmlns:a="$DML" xmlns:p="$PML" xmlns:r="$REL" xmlns:c="$CHT">$xml</x>"""
    return importNode(SafeXml.parse(wrapped.toByteArray(), "Internal fragment").documentElement.kids().first(), true) as Element
}

internal fun escapeXml(text: String): String = buildString(text.length) {
    for (ch in text) when (ch) {
        '&' -> append("&amp;"); '<' -> append("&lt;"); '>' -> append("&gt;"); '"' -> append("&quot;")
        else -> if (ch.code >= 32 || ch == '\t' || ch == '\n') append(ch)
    }
}

internal fun hexRgb(argb: Int): String = String.format(java.util.Locale.ROOT, "%06X", argb and 0xFFFFFF)

/** The relationships of one package part. */
internal class PartRels(val basePath: String, xml: ByteArray?) {
    data class Rel(val id: String, val type: String, val target: String, val external: Boolean)
    val list: List<Rel> = xml?.let { SafeXml.parse(it, "Damaged relationships").documentElement.kids("Relationship") }.orEmpty().map {
        val external = it.getAttribute("TargetMode") == "External"
        Rel(it.getAttribute("Id"), it.getAttribute("Type"), if (external) it.getAttribute("Target") else resolvePart(basePath, it.getAttribute("Target")), external)
    }
    fun target(id: String?): String? = list.firstOrNull { it.id == id && !it.external }?.target
    fun ofType(suffix: String): String? = list.firstOrNull { it.type.endsWith("/$suffix") && !it.external }?.target

    companion object {
        fun pathFor(part: String) = "${part.substringBeforeLast('/')}/_rels/${part.substringAfterLast('/')}.rels"
        fun of(zip: Map<String, ByteArray>, part: String) = PartRels(part.substringBeforeLast('/', ""), zip[pathFor(part)])
        fun resolvePart(base: String, raw: String): String {
            val target = raw.replace('\\', '/')
            val out = ArrayDeque<String>()
            for (seg in (if (target.startsWith("/")) target else "$base/$target").split('/')) when (seg) {
                "", "." -> Unit
                ".." -> out.removeLastOrNull()
                else -> out.addLast(seg)
            }
            return out.joinToString("/")
        }
    }
}
