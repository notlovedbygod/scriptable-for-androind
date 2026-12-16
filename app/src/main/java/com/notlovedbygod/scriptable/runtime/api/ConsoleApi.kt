package com.notlovedbygod.scriptable.runtime.api

import com.notlovedbygod.scriptable.runtime.LogLevel
import com.notlovedbygod.scriptable.runtime.NativeModule
import com.notlovedbygod.scriptable.runtime.NativeRegistry
import com.notlovedbygod.scriptable.runtime.RunContext
import com.notlovedbygod.scriptable.util.number
import com.notlovedbygod.scriptable.util.string
import com.notlovedbygod.scriptable.util.stringOrNull
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonNull

/** console.* и таймеры (sleep / setTimeout). */
object ConsoleApi : NativeModule {
    private const val MAX_SLEEP_MS = 24L * 60 * 60 * 1000

    override fun install(registry: NativeRegistry, ctx: RunContext) {
        registry.sync("console.log") { args ->
            val level = when (args.string(0)) {
                "info" -> LogLevel.INFO
                "warn" -> LogLevel.WARN
                "error" -> LogLevel.ERROR
                else -> LogLevel.LOG
            }
            ctx.session.log(level, args.stringOrNull(1).orEmpty())
            JsonNull
        }
        registry.async("timer.sleep") { args ->
            delay(args.number(0).toLong().coerceIn(0L, MAX_SLEEP_MS))
            JsonNull
        }
    }
}
