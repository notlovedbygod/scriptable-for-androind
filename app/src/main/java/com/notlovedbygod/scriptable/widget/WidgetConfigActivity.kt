package com.notlovedbygod.scriptable.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.notlovedbygod.scriptable.container
import com.notlovedbygod.scriptable.ui.components.ScriptPickerList
import com.notlovedbygod.scriptable.ui.theme.ScriptableTheme
import com.notlovedbygod.scriptable.ui.theme.blackTopBarColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Настройка экземпляра виджета: какой скрипт запускать и с каким параметром (app.args.parameter).
 * Открывается лаунчером при добавлении виджета, а также по нажатию на ненастроенный виджет.
 */
class WidgetConfigActivity : ComponentActivity() {
    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.BLACK),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.BLACK),
        )
        super.onCreate(savedInstanceState)
        appWidgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        // Если пользователь закроет экран, лаунчер не должен добавлять виджет (на Android < 12).
        setResult(Activity.RESULT_CANCELED, resultIntent())
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        val existing = container.widgets.config(appWidgetId)
        setContent {
            ScriptableTheme {
                ConfigScreen(
                    initialScriptId = existing?.scriptId,
                    initialParameter = existing?.parameter.orEmpty(),
                    onSave = ::save,
                    onCancel = ::finish,
                )
            }
        }
    }

    private fun resultIntent() = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)

    private fun save(scriptId: String, parameter: String) {
        val context = applicationContext
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                context.container.widgets.saveConfig(appWidgetId, WidgetConfig(scriptId = scriptId, parameter = parameter))
                // Старый снимок больше не актуален: пока скрипт выполняется, виджет покажет «Загрузка…».
                context.container.widgets.saveSnapshot(appWidgetId, WidgetSnapshot(updatedAt = System.currentTimeMillis()))
            }
            WidgetUpdater.update(context, appWidgetId)
            WidgetScheduler.refreshNow(context, appWidgetId)
            setResult(Activity.RESULT_OK, resultIntent())
            finish()
        }
    }

    companion object {
        fun intent(context: Context, appWidgetId: Int): Intent =
            Intent(context, WidgetConfigActivity::class.java)
                .setData(Uri.parse("scriptable://widget/$appWidgetId"))
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConfigScreen(
    initialScriptId: String?,
    initialParameter: String,
    onSave: (String, String) -> Unit,
    onCancel: () -> Unit,
) {
    val app = LocalContext.current.container
    val scripts by app.scripts.scripts.collectAsStateWithLifecycle()
    var selected by rememberSaveable { mutableStateOf(initialScriptId) }
    var parameter by rememberSaveable { mutableStateOf(initialParameter) }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = blackTopBarColors(),
                title = { Text("Виджет Scriptable") },
                navigationIcon = {
                    IconButton(onClick = onCancel) { Icon(Icons.Default.Close, contentDescription = "Отмена") }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
            Text(
                "Выберите скрипт. Он будет выполняться в фоне (app.runSource = \"widget\") и строить виджет через widget.set().",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(16.dp),
            )
            ScriptPickerList(
                scripts = scripts.sortedBy { it.name.lowercase() },
                selectedId = selected ?: "",
                onSelect = { selected = it },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
            OutlinedTextField(
                value = parameter,
                onValueChange = { parameter = it },
                label = { Text("Параметр (app.args.parameter)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            Button(
                onClick = { selected?.let { onSave(it, parameter) } },
                enabled = selected != null && scripts.any { it.id == selected },
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            ) {
                Text("Сохранить")
            }
        }
    }
}
