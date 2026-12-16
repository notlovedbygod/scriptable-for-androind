package com.notlovedbygod.scriptable.runtime.api

import android.content.ClipData
import android.content.ClipboardManager
import com.notlovedbygod.scriptable.runtime.NativeModule
import com.notlovedbygod.scriptable.runtime.NativeRegistry
import com.notlovedbygod.scriptable.runtime.RunContext
import com.notlovedbygod.scriptable.util.string
import com.notlovedbygod.scriptable.util.toJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonNull

/**
 * clipboard.getText / setText. На Android 10+ система отдаёт содержимое буфера только
 * приложению, которое сейчас на экране (или имеет фокус ввода). В фоне getText() вернёт null.
 */
object ClipboardApi : NativeModule {
    override fun install(registry: NativeRegistry, ctx: RunContext) {
        val context = ctx.context
        registry.async("clipboard.getText") {
            withContext(Dispatchers.Main) {
                val clip = context.getSystemService(ClipboardManager::class.java).primaryClip
                clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().toJson()
            }
        }
        registry.async("clipboard.setText") { args ->
            val text = args.string(0)
            withContext(Dispatchers.Main) {
                context.getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("Scriptable", text))
            }
            JsonNull
        }
    }
}
