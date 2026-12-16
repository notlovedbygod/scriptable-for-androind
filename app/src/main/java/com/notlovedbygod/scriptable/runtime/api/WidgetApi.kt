package com.notlovedbygod.scriptable.runtime.api

import com.notlovedbygod.scriptable.runtime.LogLevel
import com.notlovedbygod.scriptable.runtime.NativeModule
import com.notlovedbygod.scriptable.runtime.NativeRegistry
import com.notlovedbygod.scriptable.runtime.RunContext
import com.notlovedbygod.scriptable.runtime.RunSource
import com.notlovedbygod.scriptable.runtime.ScriptException
import com.notlovedbygod.scriptable.util.AppJson
import com.notlovedbygod.scriptable.util.element
import com.notlovedbygod.scriptable.widget.WidgetTree
import com.notlovedbygod.scriptable.widget.WidgetValidator
import kotlinx.serialization.json.JsonNull

/** widget.set(): проверяет дерево, построенное в JS, и сохраняет его в сессии запуска. */
object WidgetApi : NativeModule {
    override fun install(registry: NativeRegistry, ctx: RunContext) {
        registry.sync("widget.set") { args ->
            val tree = try {
                AppJson.decodeFromJsonElement(WidgetTree.serializer(), args.element(0))
            } catch (e: IllegalArgumentException) {
                throw ScriptException("widget.set: некорректное описание виджета: ${e.message}", "TypeError")
            }
            val warnings = mutableListOf<String>()
            ctx.session.widgetTree = WidgetValidator.normalize(tree, warnings)
            warnings.forEach { ctx.session.log(LogLevel.WARN, it) }
            val message = if (ctx.request.runSource == RunSource.WIDGET) {
                "Виджет обновлён"
            } else {
                "widget.set(): виджет готов. Чтобы увидеть его, добавьте виджет Scriptable на главный экран и выберите этот скрипт."
            }
            ctx.session.log(LogLevel.INFO, message)
            JsonNull
        }
    }
}
