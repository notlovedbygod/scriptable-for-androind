package com.notlovedbygod.scriptable.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface

/** Рисует значок скрипта (эмодзи на цветном круге) — для ярлыков на главном экране. */
fun renderScriptIcon(emoji: String, color: Int, sizePx: Int = 192): Bitmap {
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val circle = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    val half = sizePx / 2f
    canvas.drawCircle(half, half, half, circle)
    val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sizePx * 0.5f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        this.color = if (isDarkColor(color)) android.graphics.Color.WHITE else android.graphics.Color.BLACK
    }
    val baseline = half - (text.descent() + text.ascent()) / 2f
    canvas.drawText(emoji, half, baseline, text)
    return bitmap
}
