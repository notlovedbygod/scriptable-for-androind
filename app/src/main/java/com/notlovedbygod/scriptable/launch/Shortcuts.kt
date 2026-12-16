package com.notlovedbygod.scriptable.launch

import android.content.Context
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.notlovedbygod.scriptable.data.ScriptMeta
import com.notlovedbygod.scriptable.runtime.RunSource
import com.notlovedbygod.scriptable.util.renderScriptIcon

/** Ярлыки: динамические (последние запущенные скрипты) и закреплённые на главном экране. */
object Shortcuts {
    private const val MAX_DYNAMIC = 4

    private fun build(context: Context, meta: ScriptMeta): ShortcutInfoCompat =
        ShortcutInfoCompat.Builder(context, meta.id)
            .setShortLabel(meta.name.take(24).ifBlank { "Скрипт" })
            .setLongLabel(meta.name.ifBlank { "Скрипт" })
            .setIcon(IconCompat.createWithBitmap(renderScriptIcon(meta.emoji, meta.colorInt)))
            .setIntent(RunActivity.intent(context, meta.id, RunSource.SHORTCUT))
            .build()

    fun isPinSupported(context: Context): Boolean = ShortcutManagerCompat.isRequestPinShortcutSupported(context)

    fun requestPin(context: Context, meta: ScriptMeta): Boolean =
        isPinSupported(context) && ShortcutManagerCompat.requestPinShortcut(context, build(context, meta), null)

    /** Обновляет динамические ярлыки (долгое нажатие на значок приложения). */
    fun refreshDynamic(context: Context, scripts: List<ScriptMeta>) {
        val limit = minOf(MAX_DYNAMIC, ShortcutManagerCompat.getMaxShortcutCountPerActivity(context))
        val recent = scripts.filter { it.lastRunAt != null }.sortedByDescending { it.lastRunAt }.take(limit)
        // Лаунчер может ограничивать частоту обновлений — ошибка здесь не критична.
        runCatching { ShortcutManagerCompat.setDynamicShortcuts(context, recent.map { build(context, it) }) }
    }

    /** После переименования/смены значка обновляет уже закреплённые ярлыки. */
    fun update(context: Context, meta: ScriptMeta) {
        runCatching { ShortcutManagerCompat.updateShortcuts(context, listOf(build(context, meta))) }
    }

    fun onDeleted(context: Context, scriptId: String) {
        runCatching {
            ShortcutManagerCompat.removeDynamicShortcuts(context, listOf(scriptId))
            ShortcutManagerCompat.disableShortcuts(context, listOf(scriptId), "Скрипт удалён")
        }
    }
}
