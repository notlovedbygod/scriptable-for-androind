package com.notlovedbygod.scriptable.runtime.api

import com.notlovedbygod.scriptable.runtime.NativeModule
import com.notlovedbygod.scriptable.runtime.NativeRegistry
import com.notlovedbygod.scriptable.runtime.RunContext
import com.notlovedbygod.scriptable.util.number
import com.notlovedbygod.scriptable.util.string
import kotlinx.serialization.json.JsonPrimitive
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** format.date(): SimpleDateFormat с языком и часовым поясом устройства. Остальное format.* — в prelude.js. */
object FormatApi : NativeModule {
    override fun install(registry: NativeRegistry, ctx: RunContext) {
        registry.sync("format.date") { args ->
            val ms = args.number(0)
            // Некорректный шаблон — IllegalArgumentException, в JS это TypeError.
            val formatter = SimpleDateFormat(args.string(1), Locale.getDefault())
            JsonPrimitive(formatter.format(Date(ms.toLong())))
        }
    }
}
