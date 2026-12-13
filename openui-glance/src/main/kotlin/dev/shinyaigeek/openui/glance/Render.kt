package dev.shinyaigeek.openui.glance

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.action.Action
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.openui.lang.OpenUIValue
import dev.shinyaigeek.openui.glance.runtime.Frame
import dev.shinyaigeek.openui.glance.runtime.Interaction
import dev.shinyaigeek.openui.glance.runtime.Node

/** What every component of one widget draw shares. */
class OpenUIEnvironment(
    val library: OpenUIGlanceLibrary,
    val widget: Class<out OpenUIGlanceWidget>,
    val appWidgetId: Int,
    val frame: Frame,
)

val LocalOpenUI = staticCompositionLocalOf<OpenUIEnvironment> { error("Render is called outside an OpenUIGlanceWidget") }

/** Draws [node] with the component its library registers; a component the library cannot draw is skipped. */
@Composable
fun Render(node: Node) {
    val component = LocalOpenUI.current.library.component(node.type) ?: return
    key(node.key) { component.content(node) }
}

/** Draws the components in [prop], top to bottom. */
@Composable
fun Children(node: Node, prop: String = "children", modifier: GlanceModifier = GlanceModifier) {
    Stacked(node.children(prop), modifier) { Render(it) }
}

/**
 * A column of any length. A RemoteViews container takes at most ten children from Glance, so a
 * longer list is nested in groups of ten.
 */
@Composable
fun <T> Stacked(
    items: List<T>,
    modifier: GlanceModifier = GlanceModifier,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    content: @Composable (T) -> Unit,
) {
    Column(modifier, horizontalAlignment = horizontalAlignment) {
        if (items.size <= MaxChildren) items.forEach { content(it) }
        else {
            var group = MaxChildren
            while (group * MaxChildren < items.size) group *= MaxChildren
            items.chunked(group).forEach { Stacked(it, GlanceModifier.fillMaxWidth(), horizontalAlignment, content) }
        }
    }
}

internal const val MaxChildren = 10

// ---- What a tap does ----

/** The action of a tap on this node, carried to [OpenUIActionCallback] as data. */
@Composable
fun Node.action(interaction: Interaction): Action = actionRunCallback<OpenUIActionCallback>(
    actionParametersOf(
        OpenUIActionCallback.WidgetKey to LocalOpenUI.current.widget.name,
        OpenUIActionCallback.InteractionKey to interaction.encode(),
    ),
)

/** Runs the action plan in [prop]; with no plan, sends [label] to the assistant. [validate] checks the form first. */
@Composable
fun Node.press(label: String, prop: String = "action", validate: Boolean = false): Action =
    action(Interaction.Press(key, label, prop, validate))

/** Writes [value] to this field (its `$binding`, or its `name` in the form). */
@Composable
fun Node.setField(value: OpenUIValue, prop: String = "value"): Action = action(Interaction.SetField(key, value, prop))

/** Sets one entry of a record-valued field; a CheckBox or Switch passes its new state itself. */
@Composable
fun Node.setFieldEntry(entry: String, value: Boolean, prop: String = "value"): Action =
    action(Interaction.SetFieldEntry(key, entry, OpenUIValue.of(value), prop))

/** Keeps view state for this node (the open tab, the page), read back as [Node.view]. */
@Composable
fun Node.setView(value: String?): Action = action(Interaction.SetView(key, value))

/**
 * The handoff for input a widget cannot take. RemoteViews has no EditText and no picker, so the
 * tap opens [OpenUIInputActivity] as a dialog over the home screen; it writes the answer to this
 * field and closes, and the widget redraws with it.
 */
@Composable
fun Node.askInput(request: InputRequest): Action {
    val ui = LocalOpenUI.current
    return actionStartActivity(OpenUIInputActivity.intent(LocalContext.current, ui.widget, ui.appWidgetId, key, request))
}

// ---- The widget surface ----

/** The top-level blocks: a column Stack at the root gives one list row per child, so the widget scrolls. */
private fun blocks(node: Node): List<Node> =
    if (node.type == "Stack" && node.string("direction") != "row") node.children("children").flatMap(::blocks) else listOf(node)

// A widget has one surface and no overlay, so an open Modal takes the surface over until it is closed.
private fun openModal(frame: Frame): Node? = frame.nodes().firstOrNull { it.type == "Modal" && it.fieldValue("open")?.boolOrNull() == true }

/** The rows of the widget's list: the open Modal's children, else the root's blocks. */
internal fun rows(frame: Frame): List<Node> = openModal(frame)?.children("children") ?: frame.root?.let(::blocks).orEmpty()

@Composable
internal fun OpenUISurface(frame: Frame, rowLimit: Int?, empty: @Composable () -> Unit) {
    val surface = GlanceModifier.fillMaxSize().appWidgetBackground().cornerRadius(24.dp).background(GlanceTheme.colors.widgetBackground)
    val root = frame.root
    val modal = openModal(frame)
    Column(surface) {
        // Always the same views, only recoloured: adding or removing a view here would change the widget's
        // root layout, and the launcher answers a new root layout by rebuilding the list at offset zero.
        Box(GlanceModifier.fillMaxWidth().height(3.dp).background(if (frame.streaming) GlanceTheme.colors.primary else GlanceTheme.colors.widgetBackground)) {}
        when {
            root == null && frame.errors.isNotEmpty() && !frame.streaming -> Problems(frame)
            root == null -> Box(GlanceModifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) { empty() }
            else -> {
                if (modal != null) ModalBar(modal)
                val all = rows(frame)
                val rows = if (rowLimit != null) all.take(rowLimit) else all
                LazyColumn(GlanceModifier.fillMaxSize().padding(horizontal = 12.dp)) {
                    // The id is the node's position in the program, so a row keeps its identity (and the
                    // list its scroll offset) when a new chunk re-parses everything.
                    items(rows, itemId = { it.key.hashCode().toLong() }) { row ->
                        Box(GlanceModifier.fillMaxWidth().padding(vertical = 5.dp)) { Render(row) }
                    }
                    if (frame.streaming) item {
                        Text(LocalContext.current.getString(R.string.openui_glance_streaming), GlanceModifier.padding(vertical = 8.dp), TextStyle(GlanceTheme.colors.primary, 12.sp))
                    }
                    if (rows.size < all.size) item {
                        Text(LocalContext.current.getString(R.string.openui_glance_cut, all.size - rows.size), GlanceModifier.padding(vertical = 8.dp), TextStyle(GlanceTheme.colors.onSurfaceVariant, 12.sp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ModalBar(modal: Node) {
    Row(GlanceModifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(modal.string("title").orEmpty(), GlanceModifier.defaultWeight(), TextStyle(GlanceTheme.colors.onSurface, 16.sp, FontWeight.Bold), maxLines = 1)
        Text("✕", GlanceModifier.padding(10.dp).clickable(modal.setField(OpenUIValue.of(false), "open")), TextStyle(GlanceTheme.colors.onSurfaceVariant, 16.sp))
    }
}

@Composable
private fun Problems(frame: Frame) {
    Column(GlanceModifier.fillMaxSize().padding(16.dp)) {
        frame.errors.take(4).forEach { Text("${it.code.wire}: ${it.message}", style = TextStyle(GlanceTheme.colors.error, 12.sp), maxLines = 3) }
    }
}

@Composable
internal fun DefaultEmpty() {
    Text(LocalContext.current.getString(R.string.openui_glance_empty), style = TextStyle(GlanceTheme.colors.onSurfaceVariant, 14.sp))
}
