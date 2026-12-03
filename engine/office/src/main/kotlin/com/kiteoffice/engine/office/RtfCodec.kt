package com.kiteoffice.engine.office

/** Dependency-free RTF subset. It intentionally does not run fields, macros or embedded objects. */
object RtfCodec {
    private const val HEX = "0123456789abcdef"
    private data class State(
        val bold: Boolean = false,
        val italic: Boolean = false,
        val underline: Boolean = false,
        val strike: Boolean = false,
        val script: TextScript = TextScript.NORMAL,
        val halfPoints: Int = 22,
        val skip: Boolean = false,
    )

    fun read(rtf: String): WordDocument {
        val blocks = ArrayList<WordBlock>()
        val runs = ArrayList<TextRun>()
        val text = StringBuilder()
        var state = State()
        val stack = ArrayDeque<State>()
        var i = 0
        val skipDestinations = setOf("fonttbl", "colortbl", "stylesheet", "info", "pict", "object", "header", "footer", "field", "listtable", "listoverridetable", "rsidtbl", "generator", "themedata", "colorschememapping", "latentstyles", "datastore")

        fun flushRun() {
            if (text.isNotEmpty()) {
                runs += TextRun(text.toString(), bold = state.bold, italic = state.italic, underline = state.underline, fontSizeSp = state.halfPoints / 2f, strike = state.strike, script = state.script)
                text.clear()
            }
        }
        fun flushBlock(style: BlockStyle = BlockStyle.BODY) {
            flushRun()
            blocks += WordBlock(style = style, runs = runs.toList().ifEmpty { listOf(TextRun()) })
            runs.clear()
        }

        while (i < rtf.length) {
            val ch = rtf[i]
            when {
                ch == '{' -> { if (!state.skip) flushRun(); stack.addLast(state); i++ }
                ch == '}' -> { if (!state.skip) flushRun(); state = stack.removeLastOrNull() ?: State(); i++ }
                ch == '\\' -> {
                    i++
                    if (i >= rtf.length) break
                    val next = rtf[i]
                    if (next == '\'' && i + 2 < rtf.length) {
                        val code = rtf.substring(i + 1, i + 3).toIntOrNull(16)
                        if (code != null && !state.skip) text.append(code.toChar())
                        i += 3
                    } else if (next == '\\' || next == '{' || next == '}') {
                        if (!state.skip) text.append(next)
                        i++
                    } else if (next == '*') {
                        state = state.copy(skip = true)
                        i++
                    } else if (next == '~') {
                        if (!state.skip) text.append(' ')
                        i++
                    } else if (next.isLetter()) {
                        val start = i
                        while (i < rtf.length && rtf[i].isLetter()) i++
                        val word = rtf.substring(start, i)
                        val numStart = i
                        if (i < rtf.length && (rtf[i] == '-' || rtf[i].isDigit())) {
                            if (rtf[i] == '-') i++
                            while (i < rtf.length && rtf[i].isDigit()) i++
                        }
                        val num = rtf.substring(numStart, i).toIntOrNull()
                        if (i < rtf.length && rtf[i] == ' ') i++
                        if (word in skipDestinations) state = state.copy(skip = true)
                        if (!state.skip) {
                            val nextState = when (word) {
                                "b" -> state.copy(bold = num != 0)
                                "i" -> state.copy(italic = num != 0)
                                "ul" -> state.copy(underline = num != 0)
                                "strike" -> state.copy(strike = num != 0)
                                "super" -> state.copy(script = TextScript.SUPERSCRIPT)
                                "sub" -> state.copy(script = TextScript.SUBSCRIPT)
                                "nosupersub" -> state.copy(script = TextScript.NORMAL)
                                "ulnone" -> state.copy(underline = false)
                                "plain" -> state.copy(bold = false, italic = false, underline = false, strike = false, script = TextScript.NORMAL, halfPoints = 22)
                                "fs" -> if (num != null) state.copy(halfPoints = num.coerceIn(8, 144)) else state
                                else -> state
                            }
                            if (nextState != state) {
                                flushRun()
                                state = nextState
                            } else when (word) {
                                "par", "line" -> flushBlock(if (state.skip) BlockStyle.BODY else BlockStyle.BODY)
                                "tab" -> text.append('\t')
                                "u" -> if (num != null) {
                                    text.append(num.toChar())
                                    if (i < rtf.length && rtf[i] == '?') i++
                                }
                            }
                        }
                    } else {
                        i++
                    }
                }
                ch == '\r' || ch == '\n' -> i++
                else -> { if (!state.skip) text.append(ch); i++ }
            }
        }
        flushRun()
        if (runs.isNotEmpty() || blocks.isEmpty()) blocks += WordBlock(runs = runs.toList().ifEmpty { listOf(TextRun()) })
        return WordDocument("Untitled", blocks)
    }

    fun write(document: WordDocument): String {
        val out = StringBuilder()
        out.append("{\\rtf1\\ansi\\deff0{\\fonttbl{\\f0 Georgia;}}\n")
        for (block in document.blocks) {
            if (block.note != null) continue
            if (block.imageId != null) {
                val img = document.imageFor(block)
                val bytes = img?.let(document::bytesFor)
                val kind = when (img?.contentType) { "image/png" -> "pngblip"; "image/jpeg" -> "jpegblip"; else -> null }
                if (bytes != null && kind != null) {
                    out.append("\\pard\\sa160 {\\pict\\$kind\\picwgoal${(img.widthEmu ?: 3_810_000L) / 635}\\pichgoal${(img.heightEmu ?: 2_540_000L) / 635}\n")
                    for (b in bytes) out.append(HEX[(b.toInt() shr 4) and 15]).append(HEX[b.toInt() and 15])
                    out.append("}\\par\n")
                }
                continue
            }
            if (block.isPageBreakBlock) {
                out.append("\\page\n")
                continue
            }
            out.append("\\pard\\sa160")
            when (block.style) {
                BlockStyle.TITLE -> out.append("\\fs44\\b")
                BlockStyle.HEADING_1 -> out.append("\\fs36\\b")
                BlockStyle.HEADING_2 -> out.append("\\fs28\\b")
                BlockStyle.HEADING_3 -> out.append("\\fs24\\b")
                BlockStyle.QUOTE -> out.append("\\li720\\i")
                BlockStyle.BULLET -> out.append("\\li720\\fi-360 ")
                BlockStyle.NUMBERED -> out.append("\\li720\\fi-360 ")
                BlockStyle.BODY -> Unit
            }
            when (block.alignment) {
                BlockAlignment.CENTER -> out.append("\\qc")
                BlockAlignment.END -> out.append("\\qr")
                BlockAlignment.JUSTIFY -> out.append("\\qj")
                BlockAlignment.START -> out.append("\\ql")
            }
            out.append(' ')
            if (block.style == BlockStyle.BULLET) out.append("\\u8226? ")
            if (block.style == BlockStyle.NUMBERED) out.append("1. ")
            for (run in block.runs) {
                out.append("{\\plain")
                if (run.bold) out.append("\\b")
                if (run.italic) out.append("\\i")
                if (run.underline) out.append("\\ul")
                if (run.strike) out.append("\\strike")
                when (run.script) {
                    TextScript.SUPERSCRIPT -> out.append("\\super")
                    TextScript.SUBSCRIPT -> out.append("\\sub")
                    TextScript.NORMAL -> Unit
                }
                run.fontSizeSp?.let { out.append("\\fs${(it * 2).toInt()}") }
                out.append(' ')
                for (ch in run.text) {
                    when (ch) {
                        '\\', '{', '}' -> out.append('\\').append(ch)
                        '\n' -> out.append("\\line ")
                        '\t' -> out.append("\\tab ")
                        else -> if (ch.code < 128) out.append(ch) else out.append("\\u${ch.code.toShort()}?")
                    }
                }
                out.append('}')
            }
            out.append("\\par\n")
        }
        out.append("}")
        return out.toString()
    }
}
