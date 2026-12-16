package com.notlovedbygod.scriptable.runtime.api

import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.notlovedbygod.scriptable.runtime.NativeModule
import com.notlovedbygod.scriptable.runtime.NativeRegistry
import com.notlovedbygod.scriptable.runtime.RunContext
import com.notlovedbygod.scriptable.runtime.ScriptException
import com.notlovedbygod.scriptable.runtime.TableRow
import com.notlovedbygod.scriptable.runtime.UiBridge
import com.notlovedbygod.scriptable.runtime.UiRequest
import com.notlovedbygod.scriptable.util.obj
import com.notlovedbygod.scriptable.util.objectList
import com.notlovedbygod.scriptable.util.string
import com.notlovedbygod.scriptable.util.stringList
import com.notlovedbygod.scriptable.util.toJson
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

/** ui.alert / prompt / table / toast. Диалоги показывает экран запуска через UiBridge. */
object UiApi : NativeModule {
    override fun install(registry: NativeRegistry, ctx: RunContext) {
        fun requireUi(name: String) {
            if (ctx.request.headless) {
                throw ScriptException(
                    "ui.$name недоступен: скрипт запущен в фоне (${ctx.request.runSource.id}). " +
                        "Используйте notify.show() или console.log()",
                    "UiUnavailableError",
                )
            }
        }

        registry.async("ui.alert") { args ->
            requireUi("alert")
            val o = args.obj(0)
            val buttons = o.stringList("buttons").ifEmpty { listOf("OK") }
            val index = UiBridge.request<Int>(ctx.session) {
                UiRequest.Alert(o.string("title").orEmpty(), o.string("message").orEmpty(), buttons, it)
            }
            JsonPrimitive(index)
        }
        registry.async("ui.prompt") { args ->
            requireUi("prompt")
            val o = args.obj(0)
            UiBridge.request<String?>(ctx.session) {
                UiRequest.Prompt(o.string("title").orEmpty(), o.string("hint").orEmpty(), o.string("defaultValue").orEmpty(), it)
            }.toJson()
        }
        registry.async("ui.table") { args ->
            requireUi("table")
            val o = args.obj(0)
            val rows = o.objectList("rows").map { TableRow(it.string("title").orEmpty(), it.string("subtitle").orEmpty()) }
            val index = UiBridge.request<Int?>(ctx.session) { UiRequest.Table(o.string("title").orEmpty(), rows, it) }
            if (index == null) JsonNull else JsonPrimitive(index)
        }
        registry.sync("ui.toast") { args ->
            val text = args.string(0)
            // Toast можно показывать и из фона: он не требует активного экрана.
            Handler(Looper.getMainLooper()).post { Toast.makeText(ctx.context, text, Toast.LENGTH_SHORT).show() }
            JsonNull
        }
    }
}
