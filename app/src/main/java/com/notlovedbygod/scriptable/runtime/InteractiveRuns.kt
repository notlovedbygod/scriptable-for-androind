package com.notlovedbygod.scriptable.runtime

import com.notlovedbygod.scriptable.AppContainer
import com.notlovedbygod.scriptable.launch.Shortcuts
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

/** Запуски с интерфейсом (из приложения, ярлыка, «Поделиться»). Текущий запуск показывает RunScreen. */
class InteractiveRuns(private val app: AppContainer) {
    private val _current = MutableStateFlow<RunSession?>(null)
    val current: StateFlow<RunSession?> = _current.asStateFlow()

    /**
     * Запускает скрипт. Если этот же скрипт уже выполняется — возвращает текущий запуск,
     * чтобы двойное нажатие не создавало параллельных запусков. null — скрипт не найден.
     */
    suspend fun start(scriptId: String, runSource: RunSource, args: JsonObject): RunSession? {
        _current.value?.let { if (it.request.scriptId == scriptId && it.status.value.isActive) return it }
        val meta = app.scripts.get(scriptId) ?: return null
        val source = app.scripts.readSource(scriptId)
        val session = RunSession(RunRequest(meta.id, meta.name, source, runSource, args))
        _current.value = session
        app.appScope.launch {
            app.scripts.markRun(meta.id)
            Shortcuts.refreshDynamic(app.context, app.scripts.scripts.value)
            app.runner.execute(session)
        }
        return session
    }
}
