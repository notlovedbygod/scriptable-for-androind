package com.notlovedbygod.scriptable.ui.list

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.notlovedbygod.scriptable.AppContainer
import com.notlovedbygod.scriptable.data.ScriptMeta
import com.notlovedbygod.scriptable.launch.ScriptScheduler
import com.notlovedbygod.scriptable.launch.Shortcuts
import com.notlovedbygod.scriptable.runtime.api.StorageApi
import com.notlovedbygod.scriptable.util.readBytesLimited
import com.notlovedbygod.scriptable.widget.WidgetScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class ScriptListViewModel(private val app: AppContainer) : ViewModel() {
    val query = MutableStateFlow("")

    val scripts: StateFlow<List<ScriptMeta>> = combine(app.scripts.scripts, query) { list, q ->
        list.filter { q.isBlank() || it.name.contains(q.trim(), ignoreCase = true) }
            .sortedBy { it.name.lowercase() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _messages = Channel<String>(Channel.BUFFERED)
    /** Короткие сообщения для Snackbar. */
    val messages: Flow<String> = _messages.receiveAsFlow()

    private val _shareIntents = Channel<Intent>(Channel.BUFFERED)
    val shareIntents: Flow<Intent> = _shareIntents.receiveAsFlow()

    fun create(name: String, onCreated: (String) -> Unit) = viewModelScope.launch {
        val meta = app.scripts.create(name, NEW_SCRIPT_TEMPLATE)
        onCreated(meta.id)
    }

    fun rename(id: String, name: String) = viewModelScope.launch {
        app.scripts.rename(id, name)
        app.scripts.get(id)?.let { Shortcuts.update(app.context, it) }
    }

    fun setAppearance(id: String, emoji: String, color: Long) = viewModelScope.launch {
        app.scripts.setAppearance(id, emoji, color)
        app.scripts.get(id)?.let { Shortcuts.update(app.context, it) }
    }

    fun duplicate(id: String) = viewModelScope.launch {
        app.scripts.duplicate(id)?.let { _messages.send("Создана копия «${it.name}»") }
    }

    fun delete(id: String) = viewModelScope.launch {
        val name = app.scripts.get(id)?.name.orEmpty()
        ScriptScheduler.cancel(app.context, id)
        Shortcuts.onDeleted(app.context, id)
        app.scripts.delete(id)
        withContext(Dispatchers.IO) { StorageApi.file(app.context, id).delete() }
        // Виджеты с этим скриптом покажут «Скрипт удалён».
        WidgetScheduler.refreshForScript(app.context, id)
        _messages.send("Скрипт «$name» удалён")
    }

    fun setSchedule(id: String, minutes: Int) = viewModelScope.launch {
        app.scripts.setSchedule(id, minutes)
        ScriptScheduler.schedule(app.context, id, minutes)
        _messages.send("Расписание: ${ScriptScheduler.label(minutes)}")
    }

    fun pinShortcut(meta: ScriptMeta) = viewModelScope.launch {
        if (!Shortcuts.requestPin(app.context, meta)) _messages.send("Лаунчер не поддерживает закрепление ярлыков")
    }

    fun refreshWidgets() = viewModelScope.launch {
        val count = WidgetScheduler.refreshAll(app.context)
        _messages.send(if (count == 0) "Нет настроенных виджетов" else "Обновление виджетов: $count")
    }

    /** Сохраняет .js во временный файл и отдаёт Intent «Поделиться» через FileProvider. */
    fun share(meta: ScriptMeta) = viewModelScope.launch {
        val file = withContext(Dispatchers.IO) {
            val dir = File(app.context.cacheDir, "shared").apply { mkdirs() }
            val safeName = meta.name.replace(Regex("""[\\/:*?"<>|]"""), "_").ifBlank { "script" }
            File(dir, "$safeName.js").apply { writeText(app.scripts.readSource(meta.id)) }
        }
        val uri = FileProvider.getUriForFile(app.context, "${app.context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/javascript")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, "${meta.name}.js")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        _shareIntents.send(Intent.createChooser(send, "Поделиться скриптом"))
    }

    fun importScript(uri: Uri) = viewModelScope.launch {
        val result = runCatching {
            withContext(Dispatchers.IO) {
                val resolver = app.context.contentResolver
                val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }?.removeSuffix(".js") ?: "Импорт"
                val bytes = resolver.openInputStream(uri)?.use { it.readBytesLimited(MAX_IMPORT_BYTES) }
                    ?: error("Не удалось открыть файл")
                name to String(bytes, Charsets.UTF_8)
            }
        }
        result.onSuccess { (name, source) ->
            val meta = app.scripts.create(name, source, emoji = "📥")
            _messages.send("Импортирован «${meta.name}»")
        }.onFailure {
            _messages.send("Ошибка импорта: ${it.message}")
        }
    }

    private companion object {
        const val MAX_IMPORT_BYTES = 2L * 1024 * 1024
        const val NEW_SCRIPT_TEMPLATE = "// Новый скрипт\nconsole.log(\"Привет!\");\n"
    }
}
