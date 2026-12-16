package com.notlovedbygod.scriptable.runtime

import android.content.Context
import com.dokar.quickjs.QuickJs
import com.notlovedbygod.scriptable.AppContainer
import com.notlovedbygod.scriptable.runtime.api.AppApi
import com.notlovedbygod.scriptable.runtime.api.ClipboardApi
import com.notlovedbygod.scriptable.runtime.api.ConsoleApi
import com.notlovedbygod.scriptable.runtime.api.DeviceApi
import com.notlovedbygod.scriptable.runtime.api.DrawApi
import com.notlovedbygod.scriptable.runtime.api.FormatApi
import com.notlovedbygod.scriptable.runtime.api.FsApi
import com.notlovedbygod.scriptable.runtime.api.HttpApi
import com.notlovedbygod.scriptable.runtime.api.KeychainApi
import com.notlovedbygod.scriptable.runtime.api.ModuleApi
import com.notlovedbygod.scriptable.runtime.api.NotifyApi
import com.notlovedbygod.scriptable.runtime.api.StorageApi
import com.notlovedbygod.scriptable.runtime.api.UiApi
import com.notlovedbygod.scriptable.runtime.api.WidgetApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/** Модуль JS API: регистрирует свои нативные функции. */
fun interface NativeModule {
    fun install(registry: NativeRegistry, ctx: RunContext)
}

class RunContext(val app: AppContainer, val session: RunSession) {
    val context: Context get() = app.context
    val request: RunRequest get() = session.request
}

/**
 * Запускает скрипты в QuickJS.
 *
 * Каждый запуск получает свежий экземпляр QuickJs и собственный поток: и сам JS, и асинхронные
 * задачи библиотеки выполняются на нём, так что QuickJS никогда не трогают два потока сразу.
 * Запуски одного и того же скрипта выполняются по очереди (общий storage, виджеты).
 */
class ScriptRunner(private val app: AppContainer) {
    private val locks = ConcurrentHashMap<String, Mutex>()
    private val threadCounter = AtomicInteger()
    private val prelude: String by lazy {
        app.context.assets.open("prelude.js").bufferedReader().use { it.readText() }
    }

    private val modules: List<NativeModule> = listOf(
        ConsoleApi, HttpApi, FsApi, StorageApi, KeychainApi, NotifyApi,
        ClipboardApi, DeviceApi, UiApi, AppApi, WidgetApi, FormatApi, DrawApi, ModuleApi,
    )

    private val _stuckRuns = MutableStateFlow(0)
    /** Сколько потоков JS зависло в бесконечном цикле и не смогло остановиться. */
    val stuckRuns: StateFlow<Int> = _stuckRuns.asStateFlow()

    suspend fun execute(session: RunSession): RunStatus {
        val timeoutMs = app.settings.timeoutSeconds.first() * 1000L
        val lock = locks.getOrPut(session.request.scriptId) { Mutex() }
        if (lock.isLocked) session.log(LogLevel.INFO, "Ожидание завершения предыдущего запуска этого скрипта…")
        val status = try {
            lock.withLock {
                session.markRunning()
                runIsolated(session, timeoutMs)
            }
        } catch (e: CancellationException) {
            session.finish(RunStatus.Stopped(stuck = false))
            throw e
        }
        session.finish(status)
        return status
    }

    private suspend fun runIsolated(session: RunSession, timeoutMs: Long): RunStatus {
        val executor = Executors.newSingleThreadExecutor { runnable ->
            Thread(null, runnable, "js-${threadCounter.incrementAndGet()}", JS_THREAD_STACK).apply { isDaemon = true }
        }
        val dispatcher = executor.asCoroutineDispatcher()
        // Отдельный scope, а не дочерняя корутина: если JS завис в цикле, мы не должны ждать его завершения.
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        val evaluation = scope.async { evaluate(session, dispatcher) }
        try {
            val result: RunStatus? = coroutineScope {
                val watchdog = async {
                    while (session.activeMillis() < timeoutMs) delay(WATCHDOG_TICK_MS)
                }
                try {
                    select<RunStatus?> {
                        evaluation.onAwait { it }
                        session.stopSignal.onAwait { null }
                        watchdog.onAwait { null }
                    }
                } finally {
                    watchdog.cancel()
                }
            }
            if (result != null) return result
            if (!session.stopRequested) session.markTimedOut()
            val stuck = cancelAndCheckStuck(evaluation)
            return if (session.stopRequested) {
                session.log(LogLevel.WARN, "Скрипт остановлен пользователем")
                RunStatus.Stopped(stuck)
            } else {
                session.log(LogLevel.ERROR, "Превышен лимит времени выполнения (${timeoutMs / 1000} с)")
                RunStatus.TimedOut((timeoutMs / 1000).toInt(), stuck)
            }
        } finally {
            if (!evaluation.isCompleted) evaluation.cancel()
            executor.shutdown()
        }
    }

    /**
     * Отменяет выполнение. Если JS ждёт асинхронный вызов (сеть, таймер), отмена сработает сразу.
     * Если JS крутится в синхронном цикле, библиотека (1.0.5) не умеет прерывать его — поток
     * останется занятым до перезапуска приложения. Все нативные вызовы такого скрипта уже
     * бросают исключение (см. RunSession.ensureActive), поэтому циклы с вызовами API завершатся.
     */
    private suspend fun cancelAndCheckStuck(evaluation: Deferred<RunStatus>): Boolean {
        evaluation.cancel()
        withTimeoutOrNull(STOP_GRACE_MS) { evaluation.join() }
        if (evaluation.isCompleted) return false
        _stuckRuns.update { it + 1 }
        evaluation.invokeOnCompletion { _stuckRuns.update { count -> count - 1 } }
        return true
    }

    private suspend fun evaluate(session: RunSession, dispatcher: CoroutineDispatcher): RunStatus {
        var quickJs: QuickJs? = null
        try {
            val js = QuickJs.create(dispatcher)
            quickJs = js
            js.memoryLimit = MEMORY_LIMIT_BYTES
            js.maxStackSize = JS_STACK_LIMIT
            val registry = NativeRegistry(session)
            val ctx = RunContext(app, session)
            modules.forEach { it.install(registry, ctx) }
            registry.bindTo(js)
            js.evaluate<Any?>(prelude, "prelude.js")
            // «void 0» в конце: значение последнего выражения скрипта не нужно, а его преобразование
            // в Kotlin (например, объекта с циклическими ссылками) могло бы завершиться ошибкой.
            js.evaluate<Any?>(session.request.source + "\n;void 0;\n", SCRIPT_FILE)
            return finished(session)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            if (session.exitRequested) return finished(session)
            if (session.stopRequested) return RunStatus.Stopped(stuck = false)
            return failure(session, e)
        } finally {
            quickJs?.close()
        }
    }

    private fun finished(session: RunSession): RunStatus.Finished {
        val exit = session.exitValue?.toString()
        if (exit != null && exit != "null") session.log(LogLevel.INFO, "app.exit: $exit")
        return RunStatus.Finished(session.elapsedMillis(), exit)
    }

    private fun failure(session: RunSession, e: Throwable): RunStatus.Failed {
        val full = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
        session.log(LogLevel.ERROR, full)
        val line = LINE_REGEX.find(full)?.groupValues?.get(1)?.toIntOrNull()
        val firstLine = full.lineSequence().first().trim()
        return RunStatus.Failed(firstLine, line)
    }

    companion object {
        const val SCRIPT_FILE = "script.js"
        private val LINE_REGEX = Regex("""script\.js:(\d+)""")
        private const val MEMORY_LIMIT_BYTES = 128L * 1024 * 1024
        private const val JS_STACK_LIMIT = 1024L * 1024
        private const val JS_THREAD_STACK = 8L * 1024 * 1024
        private const val WATCHDOG_TICK_MS = 200L
        private const val STOP_GRACE_MS = 1500L
    }
}
