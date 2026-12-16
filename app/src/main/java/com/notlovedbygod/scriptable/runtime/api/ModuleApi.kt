package com.notlovedbygod.scriptable.runtime.api

import android.content.Context
import com.notlovedbygod.scriptable.runtime.LogLevel
import com.notlovedbygod.scriptable.runtime.NativeModule
import com.notlovedbygod.scriptable.runtime.NativeRegistry
import com.notlovedbygod.scriptable.runtime.RunContext
import com.notlovedbygod.scriptable.runtime.ScriptException
import com.notlovedbygod.scriptable.util.readBytesLimited
import com.notlovedbygod.scriptable.util.string
import com.notlovedbygod.scriptable.util.writeTextAtomic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/**
 * importModule(): отдаёт исходный текст модуля, а выполняет его prelude.js.
 * https-URL скачивается и кэшируется в filesDir/modules/<sha1>.js (кэш используется без сети);
 * имя — это скрипт приложения с таким названием или файл filesDir/modules/<имя>.js.
 */
object ModuleApi : NativeModule {
    private const val MAX_MODULE_BYTES = 512L * 1024
    private val SAFE_NAME = Regex("""[^/\\]+""")

    fun modulesDir(context: Context): File = File(context.filesDir, "modules")

    override fun install(registry: NativeRegistry, ctx: RunContext) {
        registry.async("module.load") { args ->
            val name = args.string(0).trim()
            val source = if (name.startsWith("https://")) loadUrl(ctx, name) else loadLocal(ctx, name)
            JsonPrimitive(source)
        }
    }

    private suspend fun loadUrl(ctx: RunContext, url: String): String {
        val httpUrl = url.toHttpUrlOrNull() ?: throw IllegalArgumentException("importModule: некорректный URL: $url")
        val cache = File(modulesDir(ctx.context), sha1(url) + ".js")
        return try {
            val text = ctx.app.http.newCall(Request.Builder().url(httpUrl).build()).await().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                withContext(Dispatchers.IO) {
                    response.body?.byteStream()?.use { String(it.readBytesLimited(MAX_MODULE_BYTES), Charsets.UTF_8) }
                } ?: throw IOException("пустой ответ")
            }
            withContext(Dispatchers.IO) { cache.writeTextAtomic(text) }
            text
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            if (!cache.isFile) throw IOException("importModule: не удалось скачать $url: ${e.message}")
            ctx.session.log(LogLevel.WARN, "importModule: нет связи (${e.message}), используется сохранённая копия $url")
            withContext(Dispatchers.IO) { cache.readText() }
        }
    }

    private suspend fun loadLocal(ctx: RunContext, rawName: String): String {
        val name = rawName.removeSuffix(".js")
        if (name.isEmpty() || !SAFE_NAME.matches(name) || name == "..") {
            throw IllegalArgumentException("importModule: некорректное имя модуля «$rawName»")
        }
        val scripts = ctx.app.scripts.scripts.value
        val script = scripts.firstOrNull { it.name == name } ?: scripts.firstOrNull { it.name.equals(name, ignoreCase = true) }
        if (script != null) return ctx.app.scripts.readSource(script.id)
        val file = File(modulesDir(ctx.context), "$name.js")
        return withContext(Dispatchers.IO) {
            if (!file.isFile) {
                throw ScriptException("importModule: модуль «$name» не найден (нет скрипта с таким названием и файла modules/$name.js)", "NotFoundError")
            }
            if (file.length() > MAX_MODULE_BYTES) throw ScriptException("importModule: модуль больше 512 КБ", "RangeError")
            file.readText()
        }
    }

    private fun sha1(text: String): String =
        MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
}
