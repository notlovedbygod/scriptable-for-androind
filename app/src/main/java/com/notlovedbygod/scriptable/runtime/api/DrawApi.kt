package com.notlovedbygod.scriptable.runtime.api

import android.graphics.Bitmap
import android.util.Base64
import com.notlovedbygod.scriptable.runtime.LogLevel
import com.notlovedbygod.scriptable.runtime.NativeModule
import com.notlovedbygod.scriptable.runtime.NativeRegistry
import com.notlovedbygod.scriptable.runtime.RunContext
import com.notlovedbygod.scriptable.runtime.ScriptException
import com.notlovedbygod.scriptable.util.AppJson
import com.notlovedbygod.scriptable.util.element
import com.notlovedbygod.scriptable.widget.DrawingNode
import com.notlovedbygod.scriptable.widget.DrawingRenderer
import com.notlovedbygod.scriptable.widget.WidgetValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonPrimitive
import java.io.ByteArrayOutputStream
import kotlin.math.min
import kotlin.math.roundToInt

/** draw.toBase64(): рендерит рисунок draw.* в PNG (масштаб плотности экрана, не больше 2x) и отдаёт base64. */
object DrawApi : NativeModule {
    override fun install(registry: NativeRegistry, ctx: RunContext) {
        registry.async("draw.render") { args ->
            val raw = try {
                AppJson.decodeFromJsonElement(DrawingNode.serializer(), args.element(0))
            } catch (e: IllegalArgumentException) {
                throw ScriptException("draw: некорректный рисунок: ${e.message}", "TypeError")
            }
            val warnings = mutableListOf<String>()
            val node = WidgetValidator.normalizeDrawing(raw, warnings)
            val scale = min(ctx.context.resources.displayMetrics.density, 2f)
            val base64 = withContext(Dispatchers.Default) {
                val bitmap = DrawingRenderer.render(
                    node,
                    (node.canvasWidth * scale).roundToInt(),
                    (node.canvasHeight * scale).roundToInt(),
                ) { warnings += it }
                val out = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                bitmap.recycle()
                Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            }
            warnings.forEach { ctx.session.log(LogLevel.WARN, it) }
            JsonPrimitive(base64)
        }
    }
}
