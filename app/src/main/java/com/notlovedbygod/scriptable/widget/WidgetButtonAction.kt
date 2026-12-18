package com.notlovedbygod.scriptable.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.util.Log
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.state.updateAppWidgetState
import com.notlovedbygod.scriptable.container
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

/**
 * Нажатие на кнопку w.button() в виджете. Выполняется в фоне через Glance ActionCallback:
 * приложение не открывается, а скрипт этого экземпляра виджета перезапускается сразу,
 * без ожидания WorkManager.
 */
class WidgetButtonAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val action = parameters[ACTION_KEY] ?: WidgetActions.REFRESH
        if (action != WidgetActions.REFRESH) return
        val appWidgetId = runCatching { GlanceAppWidgetManager(context).getAppWidgetId(glanceId) }
            .getOrDefault(AppWidgetManager.INVALID_APPWIDGET_ID)
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        val job = WidgetButtonRefresh.start(context.applicationContext, appWidgetId, glanceId) ?: return
        // Колбэк выполняется внутри BroadcastReceiver: ждём результат, пока система держит процесс
        // активным. Если скрипт работает дольше, обновление доделается в фоне приложения.
        withTimeoutOrNull(RECEIVER_BUDGET_MS) { job.join() }
    }

    companion object {
        val ACTION_KEY = ActionParameters.Key<String>("widget_action")
        private const val RECEIVER_BUDGET_MS = 50_000L
    }
}

/** Обновление виджета по кнопке с защитой от повторных нажатий. */
object WidgetButtonRefresh {
    private const val TAG = "WidgetButton"

    /** Виджеты, которые сейчас обновляются по кнопке (в памяти процесса). */
    private val running: MutableSet<Int> = ConcurrentHashMap.newKeySet()

    /** Пока виджет обновляется, кнопки неактивны. После остановки процесса флаг считается устаревшим через это время. */
    private const val BUSY_STALE_MS = 6 * 60_000L

    fun isBusy(since: Long?): Boolean {
        if (since == null || since <= 0L) return false
        val age = System.currentTimeMillis() - since
        return age in 0L until BUSY_STALE_MS
    }

    /** null — этот виджет уже обновляется, нажатие игнорируется. */
    fun start(context: Context, appWidgetId: Int, glanceId: GlanceId): Job? {
        if (!running.add(appWidgetId)) return null
        return context.container.appScope.launch {
            try {
                // Помечаем кнопки неактивными. Само дерево виджета не трогаем — на экране остаётся
                // прежний интерфейс, пока скрипт не вернёт новый.
                setBusy(context, glanceId, busy = true)
                WidgetRefresher.refresh(context, appWidgetId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Обновление виджета $appWidgetId по кнопке не удалось", e)
            } finally {
                withContext(NonCancellable) {
                    runCatching { setBusy(context, glanceId, busy = false) }
                    running.remove(appWidgetId)
                }
            }
        }
    }

    private suspend fun setBusy(context: Context, glanceId: GlanceId, busy: Boolean) {
        updateAppWidgetState(context, glanceId) { prefs ->
            if (busy) prefs[ScriptWidget.BUSY_KEY] = System.currentTimeMillis() else prefs.remove(ScriptWidget.BUSY_KEY)
        }
        ScriptWidget().update(context, glanceId)
    }
}
