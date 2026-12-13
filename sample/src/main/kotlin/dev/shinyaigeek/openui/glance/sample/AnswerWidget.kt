package dev.shinyaigeek.openui.glance.sample

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import dev.shinyaigeek.openui.glance.OpenUIGlanceWidget
import dev.shinyaigeek.openui.glance.runtime.ActionEvent
import dev.shinyaigeek.openui.glance.runtime.ToolProvider

/** The whole integration: a widget class, its tools, and what a press that leaves the page does. */
class AnswerWidget : OpenUIGlanceWidget() {
    override val tools: ToolProvider get() = ToolProvider { name -> Tasks.tools[name] }

    override suspend fun onAction(context: Context, id: GlanceId, event: ActionEvent) {
        // "@ToAssistant" is the next user turn. Here the assistant is a recording picked by the message.
        if (event.type == ActionEvent.ContinueConversation) Streams.start(context, Streams.replayFor(event.humanFriendlyMessage))
        else super.onAction(context, id, event)
    }
}

class AnswerWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = AnswerWidget()
}
