package com.notlovedbygod.scriptable.runtime.api

import com.notlovedbygod.scriptable.runtime.NativeModule
import com.notlovedbygod.scriptable.runtime.NativeRegistry
import com.notlovedbygod.scriptable.runtime.RunContext
import com.notlovedbygod.scriptable.util.double
import com.notlovedbygod.scriptable.util.obj
import com.notlovedbygod.scriptable.util.readBytesLimited
import com.notlovedbygod.scriptable.util.string
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/** http.request / get / post через OkHttp. Сетевые ошибки становятся JS-исключениями NetworkError. */
object HttpApi : NativeModule {
    private const val MAX_RESPONSE_BYTES = 20L * 1024 * 1024
    private val METHODS_WITH_BODY = setOf("POST", "PUT", "PATCH")

    override fun install(registry: NativeRegistry, ctx: RunContext) {
        registry.async("http.request") { args -> request(ctx.app.http, args.obj(0)) }
    }

    private suspend fun request(baseClient: OkHttpClient, options: JsonObject): JsonElement {
        val rawUrl = options.string("url").orEmpty()
        val url = rawUrl.toHttpUrlOrNull()
            ?: throw IllegalArgumentException("Некорректный URL (нужен http или https): $rawUrl")
        val method = options.string("method")?.uppercase() ?: "GET"
        val headers = options["headers"] as? JsonObject ?: JsonObject(emptyMap())

        val builder = Request.Builder().url(url)
        headers.forEach { (name, value) ->
            (value as? JsonPrimitive)?.contentOrNull?.let { builder.addHeader(name, it) }
        }
        builder.method(method, requestBody(method, options.string("body"), headers))

        val timeoutMs = (options.double("timeoutMs") ?: 30_000.0).toLong().coerceIn(1_000L, 300_000L)
        val client = baseClient.newBuilder().callTimeout(timeoutMs, TimeUnit.MILLISECONDS).build()

        return client.newCall(builder.build()).await().use { response ->
            val body = response.body
            val bytes = withContext(Dispatchers.IO) {
                body?.byteStream()?.use { it.readBytesLimited(MAX_RESPONSE_BYTES) } ?: ByteArray(0)
            }
            val charset = body?.contentType()?.charset(Charsets.UTF_8) ?: Charsets.UTF_8
            buildJsonObject {
                put("status", response.code)
                put("url", response.request.url.toString())
                putJsonObject("headers") {
                    response.headers.names().forEach { name ->
                        put(name.lowercase(), response.headers.values(name).joinToString(", "))
                    }
                }
                put("text", String(bytes, charset))
            }
        }
    }

    private fun requestBody(method: String, text: String?, headers: JsonObject): RequestBody? {
        if (text == null) {
            // OkHttp требует тело у POST/PUT/PATCH — отправляем пустое.
            return if (method in METHODS_WITH_BODY) ByteArray(0).toRequestBody(null) else null
        }
        require(method != "GET" && method != "HEAD") { "$method-запрос не может иметь тело" }
        val contentType = headers.entries
            .firstOrNull { it.key.equals("content-type", ignoreCase = true) }
            ?.let { (it.value as? JsonPrimitive)?.contentOrNull?.toMediaTypeOrNull() }
            ?: "text/plain; charset=utf-8".toMediaType()
        return text.toRequestBody(contentType)
    }
}
