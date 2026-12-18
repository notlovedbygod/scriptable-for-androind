package com.notlovedbygod.scriptable.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.Action
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.RowScope
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.notlovedbygod.scriptable.MainActivity
import com.notlovedbygod.scriptable.container
import com.notlovedbygod.scriptable.launch.RunActivity
import com.notlovedbygod.scriptable.util.isDarkColor
import com.notlovedbygod.scriptable.util.parseColorOrNull

/**
 * Единственный виджет приложения. Отрисовывает дерево, которое скрипт построил через widget.*.
 * Glance умеет только Box/Row/Column/Text/Image/Spacer, поэтому дерево из JS ограничено
 * этими элементами (см. WidgetValidator), а градиент рисуется заранее в картинку.
 */
class ScriptWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Responsive(setOf(SMALL, MEDIUM, LARGE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        provideContent {
            // Метка времени в состоянии Glance меняется при каждом обновлении данных,
            // что заставляет композицию перечитать снимок с диска.
            val prefs = currentState<Preferences>()
            val stamp = prefs[STAMP_KEY] ?: 0L
            // Флаг «идёт обновление по кнопке» меняет только вид кнопок; снимок берётся из кэша
            // по той же метке, поэтому прежний интерфейс остаётся на экране до конца обновления.
            val busy = WidgetButtonRefresh.isBusy(prefs[BUSY_KEY])
            WidgetContent(context, appWidgetId, WidgetStateCache.get(context, appWidgetId, stamp), busy)
        }
    }

    companion object {
        val STAMP_KEY = longPreferencesKey("snapshot_stamp")
        /** Время начала обновления по кнопке w.button (нет ключа — обновление не идёт). */
        val BUSY_KEY = longPreferencesKey("button_refresh_since")
        private val SMALL = DpSize(110.dp, 110.dp)
        private val MEDIUM = DpSize(250.dp, 110.dp)
        private val LARGE = DpSize(250.dp, 250.dp)
    }
}

/** Обновляет конкретный экземпляр виджета после сохранения нового снимка. */
object WidgetUpdater {
    suspend fun update(context: Context, appWidgetId: Int) {
        val glanceId = runCatching { GlanceAppWidgetManager(context).getGlanceIdBy(appWidgetId) }.getOrNull() ?: return
        updateAppWidgetState(context, glanceId) { prefs -> prefs[ScriptWidget.STAMP_KEY] = System.currentTimeMillis() }
        ScriptWidget().update(context, glanceId)
    }
}

internal sealed interface WidgetViewState {
    data object Unconfigured : WidgetViewState
    data object Loading : WidgetViewState
    data class Error(val message: String, val scriptId: String?) : WidgetViewState
    data class Ready(val tree: WidgetTree, val images: Map<String, Bitmap>, val gradient: Bitmap?) : WidgetViewState
}

/**
 * Кэш состояния по метке времени: в режиме Responsive содержимое строится для трёх размеров,
 * и все три получают одни и те же объекты Bitmap (на Android 12+ RemoteViews передаёт
 * одинаковые картинки один раз).
 */
internal object WidgetStateCache {
    private class Entry(val stamp: Long, val state: WidgetViewState)

    private val entries = HashMap<Int, Entry>()

    @Synchronized
    fun get(context: Context, appWidgetId: Int, stamp: Long): WidgetViewState {
        entries[appWidgetId]?.takeIf { it.stamp == stamp }?.let { return it.state }
        val state = load(context, appWidgetId)
        entries[appWidgetId] = Entry(stamp, state)
        return state
    }

    @Synchronized
    fun evict(appWidgetId: Int) {
        entries.remove(appWidgetId)
    }

    private fun load(context: Context, appWidgetId: Int): WidgetViewState {
        val store = context.container.widgets
        val config = store.config(appWidgetId) ?: return WidgetViewState.Unconfigured
        val snapshot = store.snapshot(appWidgetId) ?: return WidgetViewState.Loading
        snapshot.error?.let { return WidgetViewState.Error(it, snapshot.scriptId ?: config.scriptId) }
        val tree = snapshot.tree ?: return WidgetViewState.Loading
        val images = imageFiles(tree.children)
            .mapNotNull { path -> BitmapFactory.decodeFile(path)?.let { path to it } }
            .toMap()
        val gradient = snapshot.gradientFile?.let { BitmapFactory.decodeFile(it) }
        return WidgetViewState.Ready(tree, images, gradient)
    }

    private fun imageFiles(nodes: List<WidgetNode>): List<String> = nodes.flatMap { node ->
        when (node) {
            is ImageNode -> listOfNotNull(node.file)
            is StackNode -> imageFiles(node.children)
            else -> emptyList()
        }
    }
}

private val DEFAULT_BACKGROUND = Color(0xFF1E1E2E)
private val MESSAGE_TEXT = Color(0xFFE6E6F0)
private val OPENABLE_SCHEMES = setOf("http", "https", "mailto", "tel", "geo", "sms", "market")

private class RenderContext(val images: Map<String, Bitmap>, val textColor: Color, val busy: Boolean)

@Composable
private fun WidgetContent(context: Context, appWidgetId: Int, state: WidgetViewState, busy: Boolean) {
    when (state) {
        WidgetViewState.Unconfigured -> Message(
            title = "Scriptable",
            text = "Нажмите, чтобы выбрать скрипт",
            action = actionStartActivity(WidgetConfigActivity.intent(context, appWidgetId)),
        )
        WidgetViewState.Loading -> Message(
            title = "Scriptable",
            text = "Загрузка…",
            action = actionStartActivity(WidgetConfigActivity.intent(context, appWidgetId)),
        )
        is WidgetViewState.Error -> {
            val scriptExists = state.scriptId != null && context.container.scripts.get(state.scriptId) != null
            val intent = if (scriptExists && state.scriptId != null) {
                RunActivity.intent(context, state.scriptId)
            } else {
                WidgetConfigActivity.intent(context, appWidgetId)
            }
            Message(title = "⚠ Ошибка скрипта", text = state.message, action = actionStartActivity(intent))
        }
        is WidgetViewState.Ready -> TreeContent(context, state, busy)
    }
}

@Composable
private fun Message(title: String, text: String, action: Action) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .cornerRadius(16.dp)
            .background(DEFAULT_BACKGROUND)
            .padding(12.dp)
            .clickable(action),
        verticalAlignment = Alignment.Vertical.CenterVertically,
        horizontalAlignment = Alignment.Horizontal.CenterHorizontally,
    ) {
        Text(
            text = title,
            style = TextStyle(color = ColorProvider(Color.White), fontSize = 14.sp, fontWeight = FontWeight.Bold),
            maxLines = 1,
        )
        Spacer(GlanceModifier.height(4.dp))
        Text(
            text = text,
            style = TextStyle(color = ColorProvider(MESSAGE_TEXT), fontSize = 12.sp, textAlign = TextAlign.Center),
            maxLines = 6,
        )
    }
}

@Composable
private fun TreeContent(context: Context, state: WidgetViewState.Ready, busy: Boolean) {
    val tree = state.tree
    val background = parseColorOrNull(tree.background.color)
        ?: tree.background.gradient?.colors?.firstOrNull()?.let(::parseColorOrNull)
    val backgroundColor = background?.let { Color(it) } ?: DEFAULT_BACKGROUND
    val textColor = if (background == null || isDarkColor(background)) Color.White else Color(0xFF1B1B1F)
    val render = RenderContext(state.images, textColor, busy)

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .cornerRadius(16.dp)
            .background(backgroundColor)
            .clickable(actionStartActivity(clickIntent(context, tree.url))),
    ) {
        state.gradient?.let {
            Image(
                provider = ImageProvider(it),
                contentDescription = null,
                modifier = GlanceModifier.fillMaxSize(),
                contentScale = ContentScale.FillBounds,
            )
        }
        Column(
            modifier = GlanceModifier.fillMaxSize().padding(tree.padding.dp),
            horizontalAlignment = horizontalAlignment(tree.align),
        ) {
            ColumnChildren(tree.children, tree.gap, render)
        }
    }
}

private fun clickIntent(context: Context, url: String?): Intent {
    val uri = url?.let(Uri::parse)
    return if (uri != null && uri.scheme?.lowercase() in OPENABLE_SCHEMES) {
        Intent(Intent.ACTION_VIEW, uri)
    } else {
        Intent(context, MainActivity::class.java)
    }
}

@Composable
private fun ColumnScope.ColumnChildren(children: List<WidgetNode>, gap: Float, render: RenderContext) {
    children.forEachIndexed { index, child ->
        val modifier = if (index > 0 && gap > 0f) GlanceModifier.padding(top = gap.dp) else GlanceModifier
        if (child is SpacerNode) {
            val size = child.size
            if (size == null) Spacer(GlanceModifier.defaultWeight()) else Spacer(modifier.height(size.dp))
        } else {
            NodeView(child, render, modifier, inColumn = true)
        }
    }
}

@Composable
private fun RowScope.RowChildren(children: List<WidgetNode>, gap: Float, render: RenderContext) {
    children.forEachIndexed { index, child ->
        val modifier = if (index > 0 && gap > 0f) GlanceModifier.padding(start = gap.dp) else GlanceModifier
        if (child is SpacerNode) {
            val size = child.size
            if (size == null) Spacer(GlanceModifier.defaultWeight()) else Spacer(modifier.width(size.dp))
        } else {
            NodeView(child, render, modifier, inColumn = false)
        }
    }
}

@Composable
private fun NodeView(node: WidgetNode, render: RenderContext, modifier: GlanceModifier, inColumn: Boolean) {
    when (node) {
        is TextNode -> {
            val color = parseColorOrNull(node.color)?.let { Color(it) } ?: render.textColor
            Text(
                text = node.text,
                modifier = if (inColumn && node.align != "start") modifier.fillMaxWidth() else modifier,
                style = TextStyle(
                    color = ColorProvider(color),
                    fontSize = node.size.sp,
                    fontWeight = if (node.bold) FontWeight.Bold else FontWeight.Normal,
                    textAlign = textAlign(node.align),
                    fontFamily = if (node.mono) FontFamily.Monospace else null,
                ),
                maxLines = if (node.maxLines > 0) node.maxLines else Int.MAX_VALUE,
            )
        }
        is ImageNode -> {
            val bitmap = node.file?.let { render.images[it] }
            if (bitmap != null) {
                Image(
                    provider = ImageProvider(bitmap),
                    contentDescription = null,
                    modifier = modifier.size((node.width ?: 48f).dp, (node.height ?: 48f).dp),
                    contentScale = ContentScale.Fit,
                )
            }
        }
        is SpacerNode -> Spacer(modifier.size((node.size ?: 0f).dp))
        // Кольца заменяются картинками ещё при обработке снимка; сюда попадают только без файла.
        is RingNode -> Spacer(modifier.size(node.size.dp))
        // Рисунки тоже заменяются картинками; сюда попадают только если рендер не удался.
        is DrawingNode -> Spacer(modifier.size((node.width ?: node.canvasWidth).dp, (node.height ?: node.canvasHeight).dp))
        is ProgressNode -> {
            val color = parseColorOrNull(node.color)?.let { Color(it) } ?: render.textColor
            val track = parseColorOrNull(node.track)?.let { Color(it) } ?: color.copy(alpha = 0.25f)
            val fixedWidth = node.width
            // Цвета полосы Glance применяет на Android 12+, ниже — цвета системной темы.
            LinearProgressIndicator(
                progress = node.value,
                modifier = (if (fixedWidth != null) modifier.width(fixedWidth.dp) else modifier.fillMaxWidth())
                    .height(node.height.dp)
                    .cornerRadius((node.height / 2f).dp),
                color = ColorProvider(color),
                backgroundColor = ColorProvider(track),
            )
        }
        is DividerNode -> {
            val color = parseColorOrNull(node.color)?.let { Color(it) } ?: render.textColor.copy(alpha = 0.2f)
            val line = if (inColumn) {
                modifier.fillMaxWidth().height(node.thickness.dp)
            } else {
                modifier.fillMaxHeight().width(node.thickness.dp)
            }
            Box(modifier = line.background(color)) {}
        }
        is ButtonNode -> ButtonView(node, render, modifier)
        is StackNode -> {
            val flexible = node.children.any { it is SpacerNode && it.size == null }
            val wide = node.fill || (flexible && node.isRow)
            val tall = flexible && !node.isRow
            var outer = modifier
            if (wide) outer = outer.fillMaxWidth()
            if (tall) outer = outer.fillMaxHeight()
            val stackBackground = parseColorOrNull(node.background)
            if (stackBackground != null || node.cornerRadius > 0f) {
                // Отступ gap задан паддингом modifier; фон рисуем во вложенном блоке, чтобы gap
                // остался снаружи фона.
                var inner: GlanceModifier = GlanceModifier
                if (wide) inner = inner.fillMaxWidth()
                if (tall) inner = inner.fillMaxHeight()
                if (stackBackground != null) inner = inner.background(Color(stackBackground))
                if (node.cornerRadius > 0f) inner = inner.cornerRadius(node.cornerRadius.dp)
                Box(modifier = outer) {
                    StackLayout(node, render, inner.paddingIfPositive(node.padding))
                }
            } else {
                StackLayout(node, render, outer.paddingIfPositive(node.padding))
            }
        }
    }
}

/**
 * Кнопка w.button(). Как и у блоков, отступ gap задан паддингом [modifier], поэтому фон и область
 * нажатия рисуются во вложенном блоке. Во время обновления кнопка тускнеет и не нажимается.
 */
@Composable
private fun ButtonView(node: ButtonNode, render: RenderContext, modifier: GlanceModifier) {
    val baseColor = parseColorOrNull(node.color)?.let { Color(it) } ?: render.textColor
    val textColor = if (render.busy) baseColor.copy(alpha = baseColor.alpha * BUSY_ALPHA) else baseColor
    var inner: GlanceModifier = GlanceModifier
    parseColorOrNull(node.background)?.let { argb ->
        val background = Color(argb)
        inner = inner.background(if (render.busy) background.copy(alpha = background.alpha * BUSY_ALPHA) else background)
    }
    if (node.cornerRadius > 0f) inner = inner.cornerRadius(node.cornerRadius.dp)
    inner = inner.paddingIfPositive(node.padding)
    if (!render.busy) {
        inner = inner.clickable(
            actionRunCallback<WidgetButtonAction>(actionParametersOf(WidgetButtonAction.ACTION_KEY to node.action)),
        )
    }
    Box(modifier = modifier) {
        Box(modifier = inner, contentAlignment = Alignment.Center) {
            Text(
                text = node.text,
                style = TextStyle(
                    color = ColorProvider(textColor),
                    fontSize = node.size.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
            )
        }
    }
}

private const val BUSY_ALPHA = 0.4f

@Composable
private fun StackLayout(node: StackNode, render: RenderContext, modifier: GlanceModifier) {
    if (node.isRow) {
        Row(modifier = modifier, verticalAlignment = verticalAlignment(node.align)) {
            RowChildren(node.children, node.gap, render)
        }
    } else {
        Column(modifier = modifier, horizontalAlignment = horizontalAlignment(node.align)) {
            ColumnChildren(node.children, node.gap, render)
        }
    }
}

private fun GlanceModifier.paddingIfPositive(value: Float): GlanceModifier =
    if (value > 0f) padding(value.dp) else this

private fun horizontalAlignment(value: String): Alignment.Horizontal = when (value) {
    "center" -> Alignment.Horizontal.CenterHorizontally
    "end" -> Alignment.Horizontal.End
    else -> Alignment.Horizontal.Start
}

private fun verticalAlignment(value: String): Alignment.Vertical = when (value) {
    "center" -> Alignment.Vertical.CenterVertically
    "end", "bottom" -> Alignment.Vertical.Bottom
    else -> Alignment.Vertical.Top
}

private fun textAlign(value: String): TextAlign = when (value) {
    "center" -> TextAlign.Center
    "end" -> TextAlign.End
    else -> TextAlign.Start
}
