package com.notlovedbygod.scriptable.ui.run

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notlovedbygod.scriptable.runtime.UiBridge
import com.notlovedbygod.scriptable.runtime.UiRequest

/** Показывает запросы скрипта (ui.alert/prompt/table, разрешение на уведомления). */
@Composable
fun UiRequestHost() {
    val requests by UiBridge.requests.collectAsStateWithLifecycle()
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // Берём запрос из очереди, а не из локального состояния: оно теряется при пересоздании Activity.
        UiBridge.requests.value.filterIsInstance<UiRequest.NotificationPermission>().firstOrNull()?.reply?.complete(granted)
    }

    when (val request = requests.firstOrNull()) {
        null -> Unit
        is UiRequest.Alert -> AlertRequest(request)
        is UiRequest.Prompt -> PromptRequest(request)
        is UiRequest.Table -> TableRequest(request)
        is UiRequest.NotificationPermission -> LaunchedEffect(request) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                request.reply.complete(false)
            }
        }
    }
}

private fun optionalText(text: String): (@Composable () -> Unit)? {
    if (text.isEmpty()) return null
    return { Text(text) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlertRequest(request: UiRequest.Alert) {
    AlertDialog(
        onDismissRequest = { request.reply.complete(-1) },
        title = optionalText(request.title),
        text = optionalText(request.message),
        confirmButton = {
            FlowRow(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                request.buttons.forEachIndexed { index, label ->
                    TextButton(onClick = { request.reply.complete(index) }) { Text(label) }
                }
            }
        },
    )
}

@Composable
private fun PromptRequest(request: UiRequest.Prompt) {
    var value by remember(request) { mutableStateOf(request.defaultValue) }
    AlertDialog(
        onDismissRequest = { request.reply.complete(null) },
        title = optionalText(request.title),
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                placeholder = optionalText(request.hint),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { TextButton(onClick = { request.reply.complete(value) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = { request.reply.complete(null) }) { Text("Отмена") } },
    )
}

/** Список в обычном Dialog: AlertDialog измеряет содержимое через intrinsics, а LazyColumn их не поддерживает. */
@Composable
private fun TableRequest(request: UiRequest.Table) {
    Dialog(onDismissRequest = { request.reply.complete(null) }) {
        Surface(shape = MaterialTheme.shapes.extraLarge, tonalElevation = 6.dp) {
            Column(Modifier.padding(vertical = 16.dp)) {
                if (request.title.isNotEmpty()) {
                    Text(
                        request.title,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    )
                }
                LazyColumn(Modifier.heightIn(max = 480.dp)) {
                    itemsIndexed(request.rows) { index, row ->
                        ListItem(
                            modifier = Modifier.clickable { request.reply.complete(index) },
                            headlineContent = { Text(row.title) },
                            supportingContent = optionalText(row.subtitle),
                        )
                    }
                }
                TextButton(
                    onClick = { request.reply.complete(null) },
                    modifier = Modifier.align(Alignment.End).padding(end = 16.dp),
                ) { Text("Отмена") }
            }
        }
    }
}
