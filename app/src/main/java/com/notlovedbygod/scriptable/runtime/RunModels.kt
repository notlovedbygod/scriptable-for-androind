package com.notlovedbygod.scriptable.runtime

import com.notlovedbygod.scriptable.util.EmptyJsonObject
import com.notlovedbygod.scriptable.widget.WidgetFamily
import kotlinx.serialization.json.JsonObject

/** Откуда запущен скрипт. [headless] — без интерфейса: ui.* недоступен. */
enum class RunSource(val id: String, val headless: Boolean) {
    APP("app", false),
    SHORTCUT("shortcut", false),
    SHARE("share", false),
    WIDGET("widget", true),
    SCHEDULE("schedule", true),
    TILE("tile", true),
    ;

    companion object {
        fun fromId(id: String?): RunSource? = entries.firstOrNull { it.id == id }
    }
}

data class RunRequest(
    val scriptId: String,
    val scriptName: String,
    val source: String,
    val runSource: RunSource,
    val args: JsonObject = EmptyJsonObject,
    val widgetFamily: WidgetFamily = WidgetFamily.MEDIUM,
) {
    val headless: Boolean get() = runSource.headless
}

enum class LogLevel { LOG, INFO, WARN, ERROR }

data class LogLine(val time: Long, val level: LogLevel, val text: String)

data class ConsoleSnapshot(val lines: List<LogLine>, val dropped: Int)

sealed interface RunStatus {
    data object Queued : RunStatus
    data object Running : RunStatus
    data class Finished(val durationMs: Long, val exitValue: String?) : RunStatus
    data class Failed(val message: String, val line: Int?) : RunStatus
    /** [stuck] — поток JS не остановился (чистый бесконечный цикл без вызовов API). */
    data class TimedOut(val seconds: Int, val stuck: Boolean) : RunStatus
    data class Stopped(val stuck: Boolean) : RunStatus

    val isActive: Boolean get() = this == Queued || this == Running

    /** Короткое описание на русском — для уведомлений и виджета. */
    fun describe(): String = when (this) {
        Queued -> "В очереди"
        Running -> "Выполняется"
        is Finished -> "Готово за ${"%.1f".format(durationMs / 1000.0)} с"
        is Failed -> if (line != null) "Ошибка в строке $line: $message" else "Ошибка: $message"
        is TimedOut -> "Превышен лимит времени ($seconds с)"
        is Stopped -> "Остановлено"
    }
}

/** Ошибка, которая передаётся в JS как исключение с именем [jsName]. */
class ScriptException(message: String, val jsName: String = "Error") : RuntimeException(message)
