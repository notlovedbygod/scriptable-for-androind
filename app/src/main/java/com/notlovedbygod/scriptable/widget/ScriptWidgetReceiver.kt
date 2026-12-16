package com.notlovedbygod.scriptable.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Bundle
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import com.notlovedbygod.scriptable.container

class ScriptWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ScriptWidget()

    /** Вызывается при добавлении виджета, после перезагрузки и обновления приложения. */
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        val store = context.container.widgets
        appWidgetIds.forEach { id ->
            val config = store.config(id) ?: return@forEach
            if (config.scheduledMinutes == 0 || store.snapshot(id) == null) {
                WidgetScheduler.refreshNow(context, id)
            } else {
                WidgetScheduler.schedulePeriodic(context, id, config.scheduledMinutes, replace = false)
            }
        }
    }

    /** Изменение размера: если поменялся widget.family, скрипт нужно выполнить заново. */
    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        val store = context.container.widgets
        if (store.config(appWidgetId) == null) return
        val family = WidgetFamily.fromOptions(newOptions)
        if (store.snapshot(appWidgetId)?.family != family.id) WidgetScheduler.refreshNow(context, appWidgetId)
    }

    /** Виджет удалён с экрана: отменяем обновления и удаляем его данные. */
    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val store = context.container.widgets
        appWidgetIds.forEach { id ->
            WidgetScheduler.cancel(context, id)
            store.delete(id)
            WidgetStateCache.evict(id)
        }
    }
}
