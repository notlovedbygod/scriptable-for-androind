package com.notlovedbygod.scriptable.ui.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/**
 * «Умный» ввод: автоотступ на Enter, автозакрытие скобок и кавычек, перескок через
 * уже стоящую закрывающую скобку. Срабатывает только когда пользователь ввёл ровно один
 * символ без выделения — вставка, удаление и IME-замены проходят без изменений.
 */
object EditorAutoFormat {
    const val INDENT = "  "
    private val PAIRS = mapOf('(' to ')', '[' to ']', '{' to '}')
    private val CLOSERS = setOf(')', ']', '}')
    private val QUOTES = setOf('"', '\'', '`')

    fun process(old: TextFieldValue, new: TextFieldValue): TextFieldValue {
        val o = old.text
        val n = new.text
        if (n.length != o.length + 1 || !old.selection.collapsed || !new.selection.collapsed) return new
        val pos = old.selection.start
        if (new.selection.start != pos + 1) return new
        if (!n.regionMatches(0, o, 0, pos) || !n.regionMatches(pos + 1, o, pos, o.length - pos)) return new
        if (old.composition != null || new.composition != null) return new

        val typed = n[pos]
        val next = o.getOrNull(pos)
        return when {
            typed == '\n' -> newLine(o, pos)
            typed in CLOSERS && next == typed -> TextFieldValue(o, TextRange(pos + 1))
            typed == '}' -> dedentClosingBrace(n, pos) ?: new
            typed in PAIRS && (next == null || next.isWhitespace() || next in CLOSERS || next == ';' || next == ',') ->
                insert(o, pos, "$typed${PAIRS.getValue(typed)}", 1)
            typed in QUOTES && next == typed -> TextFieldValue(o, TextRange(pos + 1))
            typed in QUOTES && shouldPairQuote(o, pos) -> insert(o, pos, "$typed$typed", 1)
            else -> new
        }
    }

    /** Вставляет текст на месте курсора (используется панелью символов). */
    fun typeText(value: TextFieldValue, text: String): TextFieldValue {
        val start = value.selection.min
        val end = value.selection.max
        val result = value.text.substring(0, start) + text + value.text.substring(end)
        return TextFieldValue(result, TextRange(start + text.length))
    }

    private fun newLine(text: String, pos: Int): TextFieldValue {
        val lineStart = text.lastIndexOf('\n', pos - 1) + 1
        val indent = text.substring(lineStart, pos).takeWhile { it == ' ' || it == '\t' }
        val before = text.substring(lineStart, pos).trimEnd().lastOrNull()
        val after = text.getOrNull(pos)
        return when {
            before != null && before in PAIRS && after == PAIRS[before] -> {
                // {|}  →  {\n  |\n}
                val inner = "\n$indent$INDENT"
                insert(text, pos, inner + "\n" + indent, inner.length)
            }
            before != null && before in PAIRS -> {
                val inserted = "\n$indent$INDENT"
                insert(text, pos, inserted, inserted.length)
            }
            else -> {
                val inserted = "\n$indent"
                insert(text, pos, inserted, inserted.length)
            }
        }
    }

    /** Если '}' набрана в строке из одних пробелов — уменьшает отступ на один уровень. */
    private fun dedentClosingBrace(text: String, bracePos: Int): TextFieldValue? {
        val lineStart = text.lastIndexOf('\n', bracePos - 1) + 1
        val prefix = text.substring(lineStart, bracePos)
        if (prefix.isEmpty() || prefix.any { it != ' ' } || prefix.length < INDENT.length) return null
        val updated = text.removeRange(lineStart, lineStart + INDENT.length)
        return TextFieldValue(updated, TextRange(bracePos + 1 - INDENT.length))
    }

    private fun shouldPairQuote(text: String, pos: Int): Boolean {
        val prev = text.getOrNull(pos - 1)
        val next = text.getOrNull(pos)
        val prevOk = prev == null || !(prev.isLetterOrDigit() || prev == '\\' || prev == '_')
        val nextOk = next == null || next.isWhitespace() || next in CLOSERS || next == ';' || next == ','
        return prevOk && nextOk
    }

    private fun insert(text: String, pos: Int, inserted: String, cursorOffset: Int): TextFieldValue =
        TextFieldValue(text.substring(0, pos) + inserted + text.substring(pos), TextRange(pos + cursorOffset))
}
