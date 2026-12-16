package com.notlovedbygod.scriptable.runtime.api

import android.os.Build
import com.notlovedbygod.scriptable.runtime.NativeModule
import com.notlovedbygod.scriptable.runtime.NativeRegistry
import com.notlovedbygod.scriptable.runtime.RunContext
import com.notlovedbygod.scriptable.runtime.UiBridge
import com.notlovedbygod.scriptable.runtime.UiRequest
import com.notlovedbygod.scriptable.util.Notifications
import com.notlovedbygod.scriptable.util.int
import com.notlovedbygod.scriptable.util.obj
import com.notlovedbygod.scriptable.util.string
import kotlinx.serialization.json.JsonPrimitive

/**
 * notify.show(): возвращает true, если уведомление показано.
 * На Android 13+ при первом вызове из интерфейса запрашивается разрешение POST_NOTIFICATIONS;
 * в фоне (виджет, плитка, расписание) запросить его нельзя — тогда просто возвращается false.
 */
object NotifyApi : NativeModule {
    override fun install(registry: NativeRegistry, ctx: RunContext) {
        registry.async("notify.show") { args ->
            val options = args.obj(0)
            if (!ensurePermission(ctx)) {
                JsonPrimitive(false)
            } else {
                val channelName = options.string("channel")?.takeIf { it.isNotBlank() }
                val channelId = if (channelName == null) {
                    Notifications.CHANNEL_SCRIPTS
                } else {
                    "script_" + Integer.toHexString(channelName.hashCode())
                }
                if (channelName != null) Notifications.ensureChannel(ctx.context, channelId, channelName)
                val title = options.string("title").orEmpty().ifEmpty { ctx.request.scriptName }
                val builder = Notifications.builder(ctx.context, channelId, title, options.string("body").orEmpty())
                JsonPrimitive(Notifications.post(ctx.context, options.int("id") ?: Notifications.newId(), builder))
            }
        }
    }

    private suspend fun ensurePermission(ctx: RunContext): Boolean {
        if (Notifications.hasPermission(ctx.context)) return true
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || ctx.request.headless) return false
        val granted = UiBridge.request<Boolean>(ctx.session) { UiRequest.NotificationPermission(it) }
        return granted && Notifications.hasPermission(ctx.context)
    }
}
