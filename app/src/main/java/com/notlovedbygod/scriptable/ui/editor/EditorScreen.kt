package com.notlovedbygod.scriptable.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.notlovedbygod.scriptable.container
import com.notlovedbygod.scriptable.ui.theme.blackTopBarColors
import kotlinx.coroutines.launch

/** Символы на панели над клавиатурой: подпись → вставляемый текст. */
private val SYMBOLS = listOf(
    "⇥" to EditorAutoFormat.INDENT,
    "{" to "{", "}" to "}", "(" to "(", ")" to ")", "[" to "[", "]" to "]",
    ";" to ";", "=" to "=", "\"" to "\"", "'" to "'", "`" to "`",
    "." to ".", "," to ",", "=>" to " => ",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(scriptId: String, onBack: () -> Unit, onRun: () -> Unit, onDocs: () -> Unit) {
    val app = LocalContext.current.container
    val viewModel = viewModel(key = "editor-$scriptId") { EditorViewModel(app, scriptId) }
    val meta by viewModel.meta.collectAsStateWithLifecycle()
    val editor = viewModel.editor
    val scope = rememberCoroutineScope()

    val saveAndBack: () -> Unit = {
        scope.launch {
            viewModel.saveNow()
            onBack()
        }
    }
    BackHandler(onBack = saveAndBack)

    Scaffold(
        topBar = {
            TopAppBar(
                colors = blackTopBarColors(),
                title = {
                    Column {
                        Text(meta?.name ?: "Скрипт", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (viewModel.saved) "Сохранено" else "Изменено…",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = saveAndBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    IconButton(onClick = { editor?.undo() }, enabled = editor?.canUndo == true) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Отменить")
                    }
                    IconButton(onClick = { editor?.redo() }, enabled = editor?.canRedo == true) {
                        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Повторить")
                    }
                    IconButton(onClick = onDocs) {
                        Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = "Справка")
                    }
                    IconButton(onClick = {
                        scope.launch {
                            viewModel.saveNow()
                            onRun()
                        }
                    }) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Запустить")
                    }
                },
            )
        },
    ) { padding ->
        // consumeWindowInsets: нижний отступ Scaffold уже учтён, imePadding добавит только клавиатуру.
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
            if (editor == null) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                CodeEditor(editor, Modifier.weight(1f).fillMaxWidth())
                HorizontalDivider()
                SymbolBar(onSymbol = editor::type)
            }
        }
    }
}

@Composable
private fun SymbolBar(onSymbol: (String) -> Unit) {
    Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 4.dp),
        ) {
            SYMBOLS.forEach { (label, text) ->
                TextButton(onClick = { onSymbol(text) }) {
                    Text(label, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}
