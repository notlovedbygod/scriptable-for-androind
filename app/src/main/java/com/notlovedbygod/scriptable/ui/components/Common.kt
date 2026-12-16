package com.notlovedbygod.scriptable.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notlovedbygod.scriptable.container
import com.notlovedbygod.scriptable.data.ScriptMeta
import com.notlovedbygod.scriptable.ui.theme.blackTopBarColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Значок скрипта: эмодзи на тёмном квадрате, цвет скрипта — маленькая точка в углу. */
@Composable
fun ScriptBadge(emoji: String, color: Long, size: Dp = 44.dp) {
    Box(modifier = Modifier.size(size)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Text(emoji, fontSize = (size.value * 0.42f).sp)
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(6.dp)
                .clip(CircleShape)
                .background(Color(color)),
        )
    }
}

@Composable
fun TextInputDialog(
    title: String,
    initial: String,
    label: String,
    confirmText: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(label) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text.trim()) }, enabled = text.isNotBlank()) { Text(confirmText) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmText) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

/** Список скриптов с выбором одного (радиокнопки). */
@Composable
fun ScriptPickerList(
    scripts: List<ScriptMeta>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (scripts.isEmpty()) {
        Box(modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
            Text("Скриптов пока нет", style = MaterialTheme.typography.bodyMedium)
        }
        return
    }
    LazyColumn(modifier) {
        items(scripts, key = { it.id }) { script ->
            ListItem(
                modifier = Modifier.clickable { onSelect(script.id) },
                leadingContent = { ScriptBadge(script.emoji, script.color, 36.dp) },
                headlineContent = { Text(script.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                trailingContent = {
                    if (selectedId != null) {
                        RadioButton(selected = script.id == selectedId, onClick = { onSelect(script.id) })
                    }
                },
            )
        }
    }
}

/** Полноэкранный выбор скрипта (для «Поделиться»). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScriptPickerScreen(title: String, subtitle: String, onPick: (String) -> Unit, onClose: () -> Unit) {
    val scripts by LocalContext.current.container.scripts.scripts.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                colors = blackTopBarColors(),
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Закрыть")
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding), verticalArrangement = Arrangement.Top) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            ScriptPickerList(
                scripts = scripts.sortedBy { it.name.lowercase() },
                selectedId = null,
                onSelect = onPick,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
fun SectionHeader(text: String) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp)) {
        Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private val dateTimeFormat = ThreadLocal.withInitial { SimpleDateFormat("d MMM, HH:mm", Locale.forLanguageTag("ru")) }

fun formatDateTime(millis: Long): String = dateTimeFormat.get()!!.format(Date(millis))
