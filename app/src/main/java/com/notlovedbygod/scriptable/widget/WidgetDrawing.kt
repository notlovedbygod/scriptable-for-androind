package com.notlovedbygod.scriptable.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import com.notlovedbygod.scriptable.util.parseColorOrNull
import kotlin.math.max

/**
 * Рисует операции draw.* на android.graphics.Canvas. Координаты операций — dp холста
 * (canvasWidth×canvasHeight); картинка растягивается до заданного размера в пикселях.
 */
object DrawingRenderer {
    private const val DEFAULT_COLOR = 0xFFFFFFFF.toInt()
    private val PATH_TOKEN = Regex("""[MLHVQCZmlhvqcz]|[-+]?(?:\d+\.?\d*|\.\d+)(?:[eE][-+]?\d+)?""")

    fun render(node: DrawingNode, widthPx: Int, heightPx: Int, warn: (String) -> Unit): Bitmap {
        val bitmap = Bitmap.createBitmap(max(1, widthPx), max(1, heightPx), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(bitmap.width / node.canvasWidth, bitmap.height / node.canvasHeight)
        node.ops.forEach { op ->
            try {
                drawOp(canvas, op)
            } catch (e: IllegalArgumentException) {
                warn("draw.${op.op}: ${e.message}")
            }
        }
        return bitmap
    }

    private fun drawOp(canvas: Canvas, op: DrawOp) {
        when (op.op) {
            "rect" -> {
                val rect = RectF(op.x, op.y, op.x + op.w, op.y + op.h)
                shape(op) { paint ->
                    if (op.radius > 0f) canvas.drawRoundRect(rect, op.radius, op.radius, paint) else canvas.drawRect(rect, paint)
                }
            }
            "circle" -> shape(op) { paint -> canvas.drawCircle(op.x, op.y, op.r, paint) }
            "line" -> canvas.drawLine(op.x, op.y, op.x2, op.y2, strokePaint(op))
            "polyline" -> {
                if (op.points.size < 4) return
                val path = Path()
                path.moveTo(op.points[0], op.points[1])
                var i = 2
                while (i + 1 < op.points.size) {
                    path.lineTo(op.points[i], op.points[i + 1])
                    i += 2
                }
                canvas.drawPath(path, strokePaint(op))
            }
            "arc" -> {
                val oval = RectF(op.x - op.r, op.y - op.r, op.x + op.r, op.y + op.r)
                // В Canvas 0° — это 3 часа; в draw.arc 0° — 12 часов.
                canvas.drawArc(oval, op.start - 90f, op.sweep, false, strokePaint(op))
            }
            "path" -> {
                val path = parsePath(op.path.orEmpty())
                shape(op) { paint -> canvas.drawPath(path, paint) }
            }
            "text" -> {
                val text = op.text.orEmpty()
                if (text.isEmpty()) return
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = parseColorOrNull(op.color) ?: DEFAULT_COLOR
                    textSize = op.size
                    typeface = Typeface.create(
                        if (op.mono) Typeface.MONOSPACE else Typeface.DEFAULT,
                        if (op.bold) Typeface.BOLD else Typeface.NORMAL,
                    )
                    textAlign = when (op.align) {
                        "center" -> Paint.Align.CENTER
                        "right" -> Paint.Align.RIGHT
                        else -> Paint.Align.LEFT
                    }
                }
                canvas.drawText(text, op.x, op.y, paint)
            }
            else -> throw IllegalArgumentException("неизвестная операция")
        }
    }

    /**
     * Заливка цветом color (если fill не false) и обводка цветом stroke.
     * fill: false без stroke — обводка цветом color; без цветов — белая заливка.
     */
    private fun shape(op: DrawOp, draw: (Paint) -> Unit) {
        val opColor = parseColorOrNull(op.color)
        val strokeColor: Int? = when {
            op.stroke != null -> parseColorOrNull(op.stroke)
            !op.fill -> opColor ?: DEFAULT_COLOR
            else -> null
        }
        val fillColor: Int? = when {
            !op.fill -> null
            opColor != null -> opColor
            strokeColor == null -> DEFAULT_COLOR
            else -> null
        }
        if (fillColor != null) {
            draw(Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = fillColor
            })
        }
        if (strokeColor != null) {
            draw(Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = strokeColor
                strokeWidth = op.strokeWidth
                strokeJoin = Paint.Join.ROUND
                strokeCap = if (op.cap == "round") Paint.Cap.ROUND else Paint.Cap.BUTT
            })
        }
    }

    private fun strokePaint(op: DrawOp): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = parseColorOrNull(op.color) ?: DEFAULT_COLOR
        strokeWidth = op.strokeWidth
        strokeJoin = Paint.Join.ROUND
        strokeCap = if (op.cap == "round") Paint.Cap.ROUND else Paint.Cap.BUTT
    }

    /** Подмножество SVG-путей: M L H V Q C Z (заглавные — абсолютные, строчные — относительные). */
    fun parsePath(data: String): Path {
        val tokens = PATH_TOKEN.findAll(data).map { it.value }.toList()
        val path = Path()
        var i = 0
        var cmd = ' '
        var x = 0f
        var y = 0f
        var startX = 0f
        var startY = 0f
        fun num(): Float = tokens.getOrNull(i++)?.toFloatOrNull()?.takeIf { it.isFinite() }
            ?: throw IllegalArgumentException("путь: ожидается число после «$cmd»")
        while (i < tokens.size) {
            val token = tokens[i]
            if (token[0].isLetter()) {
                cmd = token[0]
                i++
                if (cmd == 'Z' || cmd == 'z') {
                    path.close()
                    x = startX
                    y = startY
                    continue
                }
            }
            val ox = if (cmd.isLowerCase()) x else 0f
            val oy = if (cmd.isLowerCase()) y else 0f
            when (cmd.uppercaseChar()) {
                'M' -> {
                    x = ox + num()
                    y = oy + num()
                    path.moveTo(x, y)
                    startX = x
                    startY = y
                    // Следующие пары чисел после M — это L.
                    cmd = if (cmd.isLowerCase()) 'l' else 'L'
                }
                'L' -> {
                    x = ox + num()
                    y = oy + num()
                    path.lineTo(x, y)
                }
                'H' -> {
                    x = ox + num()
                    path.lineTo(x, y)
                }
                'V' -> {
                    y = oy + num()
                    path.lineTo(x, y)
                }
                'Q' -> {
                    val x1 = ox + num()
                    val y1 = oy + num()
                    x = ox + num()
                    y = oy + num()
                    path.quadTo(x1, y1, x, y)
                }
                'C' -> {
                    val x1 = ox + num()
                    val y1 = oy + num()
                    val x2 = ox + num()
                    val y2 = oy + num()
                    x = ox + num()
                    y = oy + num()
                    path.cubicTo(x1, y1, x2, y2, x, y)
                }
                else -> throw IllegalArgumentException("путь: неожиданное «${tokens[i]}» (поддерживаются M L H V Q C Z)")
            }
        }
        return path
    }
}
