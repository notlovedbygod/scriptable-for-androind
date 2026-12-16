package com.notlovedbygod.scriptable.ui.list

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.notlovedbygod.scriptable.data.ScriptMeta
import com.notlovedbygod.scriptable.launch.ScriptScheduler
import com.notlovedbygod.scriptable.ui.components.ScriptBadge

private val EMOJI = listOf("📜", "⚡", "🌤️", "📋", "🔔", "🧮", "🌐", "🎵", "📈", "🔋", "🏠", "🧪")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearanceDialog(meta: ScriptMeta, onConfirm: (String, Long) -> Unit, onDismiss: () -> Unit) {
    var emoji by remember { mutableStateOf(meta.emoji) }
    var color by remember { mutableLongStateOf(meta.color) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Значок и цвет") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ScriptBadge(emoji.ifBlank { ScriptMeta.DEFAULT_EMOJI }, color, 56.dp)
                    OutlinedTextField(
                        value = emoji,
                        onValueChange = { value -> emoji = value.take(8) },
                        label = { Text("Эмодзи") },
                        singleLine = true,
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EMOJI.forEach { option ->
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).clickable { emoji = option },
                            contentAlignment = Alignment.Center,
                        ) { Text(option, style = MaterialTheme.typography.titleLarge) }
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScriptMeta.PALETTE.forEach { option ->
                        val selected = option == color
                        Box(
                            Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color(option))
                                .then(
                                    if (selected) {
                                        Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable { color = option },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(emoji, color) }) { Text("Сохранить") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
fun ScheduleDialog(meta: ScriptMeta, onConfirm: (Int) -> Unit, onDismiss: () -> Unit) {
    var minutes by remember { mutableIntStateOf(meta.scheduleMinutes) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Запуск по расписанию") },
        text = {
            Column {
                Text(
                    "Скрипт будет запускаться в фоне (app.runSource = \"schedule\"). " +
                        "Android не позволяет делать это чаще раза в 15 минут, а на HiOS/MIUI " +
                        "запуски могут задерживаться — см. «Настройки → Батарея».",
                    style = MaterialTheme.typography.bodySmall,
                )
                ScriptScheduler.OPTIONS.forEach { option ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(selected = minutes == option, onClick = { minutes = option })
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = minutes == option, onClick = { minutes = option })
                        Text(ScriptScheduler.label(option))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(minutes) }) { Text("Сохранить") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
fun ImportWarningDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Импорт скрипта") },
        text = {
            Text(
                "Импортированный скрипт получит доступ к сети, файлам скриптов, общей связке ключей " +
                    "(keychain), буферу обмена и уведомлениям. Импортируйте только скрипты из " +
                    "источников, которым доверяете, и просмотрите код перед запуском.",
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Выбрать файл") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}
