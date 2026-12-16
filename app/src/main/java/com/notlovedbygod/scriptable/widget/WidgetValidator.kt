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
            }
        }
    }
}
