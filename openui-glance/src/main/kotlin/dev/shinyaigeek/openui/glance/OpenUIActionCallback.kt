package dev.shinyaigeek.openui.glance

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.ToggleableStateKey
import com.openui.lang.OpenUIValue
import dev.shinyaigeek.openui.glance.runtime.Interaction

/**
 * Where every tap on an OpenUI widget lands. The launcher fires a PendingIntent; Glance starts
 * this process if it must and calls [onAction] with the parameters the view was built with: the
 * widget class and one encoded [Interaction].
 */
class OpenUIActionCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val widget = widgetOf(parameters[WidgetKey] ?: return) ?: return
        var interaction = Interaction.decode(parameters[InteractionKey] ?: return) ?: return
        // A compound button reports the state the launcher toggled it to; that is the truth, not our guess.
        val checked = parameters[ToggleableStateKey]
        if (checked != null && interaction is Interaction.SetFieldEntry) interaction = interaction.copy(value = OpenUIValue.of(checked))
        widget.dispatch(context, glanceId, interaction)
    }

    internal companion object {
        val WidgetKey = ActionParameters.Key<String>("openui.widget")
        val InteractionKey = ActionParameters.Key<String>("openui.interaction")

        fun widgetOf(className: String): OpenUIGlanceWidget? =
            runCatching { Class.forName(className).getDeclaredConstructor().newInstance() as OpenUIGlanceWidget }.getOrNull()
    }
}
