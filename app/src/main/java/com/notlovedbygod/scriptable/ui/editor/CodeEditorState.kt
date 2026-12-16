package com.notlovedbygod.scriptable.ui.editor

import android.os.SystemClock
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.TextFieldValue

/** Состояние редактора: текст, курсор и история отмены/повтора. */
@Stable
class CodeEditorState(initialText: String) {
    var value by mutableStateOf(TextFieldValue(initialText))
        private set

    private val history = EditHistory()

    val text: String get() = value.text
    val canUndo: Boolean get() = history.version.let { history.canUndo }
    val canRedo: Boolean get() = history.version.let { history.canRedo }

    fun onValueChange(newValue: TextFieldValue) {
        commit(EditorAutoFormat.process(value, newValue))
    }

    /** Ввод с панели символов: ведёт себя как набор с клавиатуры (с автозакрытием скобок). */
    fun type(symbol: String) {
        val typed = EditorAutoFormat.typeText(value, symbol)
        if (symbol.length == 1) onValueChange(typed) else commit(typed)
    }

    fun undo() {
        history.undo(value)?.let { value = it }
    }

    fun redo() {
        history.redo(value)?.let { value = it }
    }

    private fun commit(newValue: TextFieldValue) {
        if (newValue.text != value.text) history.record(value, newValue)
        value = newValue
    }
}

/**
 * История правок. Набор подряд идущих символов объединяется в одну запись, чтобы «Отменить»
 * откатывало слово, а не букву. Глубина ограничена: каждая запись — полная копия текста.
 */
private class EditHistory(private val limit: Int = 100) {
    private val undoStack = ArrayDeque<TextFieldValue>()
    private val redoStack = ArrayDeque<TextFieldValue>()
    private var lastRecordAt = 0L
    private var lastWasTyping = false

    /** Меняется при каждом изменении стеков — для пересчёта canUndo/canRedo в Compose. */
    var version by mutableIntStateOf(0)
        private set

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun record(before: TextFieldValue, after: TextFieldValue) {
        val now = SystemClock.uptimeMillis()
        val delta = after.text.length - before.text.length
        val start = before.selection.min.coerceIn(0, after.text.length)
        val end = (start + delta).coerceIn(start, after.text.length)
        val typing = delta in 1..2 && after.text.substring(start, end).none { it == '\n' }
        val coalesce = typing && lastWasTyping && now - lastRecordAt < COALESCE_MS && undoStack.isNotEmpty()
        if (!coalesce) {
            undoStack.addLast(before)
            if (undoStack.size > limit) undoStack.removeFirst()
        }
        redoStack.clear()
        lastRecordAt = now
        lastWasTyping = typing
        version++
    }

    fun undo(current: TextFieldValue): TextFieldValue? {
        val previous = undoStack.removeLastOrNull() ?: return null
        redoStack.addLast(current)
        lastWasTyping = false
        version++
        return previous
    }

    fun redo(current: TextFieldValue): TextFieldValue? {
        val next = redoStack.removeLastOrNull() ?: return null
        undoStack.addLast(current)
        lastWasTyping = false
        version++
        return next
    }

    private companion object {
        const val COALESCE_MS = 1000L
    }
}
