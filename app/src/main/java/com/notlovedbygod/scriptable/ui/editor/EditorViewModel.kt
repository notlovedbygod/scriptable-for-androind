package com.notlovedbygod.scriptable.ui.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.notlovedbygod.scriptable.AppContainer
import com.notlovedbygod.scriptable.data.ScriptMeta
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class EditorViewModel(private val app: AppContainer, private val scriptId: String) : ViewModel() {
    val meta: StateFlow<ScriptMeta?> = app.scripts.scripts
        .map { list -> list.firstOrNull { it.id == scriptId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), app.scripts.get(scriptId))

    /** null, пока исходник читается с диска. */
    var editor by mutableStateOf<CodeEditorState?>(null)
        private set

    var saved by mutableStateOf(true)
        private set

    private val saveMutex = Mutex()
    private var lastSaved: String? = null

    init {
        viewModelScope.launch {
            val source = app.scripts.readSource(scriptId)
            lastSaved = source
            val state = CodeEditorState(source)
            editor = state
            autosave(state)
        }
    }

    @OptIn(FlowPreview::class)
    private suspend fun autosave(state: CodeEditorState) {
        snapshotFlow { state.text }
            .distinctUntilChanged()
            .map { text ->
                saved = text == lastSaved
                text
            }
            .debounce(AUTOSAVE_DELAY_MS)
            .collect { save(it) }
    }

    /** Сохраняет немедленно (перед запуском и при выходе из редактора). */
    suspend fun saveNow() {
        editor?.text?.let { save(it) }
    }

    private suspend fun save(text: String) = saveMutex.withLock {
        if (text == lastSaved) return@withLock
        // NonCancellable: начатая запись должна завершиться, даже если экран закрывают.
        withContext(NonCancellable) { app.scripts.writeSource(scriptId, text) }
        lastSaved = text
        saved = editor?.text == text
    }

    override fun onCleared() {
        val text = editor?.text ?: return
        if (text != lastSaved) app.appScope.launch { app.scripts.writeSource(scriptId, text) }
    }

    private companion object {
        const val AUTOSAVE_DELAY_MS = 800L
    }
}
