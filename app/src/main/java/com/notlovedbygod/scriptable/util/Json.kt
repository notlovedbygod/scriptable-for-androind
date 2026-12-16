package com.notlovedbygod.scriptable.util

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

/** Общая конфигурация JSON для всего приложения. */
val AppJson: Json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
    coerceInputValues = true
}

val EmptyJsonObject: JsonObject = JsonObject(emptyMap())

fun JsonArray.element(index: Int): JsonElement = getOrNull(index) ?: JsonNull

fun JsonArray.string(index: Int): String =
    stringOrNull(index) ?: throw IllegalArgumentException("Аргумент ${index + 1}: ожидается строка")

fun JsonArray.stringOrNull(index: Int): String? = (getOrNull(index) as? JsonPrimitive)?.contentOrNull

fun JsonArray.number(index: Int): Double =
    (getOrNull(index) as? JsonPrimitive)?.doubleOrNull
        ?: throw IllegalArgumentException("Аргумент ${index + 1}: ожидается число")

fun JsonArray.obj(index: Int): JsonObject =
    getOrNull(index) as? JsonObject
        ?: throw IllegalArgumentException("Аргумент ${index + 1}: ожидается объект")

fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

fun JsonObject.double(key: String): Double? = (this[key] as? JsonPrimitive)?.doubleOrNull

fun JsonObject.int(key: String): Int? = double(key)?.toInt()

fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull

fun JsonObject.stringList(key: String): List<String> =
    (this[key] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList()

fun JsonObject.objectList(key: String): List<JsonObject> =
    (this[key] as? JsonArray)?.mapNotNull { it as? JsonObject } ?: emptyList()

fun String?.toJson(): JsonElement = if (this == null) JsonNull else JsonPrimitive(this)

fun parseJsonObjectOrEmpty(text: String?): JsonObject =
    text?.let { runCatching { AppJson.parseToJsonElement(it) as? JsonObject }.getOrNull() } ?: EmptyJsonObject
