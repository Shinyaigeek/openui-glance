package dev.shinyaigeek.openui.glance.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.CheckBox
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.RadioButton
import androidx.glance.appwidget.Switch
import androidx.glance.appwidget.selectableGroup
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import com.openui.lang.OpenUIArray
import com.openui.lang.OpenUIObject
import com.openui.lang.OpenUIValue
import dev.shinyaigeek.openui.glance.GlanceComponent
import dev.shinyaigeek.openui.glance.InputRequest
import dev.shinyaigeek.openui.glance.Render
import dev.shinyaigeek.openui.glance.Stacked
import dev.shinyaigeek.openui.glance.askInput
import dev.shinyaigeek.openui.glance.runtime.Node
import dev.shinyaigeek.openui.glance.runtime.Role
import dev.shinyaigeek.openui.glance.setField
import dev.shinyaigeek.openui.glance.setFieldEntry

/** A box that looks like a text field and opens the input handoff when tapped. */
@Composable
private fun FieldBox(text: String?, placeholder: String?, onClick: Action, trailing: String? = null, lines: Int = 1) {
    Row(GlanceModifier.fillMaxWidth().panel("sunk", 10.dp).clickable(onClick), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text ?: placeholder.orEmpty(), GlanceModifier.defaultWeight(), maxLines = lines,
            style = if (text == null) muted(14.sp) else body(),
        )
        trailing?.let { Text(it, style = muted(14.sp)) }
    }
}

/** The label a field is asked under in the handoff dialog. */
private fun title(node: Node) = node.string("placeholder") ?: node.string("label") ?: node.string("name").orEmpty()

@Composable
private fun FieldError(node: Node) {
    node.fieldError?.let { Text(it, GlanceModifier.padding(top = 2.dp), body(12.sp, color = GlanceTheme.colors.error)) }
}

/** A group's checkbox, switch or radio rows: the platform's own compound buttons, toggled in the launcher. */
@Composable
private fun Choices(node: Node, row: @Composable (item: Node) -> Unit) {
    Stacked(node.children("items"), GlanceModifier.fillMaxWidth().selectableGroup()) { item ->
        Column(GlanceModifier.fillMaxWidth().padding(vertical = 2.dp)) {
            row(item)
            item.string("description")?.takeIf { it.isNotEmpty() }?.let { Text(it, GlanceModifier.padding(start = 40.dp), muted()) }
        }
    }
}

private fun checked(group: Node, item: Node): Boolean =
    (group.fieldValue() as? OpenUIObject)?.get(item.string("name").orEmpty())?.boolOrNull() ?: (item.bool("defaultChecked") == true)

internal val FormComponents = listOf(
    GlanceComponent("Form", Role.Form) { node ->
        Column(GlanceModifier.fillMaxWidth()) {
            Stacked(node.children("fields"), GlanceModifier.fillMaxWidth()) { Box(GlanceModifier.padding(bottom = 10.dp)) { Render(it) } }
            node.child("buttons")?.let { Render(it) }
        }
    },
    GlanceComponent("FormControl") { node ->
        val input = node.child("input")
        Column(GlanceModifier.fillMaxWidth()) {
            Text(node.string("label").orEmpty(), GlanceModifier.padding(bottom = 4.dp), body(13.sp, FontWeight.Medium))
            input?.let { Render(it) }
            node.string("hint")?.let { Text(it, GlanceModifier.padding(top = 2.dp), muted()) }
            input?.let { FieldError(it) }
        }
    },
    GlanceComponent("Input", Role.Field) { node ->
        val value = node.fieldValue()?.toJsString()?.takeIf { it.isNotEmpty() }
        val type = node.string("type") ?: "text"
        val shown = if (type == "password") value?.let { "•".repeat(it.length) } else value
        FieldBox(shown, node.string("placeholder"), node.askInput(InputRequest.Text(title(node), value.orEmpty(), node.string("placeholder").orEmpty(), type)), "✎")
    },
    GlanceComponent("TextArea", Role.Field) { node ->
        val value = node.fieldValue()?.toJsString()?.takeIf { it.isNotEmpty() }
        val request = InputRequest.Text(title(node), value.orEmpty(), node.string("placeholder").orEmpty(), multiline = true)
        FieldBox(value, node.string("placeholder"), node.askInput(request), "✎", lines = node.number("rows")?.toInt()?.coerceIn(2, 8) ?: 3)
    },
    GlanceComponent("Select", Role.Field) { node ->
        val items = node.children("items")
        val value = node.fieldValue()?.stringOrNull()
        val request = InputRequest.Choice(title(node), items.map { it.string("value").orEmpty() }, items.map { it.string("label").orEmpty() }, value)
        FieldBox(items.firstOrNull { it.string("value") == value }?.string("label"), node.string("placeholder") ?: "Select", node.askInput(request), "▾")
    },
    GlanceComponent("SelectItem") {},
    GlanceComponent("DatePicker", Role.Field) { node ->
        val range = node.string("mode") == "range"
        val value = node.fieldValue()
        val shown = (value as? OpenUIObject)?.let { "${it["from"]?.stringOrNull()} → ${it["to"]?.stringOrNull()}" } ?: value?.stringOrNull()
        val current = (value as? OpenUIObject)?.get("from")?.stringOrNull() ?: value?.stringOrNull()
        FieldBox(shown, if (range) "Pick dates" else "Pick a date", node.askInput(InputRequest.Date(title(node), range, current)), "▾")
    },
    GlanceComponent("Slider", Role.Field) { node ->
        // No drag on a widget: a slider is a bar with a step down and a step up.
        val min = node.number("min") ?: 0.0
        val max = node.number("max") ?: 100.0
        val step = node.number("step")?.takeIf { it > 0 } ?: ((max - min) / 10)
        val value = ((node.fieldValue() ?: node["defaultValue"]) as? OpenUIArray)?.getOrNull(0)?.numberOrNull() ?: min
        fun to(next: Double) = OpenUIArray(listOf(OpenUIValue.of(next.coerceIn(min, max))))
        Column(GlanceModifier.fillMaxWidth()) {
            Text("${node.string("label") ?: node.string("name").orEmpty()}: ${OpenUIValue.of(value).toJsString()}", style = body(13.sp))
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("−", GlanceModifier.padding(horizontal = 12.dp, vertical = 6.dp).clickable(node.setField(to(value - step))), body(20.sp, FontWeight.Bold, GlanceTheme.colors.primary))
                LinearProgressIndicator(
                    if (max > min) ((value - min) / (max - min)).toFloat() else 0f,
                    GlanceModifier.defaultWeight().height(6.dp), GlanceTheme.colors.primary, GlanceTheme.colors.surfaceVariant,
                )
                Text("+", GlanceModifier.padding(horizontal = 12.dp, vertical = 6.dp).clickable(node.setField(to(value + step))), body(20.sp, FontWeight.Bold, GlanceTheme.colors.primary))
            }
        }
    },
    GlanceComponent("CheckBoxGroup", Role.Field) { node ->
        Choices(node) { item ->
            val on = checked(node, item)
            CheckBox(on, node.setFieldEntry(item.string("name").orEmpty(), !on), text = item.string("label").orEmpty(), style = body())
        }
    },
    GlanceComponent("CheckBoxItem") {},
    GlanceComponent("SwitchGroup", Role.Field) { node ->
        Choices(node) { item ->
            val on = checked(node, item)
            Switch(on, node.setFieldEntry(item.string("name").orEmpty(), !on), GlanceModifier.fillMaxWidth(), text = item.string("label").orEmpty(), style = body())
        }
    },
    GlanceComponent("SwitchItem") {},
    GlanceComponent("RadioGroup", Role.Field) { node ->
        val value = node.fieldValue()?.stringOrNull() ?: node.string("defaultValue")
        Choices(node) { item ->
            val option = item.string("value").orEmpty()
            RadioButton(option == value, node.setField(OpenUIValue.of(option)), text = item.string("label").orEmpty(), style = body())
        }
    },
    GlanceComponent("RadioItem") {},
)
