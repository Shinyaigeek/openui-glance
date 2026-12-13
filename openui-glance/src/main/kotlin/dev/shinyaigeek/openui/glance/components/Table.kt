package dev.shinyaigeek.openui.glance.components

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import com.openui.lang.OpenUIElement
import dev.shinyaigeek.openui.glance.GlanceComponent
import dev.shinyaigeek.openui.glance.R
import dev.shinyaigeek.openui.glance.Render
import dev.shinyaigeek.openui.glance.Stacked

/** Rows drawn before the table says "+N more": each row is a view tree the launcher must inflate. */
private const val MaxRows = 20

internal val TableComponents = listOf(
    GlanceComponent("Table") { node ->
        // A widget cannot scroll sideways, so the table shows the columns that fit the width it was given.
        val columns = node.children("columns").take((LocalSize.current.width.value / 72).toInt().coerceIn(2, 6))
        val rows = columns.maxOfOrNull { it.items("data").size } ?: 0
        Column(GlanceModifier.fillMaxWidth()) {
            Row(GlanceModifier.fillMaxWidth().padding(vertical = 4.dp)) {
                columns.forEach { col ->
                    val end = col.string("type") == "number"
                    Text(col.string("label").orEmpty(), GlanceModifier.defaultWeight().padding(end = 12.dp), muted(11.sp).copy(fontWeight = FontWeight.Bold, textAlign = if (end) TextAlign.End else TextAlign.Start), maxLines = 1)
                }
            }
            Stacked((0 until minOf(rows, MaxRows)).toList(), GlanceModifier.fillMaxWidth()) { r ->
                Column(GlanceModifier.fillMaxWidth()) {
                    Box(GlanceModifier.fillMaxWidth().height(1.dp).background(GlanceTheme.colors.outline)) {}
                    Row(GlanceModifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        columns.forEach { col ->
                            val cell = col.items("data").getOrNull(r)
                            val end = col.string("type") == "number"
                            Box(GlanceModifier.defaultWeight().padding(end = 12.dp), contentAlignment = if (end) Alignment.CenterEnd else Alignment.CenterStart) {
                                val component = col.at(cell, "data.$r")
                                if (component != null) Render(component)
                                else Text(cell?.takeUnless { it.isNull }?.toJsString().orEmpty(), style = body(13.sp), maxLines = 2)
                            }
                        }
                    }
                }
            }
            if (rows > MaxRows) Text(LocalContext.current.getString(R.string.openui_glance_more, rows - MaxRows), style = muted())
        }
    },
    GlanceComponent("Col") {},
)
