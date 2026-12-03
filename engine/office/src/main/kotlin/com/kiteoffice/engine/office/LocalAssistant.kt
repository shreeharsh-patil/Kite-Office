package com.kiteoffice.engine.office

import java.util.Locale

/**
 * Deterministic, fully offline writing assistance. It does no network calls and invents no facts:
 * summaries are extractive and rewrites only remove filler and tighten spacing.
 */
object LocalAssistant {
    private val stopWords = setOf(
        "the", "and", "for", "that", "with", "this", "from", "have", "will", "been", "were", "they", "their", "there", "which", "would", "could", "should",
        "about", "into", "than", "then", "when", "what", "your", "you", "are", "was", "has", "had", "not", "but", "can", "all", "also", "its", "our", "out", "more",
        "a", "an", "as", "at", "be", "by", "in", "is", "it", "of", "on", "or", "to", "we", "he", "she", "his", "her", "i",
    )

    fun sentences(text: String): List<String> = text.replace(Regex("\\s+"), " ")
        .split(Regex("(?<=[.!?])\\s+"))
        .map { it.trim() }
        .filter { it.length > 1 }

    fun summarize(text: String, maxSentences: Int = 3): String {
        val all = sentences(text)
        if (all.size <= maxSentences) return all.joinToString(" ")
        val freq = HashMap<String, Int>()
        for (word in words(text)) freq[word] = (freq[word] ?: 0) + 1
        val scored = all.mapIndexed { index, sentence ->
            val ws = words(sentence).ifEmpty { listOf("") }
            val score = ws.sumOf { (freq[it] ?: 0).toDouble() } / ws.size + if (index == 0) 0.35 else 0.0
            index to score
        }.sortedByDescending { it.second }.take(maxSentences).sortedBy { it.first }
        return scored.joinToString(" ") { all[it.first] }
    }

    fun keyPoints(text: String, max: Int = 5): List<String> = summarize(text, max)
        .let(::sentences)
        .map { it.removePrefix("- ").trim() }

    /** Tightening pass: removes common filler phrases and duplicate whitespace, preserving meaning. */
    fun tighten(text: String): String {
        var out = text
        val fillers = listOf(
            "\\bin order to\\b" to "to",
            "\\bdue to the fact that\\b" to "because",
            "\\bat this point in time\\b" to "now",
            "\\bin the event that\\b" to "if",
            "\\bhas the ability to\\b" to "can",
            "\\bis able to\\b" to "can",
            "\\ba large number of\\b" to "many",
            "\\bin spite of the fact that\\b" to "although",
            "\\bfor the purpose of\\b" to "for",
            "\\breally very\\b" to "very",
            "\\bvery unique\\b" to "unique",
            "\\bbasically\\s+" to "",
            "\\bactually\\s+" to "",
            "\\bit is important to note that\\s+" to "",
        )
        for ((pattern, to) in fillers) out = out.replace(Regex(pattern, RegexOption.IGNORE_CASE), to)
        out = out.replace(Regex("[ \\t]+"), " ").replace(Regex(" *\\n *"), "\n").replace(Regex("\\n{3,}"), "\n\n").trim()
        return out.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
    }

    fun outline(text: String, max: Int = 6): String {
        val points = keyPoints(text, max)
        if (points.isEmpty()) return ""
        val title = points.first().trimEnd('.', '!', '?').take(60)
        return buildString {
            appendLine("# $title")
            appendLine()
            for (point in points.drop(1)) appendLine("- ${point.trimEnd('.')}")
        }.trim()
    }

    private fun words(text: String): List<String> = Regex("[A-Za-z][A-Za-z'-]{2,}").findAll(text.lowercase(Locale.ROOT))
        .map { it.value }.filter { it !in stopWords }.toList()
}
