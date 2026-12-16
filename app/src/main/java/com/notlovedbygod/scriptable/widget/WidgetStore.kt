package com.notlovedbygod.scriptable.widget

import android.content.Context
import com.notlovedbygod.scriptable.util.AppJson
import com.notlovedbygod.scriptable.util.writeTextAtomic
import kotlinx.serialization.KSerializer
import java.io.File

/** Данные экземпляров виджетов: filesDir/widgets/<appWidgetId>/{config.json, snapshot.json, images-*}. */
class WidgetStore(context: Context) {
    private val root = File(context.filesDir, "widgets")

    private fun dir(appWidgetId: Int) = File(root, appWidgetId.toString())

    fun config(appWidgetId: Int): WidgetConfig? = read(File(dir(appWidgetId), CONFIG), WidgetConfig.serializer())

    fun saveConfig(appWidgetId: Int, config: WidgetConfig) =
        write(File(dir(appWidgetId), CONFIG), WidgetConfig.serializer(), config)

    fun snapshot(appWidgetId: Int): WidgetSnapshot? =
        read(File(dir(appWidgetId), SNAPSHOT), WidgetSnapshot.serializer())

    fun saveSnapshot(appWidgetId: Int, snapshot: WidgetSnapshot) =
        write(File(dir(appWidgetId), SNAPSHOT), WidgetSnapshot.serializer(), snapshot)

    /**
     * Новая папка для картинок очередного обновления. Старые папки удаляются в [cleanImages]
     * после сохранения снимка — так виджет никогда не ссылается на наполовину записанные файлы.
     */
    fun newImageDir(appWidgetId: Int): File =
        File(dir(appWidgetId), "$IMAGES_PREFIX${System.currentTimeMillis()}").apply { mkdirs() }

    fun cleanImages(appWidgetId: Int, keep: File?) {
        dir(appWidgetId).listFiles()
            ?.filter { it.isDirectory && it.name.startsWith(IMAGES_PREFIX) && it != keep }
            ?.forEach { it.deleteRecursively() }
    }

    fun delete(appWidgetId: Int) {
        dir(appWidgetId).deleteRecursively()
    }

    fun configuredIds(): List<Int> =
        root.listFiles().orEmpty().mapNotNull { it.name.toIntOrNull() }.filter { config(it) != null }

    fun idsForScript(scriptId: String): List<Int> = configuredIds().filter { config(it)?.scriptId == scriptId }

    private fun <T> read(file: File, serializer: KSerializer<T>): T? {
        if (!file.exists()) return null
        return runCatching { AppJson.decodeFromString(serializer, file.readText()) }.getOrNull()
    }

    private fun <T> write(file: File, serializer: KSerializer<T>, value: T) {
        file.writeTextAtomic(AppJson.encodeToString(serializer, value))
    }

    private companion object {
        const val CONFIG = "config.json"
        const val SNAPSHOT = "snapshot.json"
        const val IMAGES_PREFIX = "images-"
    }
}
