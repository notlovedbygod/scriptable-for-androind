package com.notlovedbygod.scriptable.runtime.api

import android.content.Context
import com.notlovedbygod.scriptable.runtime.NativeModule
import com.notlovedbygod.scriptable.runtime.NativeRegistry
import com.notlovedbygod.scriptable.runtime.RunContext
import com.notlovedbygod.scriptable.runtime.ScriptException
import com.notlovedbygod.scriptable.util.AppJson
import com.notlovedbygod.scriptable.util.element
import com.notlovedbygod.scriptable.util.string
import com.notlovedbygod.scriptable.util.writeTextAtomic
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File

/**
 * Хранилище «ключ → JSON» отдельно для каждого скрипта: filesDir/storage/<id>.json.
 * Запуски одного скрипта не идут параллельно (ScriptRunner), поэтому гонок записи нет.
 */
object StorageApi : NativeModule {
    fun file(context: Context, scriptId: String): File = File(context.filesDir, "storage/$scriptId.json")

    override fun install(registry: NativeRegistry, ctx: RunContext) {
        val storage = ScriptStorage(file(ctx.context, ctx.request.scriptId))
        registry.sync("storage.get") { args -> storage.get(args.string(0)) }
        registry.sync("storage.set") { args ->
            storage.set(args.string(0), args.element(1))
            JsonNull
        }
        registry.sync("storage.remove") { args ->
            storage.set(args.string(0), JsonNull)
            JsonNull
        }
        registry.sync("storage.keys") { JsonArray(storage.keys().map { JsonPrimitive(it) }) }
    }
}

private class ScriptStorage(private val file: File) {
    private val values: MutableMap<String, JsonElement> by lazy { load() }

    fun get(key: String): JsonElement = values[key] ?: JsonNull

    fun keys(): List<String> = values.keys.sorted()

    fun set(key: String, value: JsonElement) {
        if (value is JsonNull) {
            values.remove(key)
        } else {
            values[key] = value
        }
        val text = JsonObject(values).toString()
        if (text.length > MAX_CHARS) {
            values.remove(key)
            throw ScriptException("storage: превышен лимит 5 МБ на скрипт", "RangeError")
        }
        file.writeTextAtomic(text)
    }

    private fun load(): MutableMap<String, JsonElement> {
        if (!file.exists()) return mutableMapOf()
        val parsed = runCatching { AppJson.parseToJsonElement(file.readText()) as? JsonObject }.getOrNull()
        return parsed?.toMutableMap() ?: mutableMapOf()
    }

    private companion object {
        const val MAX_CHARS = 5 * 1024 * 1024
    }
}
