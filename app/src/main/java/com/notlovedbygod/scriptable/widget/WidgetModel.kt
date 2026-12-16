package com.notlovedbygod.scriptable.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Bundle
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Размер виджета, доступный скрипту как widget.family. */
enum class WidgetFamily(val id: String) {
    SMALL("small"),
    MEDIUM("medium"),
    LARGE("large"),
    ;

    companion object {
        fun fromId(id: String?): WidgetFamily = entries.firstOrNull { it.id == id } ?: MEDIUM

        /** Ширина берётся минимальная (портрет), высота — максимальная (тоже портрет). */
        fun fromSize(widthDp: Int, heightDp: Int): WidgetFamily = when {
            widthDp < 200 -> SMALL
            heightDp < 200 -> MEDIUM
            else -> LARGE
        }

        fun fromOptions(options: Bundle): WidgetFamily {
            val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
            val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
            return if (width == 0 && height == 0) MEDIUM else fromSize(width, height)
        }

        fun of(context: Context, appWidgetId: Int): WidgetFamily =
            fromOptions(AppWidgetManager.getInstance(context).getAppWidgetOptions(appWidgetId))
    }
}

/** Узел дерева виджета, построенного скриптом (см. widget.* в prelude.js). */
@Serializable
sealed class WidgetNode

@Serializable
@SerialName("text")
data class TextNode(
    val text: String,
    val size: Float = 14f,
    val bold: Boolean = false,
    val color: String? = null,
    /** 0 — без ограничения. */
    val maxLines: Int = 0,
    val align: String = "start",
) : WidgetNode()

/** [size] == null — гибкий отступ, занимающий всё свободное место. */
@Serializable
@SerialName("spacer")
data class SpacerNode(val size: Float? = null) : WidgetNode()

@Serializable
@SerialName("image")
data class ImageNode(
    val src: String,
    val width: Float? = null,
    val height: Float? = null,
    val cornerRadius: Float = 0f,
    /** Путь к подготовленному PNG; заполняется только на стороне Kotlin. */
    val file: String? = null,
) : WidgetNode()

/**
 * Кольцо прогресса с подписью в центре. Glance не умеет рисовать дуги, поэтому Kotlin заранее
 * рендерит кольцо в PNG и подменяет узел на [ImageNode] (см. WidgetImageProcessor).
 */
@Serializable
@SerialName("ring")
data class RingNode(
    /** 0..1 */
    val progress: Float = 0f,
    val size: Float = 64f,
    val thickness: Float = 6f,
    val color: String? = null,
    val track: String? = null,
    val label: String = "",
    val labelColor: String? = null,
    val labelSize: Float = 14f,
) : WidgetNode()

@Serializable
@SerialName("stack")
data class StackNode(
    val direction: String = "column",
    val gap: Float = 0f,
    val align: String = "start",
    val children: List<WidgetNode> = emptyList(),
) : WidgetNode() {
    val isRow: Boolean get() = direction == "row"
}

@Serializable
data class WidgetGradient(val colors: List<String> = emptyList(), val angle: Float = 0f)

@Serializable
data class WidgetBackground(val color: String? = null, val gradient: WidgetGradient? = null)

@Serializable
data class WidgetTree(
    val background: WidgetBackground = WidgetBackground(),
    val padding: Float = 12f,
    val url: String? = null,
    val refreshAfter: Int? = null,
    val gap: Float = 0f,
    val align: String = "start",
    val children: List<WidgetNode> = emptyList(),
)

/** Настройки экземпляра виджета: какой скрипт и с каким параметром запускать. */
@Serializable
data class WidgetConfig(
    val scriptId: String,
    val parameter: String = "",
    /** Интервал, с которым сейчас запланирована периодическая работа (0 — ещё не запланирована). */
    val scheduledMinutes: Int = 0,
)

/** Последний результат скрипта для виджета: дерево или ошибка. */
@Serializable
data class WidgetSnapshot(
    val tree: WidgetTree? = null,
    val error: String? = null,
    val scriptId: String? = null,
    val family: String = WidgetFamily.MEDIUM.id,
    val gradientFile: String? = null,
    val updatedAt: Long = 0L,
)
