package com.notlovedbygod.scriptable.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Редактор кода на BasicTextField: номера строк, подсветка, горизонтальная прокрутка без
 * переноса строк. Номера строк и текст лежат в одном вертикально прокручиваемом Row и
 * используют один стиль (шрифт и lineHeight), поэтому строки всегда совпадают.
 */
@Composable
fun CodeEditor(state: CodeEditorState, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < 0.5f
    val highlighter = remember(dark) { JsHighlightTransformation(if (dark) SyntaxPalette.Dark else SyntaxPalette.Light) }
    val textStyle = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = colors.onSurface,
    )
    val text = state.value.text
    val lineCount = remember(text) { text.count { it == '\n' } + 1 }
    val gutter = remember(lineCount) { (1..lineCount).joinToString("\n") }
    val verticalScroll = rememberScrollState()
    val horizontalScroll = rememberScrollState()
    var codeAreaWidth by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current

    BoxWithConstraints(modifier.background(colors.background)) {
        val viewportHeight = maxHeight
        Row(Modifier.fillMaxSize().verticalScroll(verticalScroll)) {
            Text(
                text = gutter,
                style = textStyle.copy(color = colors.onSurfaceVariant.copy(alpha = 0.6f), textAlign = TextAlign.End),
                modifier = Modifier
                    .background(colors.surfaceVariant.copy(alpha = 0.4f))
                    .heightIn(min = viewportHeight)
                    .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            )
            Box(
                Modifier
                    .weight(1f)
                    .onSizeChanged { codeAreaWidth = it.width }
                    .horizontalScroll(horizontalScroll),
            ) {
                BasicTextField(
                    value = state.value,
                    onValueChange = state::onValueChange,
                    textStyle = textStyle,
                    visualTransformation = highlighter,
                    cursorBrush = SolidColor(colors.primary),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Ascii,
                    ),
                    modifier = Modifier
                        .widthIn(min = with(density) { codeAreaWidth.toDp() })
                        .heightIn(min = viewportHeight)
                        .padding(8.dp),
                )
            }
        }
    }
}
