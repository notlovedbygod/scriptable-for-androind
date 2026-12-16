package com.notlovedbygod.scriptable.runtime

import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.binding.asyncFunction
import com.dokar.quickjs.binding.function
import com.notlovedbygod.scriptable.util.AppJson
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.IOException
import java.io.InterruptedIOException

typealias SyncHandler = (JsonArray) -> JsonElement
typealias AsyncHandler = suspend (JsonArray) -> JsonElement

/**
 * Реестр нативных функций. В QuickJS определяются всего две функции — __call и __acall;
 * аргументы и результат передаются строкой JSON. Так не нужно полагаться на автоматическое
 * преобразование типов библиотеки, а исключения Kotlin никогда не пересекают границу JNI
 * (в quickjs-kt 1.0.5 исключение из синхронной привязки нельзя поймать в JS).
 */
class NativeRegistry(private val session: RunSession) {
    private val syncHandlers = HashMap<String, SyncHandler>()
    private val asyncHandlers = HashMap<String, AsyncHandler>()

    fun sync(name: String, handler: SyncHandler) {
        syncHandlers[name] = handler
    }

    fun async(name: String, handler: AsyncHandler) {
        asyncHandlers[name] = handler
    }

    fun bindTo(quickJs: QuickJs) {
        quickJs.function("__call") { args -> dispatchSync(args) }
        quickJs.asyncFunction("__acall") { args -> dispatchAsync(args) }
    }

    private fun dispatchSync(args: Array<Any?>): String = envelope {
        val (name, params) = parseCall(args)
        val handler = syncHandlers[name] ?: throw ScriptException("Неизвестная функция: $name", "TypeError")
        handler(params)
    }

    private suspend fun dispatchAsync(args: Array<Any?>): String = envelope {
        val (name, params) = parseCall(args)
        val handler = asyncHandlers[name] ?: throw ScriptException("Неизвестная функция: $name", "TypeError")
        handler(params)
    }

    private fun parseCall(args: Array<Any?>): Pair<String, JsonArray> {
        val name = args.getOrNull(0) as? String ?: throw ScriptException("Некорректный вызов", "TypeError")
        val json = args.getOrNull(1) as? String ?: "[]"
        val params = AppJson.parseToJsonElement(json) as? JsonArray ?: JsonArray(emptyList())
        return name to params
    }

    private inline fun envelope(block: () -> JsonElement): String = try {
        session.ensureActive()
        val value = block()
        buildJsonObject {
            put("ok", true)
            put("v", value)
        }.toString()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        buildJsonObject {
            put("ok", false)
            put("e", e.message ?: e.javaClass.simpleName)
            put("n", jsErrorName(e))
        }.toString()
    }

    private fun jsErrorName(e: Throwable): String = when (e) {
        is ScriptException -> e.jsName
        is InterruptedIOException -> "TimeoutError"
        is IOException -> "NetworkError"
        is SecurityException -> "SecurityError"
        is IllegalArgumentException -> "TypeError"
        else -> "Error"
    }
}
