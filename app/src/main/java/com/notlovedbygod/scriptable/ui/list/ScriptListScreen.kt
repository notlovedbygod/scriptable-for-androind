package com.notlovedbygod.scriptable.ui.list

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.notlovedbygod.scriptable.container
import com.notlovedbygod.scriptable.data.ScriptMeta
import com.notlovedbygod.scriptable.launch.ScriptScheduler
import com.notlovedbygod.scriptable.ui.components.ConfirmDialog
import com.notlovedbygod.scriptable.ui.components.ScriptBadge
import com.notlovedbygod.scriptable.ui.components.TextInputDialog
import com.notlovedbygod.scriptable.ui.components.formatDateTime
import com.notlovedbygod.scriptable.ui.theme.blackTopBarColors

/** Какой диалог сейчас открыт на экране списка. */
private sealed interface ListDialog {
    data object Create : ListDialog
    data object ImportWarning : ListDialog
    data class Rename(val meta: ScriptMeta) : ListDialog
    data class Delete(val meta: ScriptMeta) : ListDialog
    data class Appearance(val meta: ScriptMeta) : ListDialog
    data class Schedule(val meta: ScriptMeta) : ListDialog
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScriptListScreen(
    onOpen: (String) -> Unit,
    onRun: (String) -> Unit,
    onSettings: () -> Unit,
    onDocs: () -> Unit,
) {
    val context = LocalContext.current
    val app = context.container
    val viewModel = viewModel { ScriptListViewModel(app) }
    val scripts by viewModel.scripts.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var searching by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<ListDialog?>(null) }
    var menuOpen by remember { mutableStateOf(false) }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importScript(uri)
    }

    LaunchedEffect(viewModel) { viewModel.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(viewModel) { viewModel.shareIntents.collect { context.startActivity(it) } }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = blackTopBarColors(),
                title = {
                    if (searching) {
                        TextField(
                            value = query,
                            onValueChange = { viewModel.query.value = it },
                            placeholder = { Text("Поиск скриптов") },
                            singleLine = true,
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        Text("Scriptable")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        if (searching) viewModel.query.value = ""
                        searching = !searching
                    }) {
                        Icon(
                            if (searching) Icons.Default.Close else Icons.Default.Search,
                            contentDescription = if (searching) "Закрыть поиск" else "Поиск",
                        )
                    }
                    IconButton(onClick = { dialog = ListDialog.ImportWarning }) {
                        Icon(Icons.Default.FolderOpen, contentDescription = "Импорт .js")
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Меню")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Обновить виджеты") },
                                leadingIcon = { Icon(Icons.Default.Widgets, null) },
                                onClick = {
                                    menuOpen = false
                                    viewModel.refreshWidgets()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Справка по API") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.MenuBook, null) },
                                onClick = {
                                    menuOpen = false
                                    onDocs()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Настройки") },
                                leadingIcon = { Icon(Icons.Default.Settings, null) },
                                onClick = {
                                    menuOpen = false
                                    onSettings()
                                },
                            )
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { dialog = ListDialog.Create },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("Новый скрипт") },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (scripts.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text(
                    if (query.isBlank()) "Скриптов пока нет — создайте первый" else "Ничего не найдено",
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 96.dp),
            ) {
                items(scripts, key = { it.id }) { meta ->
                    ScriptCard(
                        meta = meta,
                        onOpen = { onOpen(meta.id) },
                        onRun = { onRun(meta.id) },
                        onRename = { dialog = ListDialog.Rename(meta) },
                        onAppearance = { dialog = ListDialog.Appearance(meta) },
                        onDuplicate = { viewModel.duplicate(meta.id) },
                        onShare = { viewModel.share(meta) },
                        onPin = { viewModel.pinShortcut(meta) },
                        onSchedule = { dialog = ListDialog.Schedule(meta) },
                        onDelete = { dialog = ListDialog.Delete(meta) },
                    )
                }
            }
        }
    }

    when (val current = dialog) {
        null -> Unit
        ListDialog.Create -> TextInputDialog(
            title = "Новый скрипт",
            initial = "",
            label = "Название",
            confirmText = "Создать",
            onConfirm = { name ->
                dialog = null
                viewModel.create(name, onOpen)
            },
            onDismiss = { dialog = null },
        )
        ListDialog.ImportWarning -> ImportWarningDialog(
            onConfirm = {
                dialog = null
                importLauncher.launch(IMPORT_MIME_TYPES)
            },
            onDismiss = { dialog = null },
        )
        is ListDialog.Rename -> TextInputDialog(
            title = "Переименовать",
            initial = current.meta.name,
            label = "Название",
            confirmText = "Сохранить",
            onConfirm = { name ->
                dialog = null
                viewModel.rename(current.meta.id, name)
            },
            onDismiss = { dialog = null },
        )
        is ListDialog.Delete -> ConfirmDialog(
            title = "Удалить скрипт?",
            message = "«${current.meta.name}» и его данные storage будут удалены без возможности восстановления.",
            confirmText = "Удалить",
            onConfirm = {
                dialog = null
                viewModel.delete(current.meta.id)
            },
            onDismiss = { dialog = null },
        )
        is ListDialog.Appearance -> AppearanceDialog(
            meta = current.meta,
            onConfirm = { emoji, color ->
                dialog = null
                viewModel.setAppearance(current.meta.id, emoji, color)
            },
            onDismiss = { dialog = null },
        )
        is ListDialog.Schedule -> ScheduleDialog(
            meta = current.meta,
            onConfirm = { minutes ->
                dialog = null
                viewModel.setSchedule(current.meta.id, minutes)
            },
            onDismiss = { dialog = null },
        )
    }
}

// .js часто приходит как octet-stream или text/plain, поэтому список широкий.
private val IMPORT_MIME_TYPES = arrayOf(
    "application/javascript",
    "text/javascript",
    "application/x-javascript",
    "text/plain",
    "application/octet-stream",
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ScriptCard(
    meta: ScriptMeta,
    onOpen: () -> Unit,
    onRun: () -> Unit,
    onRename: () -> Unit,
    onAppearance: () -> Unit,
    onDuplicate: () -> Unit,
    onShare: () -> Unit,
    onPin: () -> Unit,
    onSchedule: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Box {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(onClick = onOpen, onLongClick = { menuOpen = true })
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ScriptBadge(meta.emoji, meta.color)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        meta.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitle = buildString {
                        append(meta.lastRunAt?.let { "Запуск: ${formatDateTime(it)}" } ?: "Ещё не запускался")
                        if (meta.scheduleMinutes > 0) append(" · ${ScriptScheduler.label(meta.scheduleMinutes)}")
                    }
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onRun) { Icon(Icons.Default.PlayArrow, contentDescription = "Запустить") }
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                val item: @Composable (String, () -> Unit) -> Unit = { label, action ->
                    DropdownMenuItem(text = { Text(label) }, onClick = {
                        menuOpen = false
                        action()
                    })
                }
                item("Запустить", onRun)
                item("Переименовать", onRename)
                item("Значок и цвет", onAppearance)
                item("Дублировать", onDuplicate)
                item("Поделиться .js", onShare)
                item("Ярлык на главный экран", onPin)
                item("Расписание…", onSchedule)
                item("Удалить", onDelete)
            }
        }
    }
}
