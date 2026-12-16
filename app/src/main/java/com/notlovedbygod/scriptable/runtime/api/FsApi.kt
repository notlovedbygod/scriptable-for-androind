package com.notlovedbygod.scriptable.runtime.api

import android.content.Context
import com.notlovedbygod.scriptable.runtime.NativeModule
import com.notlovedbygod.scriptable.runtime.NativeRegistry
import com.notlovedbygod.scriptable.runtime.RunContext
import com.notlovedbygod.scriptable.runtime.ScriptException
import com.notlovedbygod.scriptable.util.string
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import java.io.IOException

/**
 * Файлы скриптов: fs.* работает в filesDir/script-data, fs.cache.* — в cacheDir/script-data.
 * Любой путь проверяется через canonicalFile, поэтому «../» и символические ссылки
 * не позволяют выйти за пределы песочницы.
 */
object FsApi : NativeModule {
    private const val MAX_READ_BYTES = 10L * 1024 * 1024

    fun dataRoot(context: Context): File = File(context.filesDir, "script-data")

    fun cacheRoot(context: Context): File = File(context.cacheDir, "script-data")

    override fun install(registry: NativeRegistry, ctx: RunContext) {
        fun target(args: JsonArray): Pair<File, File> {
            val root = when (val area = args.string(0)) {
                "data" -> dataRoot(ctx.context)
                "cache" -> cacheRoot(ctx.context)
                else -> throw IllegalArgumentException("Неизвестная область: $area")
            }
            return root to resolveInside(root, args.string(1))
        }

        registry.sync("fs.readText") { args ->
            val (_, file) = target(args)
            if (!file.isFile) throw ScriptException("Файл не найден: ${args.string(1)}", "NotFoundError")
            if (file.length() > MAX_READ_BYTES) throw ScriptException("Файл больше 10 МБ", "RangeError")
            JsonPrimitive(file.readText())
        }
        registry.sync("fs.writeText") { args ->
            val (root, file) = target(args)
            if (file == root.canonicalFile || file.isDirectory) {
                throw ScriptException("Это папка: ${args.string(1)}", "TypeError")
            }
            file.parentFile?.mkdirs()
            file.writeText(args.string(2))
            JsonNull
        }
        registry.sync("fs.exists") { args -> JsonPrimitive(target(args).second.exists()) }
        registry.sync("fs.list") { args ->
            val (_, dir) = target(args)
            if (!dir.exists()) throw ScriptException("Папка не найдена: ${args.string(1)}", "NotFoundError")
            if (!dir.isDirectory) throw ScriptException("Это файл, а не папка: ${args.string(1)}", "TypeError")
            val names = dir.listFiles().orEmpty()
                .map { if (it.isDirectory) it.name + "/" else it.name }
                .sorted()
            JsonArray(names.map { JsonPrimitive(it) })
        }
        registry.sync("fs.remove") { args ->
            val (root, file) = target(args)
            if (file == root.canonicalFile) throw ScriptException("Нельзя удалить корневую папку", "SecurityError")
            JsonPrimitive(file.exists() && file.deleteRecursively())
        }
        registry.sync("fs.mkdir") { args ->
            val (_, dir) = target(args)
            if (dir.isFile) throw ScriptException("Уже существует файл: ${args.string(1)}", "TypeError")
            dir.mkdirs()
            JsonNull
        }
    }

    /** Возвращает канонический файл внутри [root] или бросает SecurityException. */
    fun resolveInside(root: File, path: String): File {
        root.mkdirs()
        return try {
            val base = root.canonicalFile
            val target = File(base, path.trimStart('/', '\\')).canonicalFile
            if (target != base && !target.path.startsWith(base.path + File.separator)) {
                throw SecurityException("Путь за пределами песочницы: $path")
            }
            target
        } catch (e: IOException) {
            throw SecurityException("Некорректный путь: $path")
        }
    }
}
