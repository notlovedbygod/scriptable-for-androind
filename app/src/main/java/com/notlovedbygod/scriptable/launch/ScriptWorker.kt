package com.notlovedbygod.scriptable.launch

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.notlovedbygod.scriptable.container
import com.notlovedbygod.scriptable.runtime.RunRequest
import com.notlovedbygod.scriptable.runtime.RunSession
import com.notlovedbygod.scriptable.runtime.RunSource
import com.notlovedbygod.scriptable.runtime.RunStatus
import com.notlovedbygod.scriptable.util.Notifications
import java.util.concurrent.TimeUnit

/**
 * Фоновый запуск скрипта без интерфейса: из плитки быстрых настроек (runSource "tile")
 * и по расписанию (runSource "schedule"). Результат плитки всегда показывается уведомлением,
 * для расписания — только при ошибке.
 */
class ScriptWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val scriptId = inputData.getString(KEY_SCRIPT) ?: return Result.success()
        val runSource = RunSource.fromId(inputData.getString(KEY_SOURCE)) ?: RunSource.SCHEDULE
        val app = applicationContext.container
        val meta = app.scripts.get(scriptId)
        if (meta == null) {
            if (runSource == RunSource.SCHEDULE) ScriptScheduler.cancel(applicationContext, scriptId)
            return Result.success()
        }
        val session = RunSession(RunRequest(meta.id, meta.name, app.scripts.readSource(meta.id), runSource))
        val status = app.runner.execute(session)
        app.scripts.markRun(meta.id)
        if (runSource == RunSource.TILE || status !is RunStatus.Finished) {
            val lines = session.lastLines(5).joinToString("\n") { it.text.take(200) }
            val body = listOf(status.describe(), lines).filter { it.isNotBlank() }.joinToString("\n")
            Notifications.post(
                applicationContext,
                meta.id.hashCode(),
                Notifications.builder(applicationContext, Notifications.CHANNEL_RESULTS, meta.name, body),
            )
        }
        return Result.success()
    }

    companion object {
        private const val KEY_SCRIPT = "script_id"
        private const val KEY_SOURCE = "run_source"

        fun data(scriptId: String, runSource: RunSource) = workDataOf(KEY_SCRIPT to scriptId, KEY_SOURCE to runSource.id)

        fun enqueue(context: Context, scriptId: String, runSource: RunSource) {
            val request = OneTimeWorkRequestBuilder<ScriptWorker>().setInputData(data(scriptId, runSource)).build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork("run-$scriptId", ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }
    }
}

/** Периодический запуск скрипта (минимум 15 минут — ограничение WorkManager). */
object ScriptScheduler {
    val OPTIONS = listOf(0, 15, 30, 60, 180, 720, 1440)

    private fun name(scriptId: String) = "schedule-$scriptId"

    fun schedule(context: Context, scriptId: String, minutes: Int) {
        if (minutes <= 0) {
            cancel(context, scriptId)
            return
        }
        val request = PeriodicWorkRequestBuilder<ScriptWorker>(minutes.toLong().coerceAtLeast(15L), TimeUnit.MINUTES)
            .setInputData(ScriptWorker.data(scriptId, RunSource.SCHEDULE))
            .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(name(scriptId), ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    fun cancel(context: Context, scriptId: String) {
        WorkManager.getInstance(context).cancelUniqueWork(name(scriptId))
    }

    fun label(minutes: Int): String = when {
        minutes <= 0 -> "Выключено"
        minutes < 60 -> "Каждые $minutes мин"
        minutes == 60 -> "Каждый час"
        minutes < 1440 -> "Каждые ${minutes / 60} ч"
        else -> "Раз в сутки"
    }
}
