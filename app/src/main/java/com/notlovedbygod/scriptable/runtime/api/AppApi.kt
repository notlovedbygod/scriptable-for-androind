package com.notlovedbygod.scriptable.runtime.api

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import com.notlovedbygod.scriptable.runtime.NativeModule
import com.notlovedbygod.scriptable.runtime.NativeRegistry
import com.notlovedbygod.scriptable.runtime.RunContext
import com.notlovedbygod.scriptable.runtime.ScriptException
import com.notlovedbygod.scriptable.util.element
import com.notlovedbygod.scriptable.util.string
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * app.*: контекст запуска, открытие ссылок, «Поделиться», app.exit().
 * Из фона (виджет, плитка, расписание) Android 10+ блокирует запуск экранов,
 * поэтому openUrl/share там могут ничего не сделать.
 */
object AppApi : NativeModule {
    private val BLOCKED_SCHEMES = setOf("file", "content", "intent", "javascript")

    override fun install(registry: NativeRegistry, ctx: RunContext) {
        val context = ctx.context
        registry.sync("app.context") {
            buildJsonObject {
                put("args", ctx.request.args)
                put("runSource", ctx.request.runSource.id)
                put("scriptName", ctx.request.scriptName)
                put("widgetFamily", ctx.request.widgetFamily.id)
            }
        }
        registry.sync("app.openUrl") { args ->
            val uri = Uri.parse(args.string(0))
            val scheme = uri.scheme?.lowercase()
            if (scheme == null || scheme in BLOCKED_SCHEMES) {
                throw SecurityException("app.openUrl: схема «${scheme ?: ""}» запрещена")
            }
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: ActivityNotFoundException) {
                throw ScriptException("Нет приложения, которое может открыть ссылку", "NotFoundError")
            }
            JsonNull
        }
        registry.sync("app.share") { args ->
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, args.string(0))
            context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            JsonNull
        }
        registry.sync("app.exit") { args ->
            ctx.session.requestExit(args.element(0))
            // Исключение прерывает выполнение скрипта; ScriptRunner распознаёт его как обычное завершение.
            throw ScriptException("app.exit()", "ScriptExit")
        }
    }
}
