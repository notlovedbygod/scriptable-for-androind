package com.notlovedbygod.scriptable.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Создаёт примеры скриптов при первом запуске приложения. */
object ExampleScripts {
    private data class Example(val asset: String, val name: String, val emoji: String, val color: Long)

    private val examples = listOf(
        Example("examples/hello.js", "Привет, мир", "👋", 0xFF5C6BC0L),
        Example("examples/weather.js", "Погода (виджет)", "🌤️", 0xFF42A5F5L),
        Example("examples/clipboard.js", "Буфер и уведомления", "📋", 0xFF26A69AL),
        Example("examples/codex.js", "Лимиты Codex (виджет)", "⭕", 0xFF424242L),
    )

    suspend fun seedIfNeeded(context: Context, scripts: ScriptRepository, settings: SettingsStore) {
        if (settings.isSeeded()) return
        for (example in examples) {
            val source = withContext(Dispatchers.IO) {
                context.assets.open(example.asset).bufferedReader().use { it.readText() }
            }
            scripts.create(example.name, source, example.emoji, example.color)
        }
        settings.markSeeded()
    }
}
