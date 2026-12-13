package dev.shinyaigeek.openui.glance.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ButtonDefaults
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.clickable
import androidx.glance.appwidget.components.FilledButton
import androidx.glance.appwidget.components.OutlineButton
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import dev.shinyaigeek.openui.glance.GlanceComponent
import dev.shinyaigeek.openui.glance.LocalOpenUI
import dev.shinyaigeek.openui.glance.press
import dev.shinyaigeek.openui.glance.runtime.Node

@Composable
private fun OpenUIButton(node: Node) {
    val label = node.string("label").orEmpty()
    val variant = node.string("variant") ?: "primary"
    // As react-ui: only a primary button validates its form, and a button is inert until the answer is complete.
    val onClick = node.press(label, validate = variant == "primary")
    val enabled = !LocalOpenUI.current.frame.streaming
    val destructive = node.string("type") == "destructive"
    val accent = if (destructive) GlanceTheme.colors.error else GlanceTheme.colors.primary
    when (variant) {
        "primary" -> FilledButton(
            label, onClick, enabled = enabled, maxLines = 1,
            colors = ButtonDefaults.buttonColors(accent, if (destructive) GlanceTheme.colors.onError else GlanceTheme.colors.onPrimary),
        )
        "secondary" -> OutlineButton(label, accent, onClick, enabled = enabled, maxLines = 1)
        else -> Text(
            label, (if (enabled) GlanceModifier.clickable(onClick) else GlanceModifier).padding(horizontal = 12.dp, vertical = 10.dp),
            body(14.sp, FontWeight.Medium, accent), maxLines = 1,
        )
    }
}

internal val ButtonComponents = listOf(
    GlanceComponent("Button") { node -> OpenUIButton(node) },
    GlanceComponent("Buttons") { node -> Flow(node, node.children("buttons"), row = node.string("direction") != "column") },
)
