package dev.shinyaigeek.openui.glance.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import dev.shinyaigeek.openui.glance.GlanceComponent
import dev.shinyaigeek.openui.glance.MaxChildren
import dev.shinyaigeek.openui.glance.Render
import dev.shinyaigeek.openui.glance.Stacked
import dev.shinyaigeek.openui.glance.runtime.Node
import dev.shinyaigeek.openui.glance.setView

/** Components that keep their own size in a row; anything else shares the row's width equally. */
private val Inline = setOf("Button", "Tag", "TextContent", "Label", "Image", "Separator")

/**
 * A Stack's or Card's children along its `direction`. A widget has no flex layout: a row that
 * holds blocks splits its width equally, and `wrap` breaks it into as many rows as the size the
 * launcher gave the widget needs.
 */
@Composable
internal fun Flow(
    node: Node,
    children: List<Node>,
    modifier: GlanceModifier = GlanceModifier,
    row: Boolean = node.string("direction") == "row",
) {
    val gap = gap(node)
    val align = node.string("align")
    if (!row) {
        val horizontal = when (align) {
            "center" -> Alignment.CenterHorizontally
            "end" -> Alignment.End
            else -> Alignment.Start
        }
        return Stacked(children.withIndex().toList(), modifier.fillMaxWidth(), horizontal) { (i, child) ->
            Box(GlanceModifier.padding(top = if (i == 0) 0.dp else gap)) { Render(child) }
        }
    }
    val share = children.any { it.type !in Inline }
    val perRow = when {
        node.bool("wrap") == true && share -> (LocalSize.current.width.value / 150).toInt().coerceIn(1, MaxChildren)
        share -> 4
        else -> MaxChildren
    }
    val vertical = when (align) {
        "start" -> Alignment.Top
        "end" -> Alignment.Bottom
        else -> Alignment.CenterVertically
    }
    val horizontal = when (node.string("justify")) {
        "center" -> Alignment.CenterHorizontally
        "end" -> Alignment.End
        else -> Alignment.Start
    }
    Stacked(children.chunked(perRow).withIndex().toList(), modifier.fillMaxWidth()) { (r, row) ->
        Row(GlanceModifier.fillMaxWidth().padding(top = if (r == 0) 0.dp else gap), horizontal, vertical) {
            row.forEachIndexed { i, child ->
                val cell = GlanceModifier.padding(start = if (i == 0) 0.dp else gap)
                Box(if (share) cell.defaultWeight() else cell) { Render(child) }
            }
        }
    }
}

internal val LayoutComponents = listOf(
    GlanceComponent("Stack") { node -> Flow(node, node.children("children")) },
    GlanceComponent("Card") { node -> Flow(node, node.children("children"), GlanceModifier.fillMaxWidth().panel(node.string("variant") ?: "card")) },
    GlanceComponent("Separator") { node ->
        val line = GlanceModifier.background(GlanceTheme.colors.outline)
        if (node.string("orientation") == "vertical") Box(line.width(1.dp).height(20.dp)) {} else Box(line.fillMaxWidth().height(1.dp)) {}
    },
    // No pager and no swipe on a widget: tabs, accordions and carousels switch by tap, and the choice is view state.
    GlanceComponent("Tabs") { node ->
        val tabs = node.children("items")
        val open = tabs.firstOrNull { it.string("value") == node.view } ?: tabs.firstOrNull()
        Column(GlanceModifier.fillMaxWidth()) {
            Row(GlanceModifier.fillMaxWidth()) {
                tabs.take(MaxChildren).forEach { tab ->
                    val selected = tab === open
                    Column(GlanceModifier.defaultWeight().clickable(node.setView(tab.string("value"))), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            tab.string("trigger").orEmpty(), GlanceModifier.padding(vertical = 8.dp), maxLines = 1,
                            style = body(13.sp, if (selected) FontWeight.Bold else FontWeight.Normal, if (selected) GlanceTheme.colors.primary else GlanceTheme.colors.onSurfaceVariant),
                        )
                        Box(GlanceModifier.fillMaxWidth().height(2.dp).background(if (selected) GlanceTheme.colors.primary else GlanceTheme.colors.outline)) {}
                    }
                }
            }
            if (open != null) Stacked(open.children("content"), GlanceModifier.fillMaxWidth().padding(top = 8.dp)) {
                Box(GlanceModifier.padding(bottom = 8.dp)) { Render(it) }
            }
        }
    },
    GlanceComponent("TabItem") {},
    GlanceComponent("Accordion") { node ->
        Stacked(node.children("items"), GlanceModifier.fillMaxWidth()) { item ->
            val open = node.view == item.string("value")
            Column(GlanceModifier.fillMaxWidth()) {
                Row(GlanceModifier.fillMaxWidth().padding(vertical = 8.dp).clickable(node.setView(if (open) null else item.string("value")))) {
                    Text(item.string("trigger").orEmpty(), GlanceModifier.defaultWeight(), body(14.sp, FontWeight.Medium))
                    Text(if (open) "▾" else "▸", style = muted(14.sp))
                }
                if (open) Stacked(item.children("content"), GlanceModifier.fillMaxWidth()) { Box(GlanceModifier.padding(bottom = 8.dp)) { Render(it) } }
                Box(GlanceModifier.fillMaxWidth().height(1.dp).background(GlanceTheme.colors.outline)) {}
            }
        }
    },
    GlanceComponent("AccordionItem") {},
    GlanceComponent("Steps") { node ->
        Stacked(node.children("items").withIndex().toList(), GlanceModifier.fillMaxWidth()) { (i, step) ->
            Row(GlanceModifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Box(GlanceModifier.size(22.dp).background(GlanceTheme.colors.primary).cornerRadius(11.dp), contentAlignment = Alignment.Center) {
                    Text("${i + 1}", style = body(12.sp, FontWeight.Bold, GlanceTheme.colors.onPrimary).copy(textAlign = TextAlign.Center))
                }
                Column(GlanceModifier.defaultWeight().padding(start = 8.dp)) {
                    Text(step.string("title").orEmpty(), style = body(14.sp, FontWeight.Medium))
                    step.string("details")?.let { Text(it, style = muted()) }
                }
            }
        }
    },
    GlanceComponent("StepsItem") {},
    GlanceComponent("Carousel") { node ->
        val pages = node.items("children")
        if (pages.isEmpty()) return@GlanceComponent
        val index = (node.view?.toIntOrNull() ?: 0).coerceIn(0, pages.lastIndex)
        Column(GlanceModifier.fillMaxWidth().panel(node.string("variant") ?: "card")) {
            Stacked(node.children("children").filter { it.key.startsWith("${node.key}/children.$index.") || it.key == "${node.key}/children.$index" }, GlanceModifier.fillMaxWidth()) {
                Box(GlanceModifier.padding(bottom = 6.dp)) { Render(it) }
            }
            Row(GlanceModifier.fillMaxWidth(), Alignment.CenterHorizontally, Alignment.CenterVertically) {
                Text("‹", GlanceModifier.padding(horizontal = 16.dp, vertical = 4.dp).clickable(node.setView("${(index + pages.size - 1) % pages.size}")), body(20.sp))
                Text("${index + 1} / ${pages.size}", style = muted())
                Text("›", GlanceModifier.padding(horizontal = 16.dp, vertical = 4.dp).clickable(node.setView("${(index + 1) % pages.size}")), body(20.sp))
            }
        }
    },
    // Drawn by the widget surface while it is open (see OpenUISurface); in place it takes no room.
    GlanceComponent("Modal") {},
)
