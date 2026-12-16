package com.notlovedbygod.scriptable.widget

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.util.Base64
import com.notlovedbygod.scriptable.runtime.api.await
import com.notlovedbygod.scriptable.util.parseColorOrNull
import com.notlovedbygod.scriptable.util.readBytesLimited
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Готовит картинки для виджета: скачивает/декодирует, обрезает по центру, скругляет углы
 * и уменьшает так, чтобы все картинки виджета вместе занимали не больше [BUDGET_BYTES].
 *
 * Зачем бюджет: RemoteViews передаются лаунчеру через Binder (лимит ~1 МБ на транзакцию),
 * а в режиме SizeMode.Responsive виджет строится сразу для трёх размеров. Слишком большие
 * картинки приводят к TransactionTooLargeException, и виджет просто не обновляется.
 */
class WidgetImageProcessor(private val http: OkHttpClient, private val density: Float) {

    data class Result(val tree: WidgetTree, val gradientFile: String?)

    suspend fun process(
        tree: WidgetTree,
        outDir: File,
        family: WidgetFamily,
        warn: (String) -> Unit,
    ): Result = withContext(Dispatchers.IO) {
        val images = collectImages(tree.children)
        val sources = images.map { node ->
            try {
                load(node.src)
            } catch (e: Exception) {
                warn("Не удалось загрузить изображение (${node.src.take(60)}): ${e.message}")
                null
            }
        }
        val targets = images.mapIndexed { i, node -> targetSizeDp(node, sources[i]) }
        val totalBytes = targets.sumOf { (w, h) -> (w * density) * (h * density) * 4.0 }
        val scale = if (totalBytes > BUDGET_BYTES) sqrt(BUDGET_BYTES / totalBytes) else 1.0

        val files = images.mapIndexed { i, node ->
            val source = sources[i] ?: return@mapIndexed null
            val (wDp, hDp) = targets[i]
            val widthPx = max(1, (wDp * density * scale).roundToInt())
            val heightPx = max(1, (hDp * density * scale).roundToInt())
            val rendered = renderImage(source, widthPx, heightPx, (node.cornerRadius * density * scale).toFloat())
            source.recycle()
            File(outDir, "img$i.png").also { file ->
                file.outputStream().use { rendered.compress(Bitmap.CompressFormat.PNG, 100, it) }
                rendered.recycle()
            }
        }

        var index = 0
        val processed = tree.copy(
            children = mapImages(tree.children) { node ->
                val i = index++
                val file = files[i]
                if (file == null) {
                    TextNode("[нет изображения]", size = 10f)
                } else {
                    node.copy(file = file.absolutePath, width = targets[i].first, height = targets[i].second)
                }
            },
        )
        var ringIndex = 0
        val withRings = processed.copy(
            children = mapRings(processed.children) { ring ->
                val file = File(outDir, "ring${ringIndex++}.png")
                renderRing(ring, file)
                ImageNode(src = "ring", width = ring.size, height = ring.size, file = file.absolutePath)
            },
        )
        val drawings = collectDrawings(withRings.children)
        val drawingBytes = drawings.sumOf { node ->
            val (w, h) = drawingSizeDp(node)
            (w * drawingBaseScale) * (h * drawingBaseScale) * 4.0
        }
        val budgetFactor = if (drawingBytes > DRAWING_BUDGET_BYTES) sqrt(DRAWING_BUDGET_BYTES / drawingBytes) else 1.0
        val drawingScale = drawingBaseScale * budgetFactor
        var drawingIndex = 0
        val withDrawings = withRings.copy(
            children = mapDrawings(withRings.children) { node ->
                val (w, h) = drawingSizeDp(node)
                val bitmap = DrawingRenderer.render(
                    node,
                    (w * drawingScale).roundToInt(),
                    (h * drawingScale).roundToInt(),
                    warn,
                )
                val file = File(outDir, "drawing${drawingIndex++}.png")
                file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                bitmap.recycle()
                ImageNode(src = "drawing", width = w, height = h, file = file.absolutePath)
            },
        )
        val gradient = tree.background.gradient?.let { renderGradient(it, family, File(outDir, "gradient.png")) }
        Result(withDrawings, gradient?.absolutePath)
    }

    private suspend fun load(src: String): Bitmap {
        val bytes = if (src.startsWith("http://") || src.startsWith("https://")) {
            download(src)
        } else {
            val base64 = src.substringAfter("base64,", src)
            try {
                Base64.decode(base64, Base64.DEFAULT)
            } catch (e: IllegalArgumentException) {
                throw IOException("строка не является URL или base64")
            }
        }
        return decodeSampled(bytes) ?: throw IOException("неподдерживаемый формат изображения")
    }

    private suspend fun download(url: String): ByteArray {
        val response = http.newCall(Request.Builder().url(url).build()).await()
        return response.use {
            if (!it.isSuccessful) throw IOException("HTTP ${it.code}")
            it.body?.byteStream()?.use { stream -> stream.readBytesLimited(MAX_DOWNLOAD_BYTES) }
                ?: throw IOException("пустой ответ")
        }
    }

    /** Декодирует с прореживанием, чтобы не держать в памяти огромные фото. */
    private fun decodeSampled(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_DECODE_PX) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    private fun targetSizeDp(node: ImageNode, bitmap: Bitmap?): Pair<Float, Float> {
        val aspect = if (bitmap != null && bitmap.height > 0) bitmap.width.toFloat() / bitmap.height else 1f
        val width = node.width
        val height = node.height
        val size = when {
            width != null && height != null -> width to height
            width != null -> width to width / aspect
            height != null -> height * aspect to height
            else -> {
                val w = min((bitmap?.width ?: 64) / density, DEFAULT_MAX_DP)
                w to w / aspect
            }
        }
        return size.first.coerceIn(1f, 400f) to size.second.coerceIn(1f, 400f)
    }

    private fun renderImage(src: Bitmap, width: Int, height: Int, radius: Float): Bitmap {
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val srcAspect = src.width.toFloat() / src.height
        val dstAspect = width.toFloat() / height
        // Обрезка по центру (как ContentScale.Crop), чтобы не искажать пропорции.
        val crop = if (srcAspect > dstAspect) {
            val cropWidth = (src.height * dstAspect).roundToInt().coerceIn(1, src.width)
            val x = (src.width - cropWidth) / 2
            Rect(x, 0, x + cropWidth, src.height)
        } else {
            val cropHeight = (src.width / dstAspect).roundToInt().coerceIn(1, src.height)
            val y = (src.height - cropHeight) / 2
            Rect(0, y, src.width, y + cropHeight)
        }
        val dst = RectF(0f, 0f, width.toFloat(), height.toFloat())
        if (radius > 0f) {
            canvas.clipPath(Path().apply { addRoundRect(dst, radius, radius, Path.Direction.CW) })
        }
        canvas.drawBitmap(src, crop, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        return out
    }

    /**
     * Рисует градиентный фон маленькой картинкой (Glance не умеет градиенты),
     * которую виджет растягивает на весь размер. Угол: 0° — слева направо, 90° — сверху вниз.
     */
    private fun renderGradient(gradient: WidgetGradient, family: WidgetFamily, file: File): File? {
        val colors = gradient.colors.mapNotNull(::parseColorOrNull)
        if (colors.isEmpty()) return null
        val stops = if (colors.size == 1) intArrayOf(colors[0], colors[0]) else colors.toIntArray()
        val (width, height) = when (family) {
            WidgetFamily.SMALL -> 64 to 64
            WidgetFamily.MEDIUM -> 128 to 60
            WidgetFamily.LARGE -> 64 to 68
        }
        val radians = Math.toRadians(gradient.angle.toDouble())
        val dx = cos(radians).toFloat()
        val dy = sin(radians).toFloat()
        val cx = width / 2f
        val cy = height / 2f
        val half = (abs(dx) * width + abs(dy) * height) / 2f
        val paint = Paint().apply {
            shader = LinearGradient(
                cx - dx * half, cy - dy * half, cx + dx * half, cy + dy * half,
                stops, null, Shader.TileMode.CLAMP,
            )
        }
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        return file
    }

    /**
     * Рисует кольцо прогресса: дорожка, дуга от 12 часов по часовой стрелке и подпись по центру.
     * Масштаб ограничен 2x, чтобы картинки не съедали лимит транзакции Binder.
     */
    private fun renderRing(ring: RingNode, file: File) {
        val scale = min(density, 2f)
        val px = max(1, (ring.size * scale).roundToInt())
        val stroke = ring.thickness * scale
        val bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val inset = stroke / 2f
        val oval = RectF(inset, inset, px - inset, px - inset)
        val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
        }
        arcPaint.color = parseColorOrNull(ring.track) ?: 0xFF3A3A3A.toInt()
        canvas.drawArc(oval, 0f, 360f, false, arcPaint)
        if (ring.progress > 0f) {
            arcPaint.color = parseColorOrNull(ring.color) ?: 0xFF10A37F.toInt()
            canvas.drawArc(oval, -90f, 360f * ring.progress, false, arcPaint)
        }
        if (ring.label.isNotEmpty()) {
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = parseColorOrNull(ring.labelColor) ?: 0xFFFFFFFF.toInt()
                textSize = ring.labelSize * scale
                textAlign = Paint.Align.CENTER
                isFakeBoldText = true
            }
            // Ужимаем подпись, если она шире внутреннего диаметра кольца.
            val maxWidth = px - stroke * 2.6f
            val width = textPaint.measureText(ring.label)
            if (width > maxWidth && width > 0f) textPaint.textSize *= maxWidth / width
            val baseline = px / 2f - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(ring.label, px / 2f, baseline, textPaint)
        }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }

    private fun mapRings(nodes: List<WidgetNode>, transform: (RingNode) -> WidgetNode): List<WidgetNode> =
        nodes.map { node ->
            when (node) {
                is RingNode -> transform(node)
                is StackNode -> node.copy(children = mapRings(node.children, transform))
                else -> node
            }
        }

    /** Масштаб рисунков: как у кольца, но не больше 2x — иначе картинки съедят лимит Binder. */
    private val drawingBaseScale: Double get() = min(density, 2f).toDouble()

    private fun drawingSizeDp(node: DrawingNode): Pair<Float, Float> =
        (node.width ?: node.canvasWidth) to (node.height ?: node.canvasHeight)

    private fun collectDrawings(nodes: List<WidgetNode>): List<DrawingNode> = nodes.flatMap { node ->
        when (node) {
            is DrawingNode -> listOf(node)
            is StackNode -> collectDrawings(node.children)
            else -> emptyList()
        }
    }

    private fun mapDrawings(nodes: List<WidgetNode>, transform: (DrawingNode) -> WidgetNode): List<WidgetNode> =
        nodes.map { node ->
            when (node) {
                is DrawingNode -> transform(node)
                is StackNode -> node.copy(children = mapDrawings(node.children, transform))
                else -> node
            }
        }

    private fun collectImages(nodes: List<WidgetNode>): List<ImageNode> = nodes.flatMap { node ->
        when (node) {
            is ImageNode -> listOf(node)
            is StackNode -> collectImages(node.children)
            else -> emptyList()
        }
    }

    /** Обходит дерево в том же порядке, что и [collectImages], заменяя картинки. */
    private fun mapImages(nodes: List<WidgetNode>, transform: (ImageNode) -> WidgetNode): List<WidgetNode> =
        nodes.map { node ->
            when (node) {
                is ImageNode -> transform(node)
                is StackNode -> node.copy(children = mapImages(node.children, transform))
                else -> node
            }
        }

    private companion object {
        const val BUDGET_BYTES = 220_000.0
        const val DRAWING_BUDGET_BYTES = 200_000.0
        const val MAX_DOWNLOAD_BYTES = 5L * 1024 * 1024
        const val MAX_DECODE_PX = 1024
        const val DEFAULT_MAX_DP = 120f
    }
}
