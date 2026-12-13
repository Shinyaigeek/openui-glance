package dev.shinyaigeek.openui.glance.components

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.text.Text
import com.openui.lang.OpenUIArray
import com.openui.lang.OpenUIValue
import dev.shinyaigeek.openui.glance.GlanceComponent
import dev.shinyaigeek.openui.glance.runtime.Node

private fun strings(node: Node, prop: String) = node.items(prop).map { it.takeUnless(OpenUIValue::isNull)?.toJsString().orEmpty() }
private fun numbers(node: Node, prop: String) = node.items(prop).map { it.numberOrNull() ?: 0.0 }
private fun series(node: Node) = node.children("series").map { Series(it.string("category").orEmpty(), numbers(it, "values")) }

/**
 * Paints [chart] at the width the launcher gave the widget. The bitmap is drawn at half the
 * screen density: all bitmaps of one update share a budget of 1.5 screens of ARGB pixels, and at
 * full density three charts would spend most of it.
 */
@Composable
private fun ChartImage(node: Node, height: Dp, chart: Chart) {
    val context = LocalContext.current
    val width = LocalSize.current.width - 48.dp
    val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    val colors = with(GlanceTheme.colors) {
        ChartColors(
            series = if (night) ChartColors.DarkSeries else ChartColors.LightSeries,
            text = onSurface.getColor(context).toArgb(),
            muted = onSurfaceVariant.getColor(context).toArgb(),
            grid = outline.getColor(context).toArgb() and 0x55FFFFFF,
            surface = surface.getColor(context).toArgb(),
        )
    }
    val scale = context.resources.displayMetrics.density * ChartScale
    val bitmap = remember(node.element, width, height, night) {
        ChartPainter((width.value * scale).toInt().coerceAtLeast(1), (height.value * scale).toInt(), scale, colors).paint(chart)
    }
    Column(GlanceModifier.fillMaxWidth()) {
        Image(ImageProvider(bitmap), node.type, GlanceModifier.fillMaxWidth().height(height), ContentScale.Fit)
        listOfNotNull(node.string("xLabel"), node.string("yLabel")).takeIf { it.isNotEmpty() }?.let { Text(it.joinToString(" · "), style = muted()) }
    }
}

internal const val ChartScale = 0.5f

private fun parts(node: Node): Pair<List<String>, List<Double>> = strings(node, "labels") to numbers(node, "values")

internal val ChartComponents = listOf(
    GlanceComponent("BarChart") { node -> ChartImage(node, 150.dp, Chart.Bars(strings(node, "labels"), series(node), node.string("variant") == "stacked", horizontal = false)) },
    GlanceComponent("HorizontalBarChart") { node ->
        val labels = strings(node, "labels")
        ChartImage(node, (40 + labels.size * 22).coerceAtMost(260).dp, Chart.Bars(labels, series(node), node.string("variant") == "stacked", horizontal = true))
    },
    GlanceComponent("LineChart") { node -> ChartImage(node, 150.dp, Chart.Lines(strings(node, "labels"), series(node), node.string("variant") ?: "linear", filled = false)) },
    GlanceComponent("AreaChart") { node -> ChartImage(node, 150.dp, Chart.Lines(strings(node, "labels"), series(node), node.string("variant") ?: "linear", filled = true)) },
    GlanceComponent("RadarChart") { node -> ChartImage(node, 190.dp, Chart.Radar(strings(node, "labels"), series(node))) },
    GlanceComponent("PieChart") { node ->
        val (labels, values) = parts(node)
        ChartImage(node, 170.dp, Chart.Pie(labels, values, node.string("variant") == "donut", node.string("appearance") == "semiCircular"))
    },
    GlanceComponent("RadialChart") { node -> parts(node).let { (labels, values) -> ChartImage(node, 170.dp, Chart.Radial(labels, values)) } },
    GlanceComponent("SingleStackedBarChart") { node -> parts(node).let { (labels, values) -> ChartImage(node, 70.dp, Chart.StackedBar(labels, values)) } },
    GlanceComponent("ScatterChart") { node ->
        val sets = node.children("datasets").map { set ->
            Dots(set.string("name").orEmpty(), set.children("points").map { Triple(it.number("x") ?: 0.0, it.number("y") ?: 0.0, it.number("z")) })
        }
        ChartImage(node, 170.dp, Chart.Scatter(sets))
    },
    GlanceComponent("Series") {},
    GlanceComponent("Slice") {},
    GlanceComponent("ScatterSeries") {},
    GlanceComponent("Point") {},
)

internal val DefaultComponents: List<GlanceComponent> =
    LayoutComponents + ContentComponents + ButtonComponents + FormComponents + TableComponents + ChartComponents
