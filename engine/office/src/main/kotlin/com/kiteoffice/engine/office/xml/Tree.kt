package com.kiteoffice.engine.office.xml

import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.ByteArrayInputStream
import java.io.StringReader
import javax.xml.parsers.SAXParserFactory

/*
 * A small XML tree with the part of the DOM interface that the office formats need.
 *
 * Android's own DOM takes seconds for the 350 KB style sheet found in ordinary Word files. This tree is filled by the
 * platform's native SAX parser and written by its own serializer, which is many times faster and behaves the same on
 * every device.
 */

private const val XMLNS = "http://www.w3.org/2000/xmlns/"
private const val XML = "http://www.w3.org/XML/1998/namespace"

internal sealed class Node(val ownerDocument: Document?) {
    var parentNode: Node? = null; internal set
    var previousSibling: Node? = null; internal set
    var nextSibling: Node? = null; internal set
    var firstChild: Node? = null; internal set
    var lastChild: Node? = null; internal set
    open val localName: String? get() = null
    open val namespaceURI: String? get() = null
    open val prefix: String? get() = null
    abstract val nodeName: String

    /** A copy of the children as they are now. */
    val childNodes: NodeList get() { val out = ArrayList<Node>(); var n = firstChild; while (n != null) { out += n; n = n.nextSibling }; return NodeList(out) }

    open var textContent: String
        get() {
            val only = firstChild
            if (only is Text && only.nextSibling == null) return only.data
            return buildString { collect(this@Node, this) }
        }
        set(value) { while (firstChild != null) removeChild(firstChild!!); if (value.isNotEmpty()) appendChild(Text(document, value)) }

    private fun collect(node: Node, out: StringBuilder) { var n = node.firstChild; while (n != null) { if (n is Text) out.append(n.data) else if (n is Element) collect(n, out); n = n.nextSibling } }
    private val document: Document? get() = this as? Document ?: ownerDocument

    fun <T : Node> appendChild(child: T): T = insertBefore(child, null)

    fun <T : Node> insertBefore(child: T, before: Node?): T {
        require(before == null || before.parentNode === this) { "The reference node is not a child of this node" }
        var up: Node? = this
        while (up != null) { require(up !== child) { "A node cannot be put inside itself" }; up = up.parentNode }
        if (child === before) return child
        child.parentNode?.removeChild(child)
        link(child, before)
        return child
    }

    /** Puts in a node that is known to be new. */
    internal fun link(child: Node, before: Node?) {
        val after = if (before == null) lastChild else before.previousSibling
        child.parentNode = this; child.previousSibling = after; child.nextSibling = before
        if (after == null) firstChild = child else after.nextSibling = child
        if (before == null) lastChild = child else before.previousSibling = child
    }

    fun <T : Node> removeChild(child: T): T {
        require(child.parentNode === this) { "The node is not a child of this node" }
        val a = child.previousSibling; val b = child.nextSibling
        if (a == null) firstChild = b else a.nextSibling = b
        if (b == null) lastChild = a else b.previousSibling = a
        child.parentNode = null; child.previousSibling = null; child.nextSibling = null
        return child
    }

    fun <T : Node> replaceChild(new: Node, old: T): T { if (new !== old) { insertBefore(new, old); removeChild(old) }; return old }

    fun cloneNode(deep: Boolean): Node = copy(document, deep)

    internal fun copy(to: Document?, deep: Boolean): Node = when (this) {
        is Text -> Text(to, data)
        is Comment -> Comment(to, data)
        is Document -> throw IllegalArgumentException("Documents are not copied")
        is Element -> Element(to, namespaceURI, tagName).also { e ->
            for (a in attributes.list) e.attributes.list += Attr(a.namespaceURI, a.nodeName, a.nodeValue)
            if (deep) { var n = firstChild; while (n != null) { e.link(n.copy(to, true), null); n = n.nextSibling } }
        }
    }

    fun getElementsByTagNameNS(namespace: String, name: String): NodeList {
        val out = ArrayList<Node>()
        fun visit(node: Node) { var n = node.firstChild; while (n != null) { if (n is Element) { if ((name == "*" || n.localName == name) && (namespace == "*" || n.namespaceURI == namespace)) out += n; visit(n) }; n = n.nextSibling } }
        visit(this)
        return NodeList(out)
    }
}

internal class NodeList(private val nodes: List<Node>) {
    val length: Int get() = nodes.size
    fun item(index: Int): Node = nodes[index]
}

internal class Text(owner: Document?, var data: String) : Node(owner) {
    override val nodeName get() = "#text"
    override var textContent: String get() = data; set(value) { data = value }
}

internal class Comment(owner: Document?, val data: String) : Node(owner) {
    override val nodeName get() = "#comment"
    override var textContent: String get() = data; set(_) = Unit
}

internal class Attr(val namespaceURI: String?, val nodeName: String, var nodeValue: String) {
    val localName: String get() = nodeName.substring(nodeName.indexOf(':') + 1)
}

internal class AttrList {
    internal val list = ArrayList<Attr>(4)
    val length: Int get() = list.size
    fun item(index: Int): Attr = list[index]
    fun getNamedItemNS(namespace: String?, name: String): Attr? = list.firstOrNull { it.namespaceURI == namespace && it.localName == name }
}

internal class Element(owner: Document?, override val namespaceURI: String?, val tagName: String) : Node(owner) {
    private val colon = tagName.indexOf(':')
    override val localName: String = if (colon < 0) tagName else tagName.substring(colon + 1).intern()
    override val prefix: String? get() = if (colon < 0) null else tagName.substring(0, colon)
    override val nodeName: String get() = tagName
    val attributes = AttrList()

    fun hasAttribute(name: String) = attributes.list.any { it.nodeName == name }
    fun getAttribute(name: String): String { for (a in attributes.list) if (a.nodeName == name) return a.nodeValue; return "" }
    fun getAttributeNS(namespace: String?, name: String): String { for (a in attributes.list) if (a.namespaceURI == namespace && a.localName == name) return a.nodeValue; return "" }
    fun setAttribute(name: String, value: String) {
        val old = attributes.list.firstOrNull { it.nodeName == name }
        if (old != null) old.nodeValue = value
        else attributes.list += Attr(if (name == "xmlns" || name.startsWith("xmlns:")) XMLNS else name.substringBefore(':', "").takeIf { it.isNotEmpty() }?.let(::lookup), name, value)
    }
    fun setAttributeNS(namespace: String?, name: String, value: String) {
        val old = attributes.getNamedItemNS(namespace, name.substringAfter(':'))
        if (old != null) old.nodeValue = value else attributes.list += Attr(namespace, name, value)
    }
    fun removeAttribute(name: String) { attributes.list.removeAll { it.nodeName == name } }
    fun removeAttributeNS(namespace: String?, name: String) { attributes.list.removeAll { it.namespaceURI == namespace && it.localName == name } }

    private fun lookup(prefix: String): String? {
        if (prefix == "xml") return XML
        var e: Node? = this
        while (e is Element) { for (a in e.attributes.list) if (a.namespaceURI == XMLNS && a.nodeName == "xmlns:$prefix") return a.nodeValue; if (e.prefix == prefix) return e.namespaceURI; e = e.parentNode }
        return null
    }
}

internal class Document : Node(null) {
    override val nodeName get() = "#document"
    val documentElement: Element get() { var n = firstChild; while (n != null) { if (n is Element) return n; n = n.nextSibling }; throw IllegalStateException("The document has no root") }
    fun createElementNS(namespace: String?, name: String) = Element(this, namespace, name)
    fun createComment(text: String) = Comment(this, text)
    fun importNode(node: Node, deep: Boolean): Node = node.copy(this, deep)

    fun write(): ByteArray {
        val out = StringBuilder(4096)
        out.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        write(documentElement, out, HashMap())
        return out.toString().toByteArray()
    }

    /** Namespaces that are used but not declared above are declared where they are first needed. */
    private fun write(e: Element, out: StringBuilder, above: Map<String, String>) {
        var scope = above
        fun bind(prefix: String, uri: String) { if (scope === above) scope = HashMap(above); (scope as HashMap)[prefix] = uri }
        out.append('<').append(e.tagName)
        for (a in e.attributes.list) {
            if (a.namespaceURI == XMLNS) bind(if (a.nodeName == "xmlns") "" else a.localName, a.nodeValue)
            out.append(' ').append(a.nodeName).append("=\""); escape(a.nodeValue, out, true); out.append('"')
        }
        fun declare(prefix: String, uri: String) {
            if (prefix == "xml" || (scope[prefix] ?: "") == uri) return
            bind(prefix, uri)
            out.append(if (prefix.isEmpty()) " xmlns" else " xmlns:").append(prefix).append("=\""); escape(uri, out, true); out.append('"')
        }
        declare(e.prefix.orEmpty(), e.namespaceURI.orEmpty())
        for (a in e.attributes.list) if (a.namespaceURI != null && a.namespaceURI != XMLNS && ':' in a.nodeName) declare(a.nodeName.substringBefore(':'), a.namespaceURI)
        var n = e.firstChild
        if (n == null) { out.append("/>"); return }
        out.append('>')
        while (n != null) {
            when (n) { is Element -> write(n, out, scope); is Text -> escape(n.data, out, false); else -> Unit }
            n = n.nextSibling
        }
        out.append("</").append(e.tagName).append('>')
    }

    private fun escape(text: String, out: StringBuilder, attribute: Boolean) {
        for (i in text.indices) when (val ch = text[i]) {
            '&' -> out.append("&amp;"); '<' -> out.append("&lt;"); '>' -> out.append("&gt;")
            '"' -> if (attribute) out.append("&quot;") else out.append(ch)
            '\n', '\t' -> if (attribute) out.append("&#").append(ch.code).append(';') else out.append(ch)
            '\r' -> out.append("&#13;")
            else -> if (ch >= ' ' && ch != '\uFFFE' && ch != '\uFFFF') out.append(ch)
        }
    }

    companion object {
        fun parse(bytes: ByteArray, factory: SAXParserFactory): Document {
            val doc = Document()
            // Names repeat thousands of times; sharing them saves most of the memory.
            val names = HashMap<String, String>()
            val scopes = ArrayList<Map<String, String>>().apply { add(mapOf("xml" to XML)) }
            var at: Node = doc
            val text = StringBuilder()
            fun flush() { if (text.isNotEmpty()) { if (at !== doc) at.link(Text(doc, text.toString()), null); text.setLength(0) } }
            val handler = object : DefaultHandler() {
                override fun startElement(uri: String?, local: String?, qName: String, attrs: Attributes) {
                    flush()
                    var scope = scopes.last()
                    val count = attrs.length
                    // Names without a prefix, by far the most, need no lookup.
                    for (i in 0 until count) attrs.getQName(i).let { n -> if (n == "xmlns" || n.startsWith("xmlns:")) { if (scope === scopes.last()) scope = HashMap(scope); (scope as HashMap)[n.substringAfter(':', "")] = attrs.getValue(i) } }
                    scopes += scope
                    fun find(name: String, attribute: Boolean): String? {
                        val c = name.indexOf(':')
                        if (c < 0) return if (attribute) null else scope[""]?.ifEmpty { null }
                        return scope[name.substring(0, c)] ?: throw org.xml.sax.SAXException("Unknown prefix in $name")
                    }
                    val e = Element(doc, find(qName, false), names.getOrPut(qName) { qName })
                    for (i in 0 until count) { val n = attrs.getQName(i); e.attributes.list += Attr(if (n.startsWith("xmlns") && (n.length == 5 || n[5] == ':')) XMLNS else if (n.indexOf(':') < 0) null else find(n, true), names.getOrPut(n) { n }, attrs.getValue(i)) }
                    at.link(e, null)
                    at = e
                }
                override fun endElement(uri: String?, local: String?, qName: String?) { flush(); at = at.parentNode!!; scopes.removeAt(scopes.size - 1) }
                override fun characters(ch: CharArray, start: Int, length: Int) { text.append(ch, start, length) }
                override fun ignorableWhitespace(ch: CharArray, start: Int, length: Int) { text.append(ch, start, length) }
                override fun resolveEntity(publicId: String?, systemId: String?) = InputSource(StringReader(""))
                override fun fatalError(e: org.xml.sax.SAXParseException) = throw e
            }
            factory.newSAXParser().parse(ByteArrayInputStream(bytes), handler)
            doc.documentElement
            return doc
        }
    }
}
