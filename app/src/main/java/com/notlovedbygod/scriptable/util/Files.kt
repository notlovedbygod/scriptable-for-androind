package com.notlovedbygod.scriptable.util

import java.io.File
import java.io.IOException
import java.io.InputStream

/** Пишет файл атомарно: сначала во временный файл, затем переименовывает. */
fun File.writeTextAtomic(text: String) {
    parentFile?.mkdirs()
    val tmp = File(parentFile, "$name.tmp")
    tmp.writeText(text)
    if (!tmp.renameTo(this)) {
        // На некоторых ФС renameTo не перезаписывает существующий файл.
        delete()
        if (!tmp.renameTo(this)) throw IOException("Не удалось сохранить $path")
    }
}

/** Читает поток целиком, но не больше [limit] байт — защищает от огромных ответов/файлов. */
fun InputStream.readBytesLimited(limit: Long): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(16 * 1024)
    var total = 0L
    while (true) {
        val read = read(buffer)
        if (read < 0) break
        total += read
        if (total > limit) throw IOException("Слишком большой объём данных (больше ${limit / 1024 / 1024} МБ)")
        out.write(buffer, 0, read)
    }
    return out.toByteArray()
}
