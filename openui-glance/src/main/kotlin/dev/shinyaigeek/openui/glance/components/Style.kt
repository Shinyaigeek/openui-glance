package dev.shinyaigeek.openui.glance.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import dev.shinyaigeek.openui.glance.runtime.Node

/** Text for display. One string past this length is clipped: a widget cannot page through it, and it costs update budget. */
internal fun Node.text(prop: String): String? = string(prop)?.let { if (it.length > MaxText) it.take(MaxText) + "…" else it }

private const val MaxText = 4000

internal fun gap(node: Node): Dp = when (node.string("gap")) {
    "none" -> 0.dp
    "xs" -> 2.dp
    "s" -> 4.dp
    "l" -> 12.dp
    "xl" -> 16.dp
    "2xl" -> 24.dp
    else -> 8.dp
}

@Composable
internal fun body(size: TextUnit = 14.sp, weight: FontWeight = FontWeight.Normal, color: ColorProvider = GlanceTheme.colors.onSurface) =
    TextStyle(color = color, fontSize = size, fontWeight = weight)

@Composable
internal fun muted(size: TextUnit = 12.sp) = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = size)

/** The fill and ink of a status variant (`info`, `success`, `warning`, `error`/`danger`, `neutral`). */
@Composable
internal fun tone(variant: String?): Pair<ColorProvider, ColorProvider> = with(GlanceTheme.colors) {
    when (variant) {
        "info" -> primaryContainer to onPrimaryContainer
        "success" -> secondaryContainer to onSecondaryContainer
        "warning" -> tertiaryContainer to onTertiaryContainer
        "error", "danger" -> errorContainer to onErrorContainer
        else -> surfaceVariant to onSurfaceVariant
    }
}

/** A filled, rounded box: the widget's stand-in for a card or a text field. */
@Composable
internal fun GlanceModifier.panel(variant: String?, pad: Dp = 12.dp): GlanceModifier = when (variant) {
    "clear" -> this
    "sunk" -> background(GlanceTheme.colors.surfaceVariant).cornerRadius(16.dp).padding(pad)
    else -> background(GlanceTheme.colors.surface).cornerRadius(16.dp).padding(pad)
}
