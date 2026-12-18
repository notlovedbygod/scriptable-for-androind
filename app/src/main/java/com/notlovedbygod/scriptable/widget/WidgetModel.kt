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
    /** Моноширинный шрифт. */
    val mono: Boolean = false,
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

/** Горизонтальная полоса прогресса. [width] == null — на всю ширину блока. */
@Serializable
@SerialName("progress")
data class ProgressNode(
    /** 0..1 */
    val value: Float = 0f,
    val color: String? = null,
    val track: String? = null,
    val height: Float = 6f,
    val width: Float? = null,
) : WidgetNode()

/** Линия-разделитель: в столбце горизонтальная, в строке вертикальная. */
@Serializable
@SerialName("divider")
data class DividerNode(
    val color: String? = null,
    val thickness: Float = 1f,
) : WidgetNode()

/** Действия кнопок w.button(). */
object WidgetActions {
    /** Перезапустить скрипт этого экземпляра виджета прямо по нажатию. */
    const val REFRESH = "refresh"
    val ALL = setOf(REFRESH)
}

/**
 * Интерактивная кнопка. Нажатие обрабатывает [WidgetButtonAction] (Glance ActionCallback),
 * приложение при этом не открывается.
 */
@Serializable
@SerialName("button")
data class ButtonNode(
    val text: String,
    val action: String = WidgetActions.REFRESH,
    val size: Float = 14f,
    val color: String? = null,
    /** null — кнопка без фона. */
    val background: String? = null,
    val padding: Float = 6f,
    val cornerRadius: Float = 8f,
) : WidgetNode()

/** Одна операция рисования draw.* (поля, не нужные операции, остаются по умолчанию). */
@Serializable
data class DrawOp(
    /** rect | circle | line | polyline | arc | path | text */
    val op: String = "",
    val x: Float = 0f,
    val y: Float = 0f,
    val w: Float = 0f,
    val h: Float = 0f,
    val r: Float = 0f,
    val x2: Float = 0f,
    val y2: Float = 0f,
    /** Дуга: начальный угол (0° — 12 часов) и размах по часовой стрелке. */
    val start: Float = 0f,
    val sweep: Float = 0f,
    /** Ломаная: x0, y0, x1, y1, … */
    val points: List<Float> = emptyList(),
    val path: String? = null,
    val text: String? = null,
    val color: String? = null,
    val stroke: String? = null,
    val strokeWidth: Float = 1f,
    val radius: Float = 0f,
    /** round | butt */
    val cap: String = "butt",
    /** false — фигура только обводится цветом color. */
    val fill: Boolean = true,
    val size: Float = 14f,
    val bold: Boolean = false,
    /** left | center | right */
    val align: String = "left",
    val mono: Boolean = false,
)

/**
 * Рисунок draw.*: холст [canvasWidth]×[canvasHeight] dp и список операций. Kotlin заранее
 * рендерит его в PNG и подменяет узел на [ImageNode] размером [width]×[height] (как кольцо).
 */
@Serializable
@SerialName("drawing")
data class DrawingNode(
    val canvasWidth: Float = 100f,
    val canvasHeight: Float = 100f,
    val width: Float? = null,
    val height: Float? = null,
    val ops: List<DrawOp> = emptyList(),
) : WidgetNode()

@Serializable
@SerialName("stack")
data class StackNode(
    val direction: String = "column",
    val gap: Float = 0f,
    val align: String = "start",
    /** Оформление блока: фон, внутренний отступ, скругление (Android 12+), растяжение по ширине. */
    val background: String? = null,
    val padding: Float = 0f,
    val cornerRadius: Float = 0f,
    val fill: Boolean = false,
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
