package com.kiteoffice.engine.office

import com.kiteoffice.core.document.DocumentException
import com.kiteoffice.engine.office.xml.Document
import java.nio.charset.StandardCharsets
import javax.xml.XMLConstants
import javax.xml.parsers.SAXParserFactory

/**
 * Single hardened XML entry point for every office format.
 *
 * Android's SAXParserFactory rejects most hardening switches: unknown features throw, and
 * `setXIncludeAware` throws UnsupportedOperationException even when passed `false`. Every switch is
 * therefore best effort, and the guarantee that matters (no DTD, so no entity expansion or external
 * fetches) is enforced here on the bytes instead of being delegated to the platform parser.
 */
internal object SafeXml {
    // Finding the platform's parser costs far more than parsing the small pieces a writer builds, so each thread keeps one.
    private val factory = ThreadLocal<SAXParserFactory>()

    fun parse(bytes: ByteArray, malformedMessage: String): Document {
        if (declaresDoctype(bytes)) throw DocumentException("This file contains a document type declaration, which is blocked for safety")
        return try {
            Document.parse(bytes, factory.get() ?: newFactory().also(factory::set))
        } catch (e: Exception) {
            throw DocumentException(malformedMessage, e)
        }
    }

    internal fun newFactory(factory: SAXParserFactory = SAXParserFactory.newInstance()): SAXParserFactory = factory.apply {
        // Prefixes are resolved by the tree itself, because Android and the JVM report them differently.
        isNamespaceAware = false
        attempt { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
        attempt { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        attempt { setFeature("http://xml.org/sax/features/external-general-entities", false) }
        attempt { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        attempt { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
        attempt { isXIncludeAware = false }
    }

    private inline fun attempt(block: () -> Unit) {
        try { block() } catch (_: Exception) { /* Not supported by this platform's parser. */ }
    }

    /** A DOCTYPE may only appear in the prolog, so scanning stops at the root element. */
    private fun declaresDoctype(bytes: ByteArray): Boolean {
        val text = decodeProlog(bytes)
        var i = 0
        while (i < text.length) {
            val open = text.indexOf('<', i)
            if (open < 0) return false
            i = when {
                text.startsWith("<!--", open) -> text.indexOf("-->", open + 4).let { if (it < 0) return false else it + 3 }
                text.startsWith("<?", open) -> text.indexOf("?>", open + 2).let { if (it < 0) return false else it + 2 }
                text.startsWith("<!", open) -> return true
                else -> return false
            }
        }
        return false
    }

    private fun decodeProlog(bytes: ByteArray): String {
        fun at(i: Int) = bytes.getOrNull(i)?.toInt()?.and(0xFF) ?: -1
        val charset = when {
            at(0) == 0xFE && at(1) == 0xFF || at(0) == 0 && at(1) == '<'.code -> StandardCharsets.UTF_16BE
            at(0) == 0xFF && at(1) == 0xFE || at(0) == '<'.code && at(1) == 0 -> StandardCharsets.UTF_16LE
            else -> StandardCharsets.ISO_8859_1
        }
        return String(bytes, charset)
    }
}
