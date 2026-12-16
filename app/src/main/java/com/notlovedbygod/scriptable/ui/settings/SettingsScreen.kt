package com.notlovedbygod.scriptable.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notlovedbygod.scriptable.container
import com.notlovedbygod.scriptable.data.SettingsStore
import com.notlovedbygod.scriptable.runtime.api.FsApi
import com.notlovedbygod.scriptable.ui.components.ScriptPickerList
import com.notlovedbygod.scriptable.ui.components.SectionHeader
import com.notlovedbygod.scriptable.ui.theme.blackTopBarColors
import com.notlovedbygod.scriptable.util.restartApp
import com.notlovedbygod.scriptable.widget.WidgetScheduler
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, onBattery: () -> Unit, onDocs: () -> Unit) {
    val context = LocalContext.current
    val app = context.container
    val timeout by app.settings.timeoutSeconds.collectAsStateWithLifecycle(SettingsStore.DEFAULT_TIMEOUT_SECONDS)
    val tileScriptId by app.settings.tileScriptId.collectAsStateWithLifecycle(null)
    val scripts by app.scripts.scripts.collectAsStateWithLifecycle()
    val stuck by app.runner.stuckRuns.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var pickTile by remember { mutableStateOf(false) }
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = blackTopBarColors(),
                title = { Text("Настройки") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            SectionHeader("Хранилище")
            ListItem(
                headlineContent = { Text("Папка скриптов") },
                supportingContent = { Text(app.scripts.directory.absolutePath) },
            )
            ListItem(
                headlineContent = { Text("Файлы скриптов (fs)") },
                supportingContent = { Text(FsApi.dataRoot(context).absolutePath) },
            )

            SectionHeader("Выполнение")
            ListItem(
                headlineContent = { Text("Тайм-аут: $timeout с") },
                supportingContent = {
                    Text("Скрипт останавливается по истечении лимита. Время ожидания ответа в диалогах ui.* не учитывается.")
                },
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 16.dp),
            ) {
                SettingsStore.TIMEOUT_OPTIONS.forEach { seconds ->
                    FilterChip(
                        selected = seconds == timeout,
                        onClick = { scope.launch { app.settings.setTimeoutSeconds(seconds) } },
                        label = { Text(if (seconds < 60) "$seconds с" else "${seconds / 60} мин") },
                    )
                }
            }
            if (stuck > 0) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Зависших скриптов: $stuck. Они продолжают нагружать процессор до перезапуска приложения.")
                        Button(onClick = { restartApp(context) }) { Text("Перезапустить приложение") }
                    }
                }
            }

            SectionHeader("Плитка быстрых настроек")
            ListItem(
                modifier = Modifier.clickable { pickTile = true },
                headlineContent = { Text("Скрипт для плитки") },
                supportingContent = {
                    Text(
                        tileScriptId?.let { id -> scripts.firstOrNull { it.id == id }?.name } ?: "Не выбран",
                    )
                },
            )
            Text(
                "Добавьте плитку «Scriptable» в шторку уведомлений (кнопка редактирования плиток). " +
                    "Скрипт выполняется в фоне (app.runSource = \"tile\"), результат приходит уведомлением.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )

            SectionHeader("Виджеты и фоновая работа")
            ListItem(
                modifier = Modifier.clickable {
                    val count = WidgetScheduler.refreshAll(context)
                    scope.launch {
                        snackbar.showSnackbar(if (count == 0) "Нет настроенных виджетов" else "Обновление виджетов: $count")
                    }
                },
                headlineContent = { Text("Обновить виджеты") },
                supportingContent = { Text("Перезапустить скрипты всех виджетов на главном экране") },
            )
            ListItem(
                modifier = Modifier.clickable(onClick = onBattery),
                headlineContent = { Text("Батарея и фоновые ограничения") },
                supportingContent = { Text("Что делать, если виджеты не обновляются (HiOS, MIUI, One UI…)") },
            )

            SectionHeader("О приложении")
            ListItem(
                modifier = Modifier.clickable(onClick = onDocs),
                headlineContent = { Text("Справка по JavaScript API") },
            )
            ListItem(
                headlineContent = { Text("Scriptable для Android") },
                supportingContent = {
                    Text("Версия $version · движок QuickJS (quickjs-kt). Скрипты, виджеты, ярлыки и плитка.")
                },
            )
        }
    }

    if (pickTile) {
        Dialog(onDismissRequest = { pickTile = false }) {
            Surface(shape = MaterialTheme.shapes.extraLarge, tonalElevation = 6.dp) {
                Column(Modifier.padding(vertical = 16.dp)) {
                    Text(
                        "Скрипт для плитки",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    )
                    ScriptPickerList(
                        scripts = scripts.sortedBy { it.name.lowercase() },
                        selectedId = tileScriptId ?: "",
                        onSelect = { id ->
                            pickTile = false
                            scope.launch { app.settings.setTileScriptId(id) }
                        },
                        modifier = Modifier.heightIn(max = 420.dp),
                    )
                    TextButton(
                        onClick = {
                            pickTile = false
                            scope.launch { app.settings.setTileScriptId(null) }
                        },
                        modifier = Modifier.align(Alignment.End).padding(end = 16.dp),
                    ) { Text("Сбросить") }
                }
            }
        }
    }
}
