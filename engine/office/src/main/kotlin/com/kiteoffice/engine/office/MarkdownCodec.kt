package com.kiteoffice.engine.office

/** Small Markdown reader/writer for the text subset Kite edits. */
object MarkdownCodec {
    fun read(text: String): WordDocument {
        val blocks = ArrayList<WordBlock>()
        for (line in text.replace("\r\n", "\n").replace('\r', '\n').split('\n')) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            val (style, content) = when {
                trimmed.startsWith("### ") -> BlockStyle.HEADING_3 to trimmed.removePrefix("### ")
                trimmed.startsWith("## ") -> BlockStyle.HEADING_2 to trimmed.removePrefix("## ")
                trimmed.startsWith("# ") -> BlockStyle.HEADING_1 to trimmed.removePrefix("# ")
                trimmed.startsWith("> ") -> BlockStyle.QUOTE to trimmed.removePrefix("> ")
                trimmed.startsWith("- ") || trimmed.startsWith("* ") -> BlockStyle.BULLET to trimmed.drop(2)
                Regex("^\\d+\\.\\s+").containsMatchIn(trimmed) -> BlockStyle.NUMBERED to trimmed.replaceFirst(Regex("^\\d+\\.\\s+"), "")
                else -> BlockStyle.BODY to trimmed
            }
            blocks += WordBlock(style = style, runs = inline(content))
        }
        return WordDocument("Untitled", blocks.ifEmpty { listOf(WordBlock()) })
    }

    fun write(document: WordDocument): String = document.blocks.joinToString("\n\n") { block ->
        val content = block.runs.joinToString("") { run ->
            var t = run.text
            if (run.bold) t = "**$t**"
            if (run.italic) t = "*$t*"
            if (run.strike && t.isNotEmpty()) t = "~~$t~~"
            t
        }
        when (block.style) {
            BlockStyle.TITLE -> "# $content"
            BlockStyle.HEADING_1 -> "# $content"
            BlockStyle.HEADING_2 -> "## $content"
            BlockStyle.HEADING_3 -> "### $content"
            BlockStyle.QUOTE -> "> $content"
            BlockStyle.BULLET -> "- $content"
            BlockStyle.NUMBERED -> "1. $content"
            BlockStyle.BODY -> content
        }
    } + "\n"

    private fun inline(text: String): List<TextRun> {
        val runs = ArrayList<TextRun>()
        val pattern = Regex("(~~[^~]+~~|\\*\\*[^*]+\\*\\*|\\*[^*]+\\*|`[^`]+`)")
        var last = 0
        for (match in pattern.findAll(text)) {
            if (match.range.first > last) runs += TextRun(text.substring(last, match.range.first))
            val token = match.value
            runs += when {
                token.startsWith("~~") -> TextRun(token.removeSurrounding("~~"), strike = true)
                token.startsWith("**") -> TextRun(token.removeSurrounding("**"), bold = true)
                token.startsWith("`") -> TextRun(token.removeSurrounding("`"), fontFamily = "monospace")
                else -> TextRun(token.removeSurrounding("*"), italic = true)
            }
            last = match.range.last + 1
        }
        if (last < text.length) runs += TextRun(text.substring(last))
        return runs.ifEmpty { listOf(TextRun()) }
    }
}
