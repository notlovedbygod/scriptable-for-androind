package com.notlovedbygod.scriptable.widget

/**
 * Приводит дерево виджета к тому, что умеют виджеты Android (RemoteViews/Glance):
 * не больше 10 элементов в контейнере, ограниченная вложенность, разумные размеры.
 * Произвольную вёрстку виджеты не поддерживают, поэтому лишнее отбрасывается с предупреждением.
 */
object WidgetValidator {
    const val MAX_CHILDREN = 10
    const val MAX_DEPTH = 6
    const val MIN_REFRESH_MINUTES = 15
    const val DEFAULT_REFRESH_MINUTES = 30
    const val MAX_REFRESH_MINUTES = 24 * 60
    private const val MAX_TEXT = 1000
    private const val MAX_BUTTON_TEXT = 40
    const val MAX_DRAW_OPS = 400
    const val MAX_DRAW_SIZE = 400f
    private const val MAX_POINTS = 1000
    private const val MAX_PATH = 20_000

    fun normalize(tree: WidgetTree, warnings: MutableList<String>): WidgetTree {
        val refresh = tree.refreshAfter?.let { requested ->
            val clamped = requested.coerceIn(MIN_REFRESH_MINUTES, MAX_REFRESH_MINUTES)
            if (clamped != requested) {
                warnings += "refreshAfter($requested): Android обновляет виджеты не чаще раза в " +
                    "$MIN_REFRESH_MINUTES мин и не реже раза в сутки — используется $clamped"
            }
            clamped
        }
        return tree.copy(
            padding = tree.padding.coerceIn(0f, 48f),
            gap = tree.gap.coerceIn(0f, 64f),
            refreshAfter = refresh,
            children = normalizeChildren(tree.children, depth = 1, warnings = warnings),
        )
    }

    private fun normalizeChildren(
        children: List<WidgetNode>,
        depth: Int,
        warnings: MutableList<String>,
    ): List<WidgetNode> {
        val limited = if (children.size > MAX_CHILDREN) {
            warnings += "В одном блоке ${children.size} элементов: виджет Android показывает не больше " +
                "$MAX_CHILDREN, остальные отброшены. Используйте w.row()/w.column() для группировки."
            children.take(MAX_CHILDREN)
        } else {
            children
        }
        return limited.mapNotNull { node ->
            when (node) {
                is StackNode -> if (depth >= MAX_DEPTH) {
                    warnings += "Вложенность блоков больше $MAX_DEPTH — глубокие блоки отброшены"
                    null
                } else {
                    node.copy(
                        gap = node.gap.coerceIn(0f, 64f),
                        padding = node.padding.finiteOr(0f).coerceIn(0f, 48f),
                        cornerRadius = node.cornerRadius.finiteOr(0f).coerceIn(0f, 100f),
                        children = normalizeChildren(node.children, depth + 1, warnings),
                    )
                }
                is TextNode -> node.copy(text = node.text.take(MAX_TEXT), size = node.size.coerceIn(6f, 96f))
                // file из JS игнорируется: путь к картинке задаёт только Kotlin (иначе скрипт мог бы
                // заставить виджет читать произвольные файлы приложения).
                is ImageNode -> node.copy(
                    file = null,
                    width = node.width?.coerceIn(1f, 400f),
                    height = node.height?.coerceIn(1f, 400f),
                    cornerRadius = node.cornerRadius.coerceIn(0f, 200f),
                )
                is SpacerNode -> node.copy(size = node.size?.coerceIn(0f, 400f))
                is RingNode -> node.copy(
                    progress = if (node.progress.isNaN()) 0f else node.progress.coerceIn(0f, 1f),
                    size = node.size.coerceIn(16f, 200f),
                    thickness = node.thickness.coerceIn(1f, 40f),
                    label = node.label.take(12),
                    labelSize = node.labelSize.coerceIn(6f, 48f),
                )
                is ProgressNode -> node.copy(
                    value = node.value.finiteOr(0f).coerceIn(0f, 1f),
                    height = node.height.finiteOr(6f).coerceIn(1f, 40f),
                    width = node.width?.finiteOr(100f)?.coerceIn(8f, 400f),
                )
                is DividerNode -> node.copy(thickness = node.thickness.finiteOr(1f).coerceIn(0.5f, 20f))
                is DrawingNode -> normalizeDrawing(node, warnings)
                is ButtonNode -> {
                    val action = if (node.action in WidgetActions.ALL) {
                        node.action
                    } else {
                        warnings += "w.button: неизвестное действие \"${node.action}\" — используется \"${WidgetActions.REFRESH}\""
                        WidgetActions.REFRESH
                    }
                    node.copy(
                        text = node.text.take(MAX_BUTTON_TEXT),
                        action = action,
                        size = node.size.finiteOr(14f).coerceIn(6f, 48f),
                        padding = node.padding.finiteOr(6f).coerceIn(0f, 24f),
                        cornerRadius = node.cornerRadius.finiteOr(8f).coerceIn(0f, 100f),
                    )
                }
            }
        }
    }

    /** Холст до 400×400 dp, не больше [MAX_DRAW_OPS] операций, только конечные числа. */
    fun normalizeDrawing(node: DrawingNode, warnings: MutableList<String>): DrawingNode {
        val ops = if (node.ops.size > MAX_DRAW_OPS) {
            warnings += "В рисунке ${node.ops.size} операций: используются первые $MAX_DRAW_OPS"
            node.ops.take(MAX_DRAW_OPS)
        } else {
            node.ops
        }
        val valid = ops.filter { it.isFinite() }
        if (valid.size < ops.size) warnings += "Рисунок: ${ops.size - valid.size} операций с NaN/Infinity пропущено"
        return node.copy(
            canvasWidth = node.canvasWidth.finiteOr(100f).coerceIn(1f, MAX_DRAW_SIZE),
            canvasHeight = node.canvasHeight.finiteOr(100f).coerceIn(1f, MAX_DRAW_SIZE),
            width = node.width?.finiteOr(100f)?.coerceIn(1f, MAX_DRAW_SIZE),
            height = node.height?.finiteOr(100f)?.coerceIn(1f, MAX_DRAW_SIZE),
            ops = valid.map { op ->
                op.copy(
                    points = op.points.take(MAX_POINTS * 2),
                    path = op.path?.take(MAX_PATH),
                    text = op.text?.take(MAX_TEXT),
                    strokeWidth = op.strokeWidth.coerceIn(0f, 100f),
                    size = op.size.coerceIn(1f, 200f),
                )
            },
        )
    }

    private fun DrawOp.isFinite(): Boolean =
        listOf(x, y, w, h, r, x2, y2, start, sweep, strokeWidth, radius, size).all { it.isFinite() } &&
            points.all { it.isFinite() }

    private fun Float.finiteOr(fallback: Float): Float = if (isFinite()) this else fallback
}
