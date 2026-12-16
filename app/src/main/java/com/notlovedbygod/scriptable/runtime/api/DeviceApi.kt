package com.notlovedbygod.scriptable.runtime.api

import android.content.Context
import android.content.res.Configuration
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import com.notlovedbygod.scriptable.runtime.NativeModule
import com.notlovedbygod.scriptable.runtime.NativeRegistry
import com.notlovedbygod.scriptable.runtime.RunContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.util.Locale
import java.util.TimeZone

/** device.*: неизменные сведения считываются один раз, батарея/сеть/тема/часовой пояс — при каждом обращении. */
object DeviceApi : NativeModule {
    override fun install(registry: NativeRegistry, ctx: RunContext) {
        val context = ctx.context
        registry.sync("device.static") {
            buildJsonObject {
                put("model", Build.MODEL)
                put("manufacturer", Build.MANUFACTURER)
                put("brand", Build.BRAND)
                put("androidVersion", Build.VERSION.RELEASE)
                put("sdk", Build.VERSION.SDK_INT)
                put("locale", Locale.getDefault().toLanguageTag())
            }
        }
        registry.sync("device.dynamic") {
            val battery = context.getSystemService(BatteryManager::class.java)
            val metrics = context.resources.displayMetrics
            buildJsonObject {
                put("batteryLevel", battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY))
                put("isCharging", battery.isCharging)
                put("isDarkMode", isDarkMode(context))
                put("networkType", networkType(context))
                val zone = TimeZone.getDefault()
                put("timeZone", zone.id)
                put("utcOffsetMinutes", zone.getOffset(System.currentTimeMillis()) / 60_000)
                putJsonObject("screen") {
                    put("width", metrics.widthPixels)
                    put("height", metrics.heightPixels)
                    put("density", metrics.density)
                }
            }
        }
    }

    private fun isDarkMode(context: Context): Boolean =
        context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    private fun networkType(context: Context): String {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val caps = manager.activeNetwork?.let { manager.getNetworkCapabilities(it) } ?: return "none"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "vpn"
            else -> "other"
        }
    }
}
