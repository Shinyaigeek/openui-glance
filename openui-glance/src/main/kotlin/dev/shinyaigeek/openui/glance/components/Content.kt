package dev.shinyaigeek.openui.glance.components

import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import com.openui.lang.OpenUIObject
import com.openui.lang.OpenUIValue
import dev.shinyaigeek.openui.glance.GlanceComponent
import dev.shinyaigeek.openui.glance.R
import dev.shinyaigeek.openui.glance.Stacked
import dev.shinyaigeek.openui.glance.runtime.Node
import dev.shinyaigeek.openui.glance.setField

/** Styled text as one TextView: the escape hatch from Glance's String-only Text to a Spanned CharSequence. */
@Composable
internal fun RichText(text: CharSequence, modifier: GlanceModifier = GlanceModifier.fillMaxWidth()) {
    val context = LocalContext.current
    val views = RemoteViews(context.packageName, R.layout.openui_glance_text).apply {
        setTextViewText(R.id.openui_glance_text, text)
        setTextColor(R.id.openui_glance_text, GlanceTheme.colors.onSurface.getColor(context).toArgb())
    }
    AndroidRemoteViews(views, modifier)
}

@Composable
private fun Banner(variant: String?, title: String?, description: String?, dismiss: (@Composable () -> Unit)? = null) {
    val (fill, ink) = tone(variant)
    Row(GlanceModifier.fillMaxWidth().background(fill).cornerRadius(12.dp).padding(10.dp)) {
        Column(GlanceModifier.defaultWeight()) {
            title?.let { Text(it, style = body(14.sp, FontWeight.Bold, ink)) }
            description?.let { Text(it, style = body(13.sp, color = ink)) }
        }
        dismiss?.invoke()
    }
}

@Composable
private fun TagChip(text: String, variant: String?, large: Boolean = false) {
    val (fill, ink) = tone(variant)
    Box(GlanceModifier.background(fill).cornerRadius(10.dp).padding(horizontal = 8.dp, vertical = if (large) 4.dp else 2.dp)) {
        Text(text, style = body(if (large) 13.sp else 11.sp, FontWeight.Medium, ink), maxLines = 1)
    }
}

internal val ContentComponents = listOf(
    GlanceComponent("TextContent") { node ->
        val style = when (node.string("size")) {
            "small" -> muted(12.sp)
            "large" -> body(18.sp)
            "small-heavy" -> body(12.sp, FontWeight.Bold)
            "large-heavy" -> body(24.sp, FontWeight.Bold)
            else -> body()
        }
        Text(node.text("text").orEmpty(), style = style)
    },
    GlanceComponent("Label") { node -> Text(node.string("text").orEmpty(), style = body(13.sp, FontWeight.Medium)) },
    GlanceComponent("CardHeader") { node ->
        Column(GlanceModifier.fillMaxWidth()) {
            node.string("title")?.let { Text(it, style = body(16.sp, FontWeight.Bold)) }
            node.string("subtitle")?.let { Text(it, style = muted()) }
        }
    },
    GlanceComponent("MarkDownRenderer") { node ->
        Box(GlanceModifier.fillMaxWidth().panel(node.string("variant") ?: "clear")) { RichText(Markdown.render(node.text("textMarkdown").orEmpty())) }
    },
    GlanceComponent("Callout") { node ->
        // react-ui dismisses a bound Callout after 3 s on a timer. A widget has no timer that survives its
        // process, so the same binding is cleared by a tap on the cross instead.
        val bound = node.element.props["visible"] != null
        if (bound && node.fieldValue("visible")?.boolOrNull() != true) return@GlanceComponent
        Banner(node.string("variant"), node.string("title"), node.text("description")) {
            if (bound) Text("✕", GlanceModifier.padding(4.dp).clickable(node.setField(OpenUIValue.of(false), "visible")), body(14.sp, color = tone(node.string("variant")).second))
        }
    },
    GlanceComponent("TextCallout") { node -> Banner(node.string("variant"), node.string("title"), node.text("description")) },
    GlanceComponent("Image") { node -> RemoteImage(node.string("src"), node.string("alt"), 120.dp) },
    GlanceComponent("ImageBlock") { node -> RemoteImage(node.string("src"), node.string("alt"), 160.dp) },
    GlanceComponent("ImageGallery") { node ->
        // Every bitmap of an update counts against one budget, so a gallery shows a strip, not a grid of full images.
        val images = node.items("images").filterIsInstance<OpenUIObject>()
        val perRow = (LocalSize.current.width.value / 110).toInt().coerceIn(1, 4)
        Stacked(images.take(perRow * 2).chunked(perRow), GlanceModifier.fillMaxWidth()) { row ->
            Row(GlanceModifier.fillMaxWidth().padding(bottom = 4.dp)) {
                row.forEach { image ->
                    RemoteImage(image["src"]?.stringOrNull(), image["alt"]?.stringOrNull(), 72.dp, GlanceModifier.defaultWeight().padding(end = 4.dp))
                }
            }
        }
    },
    GlanceComponent("CodeBlock") { node ->
        Column(GlanceModifier.fillMaxWidth().panel("sunk", 10.dp)) {
            node.string("language")?.let { Text(it, style = muted(10.sp)) }
            Text(node.text("codeString").orEmpty(), style = body(12.sp).copy(fontFamily = FontFamily.Monospace))
        }
    },
    GlanceComponent("Tag") { node -> TagChip(node.string("text").orEmpty(), node.string("variant"), node.string("size") == "lg") },
    GlanceComponent("TagBlock") { node ->
        val tags = node.items("tags").mapNotNull { it.stringOrNull() }
        val perRow = (LocalSize.current.width.value / 90).toInt().coerceIn(1, 6)
        Stacked(tags.chunked(perRow), GlanceModifier.fillMaxWidth()) { row ->
            Row(GlanceModifier.padding(bottom = 4.dp)) { row.forEach { Box(GlanceModifier.padding(end = 4.dp)) { TagChip(it, "neutral") } } }
        }
    },
)
