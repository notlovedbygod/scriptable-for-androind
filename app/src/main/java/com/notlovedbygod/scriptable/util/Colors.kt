package com.notlovedbygod.scriptable.util

import android.graphics.Color

/**
 * Разбирает цвет из строки: #RGB, #RRGGBB, #AARRGGBB или имя (red, white…).
 * Возвращает ARGB или null, если строка некорректна.
 */
fun parseColorOrNull(value: String?): Int? {
    val raw = value?.trim().orEmpty()
    if (raw.isEmpty()) return null
    val normalized = if (raw.length == 4 && raw.startsWith("#")) {
        "#" + raw.drop(1).map { "$it$it" }.joinToString("")
    } else {
        raw
    }
    return try {
        Color.parseColor(normalized)
    } catch (e: IllegalArgumentException) {
        null
    }
}

/** true, если цвет тёмный и поверх него нужен светлый текст. */
fun isDarkColor(argb: Int): Boolean {
    val r = Color.red(argb) / 255.0
    val g = Color.green(argb) / 255.0
    val b = Color.blue(argb) / 255.0
    return 0.299 * r + 0.587 * g + 0.114 * b < 0.55
}
