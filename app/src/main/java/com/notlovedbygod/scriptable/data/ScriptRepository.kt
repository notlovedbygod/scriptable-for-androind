package com.notlovedbygod.scriptable.data

import android.content.Context
import com.notlovedbygod.scriptable.util.AppJson
import com.notlovedbygod.scriptable.util.writeTextAtomic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Хранилище скриптов: файлы filesDir/scripts/<id>.js плюс индекс index.json с метаданными.
 * Все изменения сериализуются через [mutex], список публикуется в [scripts].
 */
class ScriptRepository(context: Context) {
    val directory: File = File(context.filesDir, "scripts").apply { mkdirs() }
    private val indexFile = File(directory, "index.json")
    private val mutex = Mutex()
    private val _scripts = MutableStateFlow(loadIndex())
    val scripts: StateFlow<List<ScriptMeta>> = _scripts.asStateFlow()

    fun get(id: String): ScriptMeta? = _scripts.value.firstOrNull { it.id == id }

    fun sourceFile(id: String): File = File(directory, "$id.js")

    suspend fun readSource(id: String): String = withContext(Dispatchers.IO) {
        sourceFile(id).takeIf { it.exists() }?.readText().orEmpty()
    }

    suspend fun writeSource(id: String, source: String) = withContext(Dispatchers.IO) {
        sourceFile(id).writeTextAtomic(source)
    }

    suspend fun create(
        name: String,
        source: String,
        emoji: String = ScriptMeta.DEFAULT_EMOJI,
        color: Long = ScriptMeta.DEFAULT_COLOR,
    ): ScriptMeta {
        val meta = ScriptMeta(
            id = UUID.randomUUID().toString(),
            name = name.trim().ifEmpty { "Без названия" },
            emoji = emoji,
            color = color,
            createdAt = System.currentTimeMillis(),
        )
        writeSource(meta.id, source)
        mutate { it + meta }
        return meta
    }

    suspend fun duplicate(id: String): ScriptMeta? {
        val original = get(id) ?: return null
        return create("${original.name} (копия)", readSource(id), original.emoji, original.color)
    }

    suspend fun rename(id: String, name: String) =
        update(id) { it.copy(name = name.trim().ifEmpty { it.name }) }

    suspend fun setAppearance(id: String, emoji: String, color: Long) =
        update(id) { it.copy(emoji = emoji.ifBlank { ScriptMeta.DEFAULT_EMOJI }, color = color) }

    suspend fun setSchedule(id: String, minutes: Int) = update(id) { it.copy(scheduleMinutes = minutes) }

    suspend fun markRun(id: String) = update(id) { it.copy(lastRunAt = System.currentTimeMillis()) }

    suspend fun delete(id: String) {
        mutate { list -> list.filterNot { it.id == id } }
        withContext(Dispatchers.IO) { sourceFile(id).delete() }
    }

    private suspend fun update(id: String, transform: (ScriptMeta) -> ScriptMeta) =
        mutate { list -> list.map { if (it.id == id) transform(it) else it } }

    private suspend fun mutate(transform: (List<ScriptMeta>) -> List<ScriptMeta>) = mutex.withLock {
        val updated = transform(_scripts.value)
        withContext(Dispatchers.IO) {
            indexFile.writeTextAtomic(AppJson.encodeToString(ScriptIndex.serializer(), ScriptIndex(updated)))
        }
        _scripts.value = updated
    }

    // Индекс маленький, поэтому читается синхронно при создании репозитория.
    private fun loadIndex(): List<ScriptMeta> {
        if (!indexFile.exists()) return emptyList()
        return runCatching {
            AppJson.decodeFromString(ScriptIndex.serializer(), indexFile.readText()).scripts
        }.getOrElse { emptyList() }
    }
}
