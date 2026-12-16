package com.notlovedbygod.scriptable.ui.editor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

enum class TokenKind { KEYWORD, LITERAL, STRING, NUMBER, COMMENT, API, FUNCTION }

/**
 * Однопроходный лексер JavaScript для подсветки. Не строит AST и не различает регулярные
 * выражения (они подсвечиваются как обычный текст), зато работает за O(n) и обрабатывает
 * шаблонные строки с вложенными ${...}.
 */
object JsLexer {
    private val KEYWORDS = hashSetOf(
        "async", "await", "break", "case", "catch", "class", "const", "continue", "debugger",
        "default", "delete", "do", "else", "export", "extends", "finally", "for", "function", "if",
        "import", "in", "instanceof", "let", "new", "of", "return", "static", "super", "switch",
        "this", "throw", "try", "typeof", "var", "void", "while", "with", "yield",
    )
    private val LITERALS = hashSetOf("true", "false", "null", "undefined", "NaN", "Infinity")
    private val API_NAMES = hashSetOf(
        "console", "http", "fs", "storage", "keychain", "notify", "clipboard", "device", "ui", "app",
        "widget", "sleep", "setTimeout", "clearTimeout", "JSON", "Math", "Promise", "Object", "Array",
        "String", "Number", "Boolean", "Date", "Error", "RegExp", "Map", "Set", "parseInt", "parseFloat",
    )

    fun tokenize(src: String, emit: (kind: TokenKind, start: Int, end: Int) -> Unit) {
        val n = src.length
        // Для каждой открытой подстановки ${...} — глубина фигурных скобок, на которой она закроется.
        val templateStack = ArrayList<Int>()
        var braceDepth = 0
        var i = 0

        // Сканирует тело шаблонной строки с позиции from; start — начало токена для подсветки.
        fun scanTemplate(start: Int, from: Int): Int {
            var j = from
            while (j < n) {
                when (src[j]) {
                    '\\' -> j += 2
                    '`' -> {
                        emit(TokenKind.STRING, start, j + 1)
                        return j + 1
                    }
                    '$' -> if (j + 1 < n && src[j + 1] == '{') {
                        emit(TokenKind.STRING, start, j + 2)
                        templateStack.add(braceDepth)
                        return j + 2
                    } else {
                        j++
                    }
                    else -> j++
                }
            }
            emit(TokenKind.STRING, start, n)
            return n
        }

        while (i < n) {
            val c = src[i]
            when {
                c == '/' && i + 1 < n && src[i + 1] == '/' -> {
                    val end = src.indexOf('\n', i).let { if (it < 0) n else it }
                    emit(TokenKind.COMMENT, i, end)
                    i = end
                }
                c == '/' && i + 1 < n && src[i + 1] == '*' -> {
                    val close = src.indexOf("*/", i + 2)
                    val end = if (close < 0) n else close + 2
                    emit(TokenKind.COMMENT, i, end)
                    i = end
                }
                c == '"' || c == '\'' -> {
                    val end = scanQuoted(src, i, c)
                    emit(TokenKind.STRING, i, end)
                    i = end
                }
                c == '`' -> i = scanTemplate(i, i + 1)
                c == '{' -> {
                    braceDepth++
                    i++
                }
                c == '}' -> {
                    if (templateStack.isNotEmpty() && templateStack[templateStack.lastIndex] == braceDepth) {
                        templateStack.removeAt(templateStack.lastIndex)
                        i = scanTemplate(i, i + 1)
                    } else {
                        braceDepth--
                        i++
                    }
                }
                c.isDigit() || (c == '.' && i + 1 < n && src[i + 1].isDigit()) -> {
                    var j = i + 1
                    while (j < n && (src[j].isLetterOrDigit() || src[j] == '.' || src[j] == '_')) j++
                    emit(TokenKind.NUMBER, i, j)
                    i = j
                }
                isIdentStart(c) -> {
                    var j = i + 1
                    while (j < n && isIdentPart(src[j])) j++
                    classify(src, i, j)?.let { emit(it, i, j) }
                    i = j
                }
                else -> i++
            }
        }
    }

    private fun classify(src: String, start: Int, end: Int): TokenKind? {
        val word = src.substring(start, end)
        val afterDot = previousNonSpace(src, start) == '.'
        val call = nextNonSpace(src, end) == '('
        return when {
            afterDot -> if (call) TokenKind.FUNCTION else null
            word in KEYWORDS -> TokenKind.KEYWORD
            word in LITERALS -> TokenKind.LITERAL
            word in API_NAMES -> TokenKind.API
            call -> TokenKind.FUNCTION
            else -> null
        }
    }

    private fun scanQuoted(src: String, start: Int, quote: Char): Int {
        var j = start + 1
        while (j < src.length) {
            when (src[j]) {
                '\\' -> j += 2
                quote -> return j + 1
                '\n' -> return j // незакрытая строка заканчивается на переводе строки
                else -> j++
            }
        }
        return src.length
    }

    private fun previousNonSpace(src: String, index: Int): Char? {
        var j = index - 1
        while (j >= 0 && (src[j] == ' ' || src[j] == '\t')) j--
        return if (j >= 0) src[j] else null
    }

    private fun nextNonSpace(src: String, index: Int): Char? {
        var j = index
        while (j < src.length && (src[j] == ' ' || src[j] == '\t')) j++
        return if (j < src.length) src[j] else null
    }

    private fun isIdentStart(c: Char) = c.isLetter() || c == '_' || c == '$'

    private fun isIdentPart(c: Char) = c.isLetterOrDigit() || c == '_' || c == '$'
}

data class SyntaxPalette(
    val keyword: SpanStyle,
    val literal: SpanStyle,
    val string: SpanStyle,
    val number: SpanStyle,
    val comment: SpanStyle,
    val api: SpanStyle,
    val function: SpanStyle,
) {
    fun style(kind: TokenKind): SpanStyle = when (kind) {
        TokenKind.KEYWORD -> keyword
        TokenKind.LITERAL -> literal
        TokenKind.STRING -> string
        TokenKind.NUMBER -> number
        TokenKind.COMMENT -> comment
        TokenKind.API -> api
        TokenKind.FUNCTION -> function
    }

    companion object {
        val Dark = SyntaxPalette(
            keyword = SpanStyle(color = Color(0xFFFFFFFF), fontWeight = FontWeight.Bold),
            literal = SpanStyle(color = Color(0xFFD0D0D0), fontWeight = FontWeight.Bold),
            string = SpanStyle(color = Color(0xFFA8A8A8)),
            number = SpanStyle(color = Color(0xFFD0D0D0)),
            comment = SpanStyle(color = Color(0xFF5C5C5C), fontStyle = FontStyle.Italic),
            api = SpanStyle(color = Color(0xFFE0E0E0)),
            function = SpanStyle(color = Color(0xFFC8C8C8)),
        )
        val Light = SyntaxPalette(
            keyword = SpanStyle(color = Color(0xFF7C3AED)),
            literal = SpanStyle(color = Color(0xFFC62828)),
            string = SpanStyle(color = Color(0xFF2E7D32)),
            number = SpanStyle(color = Color(0xFFD84315)),
            comment = SpanStyle(color = Color(0xFF8A8F98), fontStyle = FontStyle.Italic),
            api = SpanStyle(color = Color(0xFF1565C0)),
            function = SpanStyle(color = Color(0xFF8D6E00)),
        )
    }
}

/**
 * Подсветка как VisualTransformation. Текст токенизируется только когда он изменился:
 * результат запоминается, а повторные вызовы filter (рекомпозиции, мигание курсора) берут кэш.
 */
class JsHighlightTransformation(private val palette: SyntaxPalette) : VisualTransformation {
    private var cachedText: String? = null
    private var cachedResult: AnnotatedString? = null

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val cached = cachedResult
        val highlighted = if (cached != null && raw == cachedText) {
            cached
        } else {
            highlight(raw).also {
                cachedText = raw
                cachedResult = it
            }
        }
        return TransformedText(highlighted, OffsetMapping.Identity)
    }

    private fun highlight(raw: String): AnnotatedString {
        val builder = AnnotatedString.Builder(raw)
        JsLexer.tokenize(raw) { kind, start, end ->
            if (end > start) builder.addStyle(palette.style(kind), start, end.coerceAtMost(raw.length))
        }
        return builder.toAnnotatedString()
    }
}
