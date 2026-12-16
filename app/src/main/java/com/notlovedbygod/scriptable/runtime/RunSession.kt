package com.notlovedbygod.scriptable.runtime

import android.os.SystemClock
import com.notlovedbygod.scriptable.widget.WidgetTree
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.JsonElement

/**
 * Состояние одного запуска скрипта: консоль, статус, результат виджета.
 * Методы потокобезопасны: пишет поток JS, читает UI.
 */
class RunSession(val request: RunRequest) {
    private val lock = Any()
    private val buffer = ArrayDeque<LogLine>()
    private var dropped = 0

    private val _revision = MutableStateFlow(0L)
    /** Растёт при каждой новой строке консоли; UI берёт [snapshot] при изменении. */
    val revision: StateFlow<Long> = _revision.asStateFlow()

    private val _status = MutableStateFlow<RunStatus>(RunStatus.Queued)
    val status: StateFlow<RunStatus> = _status.asStateFlow()

    /** Завершается, когда пользователь нажал «Стоп». */
    val stopSignal = CompletableDeferred<Unit>()

    @Volatile var stopRequested: Boolean = false
        private set

    @Volatile var exitRequested: Boolean = false
        private set

    /** Выставляется по тайм-ауту: после этого любые вызовы API из скрипта бросают исключение. */
    @Volatile var timedOut: Boolean = false
        private set

    @Volatile var exitValue: JsonElement? = null
        private set

    @Volatile var widgetTree: WidgetTree? = null

    private var startedAt = 0L
    private var uiWaitDepth = 0
    private var uiWaitStartedAt = 0L
    private var uiWaitTotal = 0L

    fun log(level: LogLevel, text: String) {
        val line = LogLine(System.currentTimeMillis(), level, text.take(MAX_LINE_CHARS))
        synchronized(lock) {
            buffer.addLast(line)
            // Огромный вывод (console.log в цикле) не должен съесть память: храним последние строки.
            if (buffer.size > MAX_LINES) {
                buffer.removeFirst()
                dropped++
            }
        }
        _revision.update { it + 1 }
    }

    fun snapshot(): ConsoleSnapshot = synchronized(lock) { ConsoleSnapshot(buffer.toList(), dropped) }

    fun lastLines(count: Int): List<LogLine> = synchronized(lock) { buffer.takeLast(count) }

    fun stop() {
        stopRequested = true
        stopSignal.complete(Unit)
    }

    fun requestExit(value: JsonElement) {
        exitValue = value
        exitRequested = true
    }

    /** Вызывается в начале каждого нативного вызова: остановленный скрипт получает исключение. */
    fun ensureActive() {
        if (exitRequested) throw ScriptException("Скрипт завершён через app.exit()", "ScriptExit")
        if (stopRequested) throw ScriptException("Выполнение остановлено", "ScriptStopped")
        if (timedOut) throw ScriptException("Превышен лимит времени выполнения", "TimeoutError")
    }

    internal fun markTimedOut() {
        timedOut = true
    }

    internal fun markRunning() {
        synchronized(lock) { startedAt = SystemClock.elapsedRealtime() }
        _status.value = RunStatus.Running
    }

    internal fun finish(status: RunStatus) {
        _status.value = status
    }

    fun beginUiWait() {
        synchronized(lock) {
            if (uiWaitDepth == 0) uiWaitStartedAt = SystemClock.elapsedRealtime()
            uiWaitDepth++
        }
    }

    fun endUiWait() {
        synchronized(lock) {
            uiWaitDepth--
            if (uiWaitDepth == 0) uiWaitTotal += SystemClock.elapsedRealtime() - uiWaitStartedAt
        }
    }

    /**
     * Время активного выполнения: ожидание ответа пользователя в диалогах ui.*
     * не учитывается в тайм-ауте, иначе скрипт с ui.alert падал бы через 30 секунд.
     */
    fun activeMillis(): Long = synchronized(lock) {
        val now = SystemClock.elapsedRealtime()
        val waiting = if (uiWaitDepth > 0) now - uiWaitStartedAt else 0L
        now - startedAt - uiWaitTotal - waiting
    }

    fun elapsedMillis(): Long = synchronized(lock) { SystemClock.elapsedRealtime() - startedAt }

    companion object {
        const val MAX_LINES = 2000
        const val MAX_LINE_CHARS = 20_000
    }
}
