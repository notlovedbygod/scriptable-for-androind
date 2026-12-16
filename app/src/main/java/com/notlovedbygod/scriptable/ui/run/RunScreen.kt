package com.notlovedbygod.scriptable.ui.run

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notlovedbygod.scriptable.container
import com.notlovedbygod.scriptable.runtime.LogLevel
import com.notlovedbygod.scriptable.runtime.LogLine
import com.notlovedbygod.scriptable.runtime.RunSession
import com.notlovedbygod.scriptable.runtime.RunSource
import com.notlovedbygod.scriptable.runtime.RunStatus
import com.notlovedbygod.scriptable.ui.theme.blackTopBarColors
import com.notlovedbygod.scriptable.util.restartApp
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Запускает скрипт (один раз на запись в истории навигации) и показывает его выполнение.
 * Повторный вход в тот же экран после поворота не перезапускает скрипт.
 */
@Composable
fun RunRoute(scriptId: String, runSource: RunSource, args: JsonObject, onClose: () -> Unit) {
    val app = LocalContext.current.container
    val current by app.interactive.current.collectAsStateWithLifecycle()
    var started by rememberSaveable(scriptId) { mutableStateOf(false) }
    var notFound by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(scriptId) {
        if (!started) {
            started = true
            notFound = app.interactive.start(scriptId, runSource, args) == null
        }
    }

    RunScreen(
        session = current?.takeIf { it.request.scriptId == scriptId },
        notFound = notFound,
        onClose = onClose,
        onRerun = {
            scope.launch { notFound = app.interactive.start(scriptId, runSource, args) == null }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RunScreen(session: RunSession?, notFound: Boolean, onClose: () -> Unit, onRerun: () -> Unit) {
    val status = session?.status?.collectAsStateWithLifecycle()?.value
    Scaffold(
        topBar = {
            TopAppBar(
                colors = blackTopBarColors(),
                title = {
                    Column {
                        Text(session?.request?.scriptName ?: "Запуск", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (status != null) {
                            Text(
                                status.describe(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    if (status?.isActive == true) {
                        IconButton(onClick = { session?.stop() }) {
                            Icon(Icons.Default.Stop, contentDescription = "Остановить")
                        }
                    } else if (!notFound) {
                        IconButton(onClick = onRerun) {
                            Icon(Icons.Default.Refresh, contentDescription = "Запустить снова")
                        }
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                notFound -> CenteredMessage("Скрипт не найден — возможно, он был удалён")
                session == null || status == null -> CenteredMessage("Нет активного запуска. Нажмите ⟳, чтобы запустить скрипт.")
                else -> Column(Modifier.fillMaxSize()) {
                    StatusBanner(status, hasWidget = session.widgetTree != null)
                    ConsoleView(session, follow = status.isActive)
                }
            }
        }
    }
    UiRequestHost()
}

@Composable
private fun CenteredMessage(text: String) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun StatusBanner(status: RunStatus, hasWidget: Boolean) {
    val context = LocalContext.current
    when (status) {
        RunStatus.Queued, RunStatus.Running -> LinearProgressIndicator(Modifier.fillMaxWidth())
        is RunStatus.Finished -> if (hasWidget) {
            InfoCard(
                "Скрипт построил виджет. Добавьте виджет Scriptable на главный экран и выберите этот скрипт, " +
                    "либо нажмите «Обновить виджеты» в меню списка.",
                MaterialTheme.colorScheme.secondaryContainer,
            )
        }
        is RunStatus.Failed -> InfoCard(status.describe(), MaterialTheme.colorScheme.errorContainer)
        is RunStatus.TimedOut -> StuckAwareCard(
            "${status.describe()}. Лимит меняется в настройках.",
            status.stuck,
        ) { restartApp(context) }
        is RunStatus.Stopped -> if (status.stuck) {
            StuckAwareCard("Скрипт остановлен.", stuck = true) { restartApp(context) }
        }
    }
}

@Composable
private fun StuckAwareCard(message: String, stuck: Boolean, onRestart: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth().padding(12.dp),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(message)
            if (stuck) {
                Text(
                    "Скрипт завис в бесконечном цикле без вызовов API и продолжает нагружать процессор. " +
                        "Движок QuickJS нельзя прервать посреди синхронного цикла — помогает только перезапуск приложения.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Button(onClick = onRestart) { Text("Перезапустить приложение") }
            }
        }
    }
}

@Composable
private fun InfoCard(text: String, color: Color) {
    Card(
        colors = CardDefaults.cardColors(containerColor = color),
        modifier = Modifier.fillMaxWidth().padding(12.dp),
    ) {
        Text(text, modifier = Modifier.padding(12.dp))
    }
}

private val timeFormat = ThreadLocal.withInitial { SimpleDateFormat("HH:mm:ss.SSS", Locale.ROOT) }

@Composable
private fun ConsoleView(session: RunSession, follow: Boolean) {
    val revision by session.revision.collectAsStateWithLifecycle()
    val snapshot = remember(revision) { session.snapshot() }
    val listState = rememberLazyListState()
    val colors = MaterialTheme.colorScheme
    val warnColor = Color(0xFFE0B050)

    LaunchedEffect(revision, follow) {
        if (follow && snapshot.lines.isNotEmpty()) listState.scrollToItem(snapshot.lines.size)
    }

    if (snapshot.lines.isEmpty()) {
        Text(
            "Консоль пуста. Используйте console.log() для вывода.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
        )
        return
    }

    SelectionContainer {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
            item {
                if (snapshot.dropped > 0) {
                    Text(
                        "… скрыто ранних строк: ${snapshot.dropped}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }
            }
            items(snapshot.lines) { line -> ConsoleLine(line, warnColor) }
        }
    }
}

@Composable
private fun ConsoleLine(line: LogLine, warnColor: Color) {
    val colors = MaterialTheme.colorScheme
    val color = when (line.level) {
        LogLevel.LOG -> colors.onSurface
        LogLevel.INFO -> colors.primary
        LogLevel.WARN -> warnColor
        LogLevel.ERROR -> colors.error
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(
            timeFormat.get()!!.format(Date(line.time)),
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.width(8.dp))
        Text(line.text, fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = color)
    }
}
