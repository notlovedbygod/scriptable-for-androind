package com.notlovedbygod.scriptable.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.notlovedbygod.scriptable.container
import com.notlovedbygod.scriptable.runtime.LogLevel
import com.notlovedbygod.scriptable.runtime.RunRequest
import com.notlovedbygod.scriptable.runtime.RunSession
import com.notlovedbygod.scriptable.runtime.RunSource
import com.notlovedbygod.scriptable.runtime.RunStatus
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Планирование обновлений виджетов через WorkManager.
 * Периодическая работа не может выполняться чаще раза в 15 минут — это ограничение Android.
 */
object WidgetScheduler {
    private const val KEY_ID = "appWidgetId"

    private fun nowName(appWidgetId: Int) = "widget-now-$appWidgetId"
    private fun periodicName(appWidgetId: Int) = "widget-$appWidgetId"

    fun idFrom(data: Data): Int = data.getInt(KEY_ID, AppWidgetManager.INVALID_APPWIDGET_ID)

    fun refreshNow(context: Context, appWidgetId: Int) {
        val request = OneTimeWorkRequestBuilder<WidgetRefreshWorker>()
            .setInputData(workDataOf(KEY_ID to appWidgetId))
            .build()
        // APPEND_OR_REPLACE: если обновление уже идёт, новое выполнится после него, а не отменит его.
        WorkManager.getInstance(context)
            .enqueueUniqueWork(nowName(appWidgetId), ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    fun schedulePeriodic(context: Context, appWidgetId: Int, minutes: Int, replace: Boolean) {
        val interval = minutes.toLong().coerceAtLeast(WidgetValidator.MIN_REFRESH_MINUTES.toLong())
        val request = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(interval, TimeUnit.MINUTES)
            .setInitialDelay(interval, TimeUnit.MINUTES)
            .setInputData(workDataOf(KEY_ID to appWidgetId))
            .build()
        val policy = if (replace) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(periodicName(appWidgetId), policy, request)
    }

    fun cancel(context: Context, appWidgetId: Int) {
        val workManager = WorkManager.getInstance(context)
        workManager.cancelUniqueWork(nowName(appWidgetId))
        workManager.cancelUniqueWork(periodicName(appWidgetId))
    }

    fun refreshAll(context: Context): Int {
        val ids = context.container.widgets.configuredIds()
        ids.forEach { refreshNow(context, it) }
        return ids.size
    }

    fun refreshForScript(context: Context, scriptId: String) {
        context.container.widgets.idsForScript(scriptId).forEach { refreshNow(context, it) }
    }
}

class WidgetRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val appWidgetId = WidgetScheduler.idFrom(inputData)
        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            WidgetRefresher.refresh(applicationContext, appWidgetId)
        }
        // Всегда success: ошибка скрипта показывается в самом виджете, повторы только тратят батарею.
        return Result.success()
    }
}

/** Запускает скрипт виджета без интерфейса и сохраняет результат. */
object WidgetRefresher {
    /**
     * Обновления одного виджета идут строго по очереди: WorkManager и кнопка w.button могут
     * запустить их одновременно, а параллельная запись снимка и папок картинок испортила бы виджет.
     */
    private val locks = ConcurrentHashMap<Int, Mutex>()

    suspend fun refresh(context: Context, appWidgetId: Int) {
        locks.getOrPut(appWidgetId) { Mutex() }.withLock { refreshLocked(context, appWidgetId) }
    }

    private suspend fun refreshLocked(context: Context, appWidgetId: Int) {
        val app = context.container
        val store = app.widgets
        val config = store.config(appWidgetId)
        if (config == null) {
            WidgetUpdater.update(context, appWidgetId)
            return
        }
        val family = WidgetFamily.of(context, appWidgetId)
        val script = app.scripts.get(config.scriptId)
        if (script == null) {
            store.saveSnapshot(
                appWidgetId,
                WidgetSnapshot(
                    error = "Скрипт удалён. Нажмите, чтобы выбрать другой.",
                    family = family.id,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
            WidgetUpdater.update(context, appWidgetId)
            return
        }

        val args = buildJsonObject {
            put("parameter", config.parameter)
            put("widgetId", appWidgetId)
        }
        val session = RunSession(
            RunRequest(script.id, script.name, app.scripts.readSource(script.id), RunSource.WIDGET, args, family),
        )
        val status = app.runner.execute(session)
        app.scripts.markRun(script.id)

        val tree = session.widgetTree
        val now = System.currentTimeMillis()
        if (status is RunStatus.Finished && tree != null) {
            val dir = store.newImageDir(appWidgetId)
            val processor = WidgetImageProcessor(app.http, context.resources.displayMetrics.density)
            val result = processor.process(tree, dir, family) { session.log(LogLevel.WARN, it) }
            store.saveSnapshot(
                appWidgetId,
                WidgetSnapshot(
                    tree = result.tree,
                    scriptId = script.id,
                    family = family.id,
                    gradientFile = result.gradientFile,
                    updatedAt = now,
                ),
            )
            store.cleanImages(appWidgetId, keep = dir)
        } else {
            val message = if (status is RunStatus.Finished) "Скрипт не вызвал widget.set(w)" else status.describe()
            store.saveSnapshot(
                appWidgetId,
                WidgetSnapshot(error = message, scriptId = script.id, family = family.id, updatedAt = now),
            )
            store.cleanImages(appWidgetId, keep = null)
        }

        val minutes = (tree?.refreshAfter ?: WidgetValidator.DEFAULT_REFRESH_MINUTES)
            .coerceIn(WidgetValidator.MIN_REFRESH_MINUTES, WidgetValidator.MAX_REFRESH_MINUTES)
        // Конфигурацию перечитываем: её могли изменить, пока выполнялся скрипт.
        val latest = store.config(appWidgetId)
        if (latest != null && latest.scheduledMinutes != minutes) {
            WidgetScheduler.schedulePeriodic(context, appWidgetId, minutes, replace = true)
            store.saveConfig(appWidgetId, latest.copy(scheduledMinutes = minutes))
        }
        WidgetUpdater.update(context, appWidgetId)
    }
}
